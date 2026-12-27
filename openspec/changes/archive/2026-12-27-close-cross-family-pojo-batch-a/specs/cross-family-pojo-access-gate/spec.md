# Spec Delta

## ADDED Requirements

### Requirement: X3 SHALL 只统计 pojo 上真实存在的方法

`check_cross_family_pojo_access.py` 的 X3 判据 SHALL 只在接收者类型为异族 pojo 且被调用方法名
在该 pojo 或其继承链上真实存在时计入；Lombok 生成的访问器 SHALL 由字段与注解静态推导，
`declared_vars` 全文件变量名覆盖造成的词法误报 SHALL NOT 计入；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S17 X3 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造「异族 pojo 变量调用不存在的方法」与「调用真实方法」两类样本
- **THEN** 仅后者 SHALL 报 X3
