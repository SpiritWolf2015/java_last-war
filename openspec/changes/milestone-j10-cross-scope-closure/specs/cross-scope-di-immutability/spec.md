# Spec Delta

## ADDED Requirements

### Requirement: 登记目标 SHALL 按 J10 三条路径逐批收口

`cross_scope_dependency_allowlist.txt` 的 `process-shared` / `battle-owned` /
`tcpsession-shared` 目标 SHALL 按缺口分流收口：只差 `non-final-class` 的无状态
目标 SHALL 改 `final` 达成发布后只读并销项；契约作用域错位目标 SHALL 对齐
`scope_of()` 后销项；有运行态写入的目标 SHALL 走 command 通道消除跨族引用。
收口 SHALL NOT 抬高 `refs` 计数、SHALL NOT 新增基线条目、
SHALL NOT 靠加锁 / 并发容器或把写入方法改个名字绕过判据。

#### Scenario: S13 三条收口路径 SHALL 可回归

- **WHEN** 把任一已只读目标改回非 `final` 类、回添跨族字段引用，
  或抬高基线的 `refs` 登记数
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` / `REFS_INCREASE` / `STALE_COUNTS` 并 FAIL，
  合规形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
