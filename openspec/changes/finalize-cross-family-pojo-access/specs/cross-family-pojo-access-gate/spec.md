# Spec Delta

## ADDED Requirements

### Requirement: 第 17 步 SHALL 为纯全量硬门禁

`check_cross_family_pojo_access.py` SHALL 以 `mode=full` 运行，SHALL NOT 读取基线文件、
SHALL NOT 提供 STALE 销项分支；任何 X1 / X2 / X3 违规 SHALL 直接报 `VIOLATION` 并以非零码阻断；
`cross_family_pojo_access_allowlist.txt` SHALL 已删除，形态由 `CrossFamilyPojoAccessContractTest` 锁定。

#### Scenario: S20 纯全量硬门禁 SHALL 可回归

- **WHEN** 人为回添一处 X3 违规或基线文件
- **THEN** 第 17 步与语义锁 SHALL 同时 FAIL
