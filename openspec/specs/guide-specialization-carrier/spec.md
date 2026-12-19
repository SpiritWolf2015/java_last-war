# guide-specialization-carrier Specification

## Purpose

TBD - created by archiving change migrate-guide-specialization-to-carrier. Update Purpose after archive.

## Requirements

### Requirement: 引导战特化判定 SHALL 由能力域承载者标志承接

`BattleGuideAccessImpl` SHALL 持有构造期一次写入、运行期只读的 `boolean` 标志，
`supportsGuideBattleSpecialization()` SHALL 直接返回该标志，`BattleSession` 与
`GuideBattleSession` SHALL NOT 再声明该覆写入口。承载者 SHALL NOT 委托回根对象判定。

#### Scenario: 判定权下沉

- **WHEN** 全库扫描 `supportsGuideBattleSpecialization` 调用点
- **THEN** 生产代码 SHALL 只经 `BattleGuideAccess` / `BattleCapabilityBundle` 取判定
- **AND THEN** `BattleGuideAccessImpl` SHALL 以自身标志响应，SHALL NOT 出现
  `session.supportsGuideBattleSpecialization()` 形态
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添根对象覆写入口即失败」

### Requirement: 装配期 SHALL 按战斗类型写入标志

`@BattleScope` 图 SHALL 经 `@Inject` 构造器构造 `BattleGuideAccessImpl` 时按
`BattleSeed.getBattleType() == SceneBattleType.GUIDE1` 写入标志，且在 `BattleCapabilityBundle`
构造前完成；不同战斗的标志 SHALL 按战斗隔离，SHALL NOT 使用静态或进程级状态。

#### Scenario: 每场战斗独立判定

- **WHEN** `BattleSessionModule` 分别以 `SceneBattleType.GUIDE1` 与普通入参建战
- **THEN** GUIDE1 的 `BattleGuideAccess` SHALL 返回 true，普通战斗 SHALL 返回 false
- **AND THEN** `@BattleScope` 图 SHALL 用同一承载者实例注入 `BattleCapabilityBundle` 与
  按 `BattleGuideAccess` 注入的 service
- **AND THEN** 标志写入 SHALL 不引入锁 / volatile / Atomic* / 并发容器

### Requirement: 生命周期钩子 SHALL 保留在根对象白名单

`processSpecializedHeartbeat` / `processSpecializedTimeout` / `onBattleFinished` 3 个钩子
SHALL 保留在 `BattleSession` 继承链与 `GuideBattleSession` 覆写中，
`BattleSessionModule` 的 GUIDE1 建战分支 SHALL 保留；属 A1 白名单「少量多态」。

#### Scenario: 钩子行为等价

- **WHEN** 经 `BattleLifecycleCoordinator` 推进 tick 与结束
- **THEN** `GuideBattleSession` 的 3 个观测 getter SHALL 逐字返回钩子写入值
- **AND THEN** `BattleState` 契约与 guide step 门禁行为 SHALL 与迁移前一致
- **AND THEN** 全量 `mvn test` 与 `python scripts/ci/check_all.py` 12 步 SHALL 通过
