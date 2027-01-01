# Spec Delta

## ADDED Requirements

### Requirement: 同簇 service 与 dao SHALL 按层次选择注入路径

同一簇去 `static` 后，service 实现类 SHALL 经无作用域契约窄接口由跨族调用方持有；
dao 实现类 SHALL 由同族 service 直接注入具体类型，SHALL NOT 为 dao 额外新建窄接口。
`@Inject` 委托构造 SHALL 保持 `this(...)` 为构造体首句，参数经委托链传递。

#### Scenario: S34 双路径注入 SHALL 可回归

- **WHEN** 把任一已销项入口改回 `static`，或让跨族调用方持有 service 具体类，
  或让委托构造在 `this(...)` 之前赋值 final 字段
- **THEN** 第 19 步 / 第 14 步 SHALL 报违规或编译 SHALL 失败，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
