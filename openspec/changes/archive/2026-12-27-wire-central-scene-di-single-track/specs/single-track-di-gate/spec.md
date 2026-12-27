# Spec Delta

## ADDED Requirements

### Requirement: seed 过渡态 SHALL 退场为 `@Inject` 构造

由启动壳显式 `new` 后经 `XxxSingletonSeed` / `@Provides` 转发进编译期图的进程级契约实例，
SHALL 改为由 `@Inject` 构造器 + `@Singleton` 构造，seed 字段与转发 `@Provides` SHALL 删除，
启动壳 / 图入口 SHALL 从图根组件 provision 方法取实例；SHALL NOT 靠扩有限具名例外集合绕过。
运行期值（数据源、配置值、角色专属连接管理器）SHALL 经 `@BindsInstance` 提供。

#### Scenario: S14 seed 转发 SHALL 可回归

- **WHEN** 扫描 central / scene 的显式工厂与图入口
- **THEN** 三族 controller / service / dao 源码 SHALL 无手写 `new <契约类型>(`
