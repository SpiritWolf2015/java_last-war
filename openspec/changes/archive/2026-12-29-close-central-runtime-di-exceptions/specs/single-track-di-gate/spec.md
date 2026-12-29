# Spec Delta

## ADDED Requirements

### Requirement: 中心服剩余运行期构造边 SHALL 由编译期图注入或根组件 @Provides 转发收口

`AchievementManager` SHALL 由 `@Inject` 无参构造经 `BattleAchievementFacade` 的 `@Inject` 构造器注入，SHALL NOT 在门面字段上 `new` 第二套实例；`DispatchCommandSink` SHALL 由 `CentralSingletonModule` 的 `@Provides @Singleton` 从 `CentralGlobalActorRuntime` 派生，`CentralActorExecutor` SHALL 由根组件图经 `@Inject` 构造并 provision，命令通道与桥接执行器 SHALL 经同一单例 binding 保持同源；这两条 SHALL NOT 增补进 `RUNTIME_OWNER_CREATIONS` 有限具名例外集合。

#### Scenario: S26 中心服剩余构造边 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复门面字段初始化或图入口的手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，图 provision 恢复后 GREEN
