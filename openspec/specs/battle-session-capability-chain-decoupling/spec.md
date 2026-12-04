# battle-session-capability-chain-decoupling Specification

## Purpose
锁定「声明层断链」重构的可回归契约：装配层以单一能力发布承载者为注入源、冗余聚合层退场、
`BattleSession` 不再是能力接口的实现者，同时保证编译期 DI 图无环、战斗语义与线程模型逐字不变。
本 capability 同时锁定交付边界：`BattleSession` 的方法体瘦身在行为等价约束下不可达，
方法数不减是合法终态（见 design v3 D6）。

## Requirements

### Requirement: 战斗级装配 SHALL 以独立能力发布承载者为能力源

`BattleAssembler` 构造战斗级 service/system 时，其窄接口实参 SHALL 是早构造的
`BattleUnitCapabilitySource` 实例，SHALL NOT 是委派回战斗根对象的万能门面实例或 `BattleSession` 本身。
该承载者 SHALL 实现 `BattleUnitContext` / `BattleGuideAccess` 的全部窄接口、方法体逐字委托回根对象。

#### Scenario: 万能门面不再是能力源

- **WHEN** 装配器构造以 `BattleNotifyGateway` / `BattleConfigLookup` / `BattleMessageGateway` /
  `BattleEffectChainAccess` 等窄接口为参数的 service
- **THEN** 传入的实参 SHALL 是 `BattleUnitCapabilitySource` 实例，SHALL NOT 是
  `BattleResidualCapabilityFacade` 或 `BattleSession` 实例
- **AND THEN** 编译期 Dagger 图构建成功且保持 DAG，零环

#### Scenario: 能力发布者早构造解环

- **WHEN** 存在 `X → SightSystem → BattleNotifyGatewayImpl → X` 形式的构造顺序环
- **THEN** SHALL 引入只依赖根对象、不依赖任何晚构造 service 的早构造能力发布者
  `BattleUnitCapabilitySource`（与门面同构），由 `session.attachServices` 运行期解引用晚构造承载者
- **AND THEN** 高层通知承载者可继续依赖 `SightSystem` / `BattleNotifyService`，图恢复为 DAG

### Requirement: 聚合战斗上下文契约 SHALL 退场

冗余聚合层 `BattleContextView` SHALL 被删除；`BattleSession` SHALL NOT 再
`implements BattleContextView`，SHALL 只承接 DI 对象图根、生命周期、线程边界与装配。
`BattleUnitContext` 作为 `GameUnitUtils` 单字段句柄模型所必需的能力源接口 SHALL 保留，
但由 `BattleUnitCapabilitySource` 实现、SHALL NOT 再由 `BattleSession` 实现。
`BattleSession` 的 209 个 public 方法 SHALL 逐字保留（方法数不减为本 change 合法终态；新增 1 个
`getCapabilitySource()` 接线 getter 属装配成本，SHALL NOT 记为契约方法增删）。

#### Scenario: 根对象不再声明聚合契约

- **WHEN** 检查 `BattleSession` 的类声明
- **THEN** 其 `implements` 子句 SHALL NOT 含 `BattleContextView`（或等价聚合契约）
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添 `implements BattleContextView` 即失败」

#### Scenario: 运行态无万能门面字段

- **WHEN** 全库扫描生产代码
- **THEN** SHALL NOT 存在 `BattleResidualCapabilityFacade` 类型或其 99 委托方法
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添该类即失败」

### Requirement: 断链 SHALL NOT 改变战斗行为与线程模型

断链 SHALL NOT 改变任何战斗语义、协议字段、线格式、数值、广播时机、线程门禁、子类覆写与
C++ 对齐结论。`BattleSession` 的 public 方法集与有效行 SHALL 与基线逐字一致；方法体瘦身
（删除契约方法 / 迁移门禁与覆写机制 / 改 `GameUnit` 对象图）SHALL NOT 在本 change 范围内进行。

#### Scenario: 等价性回归覆盖每批

- **WHEN** 任一批次完成装配切换或契约删除
- **THEN** 既有等价性测试（`BattleFacadeBehaviorParityTest` 等）SHALL 全绿
- **AND THEN** 全量 `mvn test` 与 `check_all.py` 12 步 SHALL 通过
- **AND THEN** `BattleSession` 的 public 契约方法集 SHALL 与基线逐字一致，方法数不减为合法终态（D6）

#### Scenario: 零额外加锁

- **WHEN** 新增能力发布承载者持有战斗级运行态
- **THEN** 该承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程
- **AND THEN** SHALL NOT 引入锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / `switch`
- **AND THEN** `check_thread_ownership_no_lock.py`（第 3 步）零违规

### Requirement: 单位侧运行时对象 SHALL 只依赖所需窄接口

`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` 等 SHALL 继续以
`BattleUnitContext` 单字段作为能力源句柄（供 `GameUnitUtils` typed getter 按窄接口取用），
但该字段的运行时实例 SHALL 是 `BattleUnitCapabilitySource`、SHALL NOT 是 `BattleSession`。

#### Scenario: 单位侧收窄

- **WHEN** `BattleSession` 去掉 `implements BattleContextView` 后编译 `gameobject/unit/` 与效果类
- **THEN** 单位字段类型保持 `BattleUnitContext`（单字段句柄），注入源改为 `BattleUnitCapabilitySource`
- **AND THEN** 原调用点的方法行为与调用顺序 SHALL 与换源前一致
- **AND THEN** 相关源码锁测试 SHALL 以真红验证「注入源回退到 `BattleSession` 即失败」
