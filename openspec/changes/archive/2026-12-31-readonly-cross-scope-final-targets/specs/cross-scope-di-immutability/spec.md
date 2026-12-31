# Spec Delta

## ADDED Requirements

### Requirement: 只差 final 的无状态目标 SHALL 只读化销项

`readonly_reasons()` 只报 `non-final-class` 的无状态 service / 工厂 SHALL 由
`public class` 改为 `public final class`，达成发布后只读后 SHALL 从
`cross_scope_dependency_allowlist.txt` 销项，其跨族引用由只读豁免覆盖。
只读化 SHALL NOT 改动注解、构造器、字段与方法体，SHALL NOT 抬高 `refs` 计数。

#### Scenario: S14 final 只读化 SHALL 可回归

- **WHEN** 把任一已只读化目标改回非 `final` 类，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，`final` 与销项形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
