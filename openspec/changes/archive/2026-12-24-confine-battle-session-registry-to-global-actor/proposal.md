# Proposal

## Why

`process-global-actor` 与 `thread-ownership-no-lock` 两份 spec 已规定：进程级注册表 SHALL 由唯一一条全局 actor 线程独占读写、SHALL NOT 需要并发容器或锁，跨线程 SHALL 只经并发队列投递命令消息。但 `scene-server/.../process/BattleSessionRegistry.java` 的 `battleSessions` / `battleInfos` / `userToBattle` 仍是三个 `ConcurrentHashMap`：实测写侧散落在装配线程、battle owner 线程与全局 actor 线程，读侧散落在收包线程与统计/出站链，并发容器正在给这些越界读写兜底。它没有被 CI 拦住不是漏检——`check_thread_ownership_no_lock.py` 实测命中 `ConcurrentHashMap`、`scope_of()` 判 `process`，只是该文件已登记在 `thread_ownership_allowlist.txt`（`process|ConcurrentHashMap|进程级注册表 / 全局单例（跨线程共享，待逐批销项）`），`scan()` 只校验「已登记 + API 属 `allowed_apis` 子集 + scope 一致」即放行；全库实跑 `allowlist=85 used=85 violations=0 stale=0`。由于 `STALE` 只在文件已不含登记 API 时触发，只要字段还是并发容器，条目就永远 `used`，基线不会自动到期，销项必须由 change 主动做。

本 change 原以「销掉这条基线」为目标。apply 阶段实证后收敛为**前置批次**：先交付「CreateBattle 建战链 + GC 入站路由」的全局 actor 命令化，把这两条链上的越界读写收口，为后续销项铺路。销项本身需要更大范围重构（见 What Changes 与 Impact），不在本 change 内。

## What Changes

- **本 change 交付**：CreateBattle 入站整链与 GC 入站路由改为投递具名 `ProcessGlobalCommand`，命令体在进程全局 actor 线程内直接调用原业务方法；新增 3 个进程级窄接口使 `ProcessPojo` 层的命令不依赖 `ProcessService` 实现类；`ReportGCMsgHandler` 连接线程注册表读点清零，失败诊断日志移到 owner 线程命令体；同步补测试夹具与定向回归。
- **本 change 明确不做**：`BattleSessionRegistry` 三字段仍为 `ConcurrentHashMap`，`thread_ownership_allowlist.txt` 条目保留（85 条不变），门禁判据与任何基线计数不改。
- **销项的前置条件（另开 change）**：apply 阶段实证发现 `BattleService.java` 有 20+ 处战斗线程反查 `getBattleSession` / `getBattleInfo` / `getUserBattleInfo`，`BattleEntryAppService` 2 处、`BattleMessageParser` 1 处，属 `process-global-actor` spec「战斗线程不反查全局注册表」要禁的形态；且把离线/观战的 `offerCommand` 挪进全局命令体会令 `check_cross_thread_dispatch.py` 报 `CALLS_INCREASE` 与 3 条 `STALE`（基线只减不增、不接受新增条目）。因此销项 SHALL 先完成「`BattleService` 业务链收口或快照注入 + 第 13 步基线口径调整」，再降级三表并销项。
- **后续批次路线图**：批 A（本 change）入站编排命令化 → 批 B `BattleService` / `BattleEntryAppService` / `BattleMessageParser` 读面收口与第 13 步基线口径 → 批 C `BattleSessionRegistry` 降级 + 销 1 条基线 → 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块基线。每批独立验证、独立本地 commit、各批另开 change。
- **BREAKING**：无外部 API / 协议变化；入站消息由「连接线程就地查注册表并投递」改为「投递全局命令」，同步返回的成功/失败判定改为命令内日志，可观测行为有变化（见 Impact）。

## Capabilities

### New Capabilities

- `scene-inbound-global-actor-dispatch`：定义 CreateBattle 建战链与 GC 入站路由 SHALL 由具名全局命令在进程全局 actor 线程内执行、命令只依赖进程级窄接口、失败诊断只在 owner 线程记录的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor`、`thread-ownership-no-lock`、`cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 对齐其部分实现、不修改其 Requirement。

## Impact

- 代码：`scene-server` 的 `process/CreateBattleCommand.java`、`process/RouteInboundBattleMessageCommand.java`、`process/ClearBattleMappingsCommand.java`、`process/CreateBattleSink.java`、`process/InboundMessageRouteSink.java`、`process/BattleMappingsClearSink.java`、`process/EnhancedBattleSessionManager.java`、`service/BattleMessageService.java`、`handler/ReportGCMsgHandler.java`；测试夹具 `ImmediateGlobalActorCommandSink` / `ImmediateCommandAnswer` 与 5 个定向测试接线，新增语义锁 `SceneInboundGlobalActorDispatchContractTest`。
- 门禁与基线：全部 14 步保持绿，`thread_ownership_allowlist.txt` 仍 85 条、`cross_thread_dispatch_allowlist.txt` 的 `EnhancedBattleSessionManager` 仍 `calls=1`；SHALL NOT 修改任何门禁脚本判据、SHALL NOT 追加或抬高基线条目 / 计数。
- 可观测行为：入站 handler 当前用 `submitBattleMessage` / `submitPlayerMessageByUser` 的 `boolean` 返回值做 WARN/DEBUG 日志与分支；改为命令投递后，成败日志改为 owner 线程内统一键 `[BATTLE_FLOW] Inbound submit failed`（含 `battleId` / `userId` / `msgId` / `battlesTotal`），成功日志键保留在 handler。消息 ID、线格式与战斗数值逐字不变（A8）。
- 结构变更与发布：新增具名命令类、`implements` 变更属 `JVM热更友好编码规范` 的 P1/P6，SHALL 走停服更新，SHALL NOT 走热更 patch。
- 架构原则与项目约束：触及 **A1**（线程边界与职责边界不得下沉）、**A2**（业务单例由编译期 DI 图持有，无 Spring 容器注解 / `getInstance()`）、**A6**（完整复刻 C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、禁 lambda/匿名类/switch、J1~J10 与源文件规模）。不触及 A3/A4/A5/A7/A8/A9。无刻意偏离。
- 文档：本 change 是纯 Java 线程归属收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
