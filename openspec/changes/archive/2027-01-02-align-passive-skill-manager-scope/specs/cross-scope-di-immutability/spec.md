# Spec Delta

## ADDED Requirements

### Requirement: 契约作用域对齐 SHALL 与第 14 步销项同批完成

`declared != measured` 的登记目标对齐契约族时，SHALL 先以既有窄接口 / 局部取值
消除对齐后新增的跨族字段与构造参数引用，再同批销
`thread_ownership_contract_scope_allowlist.txt` 与
`cross_scope_dependency_allowlist.txt` 的对应条目。
SHALL NOT 靠抬高基线计数、扩基线或改判据放行对齐连锁。

#### Scenario: S17 契约对齐连锁 SHALL 可回归

- **WHEN** 回添任一已消除的跨族字段 / 构造参数，把契约改回错位族，
  或回添两份基线的对应条目
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_CHANGED` / `CONTRACT_SCOPE_MISMATCH` / `STALE`，
  第 14 步 SHALL 报 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET` / `STALE` 并 FAIL，
  合规形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
