# Spec Delta

## ADDED Requirements

### Requirement: 角色专属连接器与配置同步服务 SHALL 经 @BindsInstance 子图构造

`GateServerConnector` 与 `SceneCfgSyncService` 的既有有参构造 SHALL 补 `@Inject`，角色专属连接管理器与启动期配置值 SHALL 由 `@Component.Builder` 的 `@BindsInstance` 提供；同类 `int` / `String` 参数 SHALL 以 `@Named` 在构造器与 Builder 方法上对称声明。`GateServerConfiguration` 与 `SceneRuntimeBootstrap` SHALL 只做子图 provision 转发，SHALL NOT 手写 `new`，这两条 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S32 连接器子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处装配入口手写 `new`，移除 `@Named` 限定符导致 Dagger 绑定歧义，或把 `binds@` 锚点的窄接口改回无契约具体类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` / `no-layer-contract` 或编译期图构建失败，子图 provision 与窄接口恢复后 GREEN
