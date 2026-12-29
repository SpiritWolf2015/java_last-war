# Spec Delta

## ADDED Requirements

### Requirement: 中心服原生 JDBC 仓储 SHALL 由 @BindsInstance 运行期数据源子图构造

`CentralRuntimeBootstrap` 的 10 个 `Jdbc*Repository` 装配期构造边 SHALL 由 `CentralRepositoryComponent` 编译期子图 provision：`@Component.Builder` 以 `@BindsInstance` 绑定运行期 `DataSource`，10 个 `ProcessDao` 实现类的 `@Inject` 构造器接收 `DataSource` 并在 dao 内部构造 `JdbcTemplate`；运行期值类型 SHALL NOT 以无契约的 `JdbcTemplate` 作为 DI 锚点，装配入口 SHALL NOT 手写 `new` 构造第二套实例。

#### Scenario: S24 中心服仓储子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一中心服仓储手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，子图 provision 恢复后 GREEN
