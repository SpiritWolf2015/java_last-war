# Spec Delta

## Purpose

锁定「断链」重构的可回归契约：装配层以具名能力承载者为能力源、聚合战斗上下文契约退场、
`BattleSession` 不再是全量能力出口，同时保证编译期 DI 图无环、战斗语义与线程模型逐字不变。

## ADDED Requirements

### Requirement: 战斗级装配 SHALL 以具名能力承载者为能力源

`BattleAssembler` 构造战斗级 service/system 时，其窄接口实参 SHALL 是具名承载者实例，
SHALL NOT 是委派回战斗根对象的万能门面实例。每个窄接口 SHALL 有且仅有一个具名承载者。

#### Scenario: 万能门面不再是能力源

- **WHEN** 装配器构造以 `BattleNotifyGateway` / `BattleConfigLookup` / `BattleMessageGateway` /
  `BattleEffectChainAccess` 等窄接口为参数的 service
- **THEN** 传入的实参 SHALL 是对应具名承载者（如 `BattleNotifyGatewayImpl`），
  SHALL NOT 是 `BattleResidualCapabilityFacade` 实例
- **AND THEN** 编译期 Dagger 图构建成功且保持 DAG，零环

#### Scenario: 底层出口先解环

- **WHEN** 存在 `X → SightSystem → BattleNotifyGatewayImpl → X` 形式的构造顺序环
- **THEN** 底层出站消费点 SHALL 收窄为不依赖任何 service 的底层出口契约承载者
- **AND THEN** 高层通知承载者可继续依赖 `SightSystem` / `BattleNotifyService`，图恢复为 DAG

### Requirement: 聚合战斗上下文契约 SHALL 退场

`BattleContextView` 与 `BattleUnitContext` 聚合契约 SHALL 被删除；`BattleSession` SHALL NOT
再 `implements BattleContextView`，SHALL 只承接 DI 对象图根、生命周期、线程边界与装配。

#### Scenario: 根对象不再声明聚合契约

- **WHEN** 检查 `BattleSession` 的类声明
- **THEN** 其 `implements` 子句 SHALL NOT 含 `BattleContextView`（或等价聚合契约）
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添 `implements BattleContextView` 即失败」

#### Scenario: 运行态无万能门面字段

- **WHEN** 全库扫描生产代码
- **THEN** SHALL NOT 存在 `BattleResidualCapabilityFacade` 类型或其 99 委托方法
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添该类即失败」

### Requirement: 断链 SHALL NOT 改变战斗行为与线程模型

断链 SHALL NOT 改变任何战斗语义、协议字段、线格式、数值、广播时机、线程门禁与 C++ 对齐结论。

#### Scenario: 等价性回归覆盖每批

- **WHEN** 任一层完成装配切换或契约删除
- **THEN** 既有等价性测试（`BattleFacadeBehaviorParityTest` 等）SHALL 全绿
- **AND THEN** 全量 `mvn test` 与 `check_all.py` 12 步 SHALL 通过
- **AND THEN** `BattleSession` 契约方法数与有效行 SHALL 逐批下降

#### Scenario: 零额外加锁

- **WHEN** 新增具名承载者持有战斗级运行态
- **THEN** 该承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程
- **AND THEN** SHALL NOT 引入锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / `switch`
- **AND THEN** `check_thread_ownership_no_lock.py`（第 3 步）零违规

### Requirement: 单位侧运行时对象 SHALL 只依赖所需窄接口

`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` 等 SHALL 持有
其实际需要的窄接口（或窄接口组合）而非聚合契约。

#### Scenario: 单位侧收窄

- **WHEN** 聚合契约被删除后编译 `gameobject/unit/` 与效果类
- **THEN** 单位与效果的字段 / 构造参数 SHALL 声明为对应窄接口
- **AND THEN** 原调用点的方法行为与调用顺序 SHALL 与收窄前一致
- **AND THEN** 相关源码锁测试 SHALL 以真红验证「回添聚合契约声明即失败」
