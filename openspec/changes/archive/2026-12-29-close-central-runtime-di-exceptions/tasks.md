# Tasks（里程碑 B / M2-5 第十二个子批）

- [x] 1.1 逐条复核 central 最后 2 条构造边，订正上批 design D4 对
  `CentralActorExecutor` 的「编译期图无法表达」判断（design D2）。
- [x] 1.2 `AchievementManager` 加 `@Inject`，`BattleAchievementFacade` 改构造器注入，
  2 个定向测试适配。
- [x] 1.3 `CentralSingletonModule` 加 `@Provides DispatchCommandSink`，
  `CentralActorExecutor` 加 `@Inject`，`CentralRootComponent` 加 2 个 provision，
  `CentralProcessGraphEntry` 改用图 provision。
- [x] 1.4 基线销 2 条（33 → 31），主 spec 新增 S26 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。
