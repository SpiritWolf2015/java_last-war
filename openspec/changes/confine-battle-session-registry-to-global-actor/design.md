# Design

## Context

现状与约束见 proposal.md - Why。补充本设计所需的实测上下文：

- `SceneGlobalActorRuntime`（`sceneserver/global/`，继承 common 的 `ProcessGlobalActorRuntime`）`implements GlobalActorCommandSink`，由图构造、`ProcessGraphEntry:114-115` 显式 `setGlobalActor(...)` 后 `start()`；命令契约是 `ProcessGlobalCommand`（`@FunctionalInterface`，`extends ProcessPojo`），执行体是 `execute()`，由 `ProcessGlobalActorRuntime` 的单条 `vt-scene-global-actor-` 虚拟线程串行 drain。既有 `BattleUnregisterTask`（`battle/manager/`）是注销命令的样板。
- `EnhancedBattleSessionManager`（`process/`，`ProcessService`）是注册表唯一调用面：写 6 处（`:104` 残留清理、`:117` 注册、`:176` 绑定、`:196` 解绑、`:465` 未接线兜底、`:592` 清空），读集中在 `submitBattleMessage` / `submitPlayerMessageByUser` / `broadcastToBattle` / `sendToUser` / `finishBattleInOwnerThread` / 统计方法；`getBattleSession` 等经 `handler/`、`service/`、`battle/manager/*Outbound` 被间接调用。
- 入站消息在每连接虚拟线程（`ServerSession`）上由 `handler/*` 处理，未投递给全局 actor；出站由 battle owner 线程经 `BattleSessionBroadcastOutbound(this)` / `BattleSessionUnicastOutbound(this)` 回调。因此读写都不是 owner 线程。
- `check_cross_thread_dispatch.py` 只扫 `submitCommand` / `offerCommand` / `executeInBattle` / `executeInProgressBattle`；`GlobalActorCommandSink.submit(...)` 不在判据内，`EnhancedBattleSessionManager` 在 `cross_thread_dispatch_allowlist.txt` 的 `calls=1`（`FinishBattleCommand` 投递）SHALL 保持不变。
- `check_thread_ownership_no_lock.py` 的 `STALE` 只在文件已无登记 API 时触发，故销项必须由代码降级推动；本 change SHALL NOT 改判据、SHALL NOT 扩基线。

## Goals / Non-Goals

**Goals:**

- 让 `BattleSessionRegistry` 三张表成为「进程全局 actor 独占」的 `HashMap`，销掉 `thread_ownership_allowlist.txt` 的 1 条基线条目，且 `check_all.py` 全 14 步保持绿。
- 建立「具名 `ProcessGlobalCommand` + `GlobalActorCommandSink`」这一可复用的收口形态，供批 2/3 的 `UserNetRegistry` / `GateServerManager` 直接沿用。
- 用语义锁测试把「回添并发容器」「改回就地写」「改回连接线程就地查表」三类回退变成真红。

**Non-Goals:**

- 不动 `UserNetRegistry` / `GateServerManager` / 其它 84 条基线条目，不改 `check_thread_ownership_no_lock.py` 判据，不新增「批次到期」门禁（用户裁定另开 change）。
- 不改协议线格式、消息 ID、战斗数值、C++ 对齐结论；不改 `BattleSession` 职责边界与四层契约体系。
- 不引入新的线程、调度器、快照发布机制或请求-响应同步原语。

## Decisions

### D1 采用「读写全部命令化」，不采用只读快照与 Future 请求-响应

把跨线程的读与写都迁移到全局 actor 线程上的命令体内：连接线程只做反序列化 + 投递命令，battle owner 线程的出站/生命周期回调投递命令回全局 actor，由 owner 线程查表后把战斗消息投给 `BattleSession` 的 actor 通道。这正是 `process-global-actor` spec「连接线程只投递命令」「全局线程独占注册表」「战斗线程不反查全局注册表」三个 Scenario 的既定形态。

**命令粒度是「入站 / 出站编排级」，不是「单个写操作级」**（apply 阶段实证修订）：`BattleMessageService.handleCreateBattle` 是同步链（`:85` 读 → `createBattleWithId` 注册 → `:156` 加人 → `:169` `startBattle` 读 session → `:174` 回包，`create-battle-thread-start-order` spec 的 S1/S2/S3 锁定该时序），若只把 `:117` 注册异步投递，`startBattle` 会读到空注册表并回 `success=false`。因此 SHALL 由一条 `CreateBattleCommand` 把整条建战链搬到 owner 线程，命令体内直接调用原业务方法；owner 线程内的写 SHALL NOT 再封装命令（`cross-thread-dispatch-only` S1/S3）。同理 GC 入站路由、出站回推、对账上报各一条具名命令。

- 备选 A「发布后只读快照」：三表变更后构造 `Map.copyOf` 不可变快照（`final` 类、全 `final` 字段，符合 J10），读侧持有快照引用。**否决**：快照引用跨线程发布需要 `volatile` / `AtomicReference`，`check_thread_ownership_no_lock.py` 的 `API_PATTERN` 会命中；现有基线条目的 `allowed_apis` 是子集校验，新增任一处都会 `UNDECLARED_API` / `MISSING`，而本 change 明确不改门禁、不扩基线。故该方案须与「门禁增强」change 绑定，留作后续议题而非本批。
- 备选 B「`CompletableFuture` 请求-响应」：命令携带 Future，调用方阻塞等查表结果。**否决**：把全局 actor 当作同步 RPC，违反「SHALL 只经并发队列投递命令消息」且全局 actor 命令内等 battle 线程存在死锁面；`cross-thread-dispatch-only` spec 的「同线程投递的对外 API SHALL NOT 提供内联执行能力」也不欢迎这种折返。
- 备选 C「只收口写、读侧保留 `ConcurrentHashMap`」：**否决**，无法销项，且正是本 change 要消除的偏差。

### D2 命令类形态与落点

每类写/读收口用一个独立的具名 `ProcessGlobalCommand` 实现类，落在 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`（与 `GlobalActorCommandSink` / `BattleUnregisterSink` / `EnhancedBattleSessionManager` 同包）。按 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.2，进程级命令与配置值对象属 `Process*` 契约族；`ProcessGlobalCommand extends ProcessPojo`，故命令类天然只声明一个层次契约（Pojo），与 `scope_of()` 判 `process` 一致，不与 `InBattle*` / `TcpSession*` 混用。落 `process/` 而非 `battle/manager/`：避免再产生「战斗包树内却属进程级」的契约作用域错位（`thread_ownership_contract_scope_allowlist.txt` 已登记 42 条此类存量，SHALL NOT 新增）。

新增文件（每个恰好一个顶层类型、无嵌套类型 / 匿名类 / lambda / 方法引用 / switch，A10）：

| 新文件（均在 `sceneserver/process/`） | 承载的收口 |
|---|---|
| `CreateBattleCommand.java` | CreateBattle 入站整链：命令体内调 `BattleMessageService.handleCreateBattleInOwnerThread`，原链（含 `:117` 注册、`:104` 残留清理、`:176` 绑定、`startBattle`、回包）整体在 owner 线程执行 |
| `RouteInboundBattleMessageCommand.java` | GC 入站查表 + 归属校验 + 向 `BattleSession` 投递消息，覆盖 `submitBattleMessage` / `submitPlayerMessageByUser` 两类入口，并把成败日志与 `getTotalBattleCount()` 日志参数移入命令体 |
| `BattleOutboundCommand.java` | `broadcastToBattle` / `sendToUser` 的出站查表与回推，替代 battle owner 线程就地读 |
| `BattleRegistryStatsCommand.java` | 对账上报：命令体内执行 `BattleSyncAllBattleInfoService.reportToCentral()`（含 `getAllBattleInfos()` 读与 `trySendMsg`），触发点 `SceneServerConnector` 改为投递 |
| `UnbindUserFromBattleCommand.java` | battle owner 线程的 `finishBattleInOwnerThread` / `removePlayerFromBattle` 回调：解绑与「玩家清空则结束战斗」判定 |
| `ClearBattleMappingsCommand.java` | `:592` 全量清空（仅测试 / 关闭路径） |

`EnhancedBattleSessionManager` SHALL 新增单一窄入口 `submitGlobalCommand(ProcessGlobalCommand)`（内部走既有 `globalActor` 字段），并把跨线程入口方法分为两类：只投递的 `submitBattleMessage` / `submitPlayerMessageByUser` / `broadcastToBattle` / `sendToUser` / `clearAllBattles`，与只在 owner 线程执行的 `xxxInOwnerThread` 业务方法（原逻辑逐字搬入）；命令体调后者，SHALL NOT 再经命令通道绕行。`BattleMessageService.handleCreateBattle` 改为投递 `CreateBattleCommand`，原逻辑改名 `handleCreateBattleInOwnerThread` 供命令体调用，返回值语义变为「投递成功」，测试夹具以同步 sink 保证原断言成立。

`:465` 的「global actor 未接线时就地清理」兜底 SHALL 删除：图入口 `ProcessGraphEntry:114` 已无条件接线，未接线分支只属测试 / 异常路径，保留它等于给非 owner 线程留一条合法就地写口子（与 `线程归属与零额外加锁规则.md` 规则 4 冲突）。测试侧新增 `scene-server/src/test/java/.../ImmediateGlobalActorCommandSink.java`（具名类，同步执行 `execute()`）供不启动真实 actor 的夹具接线；生产 API SHALL NOT 提供内联执行分支（`cross-thread-dispatch-only` S3）。

### D3 入站 handler 的可观测性改法

`AskEnterBattleHandler` / `AskSelectHeroHandler` / `ReportGCMsgHandler` 等当前用 `submitBattleMessage` / `submitPlayerMessageByUser` 的 `boolean` 返回值做 WARN/DEBUG 日志与分支。命令化后 SHALL 把成败判定与日志整体移入 `RouteInboundBattleMessageCommand.execute()`：日志键（`[BATTLE_FLOW]`、`Submit failed`、`submitted`、`battlesTotal` 等）、字段顺序与英文模板保持可检索；窄入口返回值语义变为「投递成功」，`submit` 返回 false（actor 未运行 / 队列满）SHALL 记英文 WARN 且 SHALL NOT 静默丢包。handler 与 `CreateBattleHandler` 的调用形态 SHALL NOT 改变（仍调 `EnhancedBattleSessionManager` / `BattleMessageRoutingService` 窄入口），由窄入口内部统一投递，避免十余个 handler 各自持有 `GlobalActorCommandSink` 或改装配类（LoD / ISP，也避开 common 模块 `MessageHandlerManager.processMessage` 这一 8 模块共用收口点）。

### D4 出站与生命周期读点收口

`finishBattleInOwnerThread`（battle owner 线程）里的 `getBattleInfo` / `getBattleSession` / `removePlayerFromBattle` SHALL 改为投递 `UnbindUserFromBattleCommand` 与 `FinishBattleCommand`，与既有 `submitBattleUnregister` 的 `BattleUnregisterTask` 保持「战斗到全局只投回调命令」单向；`BattleSessionBroadcastOutbound(this)` / `BattleSessionUnicastOutbound(this)` 仍只做单行委托，其目标 `broadcastToBattle` / `sendToUser` 在 manager 内部改为投递 `BattleOutboundCommand`；`SceneServerConnector` 的 `reportToCentral()` 触发改为投递 `BattleRegistryStatsCommand`。全局 actor 线程内对注册表的读直接调用业务方法，SHALL NOT 再经命令通道绕行（`cross-thread-dispatch-only` 的 S1 / S3）。

### D5 分批路线图与销项判据

以「销 1 条基线」为批次的验收边界而非「改动 1 个文件」：批 1 允许改动该注册表的直接调用面（D2 表中 6 个新命令类 + 1 个测试夹具类、`EnhancedBattleSessionManager`、`BattleMessageService` 与 connector / 夹具接线），但 SHALL NOT 触碰其它 84 条登记项。路线图：批 1 `BattleSessionRegistry` → 批 2 `UserNetRegistry` → 批 3 `GateServerManager` → 批 4+ 按模块收口配置表 / ID 序列 / 存量业务态；每批独立验证、独立本地 commit，各批另开 change，change 保持 ACTIVE 直到该批验收完成。销项判据统一为：`code_hits` 空集 → 删除基线条目 → `STALE=0` 且 `violations=0` → 语义锁真红验证。

### D6 不改门禁、不扩基线

本 change SHALL NOT 修改 `check_thread_ownership_no_lock.py`、`check_cross_thread_dispatch.py` 的判据，SHALL NOT 向 `thread_ownership_allowlist.txt` / `cross_thread_dispatch_allowlist.txt` / `cross_scope_dependency_allowlist.txt` / `java_size_allowlist.txt` 追加条目或抬高计数。基线只经 `STALE` 销项收缩（85 → 84）。

## Risks / Trade-offs

- [Risk] 批 1 的实际改动面大于「单文件」，可能牵连入站链路时序与既有定向测试 → Mitigation：Migration Plan 按写侧 / 入站 / 出站统计 / 降级销项分为 4 个内部子阶段，每阶段独立跑定向测试 + `check_all.py` 并单独本地 commit；以「销 1 条基线」为止界，发现需要改其它注册表立即停手并入后续批次。
- [Risk] 入站消息由同步查表改为命令排队，引入一帧延迟，且 `boolean` 返回语义消失 → Mitigation：成败日志移入命令体、键与英文模板不变；`submit` 失败记 WARN；`ProcessGlobalActorRuntime` 的 `drainOneFrame` 已在一帧内 drain 至 `MAX_COMMANDS_PER_FRAME`，不新增节拍。
- [Risk] 降级为 `HashMap` 后，若后续批次遗漏某个非 owner 线程写点，将出现无保护的并发写（比原先更难发现） → Mitigation：语义锁 `#s2_allRegistryWritesShallBeDeliveredAsNamedCommands` 静态扫描全部生产写点；批 1 收口前逐条 grep 复核 6 个写点与读面，不靠运行期暴露。
- [Risk] 新增命令类持有 `BattleSession` / `BattleInfo` 等类型，可能触发 J10 `check_cross_scope_dependency.py` 的跨契约族非只读目标判定 → Mitigation：命令体只在 global actor 线程上持有并消费，不新增跨族持久字段；实施时以 `--self-test` + `--report` + `CrossScopeDependencyContractTest` 实测，若命中按「owner-thread-writable」分类论证，SHALL NOT 通过新增基线条目或加锁放行。
- [Risk] 新命令类 / `implements` / 字段类型变更属 P1/P6 结构变更，热更 patch 会失败 → Mitigation：按 `JVM热更友好编码规范` §3.2 走停服更新，`check_hotswap_shape.py` 与 `check_hotswap_structural_diff.py` 同步验证。
- [Risk] 与 `cross_thread_dispatch_allowlist.txt` 的 `calls=1` 冲突（若新增 `offerCommand` 调用点） → Mitigation：新增投递统一走 `GlobalActorCommandSink.submit`（不在 `DISPATCH_NAMES` 内），`EnhancedBattleSessionManager` 既有的 `FinishBattleCommand` 投递保持不变，`check_cross_thread_dispatch.py` 第 13 步验证 `calls=1` 不被抬高。

## Migration Plan

1. **子阶段 1 建战链命令化 + 夹具接线**：落 `CreateBattleCommand` 与 `ClearBattleMappingsCommand`、`ImmediateGlobalActorCommandSink`，`BattleMessageService.handleCreateBattle` 改为投递、原逻辑改名 `handleCreateBattleInOwnerThread`，manager 加 `submitGlobalCommand` 窄入口并删除 `:465` 兜底；验证建战链定向测试与 step 3 / 13 门禁。此阶段三表仍为 `ConcurrentHashMap`，基线仍 85 条。
2. **子阶段 2 入站路由命令化**：落 `RouteInboundBattleMessageCommand`，manager 的 `submitBattleMessage` / `submitPlayerMessageByUser` 改为投递 + `xxxInOwnerThread`，成败日志与 `getTotalBattleCount()` 日志参数移入命令体；验证入站链路定向测试（EnterBattle / SelectHero / Move / LoadComplete 等）。
3. **子阶段 3 出站与统计读面命令化**：落 `BattleOutboundCommand` / `BattleRegistryStatsCommand` / `UnbindUserFromBattleCommand`，改 `broadcastToBattle` / `sendToUser` / `finishBattleInOwnerThread` / `SceneServerConnector`；验证出站 / 结束战斗 / 对账定向测试。
4. **子阶段 4 降级与销项**：三字段改 `HashMap`、删除 `thread_ownership_allowlist.txt` 对应条目（85 → 84）、补语义锁测试与真红验证；跑 `python scripts/ci/check_all.py` 全 14 步与 `mvn -pl scene-server test`。
5. **回滚**：任何子阶段失败即回滚该子阶段的本地 commit（不 push），保留前序子阶段成果；四个子阶段各自独立 commit，便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单逐条核对（1-7 为 SOLID，8-21 为项目级约束）：

| # | 判定 | 说明 |
|---|---|---|
| 1 SRP | 满足 | 6 个命令类各只承载一类入站 / 出站编排收口；`BattleSessionRegistry` 仍只做注册 / 解绑 / 查找 / 统计，`EnhancedBattleSessionManager` 的 `xxxInOwnerThread` 只承载原业务方法 |
| 2 OCP | 满足 | 通过新增具名 `ProcessGlobalCommand` 实现扩展收口，不改 `ProcessGlobalActorRuntime` / `GlobalActorCommandSink` 契约 |
| 3 LSP | 满足 | 命令类实现既有 `ProcessGlobalCommand`，不新增子类型覆盖行为 |
| 4 DIP | 满足 | 调用面依赖 `GlobalActorCommandSink` 窄接口与 `BattleUnregisterSink`，不依赖 `SceneGlobalActorRuntime` 具体实现 |
| 5 ISP | 满足 | handler 不经各自持有 sink，统一走 `EnhancedBattleSessionManager` 的窄入口；命令接口保持单一 `execute()` |
| 6 LoD | 满足 | 命令体在 owner 线程直接调注册表方法，不经根对象 accessor 链转发；无新增跨层穿透 |
| 7 CARP | 满足 | 命令类用组合持有 sink / registry，不靠继承复用 |
| 8 A1 | 满足 | `BattleSession` 完全不动，无门禁模板 / 业务算法回添；线程边界只在全局 actor 命令通道 |
| 9 A2 | 满足 | 无 Spring 容器注解、`@Bean`、`getInstance()`、容器反查；`SceneGlobalActorRuntime` 仍由编译期 Dagger 图构造并 `ProcessGraphEntry` 显式接线；新增命令类属运行期值对象、不由 `@BattleScope` 构造 |
| 10 A3 | 不适用 | 不新建虚拟线程 / 调度器；沿用既有 `ProcessGlobalActorRuntime`（内部走 `VirtualExecutors`） |
| 11 A4 | 不适用 | 不触碰 Nacos / 服务发现 / 配置缺失路径 |
| 12 A5 | 不适用 | 不改 `(namespace, msgId)` 路由归属 |
| 13 A6 | 满足 | 对齐 C++ 单主线程 + 字节 / 命令投递语义，删除 Java 自造的并发容器兜底，不照抄死代码 |
| 14 A7 | 不适用 | 不涉及 objGuid / objIdx 规则 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 不适用 | 不写 `cpp_lastwar` / `unity_lastwar`，只读参考亦不引用新行号 |
| 17 A10 | 满足 | 6 个新增生产命令类各一顶层类型，无嵌套 / 匿名 / lambda / 方法引用 / switch；测试夹具 `ImmediateGlobalActorCommandSink` 同为独立具名类；用 `python scripts/ci/check_hotswap_shape.py` 验证（`src/test` 按规范豁免） |
| 18 A10 / P1-P6 | 满足 | 结构变更（新类、`implements`、字段类型）已在 Impact / Risks 标注，走停服更新不走 patch |
| 19 A10 / J1-J9 | 满足 | 命令类继承 `ProcessPojo`，恰好一个层次契约；类名与层次不冲突（无四层后缀）、无 `static final` 常量（J1）、无 `transient`（J4）、无实体 setter 调用（J7）、不新增业务 `*Utils`（J8）、不持有 `BattleSession` 根对象字段（J9 为纯全量硬门禁）；`check_layer_hygiene.py` 第 11 步验证 |
| 20 A10 / 规模 | 满足 | 新命令类均为短类，`EnhancedBattleSessionManager` 现 618 行远低于 2000 / 200 有效行；`python scripts/ci/check_java_size.py --all` 验证，不向 `java_size_allowlist.txt` 追加 |
| 21 A10 / J10 | 满足 | 不新增跨契约族持久字段；命令体只在 owner 线程消费引用，属 owner-thread-writable；`check_cross_scope_dependency.py --self-test` + `CrossScopeDependencyContractTest` 验证，不新增基线条目 / 不抬高计数 / 不加锁 |
