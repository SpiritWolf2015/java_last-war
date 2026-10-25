## ADDED Requirements

### Requirement: 英雄出生点配置 SHALL 是 Spring 管理的进程单例

`HeroBirthConfigManager` SHALL 由 Spring 容器管理（`@Component`），进程内只有一份实例；
SHALL NOT 使用「private 构造 + static INSTANCE + getInstance()」的手写静态单例。

对齐本工程既有的进程级配置做法（`SsLocalCfgManager`、`BattlePhaseDurationConfig`）。
XML 加载 SHALL 在构造阶段完成，SHALL NOT 依赖类初始化时机。

#### Scenario: 容器装配
- **WHEN** Spring 上下文启动
- **THEN** `HeroBirthConfigManager` SHALL 被创建并完成 `CSBattleMgr/MapConfig/SS_HeroBirthConfig.xml` 加载
- **AND** 日志 SHALL 出现 `[HeroBirthCfg] loaded mapCount=...`

#### Scenario: 消费方注入
- **WHEN** `BattleService` 被容器装配
- **THEN** 它的 `heroBirthConfig` 字段 SHALL 是容器里的那个 bean
- **AND** 代码中 SHALL NOT 存在 `HeroBirthConfigManager.getInstance()` 调用

#### Scenario: 非容器场景仍可构造
- **WHEN** 单测直接 `new BattleService()` 或 `new HeroBirthConfigManager()`
- **THEN** SHALL 能正常构造并完成加载，不依赖 Spring 上下文
- **AND** 两个实例之间 SHALL NOT 共享静态状态

### Requirement: 解析行为 SHALL 保持与 C++ 一致（本次不改）

`HeroBirthConfigManager` 的解析结果 SHALL 与改造前完全一致：
`MapID` 属性 + `Camp` / `HeroBirthCoordinates` / `Orientation` 文本，
`"x,y,z"` 拆分，按 `(mapId, camp)` 索引；查不到时按「同 camp 的 mapId 1001 → camp 1 → 内置常量」
逐级回退并 warn。

#### Scenario: mapId 1001 两组配置
- **WHEN** 查询 `(1001, 1)`
- **THEN** 出生点 SHALL 为 `7069,5971,10018`、朝向 SHALL 为 `1,0,0`
- **WHEN** 查询 `(1001, 2)`
- **THEN** 出生点 SHALL 为 `23263,5971,9949`、朝向 SHALL 为 `-1,0,-0.2`
