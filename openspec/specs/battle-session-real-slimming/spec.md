# battle-session-real-slimming Specification

## Purpose

锁定「真正瘦身」的可回归契约：`BattleSession` 删除 209 个契约委托方法并收敛为 A1 白名单，
`GameUnit` 对象图按能力域拆分，聚合接口与万能转发类退场，门禁据 B3 实证保留在根对象白名单。

## Requirements

### Requirement: 战斗根对象 SHALL 真正瘦身

`BattleSession` SHALL 删除 209 个契约委托方法与 28 个命令入口 facade，SHALL 只承接
DI 对象图根、生命周期、线程边界、装配 getter 与少量多态钩子；public 方法数与有效行
SHALL 显著下降。`BattleUnitCapabilitySource`（213 方法万能转发类）SHALL 被删除，
SHALL NOT 以改名方式保留。引导战特化判定 SHALL 由 `BattleGuideAccessImpl` 的构造期标志承接。

#### Scenario: 契约方法退场

- **WHEN** 全库扫描生产代码
- **THEN** SHALL NOT 存在 `BattleUnitCapabilitySource` 类型或回根对象委托的万能转发类
- **AND THEN** `BattleSession` 上为窄接口契约而存在的薄委托壳 SHALL 全部消失
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添契约委托方法即失败」

#### Scenario: 白名单职责保留

- **WHEN** 检查 `BattleSession` 的方法集合
- **THEN** 生命周期（`start` / `startBattle` / `addPlayer` …）、线程边界、装配 getter 与
  `GuideBattleSession` 生命周期钩子 SHALL 保留；28 个命令入口已迁出到
  `BattleCommandAccessImpl`，特化判定由 `BattleGuideAccessImpl` 标志承接
- **AND THEN** 根对象字段 SHALL 由 `@BattleScope` 图的 `BattleGraphInitializer` 经 4 参构造器注入，
  `attachServices` 与手写装配器 SHALL 退场，装配 getter 返回具名承载者实例

### Requirement: 单位对象图 SHALL 按能力域拆分

`GameUnit` SHALL NOT 声明任何能力域窄接口字段；能力取用 SHALL 经 `GameUnitUtils` 静态入口委托本场 `BattleCapabilityBundle` 聚合句柄，或经 battle 级 `UnitCapabilityProvider` 取得每单位独立运行态。`BattleUnitContext` 单字段句柄聚合接口 SHALL 保持删除状态。standalone 单位回退语义与换源前一致。

#### Scenario: 单位侧拆分

- **WHEN** 编译 `gameobject/unit/` 与 `gameobject/factory/` 构造链
- **THEN** `GameUnit` / `Hero` / `NPC` / `BattleNpc` SHALL NOT 声明 `BattleUnitContext` 字段或参数，SHALL NOT 声明能力域窄接口字段
- **AND THEN** 每单位独立运行态 SHALL 由 `@BattleScope` 图在构造期注入 service 层提供者，SHALL NOT 回添到单位字段
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添单字段聚合句柄或能力域窄接口字段即失败」

#### Scenario: typed getter 行为保持

- **WHEN** 调用能力取用入口取得各能力域窄接口
- **THEN** SHALL 返回本场战斗对应的能力域实例，判空与 standalone 回退语义与换源前一致
- **AND THEN** `getSession(GameUnit unit)` SHALL 随聚合接口退场

### Requirement: 能力域承载者 SHALL 职责单一且早构造解环

每个窄接口 SHALL 有且仅有一个具名承载者；新建承载者 SHALL 只实现 1 个窄接口与恰好 1 个
`InBattle*` 契约，由 `@Inject` 构造器构造、运行期经 `bindDependencies` 注入真实 service，
SHALL NOT 持有 `BattleSession` 根对象。
承载者 SHALL 由 `@BattleScope` 编译期图按构造顺序早期构造，编译期 DAG 零环。

#### Scenario: 装配层按窄接口注入

- **WHEN** `@BattleScope` 图构造以窄接口为参数的 service
- **THEN** 实参 SHALL 是对应具名承载者实例，SHALL NOT 是 `BattleSession` 或万能转发类
- **AND THEN** `BattleNotifyGatewayImpl` / `BattleMessageGatewayImpl` 等晚构造承载者 SHALL 经
  `BattleGraphInitializer.initialize` 的 bind 延迟解引用，图保持 DAG

#### Scenario: 零额外加锁

- **WHEN** 新增能力域承载者持有战斗级运行态
- **THEN** 该承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程
- **AND THEN** SHALL NOT 引入锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / `switch`
