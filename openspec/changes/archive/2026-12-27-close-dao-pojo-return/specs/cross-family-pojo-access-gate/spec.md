# Spec Delta

## ADDED Requirements

### Requirement: X1 SHALL 只检 dao 对外方法的异族 pojo 返回

`check_cross_family_pojo_access.py` 的 X1 判据 SHALL 只统计 dao 的 public / protected 方法签名，且只统计返回异族 pojo 类型的情形；private 内部辅助方法与同族 dao 数据源形态 SHALL 判为合法，SHALL NOT 为过门禁破坏 InBattle 数据源架构；判据订正 SHALL 由具名真红用例锁定。

#### Scenario: S13 X1 口径 SHALL 可回归

- **WHEN** 运行 `--self-test` 并制造异族返回、同族返回、private 辅助三类样本
- **THEN** 仅异族返回 SHALL 报 X1，另两类 SHALL 为 GREEN
