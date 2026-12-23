# Design

## Context

现状与约束见 proposal.md - Why。补充本设计所需的实测上下文：

- `SceneGlobalActorRuntime`（`sceneserver/global/`，继承 common 的 `ProcessGlobalActorRuntime`）`implements GlobalActorCommandSink`，由图构造、`ProcessGraphEntry:114-115` 显式 `setGlobalActor(...)` 后 `start()`；命令契约是 `ProcessGlobalCommand`（`@FunctionalInterface`，`extends ProcessPojo`），执行体是 `execute()`，由 `ProcessGlobalActorRuntime` 的单条 `vt-scene-global-actor-` 虚拟线程串行 drain。既有 `BattleUnregisterTask`（`battle/manager/`）是注销命令的样板。
- `EnhancedBattleSessionManager`（`process/`，`ProcessService`）是注册表唯一调用面：写 6 处（`:104` 残留清理、`:117` 注册、`:176` 绑定、`:196` 解绑、`:465` 未接线兜底、`:592` 清空），读集中在 `submitBattleMessage` / `submitPlayerMessageByUser` / `broadcastToBattle` / `sendToUser` / `finishBattleInOwnerThread` / 统计方法。
- 入站消息在每连接虚拟线程（`ServerSession`）上由 `handler/*` 处理，未投递给全局 actor；出站由 battle owner 线程经 `BattleSessionBroadcastOutbound(this)` / `BattleSessionUnicastOutbound(this)` 回调。因此读写都不是 owner 线程。
- `check_cross_thread_dispatch.py` 只扫 `submitCommand` / `offerCommand` / `executeInBattle` / `executeInProgressBattle`；`GlobalActorCommandSink.submit(...)` 不在判据内，`EnhancedBattleSessionManager` 在 `cross_thread_dispatch_allowlist.txt` 的 `calls=1` SHALL 保持不变。
- `check_thread_ownership_no_lock.py` 的 `STALE` 只在文件已无登记 API 时触发，故销项必须由代码降级推动；本 change SHALL NOT 改判据、SHALL NOT 扩基线。

**apply 阶段实证的范围修订**：`BattleService.java` 有 20+ 处战斗线程反查 `getBattleSession` / `getBattleInfo` / `getUserBattleInfo`，另见 `BattleEntryAppService` 2 处、`BattleMessageParser` 1 处；把离线 / 观战的 `offerCommand` 挪进全局命令体会令第 13 步门禁报 `CALLS_INCREASE` 与 3 条 `STALE`（基线只减不增）。因此本 change 收敛为**前置批次**：只交付建战链与 GC 入站路由的命令化，容器降级与基线销项留待后续 change。

## Goals / Non-Goals

**Goals:**

- 把 CreateBattle 建战链与 GC 入站路由的跨线程读写迁移到进程全局 actor 线程上的具名命令体内，`handler/` 层零注册表读点，且 `check_all.py` 全 14 步保持绿。
- 建立「具名 `ProcessGlobalCommand` + 进程级窄接口 + `GlobalActorCommandSink`」这一可复用的收口形态，供后续批次沿用。
- 用语义锁测试把「改回就地装配」「改回连接线程就地查表」「命令改回依赖 `ProcessService` 实现类」三类回退变成真红。

**Non-Goals:**

- 不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、不改任何门禁判据或基线计数。
- 不改协议线格式、消息 ID、战斗数值、C++ 对齐结论；不改 `BattleSession` 职责边界与四层契约体系。
- 不引入新的线程、调度器、快照发布机制或请求-响应同步原语；不新增「批次到期」门禁（用户裁定另开 change）。

## Decisions

### D1 采用「读写命令化」，不采用只读快照与 Future 请求-响应

把跨线程的读与写迁移到全局 actor 线程上的命令体内：连接线程只做反序列化 + 投递命令，由 owner 线程查表后把战斗消息投给 `BattleSession` 的 actor 通道。这是 `process-global-actor` spec「连接线程只投递命令」「全局线程独占注册表」的既定形态。

**命令粒度是「入站编排级」，不是「单个写操作级」**（apply 阶段实证修订）：`BattleMessageService.handleCreateBattle` 是同步链（`:85` 读 → `createBattleWithId` 注册 → `:156` 加人 → `:169` `startBattle` 读 session → `:174` 回包，`create-battle-thread-start-order` spec 的 S1/S2/S3 锁定该时序），若只把 `:117` 注册异步投递，`startBattle` 会读到空注册表并回 `success=false`。因此 SHALL 由一条 `CreateBattleCommand` 把整条建战链搬到 owner 线程，命令体内直接调用原业务方法；owner 线程内的写 SHALL NOT 再封装命令（`cross-thread-dispatch-only` S1/S3）。

- 备选 A「发布后只读快照」：**否决**：快照引用跨线程发布需要 `volatile` / `AtomicReference`，会命中 `check_thread_ownership_no_lock.py` 的 `API_PATTERN`；现有基线的 `allowed_apis` 是子集校验，新增任一处都会 `UNDECLARED_API` / `MISSING`，而本 change 不改门禁、不扩基线。留作后续「门禁增强」change 的议题。
- 备选 B「`CompletableFuture` 请求-响应」：**否决**：把全局 actor 当作同步 RPC，违反「SHALL 只经并发队列投递命令消息」且存在死锁面，也与 `cross-thread-dispatch-only` 的「SHALL NOT 提供内联执行能力」相悖。
- 备选 C「只收口写、读侧保留 `ConcurrentHashMap`」：**否决**，无法销项，且正是本路线图要消除的偏差。

### D2 命令类形态与落点

每类收口用一个独立的具名 `ProcessGlobalCommand` 实现类，落在 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`。按 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.2，`ProcessGlobalCommand extends ProcessPojo`，命令类天然只声明一个层次契约（Pojo），与 `scope_of()` 判 `process` 一致。落 `process/` 而非 `battle/manager/`：避免新增「战斗包树内却属进程级」的契约作用域错位。

**关键约束（apply 阶段撞 `ProcessLayerContractTest#dependenciesAreOneWay` 后补）**：命令类属 `ProcessPojo` 层，SHALL NOT 以字段 / 构造参数依赖 `ProcessService` 实现类；因此每类收口配一个无层次契约的进程级窄接口（沿用既有 `BattleUnregisterSink` 先例），由 service 实现，命令只依赖窄接口。

新增文件（每个恰好一个顶层类型、无嵌套类型 / 匿名类 / lambda / 方法引用 / switch，A10）：

| 新文件（均在 `sceneserver/process/`） | 承载的收口 |
|---|---|
| `CreateBattleCommand.java` | CreateBattle 入站整链：命令体内调 `handleCreateBattleInOwnerThread`，原链（含注册、残留清理、绑定、`startBattle`、回包）整体在 owner 线程执行 |
| `RouteInboundBattleMessageCommand.java` | GC 入站查表 + 归属校验 + 向 `BattleSession` 投递，覆盖 `submitBattleMessage` / `submitPlayerMessageByUser` 两类入口 |
| `ClearBattleMappingsCommand.java` | `:592` 全量清空（仅测试 / 关闭路径） |
| `CreateBattleSink.java` | `BattleMessageService` 实现的建战链窄接口 |
| `InboundMessageRouteSink.java` | `EnhancedBattleSessionManager` 实现的入站路由窄接口 |
| `BattleMappingsClearSink.java` | `EnhancedBattleSessionManager` 实现的清空窄接口 |

`EnhancedBattleSessionManager` 新增单一窄入口 `submitGlobalCommand(ProcessGlobalCommand)`（内部走既有 `globalActor` 字段），并把跨线程入口分为「只投递」与「只在 owner 线程执行的 `*InOwnerThread` 业务方法」两类；命令体调后者，SHALL NOT 再经命令通道绕行。`BattleMessageService.handleCreateBattle` 改为投递，原逻辑改名 `handleCreateBattleInOwnerThread`，返回值语义变为「投递成功」，测试夹具以同步 sink 保证原断言成立。

`:465` 的「global actor 未接线时就地清理」兜底 SHALL 删除：图入口已无条件接线，保留它等于给非 owner 线程留一条合法就地写口子（与 `线程归属与零额外加锁规则.md` 规则 4 冲突）。测试侧新增 `ImmediateGlobalActorCommandSink` / `ImmediateCommandAnswer`（具名类）供不启动真实 actor 的夹具接线；生产 API SHALL NOT 提供内联执行分支。

### D3 入站 handler 的可观测性改法

窄入口返回值语义变为「投递成功」，成败诊断 SHALL 移到 owner 线程的 `routeInboundMessageInOwnerThread`：统一键 `[BATTLE_FLOW] Inbound submit failed`（含 `battleId` / `userId` / `msgId` / `battlesTotal` 真实值），`submit` 返回 false 记英文 WARN 且 SHALL NOT 静默丢包；成功日志键（`TrySelectHero submitted` / `SelectHero submitted` 等）保留在 handler。handler 与 `CreateBattleHandler` 的调用形态 SHALL NOT 改变，由窄入口内部统一投递，避免十余个 handler 各自持有 sink 或改装配类（LoD / ISP，也避开 common 模块 `MessageHandlerManager.processMessage` 这一 8 模块共用收口点）。

### D4 后续批次才做的收口（本 change 未实施，apply 实证后回退）

`broadcastToBattle` / `sendToUser` 的出站查表、`finishBattleInOwnerThread` / `removePlayerFromBattle` 的解绑、`BattleSyncAllBattleInfoService.reportToCentral()` 的对账读、以及离线 / 观战 handler 的 `offerCommand`，SHALL 留待批 B：先解决 `BattleService` 业务链的反查与第 13 步基线口径冲突，再统一命令化。本 change 的回退是「不静默扩范围」的执行结果，不是遗漏。

### D5 分批路线图与销项判据

路线图：批 A（本 change）入站编排命令化 → 批 B `BattleService` / `BattleEntryAppService` / `BattleMessageParser` 读面收口与第 13 步基线口径 → 批 C `BattleSessionRegistry` 降级 + 销 1 条基线（85 → 84）→ 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块基线。每批独立验证、独立本地 commit、各批另开 change。销项判据统一为：`code_hits` 空集 → 删除基线条目 → `STALE=0` 且 `violations=0` → 语义锁真红验证。

### D6 不改门禁、不扩基线

本 change SHALL NOT 修改 `check_thread_ownership_no_lock.py`、`check_cross_thread_dispatch.py` 的判据，SHALL NOT 向四份 `*_allowlist.txt` 追加条目或抬高计数。基线本批次保持 85 条不变。

## Risks / Trade-offs

- [Risk] 改动面大于「单文件」，牵连入站链路时序与既有定向测试 → Mitigation：按建战链 / 入站路由分为 2 个内部子阶段，每阶段独立跑定向测试 + `check_all.py` 并单独本地 commit；发现需要改其它注册表立即停手并入后续批次。
- [Risk] 入站消息由同步查表改为命令排队，引入一帧延迟，且 `boolean` 返回语义消失 → Mitigation：成败日志移入命令体、键与英文模板保持可检索；`submit` 失败记 WARN；`ProcessGlobalActorRuntime` 的 `drainOneFrame` 已在一帧内 drain 至 `MAX_COMMANDS_PER_FRAME`，不新增节拍。
- [Risk] 本批未降级容器，基线不会自动到期（`STALE` 只在无违规 API 时触发） → Mitigation：在 proposal / tasks 的后续批次路线图显式登记销项前置条件，SHALL NOT 写成「已收口」；后续 change 以 `code_hits` 空集 + 销项 + 语义锁真红为验收。
- [Risk] 命令类持有跨契约族类型可能触发 J10 → Mitigation：命令只以窄接口为字段，命令体不新增跨族持久字段；`check_cross_scope_dependency.py --self-test` 与 `CrossScopeDependencyContractTest` 实测零违规。
- [Risk] 新命令类 / `implements` 变更属 P1/P6，热更 patch 会失败 → Mitigation：按 `JVM热更友好编码规范` §3.2 走停服更新。
- [Risk] 与 `cross_thread_dispatch_allowlist.txt` 的 `calls=1` 冲突 → Mitigation：新增投递统一走 `GlobalActorCommandSink.submit`（不在 `DISPATCH_NAMES` 内），第 13 步验证 `calls=1` 不被抬高；出站 / 离线收口因此延后到批 B。

## Migration Plan

1. **子阶段 1 建战链命令化 + 夹具接线**（已完成）：落 `CreateBattleCommand` / `ClearBattleMappingsCommand` 与 3 个窄接口、`ImmediateGlobalActorCommandSink` / `ImmediateCommandAnswer`；`BattleMessageService.handleCreateBattle` 改为投递、原逻辑改名 `handleCreateBattleInOwnerThread`；manager 加 `submitGlobalCommand` 窄入口并删除 `:465` 兜底。验证建战链定向测试与 step 3 / 13 门禁。
2. **子阶段 2 入站路由命令化**（已完成）：落 `RouteInboundBattleMessageCommand`，manager 的 `submitBattleMessage` / `submitPlayerMessageByUser` 改为投递 + `*InOwnerThread`，`ReportGCMsgHandler` 连接线程读点清零、诊断日志移入 owner 线程。验证 `check_all.py` 14/14 与定向测试。
3. **语义锁与最终验证**（已完成）：`SceneInboundGlobalActorDispatchContractTest` 三个方法 + 真红验证 + 全量门禁 / `openspec validate --strict`。
4. **回滚**：子阶段 3（出站 / 离线 / 对账命令化）因撞第 13 步门禁与 `BattleService` 读面问题已整体回退；各子阶段独立 commit，便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单逐条核对（1-7 为 SOLID，8-21 为项目级约束）：

| # | 判定 | 说明 |
|---|---|---|
| 1 SRP | 满足 | 3 个命令类各只承载一类入站编排收口；`BattleSessionRegistry` 仍只做注册 / 解绑 / 查找 / 统计，`EnhancedBattleSessionManager` 的 `*InOwnerThread` 只承载原业务方法 |
| 2 OCP | 满足 | 通过新增具名 `ProcessGlobalCommand` 实现扩展收口，不改 `ProcessGlobalActorRuntime` / `GlobalActorCommandSink` 契约 |
| 3 LSP | 满足 | 命令类实现既有 `ProcessGlobalCommand`，不新增子类型覆盖行为 |
| 4 DIP | 满足 | 调用面依赖 `GlobalActorCommandSink` 与 3 个进程级窄接口，不依赖 `SceneGlobalActorRuntime` 具体实现 |
| 5 ISP | 满足 | handler 不各自持有 sink，统一走 `EnhancedBattleSessionManager` 窄入口；命令接口保持单一 `execute()` |
| 6 LoD | 满足 | 命令体在 owner 线程直接调业务方法，不经根对象 accessor 链转发 |
| 7 CARP | 满足 | 命令类用组合持有窄接口，不靠继承复用 |
| 8 A1 | 满足 | `BattleSession` 完全不动，无门禁模板 / 业务算法回添；线程边界只在全局 actor 命令通道 |
| 9 A2 | 满足 | 无 Spring 容器注解、`@Bean`、`getInstance()`、容器反查；`SceneGlobalActorRuntime` 仍由编译期 Dagger 图构造并 `ProcessGraphEntry` 显式接线 |
| 10 A3 | 不适用 | 不新建虚拟线程 / 调度器，沿用既有 `ProcessGlobalActorRuntime`（内部走 `VirtualExecutors`） |
| 11 A4 | 不适用 | 不触碰 Nacos / 服务发现 / 配置缺失路径 |
| 12 A5 | 不适用 | 不改 `(namespace, msgId)` 路由归属 |
| 13 A6 | 满足 | 对齐 C++ 单主线程 + 字节 / 命令投递语义，不照抄死代码，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉及 objGuid / objIdx 规则 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 不适用 | 不写 `cpp_lastwar` / `unity_lastwar`，只读参考亦不引用新行号 |
| 17 A10 | 满足 | 3 个新增生产命令类与 3 个窄接口各一顶层类型，无嵌套 / 匿名 / lambda / 方法引用 / switch；两个测试夹具同为独立具名类；`check_hotswap_shape.py` 验证（`src/test` 按规范豁免） |
| 18 A10 / P1-P6 | 满足 | 结构变更（新类、`implements`）已在 Impact / Risks 标注，走停服更新不走 patch |
| 19 A10 / J1-J9 | 满足 | 命令类继承 `ProcessPojo`，恰好一个层次契约；无 `static final` 常量（J1）、无 `transient`（J4）、无实体 setter 调用（J7）、不新增业务 `*Utils`（J8）、不持有 `BattleSession` 根对象字段（J9）；`check_layer_hygiene.py` 第 11 步验证 |
| 20 A10 / 规模 | 满足 | 新命令类均为短类，`EnhancedBattleSessionManager` 远低于 2000 / 200 有效行；`check_java_size.py --all` 验证，不向 `java_size_allowlist.txt` 追加 |
| 21 A10 / J10 | 满足 | 不新增跨契约族持久字段；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 验证，不新增基线条目 / 不抬高计数 / 不加锁 |
