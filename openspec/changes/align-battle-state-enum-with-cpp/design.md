## Context

**当前状态**：
- Java 场景服务器中有两个战斗状态枚举：
  1. `BattleInfo.BattleStatus`（内部枚举）：用于战斗状态管理，值：1-7
  2. `BattleState.java`（独立枚举）：值：`PREPARING, IN_PROGRESS, PAUSED, FINISHED, ABORTED`
- C++ `ESSBattleState`：值 0-4（`eSSBS_SelectHero, eSSBS_SelectRune, eSSBS_Loading, eSSBS_Playing, eSSBS_Finished`）

**问题**：
1. 命名不一致：`BattleStatus` vs C++ `ESSBattleState`
2. 枚举值不对应：Java 使用 1-7，C++ 使用 0-4
3. 多余状态：Java 有 `WAITING`、`CANCELLED`，C++ 无对应
4. 两个枚举并存：`BattleInfo.BattleStatus` 和 `BattleState.java` 可能冲突

**约束**：
- 必须与 C++ `ESSBattleState` 完全对齐（命名、值、状态转换）
- 必须保持向后兼容（或提供迁移计划）
- 必须更新所有引用代码

## Goals / Non-Goals

**Goals:**
- 统一战斗状态枚举为 `BattleState`，与 C++ `ESSBattleState` 命名对齐
- 枚举值与 C++ 完全对应（0-4）
- 删除 C++ 中不存在的状态（`WAITING`、`CANCELLED`）
- 更新所有引用代码，确保行为对齐 C++

**Non-Goals:**
- 不修改 C++ 代码（仅 Java 侧对齐）
- 不修改协议定义（除非必要）
- 不重构战斗状态机的整体架构（仅枚举对齐）

## Decisions

### 决策 1：枚举定义位置

**决策**：将 `BattleState` 定义为独立枚举文件（`BattleState.java`），不再嵌套在 `BattleInfo` 中。

**理由**：
- C++ `ESSBattleState` 是独立枚举
- 独立枚举更易于引用和管理
- 避免 `BattleInfo.BattleStatus` 的嵌套引用

**备选方案**：
- 保留嵌套在 `BattleInfo` 中：更难引用，且与原 C++ 结构不完全对齐

### 决策 2：枚举值对齐策略

**决策**：枚举值必须与 C++ `ESSBattleState` 完全一致（0-4）。

**映射表**：

| C++ `ESSBattleState` | 值 | Java `BattleState` | 值 |
|----------------------|-----|---------------------|-----|
| `eSSBS_SelectHero` | 0 | `SELECTING_HERO` | 0 |
| `eSSBS_SelectRune` | 1 | `SELECTING_RUNE` | 1 |
| `eSSBS_Loading` | 2 | `LOADING` | 2 |
| `eSSBS_Playing` | 3 | `IN_PROGRESS` | 3 |
| `eSSBS_Finished` | 4 | `FINISHED` | 4 |

**理由**：
- 完全对齐 C++，便于理解和维护
- 避免值映射的复杂性

### 决策 3：删除多余状态的处理

**决策**：
- 删除 `WAITING` 状态：用 `SELECTING_HERO` 替代（C++ 中无单独等待状态）
- 删除 `CANCELLED` 状态：用 `FINISHED` 替代，并通过额外字段区分正常结束和取消

**理由**：
- C++ 中无对应状态
- 简化状态机，减少状态数量

**迁移策略**：
- `WAITING` → `SELECTING_HERO`：战斗创建后直接进入英雄选择阶段
- `CANCELLED` → `FINISHED`：通过 `BattleInfo` 的额外字段（如 `cancelReason`）记录取消原因

### 决策 4：旧枚举处理

**决策**：
- 删除 `BattleInfo.BattleStatus` 内部枚举
- 删除旧的 `BattleState.java`（如果存在且内容不同）
- 统一使用新的 `BattleState.java`

**理由**：
- 避免混淆
- 确保单一真理源

## Risks / Trade-offs

### 风险 1：BREAKING CHANGE

**风险**：所有引用 `BattleInfo.BattleStatus` 或旧 `BattleState` 的代码都会被破坏。

**缓解措施**：
- 提供详细的迁移指南
- 使用 IDE 重构工具批量更新引用
- 添加弃用注解（如果无法一次性更新所有代码）

### 风险 2：协议兼容性问题

**风险**：如果协议中使用枚举值（如 `GSToGC.BattleStatus`），修改枚举值可能导致客户端解析错误。

**缓解措施**：
- 检查协议定义，确认是否使用枚举值
- 如果是，需要与客户端协商协议版本升级

### 风险 3：状态转换逻辑错误

**风险**：删除 `WAITING` 和 `CANCELLED` 状态后，原处理逻辑可能出错。

**缓解措施**：
- 详细分析所有使用这两个状态的代码
- 提供替代方案（如额外字段、状态组合）
- 添加单元测试验证状态转换

## Migration Plan

### 步骤 1：创建新枚举
- 创建新的 `BattleState.java`，枚举值对齐 C++

### 步骤 2：更新 BattleInfo
- 删除 `BattleInfo.BattleStatus` 内部枚举
- 更新 `BattleInfo` 使用新的 `BattleState`

### 步骤 3：更新引用代码
- 使用 IDE 重构工具，将所有 `BattleInfo.BattleStatus` 引用更新为 `BattleState`
- 更新所有相关逻辑（状态转换、条件判断等）

### 步骤 4：删除旧枚举
- 删除旧的 `BattleState.java`（如果存在）
- 确保所有代码都使用新枚举

### 步骤 5：测试
- 单元测试：验证枚举值正确、状态转换正确
- 集成测试：验证战斗流程正常

### 回滚策略
- 如果发现问题，可以回滚到旧枚举
- 保留旧枚举作为弃用（临时），逐步迁移

## Open Questions

1. **协议兼容性**：协议定义中是否使用枚举值？是否需要协调客户端升级？
2. **WAITING 状态替代**：原 `WAITING` 状态的逻辑（如等待玩家加入）应该如何处理？
3. **CANCELLED 状态替代**：原 `CANCELLED` 状态的逻辑（如战斗取消）应该如何处理？
4. **测试覆盖**：现有测试是否覆盖所有状态转换？是否需要添加新的测试用例？
