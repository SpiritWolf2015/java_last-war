# heartbeat-architecture-alignment Specification

## Purpose

对齐 C++ `CSSGameUnit::OnHeartBeat()` 的心跳架构：统一 `GameUnit` / `NPC` / `Hero` 的心跳方法命名与职责，删除冗余的 `NPC.processAI()` 抽象方法，把 AI 心跳收敛到 `NPC.onHeartBeat() → AIController.heartBeat()` 调用链。

## Requirements


### Requirement: GameUnit.processHeartbeat SHALL be renamed to onHeartBeat

`GameUnit.processHeartbeat(long currentTime, long deltaTime)` SHALL be **renamed** to `onHeartBeat(long currentTime, long deltaTime)` to align with C++ `CSSGameUnit::OnHeartBeat()`.

All callers of `processHeartbeat()` SHALL be updated to call `onHeartBeat()` instead.

#### Scenario: GameUnit.onHeartBeat is the main heartbeat method
- **WHEN** `gameUnit.onHeartBeat(currentTime, deltaTime)` is called
- **THEN** the unit's heartbeat logic (recovery, movement, death check, etc.) SHALL be executed

#### Scenario: All callers updated to onHeartBeat
- **WHEN** code previously called `gameUnit.processHeartbeat(currentTime, deltaTime)`
- **THEN** it SHALL be updated to call `gameUnit.onHeartBeat(currentTime, deltaTime)` instead

### Requirement: NPC SHALL override onHeartBeat and call AIController

`NPC` SHALL override `onHeartBeat(long currentTime, long deltaTime)` method. The implementation SHALL:
1. Check if the NPC is alive
2. Call `super.processHeartbeat(currentTime, deltaTime)` for common logic (recovery, movement, etc.)
3. If `aiController` is not null, call `aiController.heartBeat(currentTime, tickSpan)` (aligning with C++ `m_pAI->HeartBeat()`)

#### Scenario: NPC.onHeartBeat calls AIController
- **WHEN** `npc.onHeartBeat(currentTime, deltaTime)` is called and `npc.aiController` is not null
- **THEN** `npc.aiController.heartBeat(currentTime, tickSpan)` SHALL be invoked

#### Scenario: NPC.onHeartBeat skips AI when aiController is null
- **WHEN** `npc.onHeartBeat(currentTime, deltaTime)` is called and `npc.aiController` is null
- **THEN** `aiController.heartBeat()` SHALL NOT be invoked

### Requirement: NPC SHALL NOT have processAI abstract method

`NPC` SHALL NOT declare `protected abstract void processAI(long currentTime, long deltaTime)`. This method SHALL be removed from `NPC` and all its implementations.

#### Scenario: NPC subclasses do not implement processAI
- **WHEN** a new `NPC` subclass is created (e.g., in `BattleMapNpcManager`, `BattleSpawnSystem`, `SkillEffectFactory`)
- **THEN** the subclass SHALL NOT need to implement `processAI()` method

### Requirement: Hero.processHeartbeat SHALL NOT call AI logic

`Hero` class SHALL override `processHeartbeat(long currentTime, long deltaTime)` method. The implementation SHALL:
1. Check if the hero is alive and not offline
2. Call `super.processHeartbeat(currentTime, deltaTime)` for common logic
3. SHALL NOT call `aiController.heartBeat()` (since heroes are player-controlled and do not need AI)

#### Scenario: Hero.processHeartbeat does not call AI
- **WHEN** `hero.processHeartbeat(currentTime, deltaTime)` is called
- **THEN** `aiController.heartBeat()` SHALL NOT be invoked (even if `aiController` is not null)

### Requirement: GameUnit.processHeartbeat SHALL NOT call AI logic

`GameUnit.processHeartbeat(long currentTime, long deltaTime)` SHALL NOT call `aiController.heartBeat()`. AI logic SHALL be called only in `NPC.onHeartBeat()`.

#### Scenario: GameUnit.processHeartbeat does not call AI
- **WHEN** `gameUnit.processHeartbeat(currentTime, deltaTime)` is called (directly or via `super.processHeartbeat()`)
- **THEN** `aiController.heartBeat()` SHALL NOT be invoked

### Requirement: Unit tests SHALL verify onHeartBeat behavior

Unit tests SHALL be added to verify:
1. `NPC.onHeartBeat()` correctly calls `AIController.heartBeat()`
2. `Hero.processHeartbeat()` does not call `AIController.heartBeat()`
3. Removing `processAI()` does not break existing functionality

#### Scenario: Unit test verifies NPC.onHeartBeat calls AIController
- **WHEN** unit test calls `npc.onHeartBeat(currentTime, deltaTime)` with a mock `AIController`
- **THEN** the mock `AIController.heartBeat()` SHALL be verified to have been called exactly once
