# map-npc-manager-facade Specification

## Purpose

在 `BattleMapNpcManager` 上提供 6 个对齐 C++ `CSSBattle` 5.9 节函数命名的门面方法（出兵、野怪刷新、野怪死亡等），内部委托给 `BattleSpawnSystem`，使调用方能按 C++ 函数名直接定位 Java 实现。

## Requirements


### Requirement: BattleMapNpcManager SHALL 提供对齐 C++ 命名的门面方法

`BattleMapNpcManager` SHALL 提供 6 个门面方法，命名对齐 C++ `CSSBattle` 5.9 节函数名，内部委托给 `BattleSpawnSystem` 的对应实现。

#### Scenario: onBornNpcFunc 委托给 processGuideBornSoldier

- **WHEN** 调用 `BattleMapNpcManager.onBornNpcFunc(long nowMillis)`（对齐 C++ `CSSBattle::OnBornNPCFunc()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.processGuideBornSoldier(long nowMillis)`

#### Scenario: doAltarBornMonster 委托给 processAltarBornSoldier

- **WHEN** 调用 `BattleMapNpcManager.doAltarBornMonster(long nowMillis)`（对齐 C++ `CSSBattle::DoAltarBornMonster()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.processAltarBornSoldier(long nowMillis)`

#### Scenario: checkWildMonsterBorn 委托给 processCommonWildMonsterBorn

- **WHEN** 调用 `BattleMapNpcManager.checkWildMonsterBorn(long nowMillis)`（对齐 C++ `CSSBattle::CheckWildMonsterBorn()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.processCommonWildMonsterBorn(long nowMillis)`

#### Scenario: doWildMonsterBorn 委托给 startCommonWildMonsterBorn

- **WHEN** 调用 `BattleMapNpcManager.doWildMonsterBorn(CommonWildMonsterSpawnPoint point)`（对齐 C++ `CSSBattle::DoWildMonsterBorn()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint point)`

#### Scenario: startBornWildMonster 委托给 spawnWildMonsterNpc

- **WHEN** 调用 `BattleMapNpcManager.startBornWildMonster(String npcName, Position bornPos, Vector3 bornDir, int npcTypeId, int belongPoint, long nextBornTimeCfgMillis)`（对齐 C++ `CSSBattle::StartBornWildMonster()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.spawnWildMonsterNpc(String npcName, Position bornPos, Vector3 bornDir, int npcTypeId, int belongPoint, long nextBornTimeCfgMillis)`

#### Scenario: doWildMonsterDead 委托给 onWildMonsterDead

- **WHEN** 调用 `BattleMapNpcManager.doWildMonsterDead(NPC npc)`（对齐 C++ `CSSBattle::DoWildMonsterDead()`）
- **THEN** 系统 SHALL 调用 `BattleSpawnSystem.onWildMonsterDead(NPC npc)`
