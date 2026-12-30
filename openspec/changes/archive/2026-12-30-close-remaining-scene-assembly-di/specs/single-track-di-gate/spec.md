# Spec Delta

## ADDED Requirements

### Requirement: 剩余 scene 装配边 SHALL 逐工厂子图化，无契约参数 SHALL 抽窄接口

`EnhancedBattleSessionManager` / `BattleService` / `BattleEntryAppService` 的有参构造 SHALL 补 `@Inject`，其运行期依赖 SHALL 由各自 `@Component.Builder` 的 `@BindsInstance` 提供；`BattleHeroTypeAssigner` 作为唯一无契约且不匹配装配豁免的参数 SHALL 经 `BattleHeroTypeAssignAccess` 窄接口绑定，`Factory` / `Assembler` 装配类锚点按第 4 步 `is_assembly()` 豁免。三个工厂方法 SHALL 保持原签名，`SceneRuntimeBootstrap` 调用链 SHALL 零改动。

#### Scenario: S34 剩余装配边与窄接口 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处工厂方法手写 `new`，或把窄接口改回无契约具体类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或第 4 步 `no-layer-contract` 并 FAIL，逐工厂子图与窄接口恢复后 GREEN
