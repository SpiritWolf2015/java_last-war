# Spec Delta

## ADDED Requirements

### Requirement: 手写启动壳 SHALL 由模块子图 provision 取得装配入口

7 个 `*Application.java` SHALL 由各模块 `XxxRuntimeComponent` 的 provision 方法取得 `XxxRuntimeBootstrap`，SHALL NOT 手写 `new` 构造；装配入口 SHALL 由 `@Inject` 构造器 + `@Singleton` 构造，运行期配置快照 SHALL 经启动期具名入口注入；对应只减不增基线条目 SHALL 销项。

#### Scenario: S20 启动壳装配入口 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 7 个 `*Application.java` SHALL 无手写 `new <契约类型>(`
