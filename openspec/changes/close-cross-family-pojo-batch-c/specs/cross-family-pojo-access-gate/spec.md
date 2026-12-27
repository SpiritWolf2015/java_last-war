# Spec Delta

## ADDED Requirements

### Requirement: X3 存量 SHALL 由 M1-6 全部销项

M1-6 处理的其余 14 个 X3 文件 SHALL 把跨族 pojo 调用与 `new` 异族 pojo 替换为 dao 具名入口，
SHALL NOT 改判据口径或新增判据例外；`cross_family_pojo_access_allowlist.txt` 的 X3 条目 SHALL 销至零。

#### Scenario: S19 X3 存量 SHALL 可回归

- **WHEN** 运行第 17 步门禁
- **THEN** 全库 X1 / X2 / X3 违规数 SHALL 为 0
