# battle-state-management Specification

## Purpose

约定战斗状态枚举 `BattleState` 的命名与取值 SHALL 与 C++ `ESSBattleState` 完全一致，并约束状态转换逻辑与全代码库的使用一致性。

## Requirements


### Requirement: BattleState 枚举定义

系统 SHALL 定义 `BattleState` 枚举（从 `BattleInfo.BattleStatus` 重命名而来），其枚举值与 C++ `ESSBattleState` 完全对应。

**枚举值定义**（必须与 C++ `ESSBattleState` 完全对应）：

| Java `BattleState` | 值 | C++ `ESSBattleState` | 说明 |
|---------------------|-----|----------------------|------|
| `SELECTING_HERO` | 0 | `eSSBS_SelectHero` | 选择英雄阶段 |
| `SELECTING_RUNE` | 1 | `eSSBS_SelectRune` | 选择符文阶段 |
| `LOADING` | 2 | `eSSBS_Loading` | 加载阶段 |
| `IN_PROGRESS` | 3 | `eSSBS_Playing` | 战斗进行中 |
| `FINISHED` | 4 | `eSSBS_Finished` | 战斗已结束 |

**删除的枚举值**（C++ 中无对应）：
- `WAITING`（等待中）
- `CANCELLED`（已取消）

#### Scenario: BattleState 枚举值正确对应 C++

- **WHEN** 系统定义 `BattleState` 枚举
- **THEN** 枚举值必须与 C++ `ESSBattleState` 完全对应（0-4）
- **AND** 删除 `WAITING` 和 `CANCELLED` 枚举值

#### Scenario: BattleState 枚举可使用

- **WHEN** 代码引用战斗状态
- **THEN** 必须使用 `BattleState` 枚举（而非旧的 `BattleStatus` 或 `BattleState.java` 中的旧定义）

### Requirement: BattleState 状态转换逻辑

系统 SHALL 实现与 C++ `CSSBattle::SetBattleState()` 对齐的状态转换逻辑。

**状态转换规则**（对齐 C++）：

1. **选择英雄阶段**：战斗创建后，进入 `SELECTING_HERO` 状态，持续 60 秒
2. **选择符文阶段**：英雄选择完成后，进入 `SELECTING_RUNE` 状态，持续 10 秒
3. **加载阶段**：符文选择完成后，进入 `LOADING` 状态，持续 10-15 秒
4. **战斗进行中**：加载完成后，进入 `IN_PROGRESS` 状态
5. **战斗结束**：战斗结束时，进入 `FINISHED` 状态

**BREAKING CHANGE**: 原 `WAITING` 和 `CANCELLED` 状态的处理逻辑必须移除或合并到其他状态。

#### Scenario: 战斗状态转换正确

- **WHEN** 战斗从创建到结束
- **THEN** 状态转换顺序为：`SELECTING_HERO` → `SELECTING_RUNE` → `LOADING` → `IN_PROGRESS` → `FINISHED`
- **AND** 每个状态的持续时间与 C++ 对齐

#### Scenario: 删除 WAITING 状态后的处理

- **WHEN** 原代码使用 `WAITING` 状态（如等待玩家加入）
- **THEN** 必须使用 `SELECTING_HERO` 状态替代（C++ 中无单独的等待状态）

#### Scenario: 删除 CANCELLED 状态后的处理

- **WHEN** 原代码使用 `CANCELLED` 状态（如战斗取消）
- **THEN** 必须使用 `FINISHED` 状态替代，并通过额外字段区分正常结束和取消

### Requirement: BattleState 枚举使用一致性

系统 SHALL 确保所有引用战斗状态的代码都使用新的 `BattleState` 枚举，且枚举值正确。

**受影响的代码**（必须更新）：

1. `BattleInfo.java`：删除内部枚举 `BattleStatus`，改为引用 `BattleState`
2. `BattleService.java`：所有引用 `BattleStatus` 的地方必须更新为 `BattleState`
3. `EnhancedBattleSessionManager.java`：战斗状态管理逻辑
4. 所有使用 `BattleInfo.BattleStatus` 或旧 `BattleState` 的其他类

#### Scenario: 代码引用新枚举

- **WHEN** 代码需要引用战斗状态
- **THEN** 必须使用 `BattleState` 枚举
- **AND** 枚举值必须与 C++ 完全对应

#### Scenario: 删除旧枚举引用

- **WHEN** 代码中存在对 `BattleInfo.BattleStatus` 或旧 `BattleState` 的引用
- **THEN** 必须全部更新为新的 `BattleState` 枚举
