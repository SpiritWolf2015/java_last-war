# battle-session-real-slimming Specification

## Purpose

锁定「真正瘦身」的可回归契约：`BattleSession` 删除 209 个契约委托方法并收敛为 A1 白名单，
`GameUnit` 对象图按能力域拆分，聚合接口与万能转发类退场，门禁据 B3 实证保留在根对象白名单。

## Requirements

### Requirement: 战斗根对象 SHALL 真正瘦身

`BattleSession` SHALL 删除 209 个契约委托方法，SHALL 只承接 DI 对象图根、生命周期、线程边界、
装配 getter 与少量多态钩子；public 方法数与有效行 SHALL 显著下降（289 → 白名单集合）。
`BattleUnitCapabilitySource`（213 方法万能转发类）SHALL 被删除，SHALL NOT 以改名方式保留。
引导战特化判定 SHALL 由 `BattleGuideAccessImpl` 的构造期标志承接，SHALL NOT 以
`GuideBattleSession` 覆写入口保留。

#### Scenario: 契约方法退场

- **WHEN** 全库扫描生产代码
- **THEN** SHALL NOT 存在 `BattleUnitCapabilitySource` 类型或回根对象委托的万能转发类
- **AND THEN** `BattleSession` 上为窄接口契约而存在的薄委托壳 SHALL 全部消失
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添契约委托方法即失败」

#### Scenario: 白名单职责保留

- **WHEN** 检查 `BattleSession` 的方法集合
- **THEN** 生命周期（`start` / `startBattle` / `addPlayer` …）、线程边界、装配 getter 与
  `GuideBattleSession` 生命周期钩子 SHALL 保留，特化判定改由 `BattleGuideAccessImpl` 标志承接
- **AND THEN** `attachServices` SHALL 继续由装配器驱动，装配 getter 返回具名承载者实例

### Requirement: 单位对象图 SHALL 按能力域拆分

`GameUnit` SHALL 声明按能力域的多个 `private final` 窄接口字段，由 `BattleUnitFactory` 注入
`BattleCapabilityBundle`；`BattleUnitContext` 单字段句柄聚合接口 SHALL 被删除。
`GameUnitUtils` 的 typed getter SHALL 从对应字段取用，1410 个调用点签名逐字不变。

#### Scenario: 单位侧拆分

- **WHEN** 编译 `gameobject/unit/` 与 `gameobject/factory/` 构造链
- **THEN** `GameUnit` / `Hero` / `NPC` / `BattleNpc` SHALL NOT 再声明 `BattleUnitContext` 字段或参数
- **AND THEN** 每个窄接口字段 SHALL 由 `BattleCapabilityBundle` 在构造期注入
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添单字段聚合句柄即失败」

#### Scenario: typed getter 行为保持

- **WHEN** 调用 `GameUnitUtils.getCombatAccess(unit)` 等 12 个 typed getter
- **THEN** SHALL 返回对应能力域窄接口实例，判空语义与换源前一致
- **AND THEN** `getSession(GameUnit unit)` SHALL 随聚合接口退场

### Requirement: 能力域承载者 SHALL 职责单一且早构造解环

每个窄接口 SHALL 有且仅有一个具名承载者；新建承载者 SHALL 只实现 1 个窄接口与恰好 1 个
`InBattle*` 契约，唯一字段为 `final BattleSession session`，经装配 getter 延迟解引用真实承载者。
承载者 SHALL 在 `BattleAssembler` 构造器早期构造，编译期 DAG 零环。

#### Scenario: 装配层按窄接口注入

- **WHEN** `BattleAssembler` 构造以窄接口为参数的 service
- **THEN** 实参 SHALL 是对应具名承载者实例，SHALL NOT 是 `BattleSession` 或万能转发类
- **AND THEN** `BattleNotifyGatewayImpl` / `BattleMessageGatewayImpl` 等晚构造承载者 SHALL 经
  早构造句柄延迟解引用，图保持 DAG

#### Scenario: 零额外加锁

- **WHEN** 新增能力域承载者持有战斗级运行态
- **THEN** 该承载者 SHALL 属 in-battle 作用域、owner 为 `BattleActorRuntime` 单虚拟线程
- **AND THEN** SHALL NOT 引入锁 / 并发容器 / volatile / Atomic* / lambda / 匿名类 / `switch`

### Requirement: 线程门禁 SHALL 保留在根对象白名单职责

B3 实施实证：28 处 `guardVoid` 门禁方法与 33 处 `gateHelper.` 属于 `BattleSession` 的
A1 白名单生命周期 / 线程边界职责，不在 198 个契约委托壳的删除集合内；立项时「接受风险去掉门禁」
的裁定据实订正为保留，避免破坏 `线程归属与零额外加锁规则.md` 的线程边界收口。
能力域承载者 SHALL NOT 复制 `shouldEnqueueToBattleThread` 判定模板。battle 逻辑层保持
单虚拟线程 actor 归属。

#### Scenario: 门禁退场与回归兜底

- **WHEN** B3 删除契约委托壳并迁移 198 个调用点后
- **THEN** 保留的门禁方法 SHALL 仍在根对象，能力域承载者 SHALL NOT 复制门禁模板
- **AND THEN** 既有等价性测试与全量 `mvn test` SHALL 全绿
- **AND THEN** `python scripts/ci/check_all.py` 12 步 SHALL 通过
- **AND THEN** 协议字段 / 线格式 / 战斗数值 / C++ 对齐结论 SHALL 逐字不变
