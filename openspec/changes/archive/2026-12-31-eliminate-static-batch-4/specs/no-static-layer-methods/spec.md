# Spec Delta

## ADDED Requirements

### Requirement: 查询数据访问类 SHALL 经同族注入取实例并维持跨族只读豁免

`Process*QueryDao` / `*WriteDao` / `*FactoryDao` 的具名入口 SHALL 为实例方法，
调用方 SHALL 经 `@Inject` 构造器取得实例；`InBattle*` 调用方经字段引用
`ProcessDao` 目标时，该目标 SHALL `final` 化以满足第 14 步
`readonly-snapshot` 豁免，SHALL NOT 抬高跨族基线计数或扩具名例外集合。

#### Scenario: S6 查询 dao 实例入口 SHALL 可回归

- **WHEN** 把任一已销项 dao 入口改回 `static`，或让调用方绕过注入重新
  以 `ClassName.method(...)` 形式调用
- **THEN** 第 19 步 SHALL 报 `UNDECLARED_STATIC_METHODS` 或
  `STATIC_METHODS_INCREASE`，第 14 步 SHALL 保持零违规，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
