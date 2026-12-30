# Spec Delta

## ADDED Requirements

### Requirement: 44 处能力域静态调用点 SHALL 有合规实例可达路径

`GameUnitQueryService` 的 3 个能力域入口 SHALL 改实例方法委托 `BattleUnitAccessFallbackService`，6 个 `new` 兜底 SHALL 退场。44 处静态形式调用点 SHALL 按宿主契约分层建立可达路径：`InBattleDao` 的 `GoodsSlotTable` SHALL 只以方法参数接收能力域窄接口，SHALL NOT 以字段或构造参数持有 `InBattleService` 或隐性上层窄接口；`ProcessService` 三宿主 SHALL 经同族静态路由与同族字段 / 后置 bind 取 fallback，SHALL NOT 注入跨族 InBattle 类型；无契约运行期值对象 SHALL 沿 `BattleEffectFactory` 的 `accessFallback` 逐级下传。新路径 SHALL NOT 新增第 14 步跨族引用计数、SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`、SHALL NOT 靠造平行无契约能力域实现绕过。

#### Scenario: S38 实例可达路径 SHALL 可回归

- **WHEN** 恢复 6 个静态兜底 `new` 中任一处，或把 `GoodsSlotTable` 的窄接口参数改回 dao 字段、`ProcessService` 改回跨族字段注入
- **THEN** 第 18 步 SHALL 报 `UNDECLARED_DI_NEW` / `STALE`，或第 11 步报 `J5`、第 14 步报 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`、`BattleLayerContractTest.daoDoesNotDependOnUpperLayers` FAIL，合规可达路径恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
