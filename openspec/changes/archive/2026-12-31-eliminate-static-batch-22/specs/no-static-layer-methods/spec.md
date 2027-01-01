# Spec Delta

## ADDED Requirements

### Requirement: Singleton 调用方 SHALL 经本场能力域 getter 访问 BattleScope 绑定

由 @Singleton 组件构造的调用方 SHALL NOT 直接注入 @BattleScope 绑定的窄接口；
SHALL 经已有的本场 `capabilityBundle` getter 通道访问，或把基线类的单点
静态调用改为接收窄接口的方法参数。窄接口 SHALL 由 `BattleCapabilityModule`
的 `@Provides @BattleScope` 绑定到本场 dao 实现。

#### Scenario: S24 跨 scope 实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，让 @Singleton 组件重新依赖
  @BattleScope 绑定，或让基线类调用点回退为静态形式
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，Dagger SHALL 报
  `MissingBinding` / `IncompatiblyScopedBindings`，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
