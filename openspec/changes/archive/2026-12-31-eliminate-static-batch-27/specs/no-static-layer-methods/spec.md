# Spec Delta

## ADDED Requirements

### Requirement: 多簇并行收口 SHALL 复用 unscoped 通道与 bind 委托链

多个无状态纯函数簇 SHALL 可并行去 `static` 与 `@BattleScope`，
调用方经 `@Inject` 构造注入；effect / AI / 配置工厂链 SHALL 复用
`bindXxx` 委托与字段名传递，`super(...)` SHALL 保持构造体首句，
断言构造签名的语义锁与无参兼容构造的测试 SHALL 同步补依赖注入。

#### Scenario: S29 多簇实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让工厂链断点导致运行期拿到
  null 依赖，或让语义锁断言残留旧构造签名
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
