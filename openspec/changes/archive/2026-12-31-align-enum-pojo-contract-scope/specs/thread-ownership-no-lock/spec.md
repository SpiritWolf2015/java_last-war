# Spec Delta

## ADDED Requirements

### Requirement: 契约作用域对齐 SHALL 先经三道门禁实证

`thread_ownership_contract_scope_allowlist.txt` 的错位条目 SHALL 在改契约声明前
先按第 14 步跨族引用、第 15 步 ProcessPojo 贫血与第 17 步异族 pojo 所有权
逐条实证；只有三道门禁零新增违规的类 SHALL 对齐 `scope_of()` 并销项。
对齐 SHALL NOT 靠扩基线、抬计数或改判据放行；有 X3/X1 调用方依赖的类
SHALL 先收口调用方，留后续子批处置。

#### Scenario: S6 契约作用域对齐 SHALL 可回归

- **WHEN** 把任一已对齐类改回 `InBattlePojo`、回添第 3 步基线条目，
  或让语义锁计数断言与基线实际条数不一致
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_MISMATCH` / `STALE` /
  `CONTRACT_SCOPE_CHANGED`，或语义锁 SHALL FAIL，恢复后 GREEN
- **AND THEN** 第 14 / 15 / 17 步与全库测试 SHALL 保持绿
