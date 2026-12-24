# Proposal

## Why

批 A（`2026-12-24-confine-battle-session-registry-to-global-actor`）、批 B 簇 A+B（`2026-12-24-eliminate-scene-registry-lookups`）、簇 C 的 C1（`2026-12-24-eliminate-battle-service-registry-reads`）、装配时序子阶段 1（`2026-12-24-wire-battle-phase-context-into-di-graph`）、启动生命周期下沉（`2026-12-24-relocate-battle-start-lifecycle`）与 C2/C3 调用面收口（`2026-12-24-eliminate-battle-service-registry-lookups`）已依次归档。`process-global-actor` spec 明确「进程级注册表的所有读写 SHALL 只发生在全局线程上；这些容器 SHALL NOT 需要并发容器或锁来保护」，而 `BattleSessionRegistry` 的写路径已由具名 `ProcessGlobalCommand` 收口到全局 actor（`CreateBattleCommand` / `BattleUnregisterTask` / `ClearBattleMappingsCommand` / `RouteInboundBattleMessageCommand`），C2/C3 又消除了 `BattleService` 10 处 `getBattleSession` 与 `BattleEntryAppService:109` 重连快照读点。但三张索引表仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍 85 条（该文件登记 `|process|ConcurrentHashMap|`）。本 change 把三字段降为普通 `HashMap` 并销掉该条基线条目（85 → 84），完成路线图批 C 的容器降级与首次基线销项。

## What Changes

- **三字段降级**：`BattleSessionRegistry` 的 `battleSessions` / `battleInfos` / `userToBattle` SHALL 由 `ConcurrentHashMap` 改为普通 `HashMap`，`import` 同步收敛；注册、解绑、查找、遍历与统计的对外 API 与方法体逐字不变，不新增锁、可见性修饰或并发容器兜底。
- **基线销 1 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `BattleSessionRegistry.java|process|ConcurrentHashMap|` 条目，条目数 85 → 84；第 3 步 `STALE` 判据 SHALL 由「已无违规 API」自然满足销项，SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁**：新增源码语义锁，断言三字段为 `HashMap`、基线 84 条、既有判据字符串与其余基线条目不变，把「恢复并发容器」「恢复基线条目」两类回退变成真红。
- **本 change 不做**：不动 `UserNetRegistry` / `GateServerManager` / `SightSystem` / `BattleRuntimeContext` 等其余 84 条基线登记文件；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt`（8 条）与 `cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）、不改 DI 覆盖 283 点；不改协议线格式、消息 ID、战斗数值与 C++ 对齐结论；不收口 `BattleService` 剩余 13 处 `enhancedBattleSessionManager.` 进程级编排侧读点（属后续批次，见 design Risks）。

## Capabilities

### New Capabilities

- `battle-session-registry-container-demotion`：定义进程级注册表容器 SHALL 为普通 `HashMap`、线程归属基线 SHALL 只减不增销项，以及降级后注册表读写语义与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor` / `thread-ownership-no-lock` / `battle-state-datasource` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 `process/BattleSessionRegistry.java`（仅字段类型与 import）、`scripts/ci/thread_ownership_allowlist.txt`（销 1 条）、新增 `scene-server/src/test/java/.../sceneserver/process/BattleSessionRegistryDemotionContractTest.java` 语义锁。另有 4 个既有源码语义锁的「线程归属基线 85 条」断言同步适配为 84 条（`BattleStartLifecycleOwnershipContractTest` / `BattlePhaseContextAccessOwnershipContractTest` / `BattlePhaseContextWiringContractTest` / `BattleServiceContextOwnershipContractTest`）。`EnhancedBattleSessionManager` / 全部命令类 / `BattleService` / `BattleEntryAppService` 未改动。
- 门禁：第 3 步线程归属 `allowlist=84 used=84 violations=0 stale=0`（`CONTRACT_SCOPE_CHANGED` 不触发）；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型变化属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由全局 actor 独占，不加锁/并发容器）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、源码规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 容器形态与基线销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
