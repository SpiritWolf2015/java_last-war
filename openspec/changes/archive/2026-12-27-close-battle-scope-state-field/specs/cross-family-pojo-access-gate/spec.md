# Spec Delta

## ADDED Requirements

### Requirement: @BattleScope 运行态 pojo SHALL 由 dao 独占并经具名入口访问

由 `BattleContextModule` / `@BindsInstance` 等编译期图提供的 @BattleScope 运行态 pojo，
SHALL 由 `@BattleScope` 的 `InBattleDao` 承载者持有；controller / service SHALL 经 dao 的具名
`query*` / `update*` 入口访问，SHALL NOT 以类级字段持有 pojo 实例；启动期只读快照 SHALL 由 dao
具名入口返回不可变容器（J10 `readonly-snapshot` 形态）；SHALL NOT 靠改契约声明、移包或换字段类型绕过。

#### Scenario: S16 图注入运行态 SHALL 可回归

- **WHEN** 扫描 `BattleRuntimeState` / `BattleSeed` / `NavMapSnapshot` 的宿主类
- **THEN** 三族 controller / service 源码 SHALL 无这些 pojo 的类级字段，
  状态读写 SHALL 只出现在 dao 具名入口或装配期发布点
