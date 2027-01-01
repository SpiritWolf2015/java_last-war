# Spec Delta

## ADDED Requirements

### Requirement: 收官簇 SHALL 由方法参数传递避开 J5 并转纯全量硬门禁

`InBattleDao` 调用方 SHALL NOT 以字段持有由 `InBattleService` 实现的层间窄接口，
SHALL 由上層 service 经方法参数传入；基线清零后第 19 步 SHALL 删除基线文件、
改为任何命中直接 `VIOLATION` 的纯全量硬门禁，语义锁与六处执行点 SHALL 同步，
主 spec SHALL 建立。

#### Scenario: S36 收官形态 SHALL 可回归

- **WHEN** 回添任一已销项 `static` 方法、让 `InBattleDao` 持有 service 实现类窄接口，
  或回添基线文件 / 基线读取 / 销项分支
- **THEN** 第 19 步 / 第 11 步 J5 / 语义锁 SHALL FAIL，形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
