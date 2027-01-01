# Spec Delta

## ADDED Requirements

### Requirement: 只读豁免筛选 SHALL 基于去 static 后的源码且显式工厂 SHALL 由工厂注入

跨族只读豁免的候选判定 SHALL 按「去 `static` 后的源码」计算
`readonly_reasons`：含 `public void` 或 `setXxx` / `addXxx` 等写入方法的
规则类 SHALL NOT 被判为可豁免。main 里由具名例外工厂构造的调用方注入目标时，
SHALL 由工厂 `@Inject` 注入目标并传字段名，SHALL NOT 在 main 里 `new` 三族实例；
调用方的兼容构造 SHALL 显式置 null 且空参数创建点 SHALL NOT 被追加实参。

#### Scenario: S14 筛选口径与显式工厂实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让工厂构造点重新出现
  `new` 三族实例，或让源码断言被误改成构造实参
- **THEN** 第 19 步 / 第 14 步 / 第 18 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余门禁与全库测试 SHALL 保持绿
