# Spec Delta

## ADDED Requirements

### Requirement: 纯函数小簇 SHALL 以 final 只读与 Inject 构造一次收口

无字段、无写入方法的纯函数目标 SHALL `final` 化并具备 `@Inject` 构造，
调用方 SHALL 经构造器或构造参数持有实例；词法工具 SHALL NOT 把
`battle/target/` 业务包按构建产物排除。

#### Scenario: S26 小簇实例入口 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让 Dagger 图重新出现
  `MissingBinding`，或让业务包创建点漏补参数
- **THEN** 第 19 步 SHALL 报对应违规，编译期 SHALL 检出构造不匹配，
  形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
