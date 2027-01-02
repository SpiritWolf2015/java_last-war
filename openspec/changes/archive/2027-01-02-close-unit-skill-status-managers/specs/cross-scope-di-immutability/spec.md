# Spec Delta

## ADDED Requirements

### Requirement: 每单位运行态管理器 SHALL 经无契约全调用面窄接口跨族共享

每单位一份的运行态管理器 SHALL NOT 直接以字段 / 集合值类型跨契约族共享；
SHALL 由实现类追加无契约全调用面窄接口，持有者接口返回类型与调用点声明
SHALL 同步换型，SHALL NOT 改变 `new` 构造点与 owner 线程归属。
达成无跨族引用后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S27 每单位运行态管理器窄接口 SHALL 可回归

- **WHEN** 回添任一持有者的具体类型字段 / 集合值类型 / 返回类型，
  或回添已销项的基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  窄接口与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
