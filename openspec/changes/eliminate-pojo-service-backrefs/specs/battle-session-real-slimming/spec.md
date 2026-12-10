# Spec Delta

## MODIFIED Requirements

### Requirement: 单位对象图 SHALL 按能力域拆分

能力域实例 SHALL 由 battle 级的 service 层提供者持有，`GameUnit` SHALL NOT 声明任何能力域窄接口字段或战斗上下文聚合字段；`BattleUnitContext` 单字段句柄聚合接口 SHALL 保持删除状态。单位侧能力取用 SHALL 经 service 提供者完成，standalone 单位回退语义与换源前一致。

#### Scenario: 单位侧拆分

- **WHEN** 编译 `gameobject/unit/` 与 `gameobject/factory/` 构造链
- **THEN** `GameUnit` / `Hero` / `NPC` / `BattleNpc` SHALL NOT 声明 `BattleUnitContext` 字段或参数，SHALL NOT 声明能力域窄接口字段或 `BattleCapabilityBundle` 类型参数
- **AND THEN** 能力域实例 SHALL 由 `BattleAssembler` 在装配期注入 service 层提供者，SHALL NOT 在单位构造期注入
- **AND THEN** 源码锁测试 SHALL 以真红验证「回添单字段聚合句柄或能力域窄接口字段即失败」

#### Scenario: typed getter 行为保持

- **WHEN** 调用能力取用入口取得各能力域窄接口
- **THEN** SHALL 返回本场战斗对应的能力域实例，判空与 standalone 回退语义与换源前一致
- **AND THEN** `getSession(GameUnit unit)` SHALL 随聚合接口退场
