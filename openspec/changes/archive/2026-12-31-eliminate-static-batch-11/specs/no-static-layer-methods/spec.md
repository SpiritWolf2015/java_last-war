# Spec Delta

## ADDED Requirements

### Requirement: 跨族纯函数目标 SHALL 以 final 只读加 Inject 构造提供

InBattle 纯函数 service 被 Process 族调用方持有时，目标 SHALL `final` 化且
无字段 / 无写入方法以满足第 14 步发布后只读豁免，并 SHALL 具备
`@Inject` 构造使各 Dagger 组件均可提供；调用方 SHALL 经构造注入持有实例，
无参兼容构造 SHALL 显式置 null 且走该构造的测试夹具 SHALL NOT 被追加实参。

#### Scenario: S13 跨族只读实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让目标重新带上写入方法、字段，
  或让 Dagger 图重新出现 `MissingBinding`
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
