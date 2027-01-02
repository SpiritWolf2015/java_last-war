# Spec Delta

## ADDED Requirements

### Requirement: 进程级注册表 SHALL 经无契约状态视图持有战斗信息

进程级注册表 SHALL NOT 以字段直接持有跨契约族战斗信息 pojo；
SHALL 经无契约只读状态视图持有，统计经视图状态查询完成，
既有查询接口签名与调用面 SHALL 零改动。达成无跨族引用后 SHALL 销项。

#### Scenario: S30 注册表状态视图 SHALL 可回归

- **WHEN** 回添注册表的具体 `BattleInfo` 字段 / 返回类型，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  状态视图与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
