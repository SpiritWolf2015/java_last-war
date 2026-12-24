# Design

## Context

见 `proposal.md` 的 Why。实测上下文（2026-12-24，全库 grep 与门禁实测）：

- `BattleSessionRegistry`（`sceneserver/process/`，`ProcessService` + `BattleUnregisterSink`，由 `SceneMiscConfiguration:28` 显式 `new`）持有三张索引表：`battleSessions` / `battleInfos` / `userToBattle`，均为 `private final ConcurrentHashMap<...>`；对外 API 共 18 个方法，只做注册、解绑、查找、遍历、统计与清空，方法体无同步原语。
- 写路径已命令化到进程全局 actor：`createBattleWithId`（`:139 registerBattle`、`:126 unregisterBattle`）由 `CreateBattleCommand` 命令体调用；`BattleUnregisterTask`（`battle/manager/`）直接 `sessionRegistry.unregisterBattle(battleId)`；`ClearBattleMappingsCommand` 调 `clearAllBattlesInOwnerThread`；`RouteInboundBattleMessageCommand` 调 `routeInboundMessageInOwnerThread` / `routePlayerMessageInOwnerThread`。`submitGlobalCommand` 是唯一跨线程写入口，无内联执行分支（批 A design D4/D6）。
- 批 A / 批 B 簇 A+B / 簇 C C1 / 装配时序子阶段 1 / 启动生命周期下沉 / C2/C3 已依次归档；C2/C3 后 `BattleService` 的 10 处 `getBattleSession` 与 `BattleEntryAppService:109` 重连快照读点已退场，本场能力经 `@BattleScope` 承载者以方法参数传给进程级编排。
- `thread_ownership_allowlist.txt` 该文件条目：`scene-server/com/gzc/just/play/last/war/sceneserver/process/BattleSessionRegistry.java|process|ConcurrentHashMap|进程级注册表 / 全局单例（跨线程共享，待逐批销项）`（`:75`）；实测 `allowlist=85 used=85 violations=0 stale=0`。`check_thread_ownership_no_lock.py` 的 `STALE` 判据为「基线条目已无登记的违规 API」，降级后自然满足销项；`--self-test` 的 STALE 真红锁定该判据。
- 门禁现状：投递 8 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`（`refs=155`）、DI 覆盖 283 点；`check_all.py` 14 步全绿。
- 测试面：`BattleSessionRegistryTest`（单线程注册/解绑与计数）、`BattleConcurrentLifecycleTest`（`PARALLELISM=4` 并发 `BattleSessions.create`，不写注册表；`finishedBattlesShouldBeReleasedFromRegistry` 单线程顺序注册/解绑）、`CreateBattleThreadStartOrderTest`、`EnhancedBattleSessionManagerDuplicateBattleTest`、`BattleMoveSyncOutboundWiringTest`。全库无对注册表三字段的并发写测试。另有 4 个既有源码语义锁断言「线程归属基线 85 条」，销项后 SHALL 同步适配为 84 条（测试桩适配，属本 change 范围）。
- 剩余读点（如实登记，不在本 change 范围）：`BattleService` 仍有 13 处 `enhancedBattleSessionManager.` 调用（`getBattleInfo` / `getUserBattleInfo` / `addPlayerToBattle` / `clearUserNetInfo` / `endBattle` / `getActiveBattleCount` 等），其中 `endBattle` 已命令化投递到全局 actor；其余读点发生在进程级编排侧，经 `@BattleScope` 组件调用时处于 battle owner 线程。这批读点的进一步收口由后续批次登记，本 change SHALL NOT 静默扩范围。

## Goals / Non-Goals

**Goals:**

- 三字段降为普通 `HashMap`，`import` 与并发保护 API 归零；`thread_ownership_allowlist.txt` 销 1 条（85 → 84）。
- 注册表全部对外 API 与方法体逐字保留；第 3 步 `STALE` 判据自然满足销项，不改判据字符串。
- 门禁判据与其余基线（投递 8 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点）零变化。
- 新增语义锁把「恢复并发容器」「回添基线条目」「改空判据」三类回退变成真红。

**Non-Goals:**

- 不动 `UserNetRegistry` / `GateServerManager` / `SightSystem` / `BattleRuntimeContext` 等其余 84 条基线登记文件（批 D/E/F+ 另开 change）。
- 不改 `check_all.py` 任何一步判据、不动 `cross_thread_dispatch_allowlist.txt` / `cross_scope_dependency_allowlist.txt` / `java_size_allowlist.txt`。
- 不改 `EnhancedBattleSessionManager` / 命令类 / `BattleService` / `BattleEntryAppService`，不移动既有类包路径，不改协议线格式 / 消息 ID / 战斗数值 / C++ 对齐结论。
- 不引入新线程、调度器、锁、`volatile` / `Atomic*`、并发容器或请求-响应同步原语。

## Decisions

### D1 只换字段类型与 import，方法体逐字保留（主线）

把 `import java.util.concurrent.ConcurrentHashMap;` 改为 `import java.util.HashMap;`，三字段声明与初始化改为 `private final HashMap<Long, ...> ... = new HashMap<>();`，其余 18 个方法、Javadoc 与类注释逐字不动。随后删除 `thread_ownership_allowlist.txt` 第 75 行。

理由：① 写路径已由全局 actor 命令体独占，`process-global-actor` spec「这些容器 SHALL NOT 需要并发容器或锁来保护」的目标态直接适用；② 门禁 `STALE` 判据按「文件是否仍含登记的违规 API」判定，降级后销项是自然结果，无需改判据；③ 最小改动面（1 个 Java 文件 + 1 行基线 + 1 个测试），风险最低。

**否决的备选**：

1. **改成 `Map.of` / 不可变快照整体替换字段**：适用于进程级配置表（如 `UnitConfigManager`），但注册表需要高频增删，不可变快照会放大拷贝成本且改变方法体语义。
2. **保留 `ConcurrentHashMap` 但把基线 `allowed_apis` 改为空**：等价于放宽门禁，违反「只减不增 / STALE 强制销项」，且 `check_thread_ownership_no_lock.py` 的 `allowed_apis` 子集判定会直接报 `STALE`。
3. **顺手收口 `BattleService` 剩余 13 处读点**：属后续批次，会牵动 phase 链与十余个测试桩，超出本批范围。

### D2 语义锁落点与真红口径

新增 `scene-server/src/test/java/.../sceneserver/process/BattleSessionRegistryDemotionContractTest.java`，沿用 `BattlePhaseContextAccessOwnershipContractTest` 的 `readRepo` 兼容 surefire cwd 形态，一文件一主体、无嵌套 / 匿名 / lambda / 方法引用 / switch（A10）。S1 断言三字段 `HashMap`、文件零 `ConcurrentHashMap`、基线 84 条且不含该条目；S2 断言 `registerBattle` / `unregisterBattle` / `bindUserToBattle` / `unbindUserFromBattle` / `getBattleSessions` / `getAllBattleInfos` / `getActiveBattleCount` / `clearBattleMappings` 等具名入口仍在；S3 断言第 3 步判据字符串（`STALE` / `UNDECLARED_API` / `CONTRACT_SCOPE_CHANGED`）、投递基线 8 条、线程归属基线 84 条、`BattleService|6|0|`。

真红：恢复任一 `ConcurrentHashMap` 或回添基线条目 → S1 FAIL；删注册表具名入口 → S2 FAIL；往任一基线追加条目 → S3 FAIL；字节级恢复后 GREEN。

### D3 门禁、基线与跨族依赖

不新增投递点（第 13 步 8 条不变）；不新增类与 DI 构造点（第 4 步仍 283 点）；不产生新的跨契约族字段（第 14 步 `refs=155` 不变）；`check_layer_hygiene.py` 的 J1~J9、`check_hotswap_shape.py` 的 H1/H2/H3、`check_java_size.py --all` 均按既有形态保持。字段类型变更属 P1 结构变更，**本次发布 SHALL 走停服更新，不得作为 hotfix patch**。

### D4 分批路线图

批次：批 A / 批 B 簇 A+B / 簇 C C1 / 装配时序子阶段 1 / 启动生命周期下沉 / C2/C3（均已归档）→ **本 change（批 C 容器降级 + 销 1 条，85 → 84）** → 批 D `UserNetRegistry` → 批 E `GateServerManager` → 批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位与「基线到期 / 批次判据」门禁增强另开 change。每批独立验证、独立本地 commit（不 push）、各批另开 change；本 change 内部按 2 个子阶段推进：① 降级与销项；② 语义锁、真红、最终回归与归档。

### D5 回滚

任一子阶段失败即回滚该子阶段本地 commit（不 push），保留前序成果；各子阶段独立 commit 便于定点回退。全程不涉及远端 / 数据库 / 配置变更，无数据迁移。

## Risks / Trade-offs

- **剩余跨线程读点**：`BattleService` 仍有 13 处 `enhancedBattleSessionManager.` 调用，其中部分由 battle owner 线程发起；`process-global-actor` spec 的目标态要求这些读也经命令或装配期只读快照承接。本 change 依据「写路径已命令化 + 门禁只减不增」完成容器降级，读点收口如实登记为后续批次，SHALL NOT 写成「已收口」。
- **HashMap 非线程安全的语义面**：降级后若出现 owner 线程外的并发写，不会再被并发容器保护而会暴露为不一致状态；这符合「加锁反而掩盖越界写入 bug」的项目约束，反而使后续越界路径更易被发现。
- **STALE 判据天然满足**：若降级后仍有登记的违规 API 残留，脚本会报 `STALE` 并阻断；销项 SHALL 与降级在同一子阶段完成，避免中间态长时间红门禁。
- **收敛节奏**：本 change 只销 1 条（85 → 84），其余 84 条仍按批 D/E/F+ 逐批销项，SHALL NOT 写成「全库已零锁」。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 SRP | 满足 | 注册表仍只承接索引与统计，不承载创建/结束/路由策略 |
| 2 OCP | 满足 | 只换容器形态，未改对外 API 与框架契约 |
| 3 LSP | 不适用 | 无继承 / 子类替换 |
| 4 DIP | 不适用 | 无新增依赖 |
| 5 ISP | 不适用 | 无新增接口 |
| 6 LoD | 满足 | 调用面不变，不新增链式穿透 |
| 7 CARP | 不适用 | 无组合关系变化 |
| 8 A1 | 满足 | 进程级状态由全局 actor 独占，降级后无锁 / 并发容器兜底 |
| 9 A2 | 不适用 | 不新增 Spring 注解 / 手写单例 / 图构造对象 |
| 10 A3 | 不适用 | 不新增虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不涉服务发现 |
| 12 A5 | 不适用 | 不涉连接路由 |
| 13 A6 | 满足 | 对齐 C++ 单主线程语义，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉 ID 生成与下发 |
| 15 A8 | 不适用 | 不涉线格式 |
| 16 A9 | 满足 | 只写 `java_last-war`，未触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 满足 | 新增 1 个语义锁测试，一文件一主体，无嵌套 / 匿名 / lambda / 方法引用 / switch |
| 18 A10 / P1-P6 | 注意 | 字段类型变更属 P1 结构变更，本次发布 SHALL 走停服更新，不作为 hotfix patch |
| 19 A10 / 4.1.2 | 满足 | 注册表无 `InBattle*` 契约，不新增 `static final` 常量 / `transient` / 业务 `*Utils`，不持有根对象字段 |
| 20 A10 / 规模规范 | 满足 | 改动未抬高有效行数，远低于 2000 / 200 阈值 |
| 21 A10 / 4.1.3 | 满足 | 不新增跨契约族字段，J10 计数与三份基线（除销项外）零变化 |
