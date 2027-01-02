# Spec Delta

## ADDED Requirements

### Requirement: 只读快照上的纯应用动作 SHALL 带结果而非 void

只读快照上不写自身状态、只把配置应用到参数对象的动作 SHALL 声明为
带返回值的动作（返回应用条数），SHALL NOT 以 `public void` 形态暴露；
SHALL NOT 通过把写入方法改名或把真正的状态写入伪装成应用动作来绕过判据。
达成发布后只读后 SHALL 从 `cross_scope_dependency_allowlist.txt` 销项。

#### Scenario: S23 纯应用动作形态 SHALL 可回归

- **WHEN** 把已快照化目标的应用动作改回 `public void`、回添 public `register`
  写入方法，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `UNDECLARED_CROSS_SCOPE_TARGET` /
  `READONLY_TARGET_REGISTERED` 并 FAIL，合规形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
