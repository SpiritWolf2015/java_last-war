## 1. BattleFinishRulesService per-battle 化

- [x] 1.1 去掉 `@Component` 与 `@Autowired`，保留构造器 `(MapBaseConfigManager, BattleFinishProtectConfig)`
- [x] 1.2 两个 `ConcurrentHashMap`（key = battleId）退化为 `allOfflineDeadlineMillis` / `lastOfflineCheckMillis`
- [x] 1.3 `checkAllOfflineTimeout` 去掉 battleId 参数；`clear(battleId)` 改为无参 `reset()`
- [x] 1.4 `BattleSessionRuntimeFactory` 每场 new 并注入（不再注入 Spring bean）；factory 注入 `BattleFinishProtectConfig`

## 2. MoveRejectStateSyncService per-battle 化

- [x] 2.1 去掉 `@Service`，改构造器注入 `EnhancedBattleSessionManager`
- [x] 2.2 `moveRejectStateSyncAt` 改 `HashMap`
- [x] 2.3 由 factory 每场 new 并注入 `BattleSession`

## 3. BattleMovementAppService per-battle 化并删除死状态

- [x] 3.1 去掉 `@Service`，持有本场 `BattleSession`，改构造器注入 `NavigationService`
- [x] 3.2 删除 `directionalMoveIntents`、`rememberDirectionalMoveIntent`、`clearMovementIntent`、
      `DirectionalMoveIntent`（只写不读，C++ 对应在 `SSMoveObject` 单位字段上）
- [x] 3.3 `markUserActive` 改用 `BattleSession` 的 playerBattleStatsProvider，去掉 `BattleService` 依赖
- [x] 3.4 由 factory 每场 new 并注入 `BattleSession`

## 4. 调用点改造

- [x] 4.1 `BattleService`：`handleInProgressPhase` 与 `finishBattle` 改走 `session.getFinishRules()`
- [x] 4.2 `VirtualThreadBattleMessageHandler`：移动入口先定位 session 再取 per-battle service；
      `handleBuyRebornHero` 的回显回调改从 session 取
- [x] 4.3 `BattleEntryAppService`：删除已失效的 `clearMovementIntent` 调用

## 5. 路径缓存与规范

- [x] 5.1 `BattlePathCacheService` 保留 `ConcurrentHashMap`，补注释说明 mapId 级共享范围
- [x] 5.2 spec `battle-thread-ownership` 增加需求：per-battle 业务 service SHALL 由 BattleSession 装配

## 6. 验证

- [x] 6.1 `mvn -pl scene-server -am test-compile` 通过
- [x] 6.2 `mvn -pl scene-server spotless:apply` → `spotless:check` 通过
- [x] 6.3 `mvn -pl scene-server test` 全量通过
