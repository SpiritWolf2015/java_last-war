# Spec Delta

## ADDED Requirements

### Requirement: 可达路径就绪后 SHALL 对齐契约族并销项

第 17 步异族调用收口完成且临时改契约族实证零违规后，
`declared != measured` 的错位类 SHALL 把契约声明对齐 `scope_of()`，
并从 `thread_ownership_contract_scope_allowlist.txt` 销项；
语义锁清单与计数断言 SHALL 同步，SHALL NOT 放宽形态锁。

#### Scenario: S7 剩余错位 SHALL 可回归

- **WHEN** 把任一已对齐类改回原契约族、回添第 3 步基线条目，
  或让语义锁计数与基线实际条数不一致
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_MISMATCH` / `STALE` /
  `CONTRACT_SCOPE_CHANGED`，或语义锁 SHALL FAIL，恢复后 GREEN
- **AND THEN** 第 14 / 15 / 17 步与全库测试 SHALL 保持绿
