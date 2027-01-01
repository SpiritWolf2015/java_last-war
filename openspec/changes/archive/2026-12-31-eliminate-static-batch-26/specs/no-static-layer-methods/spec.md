# Spec Delta

## ADDED Requirements

### Requirement: 无状态纯函数目标 SHALL 可去 BattleScope 供显式工厂链共用

无状态纯函数目标及其依赖均为 unscoped 时，SHALL 允许去掉 `@BattleScope`
使 @Singleton 显式工厂与 @BattleScope 图共用编译期构造；配置对象与显式工厂链
SHALL 逐级传字段名，SHALL NOT 在 main 里 `new` 三族实例，SHALL NOT 让
@Singleton 组件依赖 @BattleScope 绑定。语义锁要求的兼容构造 SHALL 显式置 null。

#### Scenario: S28 unscoped 纯函数实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让 @Singleton 组件重新依赖
  @BattleScope 绑定，或让显式工厂链断点导致配置对象拿到 null 依赖
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规，Dagger SHALL 报
  `IncompatiblyScopedBindings`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
