## 1. 新增接入点回归测试

- [x] 1.1 新增 `scene-server/src/test/.../battle/service/BattleServiceHeroVarietyBootstrapTest.java`，
      沿用 `BattleServiceHeroAppearNotifyTest` 的反射装配（`setField` + 反射调 `bootstrapBattleWorldIfNeeded`）
- [x] 1.2 注入**真实** `BattleHeroTypeAssigner`：英雄池用替身 `UnitConfigManager`
      （只覆写 `getRobotChooseHeroList()`，22 个英雄 10001~10022），禁止把 assigner 本身 mock 掉
- [x] 1.3 `bootstrap_withAssigner_goAppearObjTypeIdsAreDistinct`：6 条 `obj_type_id` 两两不同且在池区间内
- [x] 1.4 `bootstrap_assignerAbsent_keepsLegacyFallback10001`：字段为 null 时仍全部 10001
- [x] 1.5 `bootstrap_sessionNull_usesBattleIdAsSeed`：session 为 null 时传入的 seed 是 battleId
      （用记录型 assigner 子类捕获入参，不要从 GOAppear 反推）
- [x] 1.6 `bootstrap_observerSeat_skipped`：OB 位不出现在 GOAppear，且不消耗英雄池
- [x] 1.7 所有用例 SHALL 断言真实捕获到的 `GOAppear`（bootstrap 内部吞异常，只验“没抛异常”会漏）

## 2. 回归

- [x] 2.1 `mvn -pl scene-server test` BUILD SUCCESS（含既有 `BattleServiceHeroAppearNotifyTest`）
- [x] 2.2 全量 `mvn test` BUILD SUCCESS
