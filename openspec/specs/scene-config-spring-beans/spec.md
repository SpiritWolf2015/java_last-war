# scene-config-spring-beans Specification

## Purpose

scene-server 里“进程内只需要一份”的配置管理器 / 计算器，其生命周期 SHALL 由 Spring 容器托管，
SHALL NOT 使用 `private static final X INSTANCE = new X();` + `public static X getInstance()`
这类手写 Java 原始进程级单例。

边界：每战斗 / 每单位一份的对象（`BattleSession` 及其 new 出来的 service、`NPC`、`Skill`、`SkillManager`、
robot 行为树节点）不属于进程级单例，SHALL 保持 `new`，通过构造参数或从 `BattleSession` 上取得依赖。

## Requirements

### Requirement: scene-server 的进程级配置 / 管理器 SHALL 由 Spring 容器管理

下列 10 个类 SHALL 是 Spring `@Component`，由容器保证进程内只有一份实例；
SHALL NOT 使用 `private static final X INSTANCE = new X();` 这类手写静态单例字段：

SkillConfigManager、UnitConfigManager、PassiveSkillConfigManager、
RobotAiConfigManager、MapObjConfigManager、CommonWildMonsterConfigManager、
AltarBornNpcConfigManager、HeroBirthConfigManager、GuideBornNpcConfigManager、
GuideHurtBuildConfigManager。

对齐工程既有的 `SsLocalCfgManager` / `BattlePhaseDurationConfig`。

例外：`DamageCalculator` 经核实是纯静态工具类（全部方法 static，改造前唯一的实例状态 `Random`
只作无 session 时的兜底），不属于“进程内需要一份实例”的语义，按无状态工具类例外
删除其 `INSTANCE` / `getInstance()` 即可，SHALL NOT 改成 `@Component`；
兜底随机源改用 `ThreadLocalRandom.current()`（原共享 `Random` 实例在多线程下存在竞争）。

#### Scenario: 容器启动时创建并加载
- **WHEN** Spring 上下文启动
- **THEN** 这 10 个类 SHALL 各被创建一次，并在构造阶段完成自己的资源加载
- **AND** 各自的加载日志 SHALL 集中在容器启动阶段，而不是散落在首次调用处

#### Scenario: 进程内只有一份
- **WHEN** 容器内多处注入同一个类
- **THEN** SHALL 是同一个实例
- **AND** 代码中 SHALL NOT 存在 `private static final X INSTANCE` 字段

#### Scenario: 无容器场景仍可构造
- **WHEN** 单测直接 `new XxxManager()` 或 `new BattleSession(...)`
- **THEN** SHALL 能正常构造并完成加载，不依赖 Spring 上下文

### Requirement: 进程级单例 SHALL 经 BattleSession 传递给每战斗 / 每单位对象

进程级单例 SHALL 由容器注入 `BattleSessionRuntimeFactory`，再由它写入 `BattleSession`，
最后由 `BattleSession` 传给 `SkillManager` / `Skill` / `NPC` / `GuideBattleEventRule` / robot 行为树节点。

#### Scenario: 经 session 传递
- **WHEN** 每战斗 / 每单位对象需要读配置
- **THEN** SHALL 从自己所属的 `BattleSession` 上取，SHALL NOT 反向取容器 bean
- **AND** robot 节点 SHALL 统一走 `RobotBtUtil.skillConfigOf(unit)` / `unitConfigOf(unit)`

#### Scenario: 无法注入的 static 上下文
- **WHEN** 调用点位于 static 方法内
- **THEN** SHALL 把该方法改为实例方法后注入，或由调用方把实例作为参数传入
- **AND** 确实无法改造时 SHALL 在代码里写明原因并登记后续任务，SHALL NOT 用 `getInstance()` 绕过

### Requirement: 调用点 SHALL 通过注入获取，SHALL NOT 保留 getInstance()

上述 10 个类与 `DamageCalculator` SHALL NOT 提供 `public static getInstance()`。
使用方 SHALL 通过注入获取实例；SHALL NOT 保留 `getInstance()` 做过渡桥接
（例如 `getInstance()` 内部走 `ApplicationContextProvider.getBean`）。

#### Scenario: 全仓库无残留调用
- **WHEN** 改造完成
- **THEN** 全仓库 SHALL NOT 再出现这些类的 `getInstance()` 调用
- **AND** SHALL NOT 出现 `static final X INSTANCE` 字段

### Requirement: 配置解析行为 SHALL 保持不变（本次不改）

本次只改生命周期归属与获取方式，SHALL NOT 改变任何类的解析结果、回退顺序或告警文案。

#### Scenario: HeroBirthConfigManager 解析结果不变
- **WHEN** 查询 (1001, 1) 与 (1001, 2)
- **THEN** 出生点与朝向 SHALL 与改造前一致（7069,5971,10018 / 1,0,0；23263,5971,9949 / -1,0,-0.2）

### Requirement: 进程级单例的注入字段 SHALL NOT 使用 `new` 兜底初始化

使用方声明进程级单例依赖时，SHALL 写成纯注入字段（`@Autowired private XxxConfig xxx;`），
SHALL NOT 出现 `@Autowired(required = false) private XxxConfig xxx = new XxxConfig();`
这类“字段初始化 + 注入”并存形态。

`required = false` 与 `new` 兜底的组合会造成两套入口：容器里那份 bean 与字段初始化出来的手工实例
并存，配置加载时机重新变得不可观测。

#### Scenario: 容器场景只存在容器实例

- **WHEN** Spring 上下文装配 `BattleService`
- **THEN** `heroBirthConfig` / `battlePhaseDurations` 字段 SHALL 是容器中的 bean 实例
- **AND** 字段声明处 SHALL NOT 存在 `= new Xxx()` 初始化
- **AND** 构造阶段有副作用的类（如 `HeroBirthConfigManager` 在构造里 `load()`）SHALL 只加载一次，
  SHALL NOT 出现重复的加载 / 告警日志

#### Scenario: bean 缺失时快速失败而非静默退化

- **WHEN** 容器中缺少该 bean
- **THEN** 上下文启动 SHALL 失败并报出装配错误
- **AND** SHALL NOT 静默回退到字段初始化出来的手工实例

#### Scenario: 无容器场景显式注入，不依赖字段兜底

- **WHEN** 单测直接 `new BattleService()` 且用例触达该依赖
- **THEN** 用例 SHALL 显式 `new` 一份真实配置或 mock 后反射注入该字段
- **AND** 被测类 SHALL NOT 依赖字段初始化提供默认值
