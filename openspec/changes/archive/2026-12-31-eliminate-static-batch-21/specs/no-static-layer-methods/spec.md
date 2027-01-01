# Spec Delta

## ADDED Requirements

### Requirement: 纯函数目标 SHALL 以 final 只读豁免跨族引用并复用后置 bind 链

无字段、无写入方法的纯函数目标 SHALL `final` 化以满足第 14 步发布后只读
豁免，异族调用方 SHALL 直接注入实现类型；装配期后置 bind 委托链 SHALL
复用既有绑定点传递实例，SHALL NOT 在 main 里 `new` 三族实例，
构造体内 `super(...)` SHALL 保持首句。

#### Scenario: S23 纯函数只读实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`、让目标重新带上写入方法，
  或让工厂创建点重新出现 `new` 三族实例
- **THEN** 第 19 步 / 第 14 步 / 第 18 步 SHALL 报对应违规，
  编译期 SHALL 检出构造体首句约束，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
