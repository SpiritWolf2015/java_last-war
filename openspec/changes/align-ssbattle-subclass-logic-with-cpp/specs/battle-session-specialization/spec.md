## ADDED Requirements

### Requirement: Runtime creation by battle specialization

The system SHALL create battle runtime instances according to C++ `CSSBattle` subclass semantics.

#### Scenario: Create normal battle runtime
- **WHEN** a battle is created with type `FREE`, `ROOM`, or `MATCH`
- **THEN** the system MUST create a normal battle runtime using the standard `BattleSession` behavior
- **AND** guide-only specialization MUST NOT be enabled

#### Scenario: Create guide battle runtime
- **WHEN** a battle is created with type `GUIDE1`
- **THEN** the system MUST create or configure a guide-specialized battle runtime equivalent to C++ `CSSGuideBattle`
- **AND** the runtime MUST expose guide-specific behavior through a clear specialization boundary

#### Scenario: Preserve session abstraction
- **WHEN** other services register, route, or query the created battle runtime
- **THEN** they MUST continue to interact through the `BattleSession` abstraction
- **AND** they MUST NOT depend on concrete guide runtime implementation details

### Requirement: Guide step message gating

The system SHALL gate guide step messages to guide-specialized battles only.

#### Scenario: Accept guide step in guide battle
- **WHEN** a guide step completion message is received for a `GUIDE1` battle with guide specialization enabled
- **THEN** the system MUST route the message to the guide-specific handler
- **AND** the handler MUST apply guide step side effects such as hero/NPC/soldier spawning and guide event state changes

#### Scenario: Reject guide step in normal battle
- **WHEN** a guide step completion message is received for a non-guide battle
- **THEN** the system MUST reject the message
- **AND** it MUST NOT mutate guide-only runtime state

#### Scenario: Reject guide step without guide runtime capability
- **WHEN** a guide step completion message is received but the current session does not support guide specialization
- **THEN** the system MUST reject the message
- **AND** it MUST log enough diagnostic information to identify battle id, user/hero, and battle type

### Requirement: Guide-only behavior isolation

The system SHALL keep C++ `CSSGuideBattle`-specific behavior isolated from normal battles.

#### Scenario: Guide hurt rule is enabled only for guide runtime
- **WHEN** a guide-specialized battle runtime is created
- **THEN** the system MUST enable guide-specific hurt rules equivalent to `CSSGuideBattle::CheckObjCanBeHurt`

#### Scenario: Normal battle uses default hurt rule
- **WHEN** a normal battle runtime is created
- **THEN** guide-specific hurt rule state MUST remain disabled unless explicitly enabled by a guide specialization path

#### Scenario: Guide spawning is isolated
- **WHEN** guide step logic triggers guide hero, NPC, soldier, or altar monster spawning
- **THEN** those effects MUST be executed only inside guide-specialized runtime state
- **AND** they MUST NOT affect normal battle sessions

### Requirement: Guide specialization lifecycle hooks

The system SHALL provide lifecycle hooks for guide-specialized behavior without changing the public battle state model.

#### Scenario: Guide heartbeat hook
- **WHEN** a guide-specialized battle ticks
- **THEN** it MUST run guide-specific heartbeat work needed for C++ `CSSGuideBattle` semantics
- **AND** it MUST preserve the common battle tick ordering required by normal `BattleSession`

#### Scenario: Guide timeout hook
- **WHEN** timeout checks run for a guide-specialized battle
- **THEN** the system MUST apply guide-specific timeout behavior where it differs from normal battle behavior
- **AND** it MUST preserve the common `BattleState` values

#### Scenario: Guide finish hook
- **WHEN** a guide-specialized battle finishes
- **THEN** the system MUST run guide-specific finish cleanup and notifications
- **AND** it MUST not require a guide-only battle state enum
