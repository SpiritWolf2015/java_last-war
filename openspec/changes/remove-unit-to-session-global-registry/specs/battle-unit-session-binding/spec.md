# battle-unit-session-binding Specification

## Purpose

约定战斗内游戏单位（`GameUnit` 及其子类）如何持有所属 `BattleSession`，对齐 C++
`CSSGameObject` 构造注入 `CSSBattle* m_pcBattle` 并提供 `GetCurBattle()`
（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.h:46/59/86`，只读参考）；
同时禁止以进程级全局反查表替代该绑定。

## ADDED Requirements

### Requirement: 游戏单位 SHALL 在构造时持有所属 BattleSession

`GameUnit` SHALL 在构造时接收 `BattleSession`，并在实例上保存该引用；SHALL 提供
`getSession()` 返回构造时注入的实例，SHALL NOT 提供可变的 session setter。
子类（`NPC` / `Hero`）的构造函数 SHALL 透传该参数。
单位所属战斗在整个生命周期内 SHALL NOT 变更；单位离开战斗后该引用可保持不再使用。

#### Scenario: 新建 NPC 在注册前即可拿到所属战斗

- **WHEN** 在 `BattleSpawnSystem` 中 `new NPC(...)` 完成、尚未调用 `registerUnit`
- **THEN** `npc.getSession()` SHALL 返回创建它的 `BattleSession`
- **AND** SHALL NOT 返回 null

#### Scenario: 英雄运行时与单位属于同一场战斗

- **WHEN** 一场战斗内创建了 `Hero` 与若干 `NPC`
- **THEN** 所有单位的 `getSession()` SHALL 返回同一个 `BattleSession` 实例

### Requirement: 系统 SHALL NOT 以全局反查表解析单位所属战斗

`UnitRegistry` SHALL NOT 持有静态（进程级）的 objGuid → `BattleSession` 映射，
SHALL NOT 提供 `getSessionByUnitId(...) / getSessionByUnit(...)` 之类的静态反查入口；
`BattleSession` SHALL NOT 暴露同义的静态转发方法。
需要「单位 → 战斗」时，调用方 SHALL 使用 `unit.getSession()`。

#### Scenario: 反查方法已移除后编译期无残留调用

- **WHEN** 全仓库编译
- **THEN** `src/main` 中 SHALL NOT 存在对 `getSessionByUnitId` 的调用
- **AND** `UnitRegistry` 中 SHALL NOT 存在静态 session 映射字段

#### Scenario: 伤害结算在战斗线程内取到正确战斗

- **WHEN** `DamageCalculator` 以 `attacker` / `target` 两个单位结算伤害
- **THEN** 所使用的 session SHALL 来自 `unit.getSession()`
- **AND** SHALL 与该单位被注册的 `BattleSession` 为同一实例

### Requirement: 单位注册与注销 SHALL 只维护战斗内索引

`UnitRegistry` 的注册 / 注销 SHALL 只操作本 session 内的 `units`、
`unitSkillManagers`、`unitStatusEffectManagers`，SHALL NOT 写入任何跨战斗或进程级索引。

#### Scenario: 战斗结束后不残留跨战斗状态

- **WHEN** 一场战斗结束并清理其 `UnitRegistry`
- **THEN** 进程中 SHALL NOT 残留任何以 objGuid 为 key 的全局映射项
- **AND** 新建另一场战斗 SHALL NOT 受到前一场战斗注册记录的影响
