# Spec Delta

## ADDED Requirements

### Requirement: 小扇入跨族目标 SHALL 经无契约窄接口消除跨族引用并销项

被单一持有者跨族引用的登记目标 SHALL 由具名承载者声明无契约窄接口，
持有者的字段与构造参数 SHALL 只依赖该窄接口，窄接口由编译期 DI 图绑定。
收口后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项，
SHALL NOT 抬高 `refs` 计数、SHALL NOT 新增基线条目、
SHALL NOT 改动持有者方法体或借机加宽窄接口 API。

#### Scenario: S15 窄接口收口 SHALL 可回归

- **WHEN** 把任一已收口持有者的字段 / 构造参数改回跨族具体类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` / `STALE` / `REFS_INCREASE`
  并 FAIL，窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
