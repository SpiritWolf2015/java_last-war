# Spec Delta

## ADDED Requirements

### Requirement: 战斗消息服务装配边 SHALL 逐工厂方法经 @BindsInstance 子图构造

`BattleMessageService` 与 `BattleMessageRoutingService` 的有参构造 SHALL 补 `@Inject`，其运行期依赖 SHALL 由各自 `@Component.Builder` 的 `@BindsInstance` 提供；`SceneServiceConfiguration` 的两个工厂方法 SHALL 保持原签名并只做子图 provision 转发，`SceneRuntimeBootstrap` 调用链 SHALL 零改动。逐工厂独立子图 SHALL NOT 合并成绑定全部参数的大组件，也不 SHALL 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S33 消息服务子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处工厂方法手写 `new`，或让子图另造第二套 `BattleMessageService`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或编译期图构建失败，逐工厂子图 provision 恢复后 GREEN
