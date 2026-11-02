## Why

上一轮（归档 change `2026-11-02-remove-redundant-concurrent-collections`）删掉了挂在 `BattleSession` /
`GameUnit` 上的并发容器，但还剩一类同源问题没处理：**名义上是 Spring 单例、实际持有 per-battle 状态**的
业务 service。它们被所有战斗共享同一个实例，状态只能按 userId / battleId 建索引，
于是"不得不"用 `ConcurrentHashMap` 兜底——并发容器成了单例 misuse 的遮羞布。

实测（`scene-server/src/main` 88 个带 `@Component`/`@Service` 的文件中，26 个持有集合状态字段）：

| 类别 | 数量 | 处置 |
|---|---|---|
| 真全局（配置表 / 注册表 / 连接表 / 命令队列） | 21 | 保留并发容器 |
| **per-battle 业务 service（本轮改造）** | **3** | 改为 `BattleSession` 装配，容器改普通集合 |
| 地图级缓存（跨 battle 共享，非 per-battle） | 1 | 保留并发容器并补注释 |

三个待改造对象及其 C++ 归属：

1. `BattleFinishRulesService`（`allOfflineDeadlineByBattle` / `lastOfflineCheckByBattle`，key = battleId）：
   C++ 对应 `m_BattleFinishProtectTime` / `m_tLastCheckPlayTimeout`，是 `CSSBattle` 的**成员字段**，
   不是全局表；Java 侧的两个 map 还有 `clear(battleId)` 手工清理，正是"全局表 + 生命周期外挂"的典型症状。
2. `MoveRejectStateSyncService`（`moveRejectStateSyncAt`，key = playerGuid + objGuid）：移动拒绝回显的节流时间戳，
   随战斗生命周期，跨战斗残留会让新战斗首次拒绝不回显。
3. `BattleMovementAppService`（`directionalMoveIntents`，key = userId）：**经核查为死状态**——
   全库只有 `rememberDirectionalMoveIntent` 写、`clearMovementIntent` 删，**没有任何读取点**；
   C++ 的对应语义是 `SSMoveObject::SetAskMoveDir/GetAskMoveDir`（存在**单位对象**上），不是全局表。
   按项目「禁止照抄 C++ 没有的死代码」规则，本轮**直接删除**该字段与相关方法。

## What Changes

- `BattleFinishRulesService`：去掉 `@Component`；两个 map 退化为两个 `long` 字段
  （`allOfflineDeadlineMillis` / `lastOfflineCheckMillis`）；`checkAllOfflineTimeout` 去掉 battleId 参数、
  `clear(battleId)` 改为无参 `reset()`；由 `BattleSessionRuntimeFactory` 每场 new 并注入。
- `MoveRejectStateSyncService`：去掉 `@Service`；map 改 `HashMap`；由 factory 每场 new。
- `BattleMovementAppService`：去掉 `@Service`；删除 `directionalMoveIntents`、
  `rememberDirectionalMoveIntent`、`clearMovementIntent` 与内部类 `DirectionalMoveIntent`；
  持有本场 `BattleSession`，由 factory 每场 new。
- 调用点改造：`BattleService`（离线判定与收尾清理改走 `session.getFinishRules()`）、
  `VirtualThreadBattleMessageHandler`（移动入口先定位 session 再取 per-battle service；
  `handlePlayerDisconnect` 删除已失效的 clearMovementIntent 调用）、
  `BattleEntryAppService`（同上删除 clearMovementIntent 调用）。
- `BattlePathCacheService`：保留 `ConcurrentHashMap`，补注释说明它是按 `GridNavMap`（mapId 级）共享的
  地图级路径缓存，与战斗无关，属真全局。
- 同步更新受影响的单元测试。

## Impact

- 行为收益：离线保护 deadline 与移动拒绝节流时间戳不再跨战斗残留（此前 `clear(battleId)` 漏调用即串数据）。
- 线程口径：三个 service 的状态随 `BattleSession` 生命周期，只被 owner 线程读写，
  与已建立的 owner 线程唯一性一致，因此不再需要并发容器。
- 风险：`BattleMovementAppService` 删除的意图表无任何读取方，删除不改变可观测行为；
  移动入口的 command 投递保持在调用方（handler 侧）执行，投递时机不变。
- 回归：`mvn -pl scene-server test` 全量通过。
