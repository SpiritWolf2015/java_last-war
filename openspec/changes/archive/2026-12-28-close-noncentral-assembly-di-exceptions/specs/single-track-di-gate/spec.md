# Spec Delta

## ADDED Requirements

### Requirement: 非 central 装配期构造边 SHALL 由编译期子图或 @Inject 构造收口

4 个 `XxxRuntimeBootstrap`、`NacosServiceWatcher` / `RobotClientManager`、`InMemoryGateTokenService` 与 `ServerManager` SHALL 由编译期子图经 `@Inject` 构造 provision 转发；运行期值 SHALL 经装配期具名入口注入，零引用空壳 SHALL 按 A9 删除；对应只减不增基线条目 SHALL 销项。

#### Scenario: S18 非 central 装配期构造边 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 这些源码 SHALL 无手写 `new <契约类型>(`
