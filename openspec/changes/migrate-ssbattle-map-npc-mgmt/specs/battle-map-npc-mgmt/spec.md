## ADDED Requirements

### Requirement: BattleMapNpcManager provides loadMapData for map loading

`BattleMapNpcManager` SHALL provide a `loadMapData(int mapId)` method that loads map configuration and blocking data, aligning with C++ `CSSBattle::LoadMapData()`.

#### Scenario: Load valid map data

- **WHEN** `loadMapData(1001)` is called with a valid map ID
- **THEN** the map configuration (`SMapCfg`) is loaded, and static blocking data is added to the navigation/blocking system

#### Scenario: Load invalid map data

- **WHEN** `loadMapData(-1)` is called with an invalid map ID
- **THEN** an exception is thrown or an error is logged, and the battle fails to initialize

### Requirement: BattleMapNpcManager provides loadMapConfigNpc for static NPC loading

`BattleMapNpcManager` SHALL provide a `loadMapConfigNpc()` method that loads static NPCs (base, turret, altar) from map configuration, aligning with C++ `CSSBattle::LoadMapConfigNpc()`.

#### Scenario: Load static NPCs from map config

- **WHEN** `loadMapConfigNpc()` is called after map data is loaded
- **THEN** all static NPCs defined in `SMapObjCfg` are created and added to the battle

### Requirement: BattleMapNpcManager provides doNpcBuildDead for building NPC death

`BattleMapNpcManager` SHALL provide a `doNpcBuildDead(NPC npc, GameUnit killer)` method that handles building NPC death, aligning with C++ `CSSBattle::DoNPCBuildDead()`.

#### Scenario: Altar soldier dies

- **WHEN** `doNpcBuildDead(altarSoldier, killer)` is called and the NPC is an altar soldier
- **THEN** the altar's spawn count is updated (联动 `BattleSpawnSystem`)

#### Scenario: Altar itself dies

- **WHEN** `doNpcBuildDead(altar, killer)` is called and the NPC is an altar
- **THEN** the altar info is cleaned up, super soldier tips are triggered, and spawn logic is updated

### Requirement: BattleMapNpcManager provides setWildNpcGroupCurEnemy for wild monster enemy setting

`BattleMapNpcManager` SHALL provide a `setWildNpcGroupCurEnemy(GameUnit master, GameUnit reasonGo)` method that sets the current enemy for wild monster groups, aligning with C++ `CSSBattle::SetWildNPCGroupCurEnemy()`.

#### Scenario: Set wild monster group enemy

- **WHEN** `setWildNpcGroupCurEnemy(master, reasonGo)` is called
- **THEN** the wild monster group's current enemy is set (for AI hate)

### Requirement: BattleMapNpcManager provides initBattleParamCfg for battle parameter initialization

`BattleMapNpcManager` SHALL provide an `initBattleParamCfg()` method that initializes battle parameter configuration (wild monster respawn delay, spawn interval, etc.), aligning with C++ `CSSBattle::InitBattleParamCfg()`.

#### Scenario: Initialize battle parameters

- **WHEN** `initBattleParamCfg()` is called during battle initialization
- **THEN** battle parameters (wild monster respawn delay, spawn interval, etc.) are initialized from configuration

### Requirement: BattleMapNpcManager is integrated into BattleSession

`BattleMapNpcManager` SHALL be integrated into `BattleSession` for battle initialization and NPC death handling, aligning with C++ `CSSBattle` calling these functions.

#### Scenario: Battle initialization calls manager methods

- **WHEN** `BattleSession` initializes the battle
- **THEN** `battleMapNpcManager.loadMapData(mapId)`, `battleMapNpcManager.loadMapConfigNpc()`, and `battleMapNpcManager.initBattleParamCfg()` are called

#### Scenario: NPC death calls manager method

- **WHEN** an NPC dies and it is a building or altar
- **THEN** `battleMapNpcManager.doNpcBuildDead(npc, killer)` is called

## Notes

- The following C++ 5.9 functions are already implemented in Java `BattleSpawnSystem`:
  - `OnBornNPCFunc()` → `BattleSpawnSystem.processGuideBornSoldier()`
  - `DoAltarBornMonster()` → `BattleSpawnSystem.processAltarBornSoldier()`
  - `CheckWildMonsterBorn()` → `BattleSpawnSystem.processCommonWildMonsterBorn()`
  - `DoWildMonsterBorn()` → `BattleSpawnSystem.startCommonWildMonsterBorn()`
  - `StartBornWildMonster()` → `BattleSpawnSystem.spawnWildMonsterNpc()`
  - `DoWildMonsterDead()` → `BattleSpawnSystem.onWildMonsterDead()`
- This spec only covers the remaining 5 functions that are not yet implemented in Java.
