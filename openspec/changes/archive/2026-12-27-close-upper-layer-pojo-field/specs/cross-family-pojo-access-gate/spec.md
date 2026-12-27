# Spec Delta

## ADDED Requirements

### Requirement: X2 类级字段 SHALL 按 FQN 解析并豁免 enum

`check_cross_family_pojo_access.py` 的 X2 类级字段判据 SHALL 按宿主文件的 import 或同包关系解析
字段类型的全限定名，仅当该全限定名与登记的 pojo 契约类一致时计入；同包同名但无契约的类 SHALL NOT 误判；
声明 pojo 契约的 enum 类型字段 SHALL 豁免（与 P3 / T3 的「非 enum」口径一致）；
`new` 本族 pojo 与状态变更调用口径 SHALL NOT 改变，判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S15 X2 字段口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造 enum 字段、同包同名非契约类字段、import 的 pojo 字段三类样本
- **THEN** 仅 import 的 pojo 字段 SHALL 报 X2，另两类 SHALL 为 GREEN
