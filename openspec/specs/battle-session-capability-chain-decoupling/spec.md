# battle-session-capability-chain-decoupling Specification

## Purpose
锁定「声明层断链」重构的可回归契约：装配层以单一能力发布承载者为注入源、冗余聚合层退场、
`BattleSession` 不再是能力接口的实现者，同时保证编译期 DI 图无环、战斗语义与线程模型逐字不变。
本 capability 同时锁定交付边界：`BattleSession` 的方法体瘦身在行为等价约束下不可达，
方法数不减是合法终态（见 design v3 D6）。

## Requirements

### Requirement: 战斗级装配 SHALL 以独立能力发布承载者为能力源

`@BattleScope` 编译期图构造战斗级 service/system 时（`@Inject` 构造器 / `@Provides @BattleScope`），
其窄接口实参 SHALL 是按能力域拆分的具名承载者实例（早构造、只实现单一窄接口），
SHALL NOT 是委派回战斗根对象的万能转发类或 `BattleSession` 本身。A 引入的 `BattleUnitCapabilitySource`（213 方法委托回根对象）SHALL 被删除，其职责 SHALL
由 5 个 GAP 承载者 + `BattleNotifyGatewayHandle` + `BattleMessageGatewayHandle` 分担。

#### Scenario: 万能门面不再是能力源

- **WHEN** `@BattleScope` 图构造以 `BattleNotifyGateway` / `BattleConfigLookup` / `BattleMessageGateway` /
  `BattleEffectChainAccess` 等窄接口为参数的 service
- **THEN** 传入的实参 SHALL 是对应具名承载者实例，SHALL NOT 是 `BattleResidualCapabilityFacade`、
  `BattleUnitCapabilitySource` 或 `BattleSession` 实例
- **AND THEN** 编译期 Dagger 图构建成功且保持 DAG，零环

#### Scenario: 能力发布者早构造解环

- **WHEN** 存在 `X → SightSystem → BattleNotifyGatewayImpl → X` 形式的构造顺序环
- **THEN** SHALL 引入早构造、按能力域单一职责的承载者，运行期经
  `BattleGraphInitializer.initialize` 的 bind 延迟解引用晚构造承载者
- **AND THEN** 高层通知承载者可继续依赖 `SightSystem` / `BattleNotifyService`，图恢复为 DAG

### Requirement: 聚合战斗上下文契约 SHALL 退场

冗余聚合层 `BattleContextView`（A 已删）与 `BattleUnitContext`（本 change 删）SHALL 全部退场；
`BattleSession` SHALL NOT 再 `implements` 任何能力接口，SHALL 只承接 DI 对象图根、生命周期、
线程边界与装配。单位侧 SHALL 改由 `BattleCapabilityBundle` 按能力域注入多个窄接口字段，
SHALL NOT 再依赖单字段聚合句柄。`BattleSession` 的 209 个契约委托方法 SHALL 被删除。

#### Scenario: 根对象不再声明聚合契约

- **WHEN** 检查 `BattleSession` 的类声明与方法集合
- **THEN** 其 `implements` 子句 SHALL 为空，契约委托方法 SHALL 全部消失
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添 `implements BattleUnitContext` 或契约委托壳即失败」

#### Scenario: 运行态无万能门面字段

- **WHEN** 全库扫描生产代码
- **THEN** SHALL NOT 存在 `BattleResidualCapabilityFacade` / `BattleUnitCapabilitySource` /
  `BattleUnitContext` 类型或其委托方法
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添任一即失败」

### Requirement: 断链 SHALL NOT 改变战斗行为与线程模型

协议字段、线格式、战斗数值、广播目标与 C++ 对齐结论 SHALL 逐字不变；battle 逻辑层 SHALL 保持
单虚拟线程 actor 归属。按用户 2026-12-04 裁定，28 处 `gateHelper` 门禁与 `GuideBattleSession`
多态边界 SHALL 按「接受行为等价性风险」处理，允许可观测差异由全量回归兜底；A 的
「方法数不减为合法终态 / 方法体瘦身不在范围内」边界 SHALL 被本 change 推翻。

#### Scenario: 等价性回归覆盖每批

- **WHEN** 任一批次完成承载者换源、对象图拆分或契约删除
- **THEN** 既有等价性测试（`BattleFacadeBehaviorParityTest` 等）与全量 `mvn test` SHALL 全绿
- **AND THEN** 全量 `python scripts/ci/check_all.py` 12 步 SHALL 通过
- **AND THEN** `BattleSession` 的 public 方法数 SHALL 显著下降，SHALL NOT 再出现契约委托壳

#### Scenario: 零额外加锁

- **WHEN** 新增具名承载者持有战斗级运行态
- **THEN** 该承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程
- **AND THEN** SHALL NOT 引入锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / `switch`
- **AND THEN** `check_thread_ownership_no_lock.py`（第 3 步）零违规

### Requirement: 单位侧运行时对象 SHALL 只依赖所需窄接口

`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` SHALL 改持按能力域的多个
`private final` 窄接口字段，由 `BattleUnitFactory` 注入 `BattleCapabilityBundle`；SHALL NOT 再
声明 `BattleUnitContext` 单字段句柄。`GameUnitUtils` typed getter SHALL 从对应字段取用。

#### Scenario: 单位侧收窄

- **WHEN** 编译 `gameobject/unit/` 与效果类
- **THEN** 单位字段类型 SHALL 为各能力域窄接口，注入源为 `BattleCapabilityBundle` 中的具名承载者
- **AND THEN** 原调用点的方法行为与调用顺序 SHALL 与换源前一致
- **AND THEN** 相关源码锁测试 SHALL 以真红验证「注入源回退到单字段聚合句柄或 `BattleSession` 即失败」
