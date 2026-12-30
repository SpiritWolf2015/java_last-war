# Spec Delta

## ADDED Requirements

### Requirement: 单位能力域静态兜底 SHALL 经夹具先行迁移后收口

`QuerySupport.unitQuery()` SHALL 作为测试夹具唯一创建入口并绑定 `BattleUnitAccessFallbackService`；`GameUnitQueryService` SHALL 提供后置 `bindAccessFallback(...)`，由 `BattleGraphInitializer` 在构造期绑定图内回退服务。3 个静态能力域入口的 6 个 `new` 兜底 SHALL 在夹具迁移完成后再收口，SHALL NOT 在夹具未就绪时先删兜底，SHALL NOT 靠造平行无契约能力域实现或扩 `RUNTIME_OWNER_CREATIONS` 绕过。

#### Scenario: S37 夹具迁移 SHALL 可回归

- **WHEN** 让测试重新直接 `new GameUnitQueryService()` 而不绑定回退服务，或在夹具未就绪时提前删除静态兜底 `new`
- **THEN** 第 18 步 SHALL 报 `STALE` 或全库测试 SHALL 报无 session 能力域 NPE，夹具迁移与后置 bind 恢复后 GREEN
