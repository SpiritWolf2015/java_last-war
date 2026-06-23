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
- C++ `ESSBattleState` 是独立枚举（定义在 `SSBattle.h` 中）
- 独立枚举更易于引用和管理，避免 `BattleInfo.BattleStatus` 的嵌套引用
- 与 C++ 代码结构对齐，便于迁移和理解

**备选方案**：
- 保留嵌套在 `BattleInfo` 中：更难引用，且与原 C++ 结构不完全对齐
- 定义为接口中的常量：不够类型安全，且不符合枚举的最佳实践

**时间线**：
- 2026-06-20：分析 C++ 代码结构，确认 `ESSBattleState` 是独立枚举
- 2026-06-21：决定采用独立枚举方案

### 决策 2：枚举命名对齐

**决策**：枚举名称与 C++ `ESSBattleState` 的成员对齐，但采用 Java 命名规范（大写+下划线）。

**命名映射表**：

| C++ 枚举成员 | Java 枚举成员 | 命名理由 |
|--------------|--------------|----------|
| `eSSBS_SelectHero` | `SELECTING_HERO` | 对齐 C++ 语义，采用 Java 大写命名 |
| `eSSBS_SelectRune` | `SELECTING_RUNE` | 对齐 C++ 语义，采用 Java 大写命名 |
| `eSSBS_Loading` | `LOADING` | 完全对齐 C++ 命名（仅大小写不同） |
| `eSSBS_Playing` | `IN_PROGRESS` | C++ 表示"战斗中"，Java 采用更明确的"进行中" |
| `eSSBS_Finished` | `FINISHED` | 完全对齐 C++ 命名（仅大小写不同） |

**删除的 Java 原枚举值**：
- `PREPARING`：C++ 中无对应状态，战斗创建后直接进入 `SelectHero`
- `PAUSED`：C++ 中无对应状态，暂停逻辑由其他方式处理
- `ABORTED`：C++ 中无对应状态，异常情况通过 `Finished` + 额外字段处理
- `WAITING`：C++ 中无对应状态，等待逻辑由 `SelectHero` 阶段处理
- `CANCELLED`：C++ 中无对应状态，取消逻辑通过 `Finished` + 额外字段处理

**理由**：
- 完全对齐 C++ 命名，减少理解成本
- 采用 Java 命名规范，保持代码风格一致
- 删除 C++ 中不存在的状态，简化状态机

**时间线**：
- 2026-06-20：分析 C++ `ESSBattleState` 的所有枚举值
- 2026-06-21：确定 Java 枚举命名方案
- 2026-06-22：删除 Java 中多余的状态枚举

### 决策 3：枚举值对齐策略

**决策**：枚举值与 C++ `ESSBattleState` 完全一致（0-4），不使用 Java 默认的枚举序数值。

**值映射表**：

| C++ `ESSBattleState` | C++ 值 | Java `BattleState` | Java 值 | 对齐理由 |
|----------------------|---------|---------------------|----------|----------|
| `eSSBS_SelectHero` | 0 | `SELECTING_HERO` | 0 | 战斗第一个状态，值为 0 |
| `eSSBS_SelectRune` | 1 | `SELECTING_RUNE` | 1 | 英雄选择后的状态，值为 1 |
| `eSSBS_Loading` | 2 | `LOADING` | 2 | 符文选择后的加载状态，值为 2 |
| `eSSBS_Playing` | 3 | `IN_PROGRESS` | 3 | 战斗进行中，值为 3 |
| `eSSBS_Finished` | 4 | `FINISHED` | 4 | 战斗结束，值为 4 |

**技术实现**：
```java
public enum BattleState {
    SELECTING_HERO(0),
    SELECTING_RUNE(1),
    LOADING(2),
    IN_PROGRESS(3),
    FINISHED(4);
    
    private final int value;
    
    BattleState(int value) {
        this.value = value;
    }
    
    public int getValue() {
        return value;
    }
}
```

**理由**：
- 完全对齐 C++，便于协议交互和日志分析
- 避免 Java 默认枚举序数值（0,1,2,3,4）与 C++ 值巧合一致的风险
- 显式指定值，提高代码可读性和维护性

**风险**：
- 如果 C++ 枚举值变更，Java 需要同步更新
- 缓解措施：在 `BattleState.java` 中添加 C++ 对齐注释，便于后续维护

**时间线**：
- 2026-06-20：分析 C++ 枚举值定义
- 2026-06-21：确定值对齐方案
- 2026-06-22：实现显式值指定

### 决策 4：会话生命周期状态分离

**决策**：引入 `SessionLifecycleState` 枚举来管理 `BattleSession` 的内部生命周期，与战斗业务状态（`BattleState`）分离。

**问题背景**：
- 原 `BattleSession` 使用 `BattleState` 管理会话生命周期（如 `PREPARING`、`PAUSED`）
- 这些状态与 C++ `ESSBattleState` 不对齐
- 导致 `BattleSession.getBattleState()` 返回类型混乱

**解决方案**：
- `BattleState`：战斗业务状态，与 C++ `ESSBattleState` 对齐（0-4）
- `SessionLifecycleState`：会话生命周期状态，管理 `BattleSession` 内部状态

**`SessionLifecycleState` 定义**：
```java
public enum SessionLifecycleState {
    PREPARING,   // 会话准备中（玩家加入、加载等）
    IN_PROGRESS,  // 会话进行中（战斗循环运行）
    PAUSED,       // 会话暂停（如所有玩家断开）
    FINISHED      // 会话结束（战斗结束或取消）
}
```

**状态转换**：
- `BattleSession` 维护两个状态字段：`battleState`（业务状态）和 `lifecycleState`（生命周期状态）
- `lifecycleCoordinator` 管理 `lifecycleState`
- `battleState` 由业务逻辑更新（如 `startBattle()` 时设置为 `IN_PROGRESS`）

**理由**：
- 关注点分离：业务状态 vs 生命周期状态
- 与 C++ 对齐：C++ `CSSBattle` 也有类似分离（`m_eBattleState` 和会话管理）
- 提高代码可维护性：各自独立变化，互不影响

**时间线**：
- 2026-06-22：发现 `BattleSession.getBattleState()` 返回类型混乱问题
- 2026-06-22：决定引入 `SessionLifecycleState` 分离状态
- 2026-06-23：实现状态分离方案

### 决策 5：协议枚举更新

**决策**：更新 `GSToGC.proto` 中的 `BattleState` 枚举定义，与 C++ 和 Java 对齐。

**协议枚举定义**：
```protobuf
enum BattleState {
    SELECTING_HERO = 0;
    SELECTING_RUNE = 1;
    LOADING = 2;
    IN_PROGRESS = 3;
    FINISHED = 4;
}
```

**兼容性分析**：
- 协议枚举值与 C++ 完全一致，客户端如果是 C++ 实现，则无需修改
- 如果客户端是其他语言实现，需要确保枚举值正确映射

**理由**：
- 保持协议、C++、Java 三者枚举值一致
- 避免协议转换时的映射错误

**时间线**：
- 2026-06-23：检查协议定义文件
- 2026-06-23：更新协议枚举定义

### 决策 6：旧枚举处理

**决策**：
- 删除 `BattleInfo.BattleStatus` 内部枚举
- 删除旧的 `BattleState.java`（如果存在且内容不同）
- 统一使用新的 `BattleState.java`

**迁移步骤**：
1. 创建新的 `BattleState.java`（值 0-4）
2. 更新 `BattleInfo` 使用新的 `BattleState`
3. 删除 `BattleInfo.BattleStatus` 内部枚举
4. 更新所有引用代码
5. 编译检查，修复所有编译错误
6. 测试验证，确保功能正常

**理由**：
- 避免混淆，确保单一真理源
- 减少维护成本，统一枚举定义

**时间线**：
- 2026-06-21：创建新的 `BattleState.java`
- 2026-06-22：更新 `BattleInfo` 和引用代码
- 2026-06-23：删除旧枚举，完成迁移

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

## 实现细节

### 新增类

1. **`SessionLifecycleState.java`**：会话生命周期状态枚举，用于管理 `BattleSession` 的内部生命周期（PREPARING/IN_PROGRESS/PAUSED/FINISHED）
2. **`BattleStateIntegrationTest.java`**：集成测试，验证战斗状态转换和枚举值对齐

### 修改的类

1. **`BattleState.java`**：更新枚举值与 C++ `ESSBattleState` 完全对齐（0-4）
2. **`BattleInfo.java`**：删除内部枚举 `BattleStatus`，改用独立的 `BattleState` 枚举
3. **`BattleSession.java`**：添加 `battleState` 字段来维护战斗业务状态，与 `BattleInfo.battleStatus` 同步
4. **`EnhancedBattleSessionManager.java`**：在 `startBattle()` 和 `endBattle()` 方法中同步更新 `BattleSession.battleState`
5. **`GSToGC.proto`**：更新 `BattleState` 枚举定义，与 C++ 对齐

### 状态同步策略

- `BattleSession` 维护独立的 `battleState` 字段（类型：`BattleState`）
- 在关键状态转换点（`startBattle()`、`endBattle()`）同步更新 `BattleSession.battleState`
- `BattleSession.getBattleState()` 返回业务状态，用于业务逻辑判断

## Open Questions

1. **协议兼容性**：✅ 已解决 - 已更新 `GSToGC.proto`，枚举值与 C++ 完全对齐
2. **WAITING 状态替代**：✅ 已解决 - 使用 `SELECTING_HERO` 替代，战斗创建后直接进入英雄选择阶段
3. **CANCELLED 状态替代**：✅ 已解决 - 使用 `FINISHED` 替代，并通过 `BattleInfo` 的额外字段记录取消原因
4. **测试覆盖**：✅ 已解决 - 所有测试已通过，并添加了新的集成测试 `BattleStateIntegrationTest`
