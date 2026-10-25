## ADDED Requirements

### Requirement: scene-server 的进程级配置 / 管理器 SHALL 由 Spring 容器管理

下列 11 个类 SHALL 是 Spring `@Component`，由容器保证进程内只有一份实例；
SHALL NOT 使用 `private static final X INSTANCE = new X();` 这类手写静态单例字段：

`SkillConfigManager`、`UnitConfigManager`、`PassiveSkillConfigManager`、
`RobotAiConfigManager`、`MapObjConfigManager`、`CommonWildMonsterConfigManager`、
`AltarBornNpcConfigManager`、`HeroBirthConfigManager`、`GuideBornNpcConfigManager`、
`GuideHurtBuildConfigManager`、`DamageCalculator`。

对齐工程既有的 `SsLocalCfgManager` / `BattlePhaseDurationConfig`。

#### Scenario: 容器启动时创建并加载
- **WHEN** Spring 上下文启动
- **THEN** 这 11 个类 SHALL 各被创建一次，并在构造阶段完成自己的资源加载
- **AND** 各自的加载日志 SHALL 集中在容器启动阶段，而不是散落在首次 `getInstance()` 处

#### Scenario: 进程内只有一份
- **WHEN** 容器内多处通过 `getInstance()` 或注入拿到同一个类
- **THEN** SHALL 是同一个实例
- **AND** 代码中 SHALL NOT 存在 `private static final X INSTANCE` 字段

#### Scenario: 无容器场景仍可构造
- **WHEN** 单测直接 `new XxxManager()` 或 `new BattleService()`
- **THEN** SHALL 能正常构造并完成加载
- **AND** `getInstance()` 在拿不到容器时 SHALL 回退为 `new`，不抛异常

### Requirement: getInstance() SHALL 只是过渡桥接，并标注迁出计划

改造后 `getInstance()` SHALL 优先返回 Spring 容器里的 bean
（`ApplicationContextProvider.getBean`），SHALL NOT 自己持有静态实例。
每个保留的 `getInstance()` SHALL 带 `TODO` 注释指向二期（调用点改注入后删除）。

#### Scenario: 一期调用点不动
- **WHEN** 一期改造完成
- **THEN** 现有约 222 处 `Xxx.getInstance()` 调用点 SHALL 仍能正常工作，行为与改造前等价

### Requirement: 配置解析行为 SHALL 保持不变（本次不改）

本次只改生命周期归属，SHALL NOT 改变任何类的解析结果、回退顺序或告警文案。

#### Scenario: HeroBirthConfigManager 解析结果不变
- **WHEN** 查询 `(1001, 1)` 与 `(1001, 2)`
- **THEN** 出生点与朝向 SHALL 与改造前一致（`7069,5971,10018` / `1,0,0`；
  `23263,5971,9949` / `-1,0,-0.2`）
