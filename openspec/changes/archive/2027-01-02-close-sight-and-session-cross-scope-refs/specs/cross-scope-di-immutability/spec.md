# Spec Delta

## ADDED Requirements

### Requirement: 双向跨族引用 SHALL 由成对窄接口收口且装配期绑定不成环

互为跨族引用的两个登记目标 SHALL 各自声明无契约窄接口，
持有方字段、构造参数与装配期绑定参数 SHALL 只依赖窄接口；
后置绑定 SHALL NOT 因换型形成编译期 DI 图环路。
收口后两个目标 SHALL 同时从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S16 成对窄接口收口 SHALL 可回归

- **WHEN** 回添任一方向的跨族具体类型字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  成对窄接口与销项形态恢复后 GREEN
- **AND THEN** 编译期 DI 图与其余 18 步门禁、全库测试 SHALL 保持绿
