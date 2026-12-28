# Spec Delta

## ADDED Requirements

### Requirement: 角色专属连接管理器 SHALL 经 @BindsInstance 子图构造

3 个 `XxxConnectionManagerConfig` SHALL 由 `ConnectionManagerComponent` 的 `@Component.Builder` 以 `@BindsInstance` 绑定角色名与进程级共享事件循环组，经编译期子图 provision 取得 `ServerConnectionManager`；`ServerConnectionManager` 的既有 `(String, EventLoopGroup)` 构造器 SHALL 标 `@Inject`，`()` 兼容构造与构造逻辑 SHALL NOT 变化；角色专属连接管理器 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS` 有限具名例外集合。

#### Scenario: S22 角色专属连接管理器 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一角色专属手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN
