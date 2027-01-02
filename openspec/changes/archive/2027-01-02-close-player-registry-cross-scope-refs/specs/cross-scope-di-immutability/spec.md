# Spec Delta

## ADDED Requirements

### Requirement: 多持有者目标 SHALL 按调用面复用 / 拆分窄接口

已有无契约窄接口已覆盖部分持有者时 SHALL 直接复用，SHALL NOT 新造重复接口；
剩余调用面 SHALL 按读写语义另立专用窄接口，SHALL NOT 把写方法混入只读窄接口。
门面与后置绑定参数 SHALL 同步换型，保证 84 处既有调用点源码零改动。

#### Scenario: S18 多持有者窄接口复用 SHALL 可回归

- **WHEN** 回添任一持有者的跨族具体类型字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  复用 / 拆分形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
