# Spec Delta

## MODIFIED Requirements

### Requirement: 游戏单位 SHALL 在构造时持有所属 BattleSession

`GameUnit` SHALL 在构造时接收且只保存**一个** `BattleCapabilityBundle` 聚合句柄 `battleSession`（对齐 C++ `CSSGameObject::m_pcBattle`），SHALL NOT 再以能力域窄接口字段重复持有同一实例，SHALL NOT 提供可变的 session setter。每单位独立的能力域运行态（FORCE 位移持有者、BUFF 管理器、NPC AI 句柄）SHALL 由 battle 级 service 提供者按 objGuid 持有。单位所属战斗在整个生命周期内 SHALL NOT 变更。

#### Scenario: 新建 NPC 在注册前即可拿到所属战斗

- **WHEN** 在 `BattleSpawnSystem` 中创建 NPC、尚未调用 `registerUnit`
- **THEN** 经聚合句柄解析的能力域实例 SHALL 返回创建它的那场战斗的 bundle
- **AND** SHALL NOT 返回 null，SHALL NOT 依赖能力域窄接口字段

#### Scenario: 英雄运行时与单位属于同一场战斗

- **WHEN** 一场战斗内创建了 `Hero` 与若干 `NPC`
- **THEN** 所有单位的 `battleSession` SHALL 指向同一个 `BattleCapabilityBundle` 实例

### Requirement: 系统 SHALL NOT 以全局反查表解析单位所属战斗

`UnitRegistry` SHALL NOT 持有静态（进程级）的 objGuid → `BattleSession` 映射，SHALL NOT 提供 `getSessionByUnitId(...) / getSessionByUnit(...)` 之类的静态反查入口；`BattleSession` SHALL NOT 暴露同义的静态转发方法。需要「单位 → 战斗」时，调用方 SHALL 使用单位构造期注入的聚合句柄或本场战斗对象图内的 service 层提供者，SHALL NOT 新建跨战斗反查结构。

#### Scenario: 反查方法已移除后编译期无残留调用

- **WHEN** 全仓库编译
- **THEN** `src/main` 中 SHALL NOT 存在对 `getSessionByUnitId` 的调用
- **AND** `UnitRegistry` 中 SHALL NOT 存在静态 session 映射字段

#### Scenario: 伤害结算在战斗线程内取到正确战斗

- **WHEN** 以 `attacker` / `target` 两个单位结算伤害
- **THEN** 所使用的能力域 SHALL 来自本场战斗的聚合句柄或 service 层提供者
- **AND** SHALL 与该单位被注册的战斗为同一场实例
