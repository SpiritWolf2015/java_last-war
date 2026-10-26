## 1. BattleService 字段改为纯注入

- [x] 1.1 `BattleService.java:49-50` `heroBirthConfig`：去掉 `= new HeroBirthConfigManager()` 与
      `required = false`，改为 `@Autowired private HeroBirthConfigManager heroBirthConfig;`
- [x] 1.2 `BattleService.java:41-42` `battlePhaseDurations`：同样去掉 `= new BattlePhaseDurationConfig()`
      与 `required = false`
- [x] 1.3 同步更新两处字段的 Javadoc：删掉“未装配时使用默认实例避免 NPE”的旧说明，
      改为说明“由容器注入，无容器场景由调用方显式注入”

## 2. 测试改为显式注入

- [x] 2.1 `BattleServiceHeroAppearNotifyTest:104` 反射注入 `heroBirthConfig`
      （该用例触达 `calcHeroSpawn` → `getHeroBornPos`）
- [x] 2.2 `BattleServiceHeroVarietyBootstrapTest:175` 反射注入 `heroBirthConfig`
- [x] 2.3 `BattleServiceSelectRunePhaseTest` 6 处 `new BattleService()` 反射注入
      `battlePhaseDurations`（选符文 / 加载 deadline 依赖它）
- [x] 2.4 `BattleServiceFinishBattleReportTest` 与 `BattleStateDurationTest` 复查：
      前者不触达两个字段、后者已 `setField`，均无需改

## 3. 验证

- [x] 3.1 全仓库检索确认再无 `@Autowired` + `= new` 并存的字段
- [x] 3.2 `mvn -pl scene-server test` BUILD SUCCESS
- [x] 3.3 全量 `mvn test` BUILD SUCCESS
- [x] 3.4 `mvn clean install -DskipTests` BUILD SUCCESS
