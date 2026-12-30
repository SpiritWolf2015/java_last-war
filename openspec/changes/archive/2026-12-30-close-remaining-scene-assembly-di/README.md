# close-remaining-scene-assembly-di（里程碑 B / M2-5 第十九个子批）

`EnhancedBattleSessionManager` / `BattleService` / `BattleEntryAppService`
补 `@Inject` 有参构造，各建逐工厂 `@Component.Builder` 子图；
抽 `BattleHeroTypeAssignAccess` 窄接口处理唯一无契约参数；
单轨基线 16 → 13，assembly 边清零，逐条论证见 design.md。
