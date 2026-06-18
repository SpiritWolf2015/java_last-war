## Why

Java 场景服务器中的战斗状态枚举当前命名为 `BattleStatus`（定义在 `BattleInfo` 内部），其枚举值与 C++ `ESSBattleState` 不完全对应，且包含 C++ 中不存在的额外状态（`WAITING`、`CANCELLED`）。这导致：
1. 命名不一致：`BattleStatus` vs C++ `ESSBattleState`
2. 枚举值不对应：Java 使用 1-7，C++ 使用 0-4
3. 多余状态：Java 有 `WAITING`、`CANCELLED`，C++ 无对应

此变更将统一命名、对齐枚举值，并修正所有相关调用逻辑。

## What Changes

- **重命名枚举**：将 `BattleInfo.BattleStatus` 重命名为 `BattleState`（独立枚举，不再嵌套在 `BattleInfo` 中），与 C++ `ESSBattleState` 命名对齐
- **对齐枚举值**：修改枚举值，使其与 C++ `ESSBattleState` 完全对应：
  - `SELECTING_HERO = 0`（原 `SELECTING_HERO = 2`）
  - `SELECTING_RUNE = 1`（原 `SELECTING_RUNE = 7`）
  - `LOADING = 2`（原 `LOADING = 3`）
  - `IN_PROGRESS = 3`（原 `IN_PROGRESS = 4`）
  - `FINISHED = 4`（原 `FINISHED = 5`）
- **删除多余状态**：移除 `WAITING` 和 `CANCELLED`（C++ 中无对应状态）
- **BREAKING**: 此变更会破坏依赖于 `BattleStatus` 名称和现有枚举值的所有代码
- **更新调用逻辑**：修正所有使用 `BattleStatus` 的代码，使其行为与 C++ `ESSBattleState` 对齐

## Capabilities

### New Capabilities

<!-- 此变更不需要新 capability，属于现有战斗状态管理的重构 -->

### Modified Capabilities

- `battle-state-management`: 修改战斗状态枚举定义和状态转换逻辑，使其与 C++ `ESSBattleState` 完全对齐

## Impact

**受影响的代码**：
- `BattleInfo.java`：删除内部枚举 `BattleStatus`，改为引用独立的 `BattleState` 枚举
- `BattleState.java`：已存在但需更新枚举值（当前为 `PREPARING, IN_PROGRESS, PAUSED, FINISHED, ABORTED`）
- `BattleService.java`：所有引用 `BattleStatus` 的地方需更新为 `BattleState`
- `EnhancedBattleSessionManager.java`：战斗状态管理逻辑
- 所有使用 `BattleInfo.BattleStatus` 或 `BattleState` 的其他类

**受影响的 API**：
- 战斗状态相关的协议字段（需确认是否需要同步修改 proto 定义）

**依赖系统**：
- 战斗生命周期管理
- 战斗状态机转换
- 客户端状态同步
