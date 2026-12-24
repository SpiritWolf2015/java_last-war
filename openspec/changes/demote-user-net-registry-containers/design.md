# Design

## Context

见 `proposal.md` 的 Why。实测上下文（2026-12-24）：

- `UserNetRegistry`（`sceneserver/process/`，`ProcessDao`，由 `SceneMiscConfiguration:33` 显式 `new`）两字段 `guidToNetInfo` / `netInfoToGuid` 均为 `private final ConcurrentHashMap`，9 个对外 API 只做索引维护与查询，方法体无同步原语；私有 `packNetInfoKey` 打包 `(gsid, gcnid)`。
- 基线：`scene-server/.../process/UserNetRegistry.java|process|ConcurrentHashMap|进程级注册表 / 全局单例（跨线程共享，待逐批销项）`（`:76`）；实测 `allowlist=84 used=84 violations=0 stale=0`，`STALE` 判据按「已无登记违规 API」判定。
- 写路径（连接线程）：`NotifyUserNetInfoChangeHandler:56` / `NotifyUserOnlineHandler:56` 调 `updateUserNetInfo`；`GSUserOfflineHandler:69` / `NotifyUserOfflineHandler:50` 调 `clearUserNetInfo`；`BattleMessageService:143` 的 `updateUserNetInfo` 已在 `handleCreateBattleInOwnerThread`（`CreateBattleCommand` 命令体）内，属合法 owner 线程写；`clearAllBattlesInOwnerThread` 的 `clear()` 已在 `ClearBattleMappingsCommand` 命令体内。
- 读路径：`AskEnterBattleHandler:51` 与 `ReportGCMsgHandler` 的 `resolveGuidFromGateForward`（`:700-702`，被 23 个 handler 方法调用）调 `resolveGuidByNetInfo`；`GSUserOfflineHandler:63` 同；`BattleService:708` / `:1364` 调 `getUserNetInfo` 做出站单播与按 gsid 聚合广播；`BattleMessageOutbound:46`（`InBattleController`）调 `getUserNetInfo` 做单播，被 20+ 处 battle 内组件共享。
- 既有命令形态（批 A）：`CreateBattleCommand` / `ClearBattleMappingsCommand` / `RouteInboundBattleMessageCommand` / `BattleUnregisterTask` 均实现 `ProcessGlobalCommand`，持进程级窄接口 sink（`CreateBattleSink` / `BattleMappingsClearSink` / `InboundMessageRouteSink` / `BattleUnregisterSink`）与纯数据，`execute()` 单行委托 `xxxInOwnerThread`。`submitGlobalCommand` 不在 `check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES`（`submitCommand` / `offerCommand` / `executeInBattle` / `executeInProgressBattle`）内，新增投递不抬高 `calls`。测试夹具 `ImmediateCommandAnswer` 让 mock 的 `submitGlobalCommand` 同步执行命令。
- 5 个既有源码语义锁断言「线程归属基线 84 条」：`BattleStartLifecycleOwnershipContractTest` / `BattlePhaseContextAccessOwnershipContractTest` / `BattlePhaseContextWiringContractTest` / `BattleServiceContextOwnershipContractTest` / `BattleSessionRegistryDemotionContractTest`，销项后 SHALL 同步适配为 83。
- 门禁现状：投递 8 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`（`refs=155`）、DI 覆盖 283 点；`check_all.py` 14 步全绿。

## Goals / Non-Goals

**Goals:**

- 把连接线程与进程级编排侧的主要 `UserNetRegistry` 读写入口收口到具名 `ProcessGlobalCommand` 命令体内；连接线程只做反序列化 + 投递命令。
- 两字段降为普通 `HashMap`，基线销 1 条（84 → 83），9 个对外 API 与方法体逐字保留。
- 门禁判据与其余基线（投递 8 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点）零变化。
- 语义锁把「恢复就地读写」「恢复并发容器 / 回添基线条目」「改空判据」三类回退变成真红。

**Non-Goals:**

- 不命令化 `BattleMessageOutbound` 的 `getUserNetInfo` 只读路径（见 Risks），不改 `GateServerManager` 与其余 83 条登记文件。
- 不改 `check_all.py` 任何一步判据、不动 `cross_thread_dispatch_allowlist.txt` / `cross_scope_dependency_allowlist.txt` / `java_size_allowlist.txt`。
- 不移动既有类包路径，不改协议线格式 / 消息 ID / 战斗数值 / C++ 对齐结论；不引入新线程、调度器、锁、`volatile` / `Atomic*` 或请求-响应同步原语。

## Decisions

### D1 沿用批 A 的「具名命令 + 进程级窄接口 + InOwnerThread」（主线）

新增 5 个进程级窄接口（`UserNetInfoOwnerSink` / `UserNetOfflineMarkSink` / `AskEnterBattleOwnerSink` / `ReportGCMsgOwnerSink` / `BattleOutboundOwnerSink`，均在 `sceneserver/process/`）与 7 个具名 `ProcessGlobalCommand` 类（每个顶层类一主体，A10 合规、无 lambda / switch）：`UpdateUserNetInfoCommand` / `ClearUserNetInfoCommand` / `GsUserOfflineCommand` / `AskEnterBattleCommand` / `ReportGCMsgCommand` / `BroadcastToBattleCommand` / `SendToSingleUserCommand`。`EnhancedBattleSessionManager` 实现网络索引与出站窄接口，两个入站 handler 各自实现分发窄接口，两个离线 handler 实现离线标记窄接口；命令体经窄接口在 owner 线程内承接原校验、动作顺序与下发组包。

各 `handler` 的 `handle` 改为「反序列化 + 校验 + `submitGlobalCommand(new XxxCommand(...))`」，原 `handle` 主体改名为 `xxxInOwnerThread` 并保留为 sink 实现（校验、日志键、动作顺序逐字不变）；`ReportGCMsgHandler` 的 23 个私有分发方法原地不动，仅由 sink 方法在 owner 线程内调用，避免整体搬迁 600 行。

**否决的备选**：

1. **在 `EnhancedBattleSessionManager` 的方法内加 owner 线程判定并内联执行**：违反「命令通道 SHALL NOT 提供同线程内联执行分支」与 `cross-thread-dispatch-only`，且 `submitGlobalCommand` 是 fire-and-forget，同步返回值语义无法保持。
2. **用 `Map.copyOf` 快照整体替换字段**：写路径仍在连接线程，字段替换无可见性保证；要补 `volatile` / `AtomicReference` 又会触发第 3 步违规 API 判定，与销项目标冲突。
3. **把 `ReportGCMsgHandler` 的 23 个方法搬进 manager**：manager 会从 665 行膨胀到 1200+ 行，且无业务收益；命令化整条分发链即可让 23 处读点全部落在 owner 线程。

### D2 出站 2 处读点的命令体承接

`BattleService.broadcastToBattle` / `sendToSingleUser` 改为投递具名命令；命令体内经 sink 在全局 actor 线程读 `getUserNetInfo` 并聚合下发到 `GateServerManager`，保留 `missingNetInfo` 计数、`[BATTLE_FLOW] broadcastToBattle` 日志键与 `OrderPostToGC` 组包形态。命令体 SHALL NOT 再经命令通道绕行（同线程直接调业务方法）。测试夹具经 `ImmediateCommandAnswer` 保持同步可验证。

### D3 测试夹具与门禁

命令类由 `new` 构造（非图构造），不新增 DI 构造点（283 点不变）；`submitGlobalCommand` 不在第 13 步判据内（8 条不变）；命令类不声明 `InBattle*` 契约、不持有根对象字段（J9）、无 `static final` 业务常量（J1）、无 `transient`（J4）。新增语义锁 `UserNetRegistryDemotionContractTest`（S1/S2/S3）落 `sceneserver/process/` 测试包，沿用 `readRepo` 兼容 surefire cwd 形态。

### D4 分批路线图与回滚

批次：批 A~C 与 C2/C3（均已归档）→ **本 change（批 D 读面命令化 + 容器降级 + 销 1 条，84 → 83）** → 批 E `GateServerManager` → 批 F+ 其它模块基线。本 change 内部按 3 个子阶段推进：① 窄接口 / 命令类与 manager 的 `InOwnerThread` 承接；② handler / `BattleService` 调用面与测试桩适配；③ 降级、销项、语义锁、真红、最终回归与归档。每子阶段独立验证、独立本地 commit（不 push）；失败即回滚该子阶段本地 commit，保留前序成果。

## Risks / Trade-offs

- **`BattleMessageOutbound` 只读路径未命令化**：其 `sendToUser` 返回 boolean 且被 20+ 处 battle 内组件调用，命令化会改变下行时序与返回值语义，波及大量定向测试。本 change 如实登记为后续「出站命令化」批次，SHALL NOT 写成已收口；降级后该路径为 owner 线程外只读，`UserNetRegistry` 的写已全部落在全局 actor 线程，读写并发面较批 C 进一步收窄。
- **命令化引入一帧延迟**：连接线程改为 fire-and-forget，成败日志移入命令体，键与英文模板保持可检索；`ProcessGlobalActorRuntime.drainOneFrame` 一帧内 drain 至 `MAX_COMMANDS_PER_FRAME`，不新增节拍。
- **测试夹具需接 `ImmediateCommandAnswer`**：mock `submitGlobalCommand` 默认返回 false 会让命令不执行，定向测试 SHALL 显式接该夹具；逐子批跑定向测试定位，SHALL NOT 用放宽断言绕过。
- **STALE 判据天然满足**：降级后仍有登记的违规 API 残留会报 `STALE` 并阻断；销项 SHALL 与降级在同一子阶段完成。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 SRP | 满足 | 注册表仍只做索引维护与查询，命令类只做投递委托 |
| 2 OCP | 满足 | 通过新增具名命令与窄接口扩展收口，不改框架契约 |
| 3 LSP | 不适用 | 无继承 / 子类替换 |
| 4 DIP | 满足 | 命令依赖进程级窄接口，不依赖上层 controller 实现 |
| 5 ISP | 满足 | sink 按动作域具名声明，不新增跨战斗全局反查入口 |
| 6 LoD | 满足 | 连接线程不穿透注册表，命令体只调直接注入的 sink |
| 7 CARP | 满足 | 用组合（构造器注入 sink）而非继承 |
| 8 A1 | 满足 | 进程级注册表由全局 actor 独占，跨线程只经并发队列投递命令 |
| 9 A2 | 满足 | 无 Spring 容器注解 / `getInstance()`；命令类由 `new` 构造、不进图 |
| 10 A3 | 不适用 | 不新增虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不涉服务发现 |
| 12 A5 | 不适用 | 路由归属形态由既有 `submitBattleMessage` 承接 |
| 13 A6 | 满足 | 对齐 C++ 单主线程语义，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉 ID 生成与下发 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 满足 | 只写 `java_last-war`，未触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 满足 | 新命令类 / 窄接口 / 语义锁各一顶层类型，无嵌套 / 匿名 / lambda / 方法引用 / switch |
| 18 A10 / P1-P6 | 注意 | 字段类型、方法签名与新增命令类属 P1 结构变更，本次发布 SHALL 走停服更新，不作为 hotfix patch |
| 19 A10 / 4.1.2 | 满足 | 新类不声明 `InBattle*` 契约、不持有 `BattleSession` 字段（J9），无新增 `static final` 常量（J1）/ `transient`（J4）/ 业务 `*Utils`（J8） |
| 20 A10 / 规模规范 | 满足 | `EnhancedBattleSessionManager` 改动有效行数远低于 2000 / 200 阈值 |
| 21 A10 / 4.1.3 | 满足 | 不新增跨契约族字段，J10 计数与三份基线（除销项外）零变化 |
