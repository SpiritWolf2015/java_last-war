## ADDED Requirements

### Requirement: BattleProtocolUtils provides toPos for Position conversion

`BattleProtocolUtils` SHALL provide a static `toPos(Position pos)` method that converts a `Position` object to a `GSToGC.Pos` protocol message by rounding `pos.getX()` and `pos.getZ()` to the nearest integer.

#### Scenario: Convert Position with integer coordinates

- **WHEN** `toPos` is called with a `Position` at (100.0, 0, 200.0)
- **THEN** the returned `GSToGC.Pos` has `x=100`, `z=200`

#### Scenario: Convert Position with fractional coordinates (rounding)

- **WHEN** `toPos` is called with a `Position` at (100.4, 0, 200.7)
- **THEN** the returned `GSToGC.Pos` has `x=100`, `z=201` (rounded to nearest integer)

#### Scenario: Convert Position with negative coordinates

- **WHEN** `toPos` is called with a `Position` at (-50.6, 0, -30.2)
- **THEN** the returned `GSToGC.Pos` has `x=-51`, `z=-30` (rounded to nearest integer)

### Requirement: BattleProtocolUtils provides toPos for raw coordinates

`BattleProtocolUtils` SHALL provide a static `toPos(float x, float z)` method that converts raw x/z coordinates to a `GSToGC.Pos` protocol message by rounding to the nearest integer.

#### Scenario: Convert raw coordinates

- **WHEN** `toPos(150.3f, 250.7f)` is called
- **THEN** the returned `GSToGC.Pos` has `x=150`, `z=251`

### Requirement: BattleProtocolUtils provides toDir for Vector3 conversion

`BattleProtocolUtils` SHALL provide a static `toDir(Vector3 dir)` method that converts a `Vector3` direction vector to a `GSToGC.Dir` protocol message. The angle SHALL be computed using `BattleMath.calcAngleRadTimes10000(dir)`, which aligns with C++ `CSSBattle::SetDir` (`atan2f(z,x) * 10000`).

#### Scenario: Convert direction vector pointing along X axis

- **WHEN** `toDir` is called with `Vector3(1, 0, 0)` (pointing along X axis)
- **THEN** the returned `GSToGC.Dir` has `angle=0` (`atan2(0,1) * 10000 = 0`)

#### Scenario: Convert direction vector pointing along Z axis

- **WHEN** `toDir` is called with `Vector3(0, 0, 1)` (pointing along Z axis)
- **THEN** the returned `GSToGC.Dir` has `angle=15708` (`atan2(1,0) * 10000 ≈ π/2 * 10000 = 15708`)

#### Scenario: Convert null direction vector

- **WHEN** `toDir` is called with `null`
- **THEN** the returned `GSToGC.Dir` has `angle=0` (matching `BattleMath.calcAngleRadTimes10000(null)` behavior)

### Requirement: BattleProtocolUtils provides toDir for direction components

`BattleProtocolUtils` SHALL provide a static `toDir(float dx, float dz)` method that converts raw direction components to a `GSToGC.Dir` protocol message. The angle SHALL be computed as `atan2(dz, dx) * 10000` (aligned with C++ `SetDir`).

#### Scenario: Convert raw direction components along X axis

- **WHEN** `toDir(1.0f, 0.0f)` is called
- **THEN** the returned `GSToGC.Dir` has `angle=0`

#### Scenario: Convert raw direction components along Z axis

- **WHEN** `toDir(0.0f, 1.0f)` is called
- **THEN** the returned `GSToGC.Dir` has `angle=15708`

### Requirement: BattleProtocolUtils methods are static and stateless

All methods in `BattleProtocolUtils` SHALL be `static` and SHALL NOT modify or rely on shared mutable state.

#### Scenario: Concurrent calls to toPos

- **WHEN** multiple threads call `toPos` concurrently
- **THEN** each call returns correct result without interference

#### Scenario: Concurrent calls to toDir

- **WHEN** multiple threads call `toDir` concurrently
- **THEN** each call returns correct result without interference

### Requirement: BattleProtocolUtils javadoc documents C++ SetDir alignment

The `BattleProtocolUtils` class SHALL include Javadoc explaining the C++ `SetPos`/`SetDir` alignment, specifically noting that `toDir` uses `atan2(z, x) * 10000` to exactly match C++ `CSSBattle::SetDir`.

#### Scenario: Javadoc mentions C++ SetDir formula

- **WHEN** a developer reads the `BattleProtocolUtils` Javadoc
- **THEN** they can find the `atan2(z, x) * 10000` formula and its C++ `CSSBattle::SetDir` alignment note
