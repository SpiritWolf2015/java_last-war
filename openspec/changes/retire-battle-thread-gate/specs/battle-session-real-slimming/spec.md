## MODIFIED Requirements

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
- **AND THEN** `attachServices` SHALL 继续由装配器驱动，装配 getter 返回具名承载者实例

## REMOVED Requirements

### Requirement: 线程门禁 SHALL 保留在根对象白名单职责
