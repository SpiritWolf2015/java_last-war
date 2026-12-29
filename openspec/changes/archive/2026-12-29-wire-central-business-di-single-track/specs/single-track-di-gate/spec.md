# Spec Delta

## ADDED Requirements

### Requirement: 中心服业务服务 SHALL 由运行期值绑定的编译期子图构造

`CentralBusinessComponent` SHALL 以 `@BindsInstance` 绑定 11 个仓储 / 缓存接口、`String` 配置值与两个带 `@Named` 的 `int` 配置值，provision 10 个 `ProcessService` 业务对象；service 的构造器参数 SHALL 保持 dao 接口类型，SHALL NOT 改成具体 dao 实现，SHALL NOT 用 `@Provides` 转发后在装配入口手写 `new`；Lombok 生成的构造器改为显式 `@Inject` 时签名 SHALL 不变。依赖图初始化后才产生的 `DispatchCommandSink` 桥接执行器 SHALL NOT 混入本子图。

#### Scenario: S25 中心服业务子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一中心服业务服务手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，子图 provision 恢复后 GREEN
