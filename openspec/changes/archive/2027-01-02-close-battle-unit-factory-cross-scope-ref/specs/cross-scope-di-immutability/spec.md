# Spec Delta

## ADDED Requirements

### Requirement: 实体构造链上下文 SHALL 经运行时方法参数传递

进程级工厂 SHALL NOT 以字段 / 构造参数持有战斗级能力集合；
当该集合只能以具体类型传入实体构造链（`InBattlePojo` 受 J5 约束不得
直接持有 Service 实现类的窄接口）时，SHALL 经工厂创建方法的运行时参数传入，
调用方经具名入口取得同一实例。达成无跨族引用后 SHALL 销项。

#### Scenario: S28 上下文方法参数化 SHALL 可回归

- **WHEN** 回添进程级工厂的跨族能力集合字段 / 构造参数，或回添其基线条目
- **THEN** 第 14 步 SHALL 报 `STALE` / `UNDECLARED_CROSS_SCOPE_TARGET` 并 FAIL，
  方法参数化与销项形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿
