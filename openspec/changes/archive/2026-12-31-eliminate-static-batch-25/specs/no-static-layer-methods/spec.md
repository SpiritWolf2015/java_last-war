# Spec Delta

## ADDED Requirements

### Requirement: 多级 effect 工厂链 SHALL 以后置 bind 委托传递窄接口

基线中间 service 及其对应 dao 收口时，效果工厂链 SHALL 复用
`bindXxx` 后置绑定点逐级传递窄接口字段名，SHALL NOT 在 main 里
`new` 三族实例，SHALL NOT 给 @Singleton 组件新增 @BattleScope 依赖。

#### Scenario: S27 多级工厂链实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让工厂创建点重新出现
  `new` 三族实例，或让 bind 委托链断点导致效果实例拿到 null 依赖
- **THEN** 第 19 步 / 第 18 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
