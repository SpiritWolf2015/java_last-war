# Proposal

## Why

已归档的 `2026-12-24-confine-battle-session-registry-to-global-actor`（批 A）把 CreateBattle 建战链与 GC 入站路由收口到全局 actor，但 `BattleSessionRegistry` 三张表仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍是 85 条。批 A 的 apply 实证把销项前置条件钉在「`BattleService` 等业务链的战斗线程反查注册表」：本轮全库实测 `BattleService.java` 有 18 处 `getBattleSession` / `getBattleInfo` / `getUserBattleInfo` / `getActiveBattleCount`，`BattleEntryAppService` 2 处、`BattleMessageParser` 1 处；`battle/*` 包另有 14 处 `battleService.getUserBattle(userId)` 经进程级 service 间接落到同一张 `userToBattle` 表。这与 `process-global-actor` 的「战斗线程不反查全局注册表」、`battle-state-datasource` 的「每场战斗唯一数据源」相冲突，也是三表降为 `HashMap` 后并发读-写风险的来源。本 change 是路线图的批 B，apply 阶段实证后收敛为**簇 A+B 交付批次**：消除 battle 内间接反查、删除死代码并销 1 条第 13 步基线；簇 C（`BattleService` 18 处直接读点、`BattleMessageParser` 解析链）另开 change。

## What Changes

- **消除 battle 内间接反查（已交付）**：`battle/*` 包 13 处 `battleService.getUserBattle(...)` 调用面改用本场 `@BattleScope` 图持有的 `BattleInfo` / `BattleCapabilityBundle` / `BattleRuntimeState` 只读视图。
- **簇 C 另开 change**：`BattleService` 18 处直接读点、`BattleMessageParser` 解析链、`BattleEntryAppService` 重连快照读点，需改 1460 行 service 的方法签名与十余个调用点及一批测试桩，属更大子批；本 change SHALL NOT 静默扩范围。
- **删除死代码并销项**：`BattleEntryAppService.handlePlayerDisconnect` 全库 `.handlePlayerDisconnect(` 零命中（仅声明），属无生产调用点的死代码，SHALL 删除；随之 `cross_thread_dispatch_allowlist.txt` 的 `BattleEntryAppService|cross-thread|1` 条目 SHALL 经 `STALE` 销项（9 → 8，只减不增）。
- **不改门禁判据**（对归档路线图「第 13 步基线口径调整」的实证订正）：`check_cross_thread_dispatch.py` 的 `UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `STALE` 判据与 `CrossThreadDispatchContractTest` 的 S1/S2 语义锁、`cross-thread-dispatch-only` spec 的「基线只减不增」Requirement SHALL 全部保持不变；批 B 通过「不移动已登记投递点所在文件、不新增 `offerCommand` 调用点」满足门禁，SHALL NOT 靠放宽判据或追加基线条目放行。
- **本 change 不做**：不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`、不改 `check_thread_ownership_no_lock.py` 判据；簇 C 的 `BattleService` / `BattleMessageParser` 改动不在本 change 内。
- **BREAKING**：无外部 API / 协议变化；`BattleService` 部分方法签名可能调整（内部调用面），协议线格式、消息 ID 与战斗数值逐字不变。

## Capabilities

### New Capabilities

- `battle-context-lookup-elimination`：定义 battle 内业务代码 SHALL 从本场战斗数据源取得上下文、SHALL NOT 经进程级 service 间接反查，跨作用域读 SHALL 由 owner 线程具名命令 / 窄接口完成，以及死代码与基线只减不增销项的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。`process-global-actor`、`battle-state-datasource`、`cross-thread-dispatch-only`、`scene-inbound-global-actor-dispatch` 的 Requirement 已描述目标行为，本 change 对齐实现、不修改其 Requirement。

## Impact

- 代码：`scene-server` 的 `process/BattleEntryAppService.java`、`battle/combat/BattleCombatAppService.java`、`battle/move/BattleMovementMessageService.java`、`battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java` 及 6 个定向测试；新增 `BattleContextLookupEliminationContractTest` 语义锁；`process/BattleService.java` / `util/BattleMessageParser.java` 未改动。
- 门禁与基线：`check_all.py` 14 步全绿；`cross_thread_dispatch_allowlist.txt` 由 9 条销为 8 条（`STALE` 销项），`thread_ownership_allowlist.txt` 仍 85 条；SHALL NOT 修改任何门禁脚本判据、SHALL NOT 向 `*_allowlist.txt` 追加条目或抬高计数。
- 结构变更与发布：方法签名 / 字段变更属 `JVM热更友好编码规范` 的 P1/P6，SHALL 走停服更新，SHALL NOT 走热更 patch。
- 架构原则与项目约束：触及 **A1**（线程边界与职责边界）、**A2**（编译期 DI 图持有业务单例，无 Spring 注解 / `getInstance()`）、**A6**（完整复刻 C++ 语义，不照抄死代码）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 线程归属与上下文注入收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
