# Spec Delta

## ADDED Requirements

### Requirement: 基线中间 service SHALL 与同族大扇入 dao 同批收口并经窄接口暴露

同族大扇入 dao 的静态调用链上若存在基线中间 service，两者 SHALL 同批改
实例方法：service 经 `@Inject` 构造持有 dao、实现无契约族窄接口并由
`@Provides` 绑定，跨族调用方与测试静态调用面 SHALL 只持有窄接口或具名常量，
SHALL NOT 直接引用实现类型。

#### Scenario: S20 基线中间 service 实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让测试静态调用面回退为
  `ClassName.method(...)` 形式
- **THEN** 第 19 步 / 第 14 步 SHALL 报对应违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
