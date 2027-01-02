# Spec Delta

## ADDED Requirements

### Requirement: 第 3 步在册 pojo SHALL 经无契约视图跨族持有

同时登记在第 3 步契约作用域基线中的 pojo SHALL NOT 直接改动契约声明或类形态；
跨族持有 SHALL 经无契约只读视图与构造期快照实现，查询接口边界 SHALL
还原既有 pojo 返回类型，调用面 SHALL 零改动。达成无跨族引用后 SHALL 销项。

#### Scenario: S29 在册 pojo 视图隔离 SHALL 可回归

- **WHEN** 回添持有者的具体 pojo 字段 / 集合值类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  视图隔离与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
