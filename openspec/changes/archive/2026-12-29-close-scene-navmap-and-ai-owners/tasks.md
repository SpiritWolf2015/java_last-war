# Tasks（里程碑 B / M2-5 第十三个子批）

- [x] 1.1 逐条复核 `NavMapManager` 两条构造边与 `BattleAiFactory|AiBehaviorService`
  的承载者形态，按第九批四条判据完成 A 类论证（design D2）。
- [x] 1.2 `MapFileNavMapLoader` / `GridNavMapFactory` 补 `@Inject`，
  `NavMapManager` 改构造器注入，测试辅助 `BattleSessions` 适配。
- [x] 1.3 按 S19 增补 `RUNTIME_OWNER_CREATIONS`（20 → 21），
  同步真红与语义锁计数锁；基线销 3 条（31 → 28）。
- [x] 1.4 主 spec 新增 S27 Requirement 与子 change 产物；
  全 18 步、全库测试、openspec validate 通过后归档并本地 commit（未 push）。
