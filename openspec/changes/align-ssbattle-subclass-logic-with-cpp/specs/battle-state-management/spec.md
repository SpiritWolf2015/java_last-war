## ADDED Requirements

### Requirement: Specialized runtime preserves BattleState contract

The system SHALL preserve the existing `BattleState` enum and state transition contract when introducing battle runtime specialization.

#### Scenario: Guide specialization uses common BattleState values
- **WHEN** a guide-specialized battle runtime is created
- **THEN** it MUST use the same `BattleState` values as normal battles
- **AND** it MUST NOT introduce guide-only battle state enum values

#### Scenario: Specialized timeout keeps state contract
- **WHEN** guide-specific timeout logic differs from normal battle timeout logic
- **THEN** the system MUST implement the difference as specialized behavior inside the existing state lifecycle
- **AND** state names and numeric values MUST remain aligned with C++ `ESSBattleState`

#### Scenario: Specialized finish keeps FINISHED semantics
- **WHEN** a guide-specialized battle finishes
- **THEN** it MUST enter `BattleState.FINISHED`
- **AND** guide-specific cleanup or notifications MUST be implemented as finish hooks rather than new terminal states
