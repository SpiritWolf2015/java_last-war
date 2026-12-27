# Spec Delta

## ADDED Requirements

### Requirement: X2 SHALL 只检上层对本族 pojo 的写入

`check_cross_family_pojo_access.py` 的 X2 判据 SHALL 只统计 controller / service 中
「类级字段持有本族 pojo」「`new` 本族 pojo」「对本族 pojo 接收者调用状态变更方法」三类形态；
方法内局部变量声明作为同族只读 getter 数据流 SHALL 判为合法，但局部变量接收者的状态变更调用
SHALL 仍报 X2；dao 的具名工厂 / 更新入口 SHALL 是上层写入的唯一合规落点，判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S14 X2 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造局部只读声明、局部变量状态变更、类级字段、`new` 四类样本
- **THEN** 仅局部只读声明 SHALL 为 GREEN，其余三类 SHALL 报 X2
