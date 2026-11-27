# battle-solder-wave Specification

## Purpose

定义战斗兵线小兵刷新的契约：战斗 SHALL 按兵线配置周期性出生小兵（首兵延迟、轮间隔、按轮次出工程车），且兵线小兵 SHALL 沿配置路径巡线。

## Requirements

### Requirement: 战斗 SHALL 按兵线配置周期性地出生小兵

SHALL 实现 C++ `OnBornNPCFunc`（`SSBattle_Func.cpp:74-173`）的等价逻辑：按 `SS_MapBaseConfig.xml` 的兵线配置
（`BatmanTotal` / `BatchBatmanInterval` / `SingleBatmanInterval` / `BatmanID` / `SiegeVehicles` / `SuperBatmanID` /
`SoliderBornPoint`）与 `SS_SoldierWaypoints.xml` 的兵线路径，周期性地在兵线上创建小兵并沿路径巡线。

#### Scenario: 首兵延迟后开始出兵
- **WHEN** 战斗进入 IN_PROGRESS 且超过首兵延迟（`BatmanDelay`，map1001 = 15000ms）
- **THEN** SHALL 开始按 `SingleBatmanInterval`（1000ms）逐只出兵

#### Scenario: 一轮出满后进入轮间隔
- **WHEN** 本轮已出满 `BatmanTotal`（4）只
- **THEN** SHALL 等待 `BatchBatmanInterval`（30000ms）后开始下一轮，并递增轮次

#### Scenario: 按轮次出工程车
- **WHEN** 轮次满足 `SiegeVehicles` 的倍数条件
- **THEN** 该只 SHALL 使用 `SiegeVehiclesID` 对应的工程车兵种

### Requirement: 兵线小兵 SHALL 沿配置路径巡线

SHALL 用 `SS_SoldierWaypoints.xml` 的路径点调用 `SetOccupyPath`（Java 侧 `setOccupyPath` + `applyOccupyPathMoveIfNeeded`），
阵营取该兵线配置的 Camp。

#### Scenario: 出生后沿兵线移动
- **WHEN** 小兵在兵线上出生
- **THEN** SHALL 沿该 WayID 的路径点向敌方基地移动
