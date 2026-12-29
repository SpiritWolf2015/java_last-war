# Spec Delta

## ADDED Requirements

### Requirement: 导航管理器依赖与按 owner 创建的 AI 控制器 SHALL 分别走图注入与有限具名例外

`NavMapManager` 的 `@Inject` 构造器 SHALL 接收 `MapFileNavMapLoader` 与 `GridNavMapFactory`，SHALL NOT 在字段初始化或构造器内 `new` 这两个 `ProcessService`；`BattleAiFactory.createForUnit(GameUnit owner)` 按 owner 创建的 `AiBehaviorService` SHALL 登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外（20 → 21），并同步计数锁与具名真红，`@Singleton` / `@BattleScope` 类的兜底 `new` 与角色专属运行期值 SHALL NOT 混入该集合。

#### Scenario: S27 导航依赖与 AI 承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复导航管理器字段初始化，或向例外集合追加未经论证的构造边
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或语义锁计数锁 FAIL，图注入恢复后 GREEN
