# Design: 对齐 C++ EBattleType 枚举

## Context

**当前状态**：
- C++ `EBattleType` 枚举（`SSBattle.h` 第119-126行）：值 0-4，成员为 `Free`、`Room`、`Match`、`Guide1`、`Guide2`
- Java `BattleInfo.BattleType` 枚举（`BattleInfo.java` 第52-58行）：值 1-6，成员为 `PVP`、`PVE`、`SOLO`、`TEAM`、`ARENA`、`DUNGEON`
- 协议 `BattleType` 枚举（`CSToSS.proto` 第445-452行）：值 0-4，与 C++ 对齐

**问题**：
1. 命名不一致：Java 枚举与 C++ 完全不匹配
2. 枚举值不对应：Java 使用 1-6，C++ 使用 0-4
3. 枚举成员不匹配：Java 有 6 个成员，C++ 有 5 个成员
4. 逻辑行为可能不一致：Java 中未实现 C++ 中根据战斗类型的不同行为

**约束**：
- 必须与 C++ `EBattleType` 完全对齐（命名、值、成员）
- 必须保持向后兼容（或提供迁移计划）
- 必须更新所有引用代码

---

## Goals / Non-Goals

**Goals:**
- 统一战斗类型枚举为 `BattleType`，与 C++ `EBattleType` 命名对齐
- 枚举值与 C++ 完全对应（0-4）
- 删除 Java 中 C++ 不存在的战斗类型
- 更新所有引用代码，确保行为对齐 C++
- 确保协议枚举与 Java 枚举值一致

**Non-Goals:**
- 不修改 C++ 代码（仅 Java 侧对齐）
- 不重构战斗类型分类的整体架构（仅枚举对齐）
- 不修改客户端代码（除非必要）

---

## Decisions

### 决策 1：枚举定义位置

**决策**：将 `BattleType` 定义为 `BattleInfo` 的内部枚举（保持现状）。

**理由**：
- `BattleType` 目前是 `BattleInfo` 的内部枚举
- 与 `BattleState` 不同，`BattleType` 仅在 `BattleInfo` 中使用
- 保持内部枚举可以减少引用复杂度

**备选方案**：
- 定义为独立枚举文件：更复杂，且没有必要

### 决策 2：枚举值和成员对齐策略

**决策**：枚举值和成员必须与 C++ `EBattleType` 完全一致（0-4）。

**映射表**：

| C++ `EBattleType` | 值 | Java `BattleType` | 值 | 说明 |
|---------------------|-----|---------------------|-----|------|
| `eBattleType_Free` | 0 | `FREE` | 0 | 自由战斗 |
| `eBattleType_Room` | 1 | `ROOM` | 1 | 房间战斗 |
| `eBattleType_Match` | 2 | `MATCH` | 2 | 匹配战斗 |
| `eBattleType_Guide1` | 3 | `GUIDE1` | 3 | 引导1战斗 |
| `eBattleType_Guide2` | 4 | `GUIDE2` | 4 | 引导2战斗 |

**删除的 Java 原枚举值**：
- `PVP`（值1）：C++ 中无对应，PVP 战斗可以是 `MATCH` 或 `ROOM`
- `PVE`（值2）：C++ 中无对应，PVE 战斗可以是 `FREE` 或 `ROOM`
- `SOLO`（值3）：C++ 中无对应，单人战斗可以是 `FREE`
- `TEAM`（值4）：C++ 中无对应，团队战斗可以是 `MATCH` 或 `ROOM`
- `ARENA`（值5）：C++ 中无对应，竞技场可以是 `MATCH`
- `DUNGEON`（值6）：C++ 中无对应，副本可以是 `ROOM` 或 `GUIDE1`

**理由**：
- 完全对齐 C++，便于理解和维护
- 避免值映射的复杂性
- 与协议枚举一致

### 决策 3：旧枚举值迁移策略

**决策**：
- `PVP` → `MATCH` 或 `ROOM`（根据具体情况）
- `PVE` → `FREE` 或 `ROOM`（根据具体情况）
- `SOLO` → `FREE`
- `TEAM` → `MATCH` 或 `ROOM`
- `ARENA` → `MATCH`
- `DUNGEON` → `ROOM` 或 `GUIDE1`

**迁移示例**：

| 原 Java 代码 | 新 Java 代码 | 说明 |
|--------------|--------------|------|
| `BattleType.PVP` | `BattleType.MATCH` | 如果是匹配战斗 |
| `BattleType.PVP` | `BattleType.ROOM` | 如果是房间战斗 |
| `BattleType.PVE` | `BattleType.FREE` | 如果是自由 PVE |
| `BattleType.SOLO` | `BattleType.FREE` | 单人自由战斗 |
| `BattleType.GUIDE1` | `BattleType.GUIDE1` | 引导1（新增） |

**理由**：
- 根据 C++ 代码逻辑，战斗类型主要由创建方式决定（自由、房间、匹配、引导）
- Java 中的 `PVP`、`PVE` 等是从游戏玩法角度分类，而 C++ 是从创建方式分类

### 决策 4：逻辑行为对齐

**决策**：根据 C++ 代码，实现不同战斗类型的逻辑行为。

**C++ 逻辑分析**：

1. **引导战斗**（`Guide1` 或 `Guide2`）：
   - 使用 `CSSGuideBattle` 类（继承自 `CSSBattle`）
   - 有特殊的状态转换逻辑
   - 有特殊的时间检查逻辑

2. **匹配战斗**（`Match`）：
   - 使用 `CSSBattle` 类
   - 有匹配的玩家队列管理
   - 有特殊的时间检查逻辑

3. **房间战斗**（`Room`）：
   - 使用 `CSSBattle` 类
   - 有房间管理逻辑
   - 玩家可以加入/离开房间

4. **自由战斗**（`Free`）：
   - 使用 `CSSBattle` 类
   - 最简单的战斗类型
   - 用于测试或自由对战

**Java 逻辑对齐方案**：

1. **创建 `GuideBattleSession` 类**（可选）：
   - 继承自 `BattleSession`
   - 实现引导战斗的特殊逻辑

2. **更新 `BattleService`**：
   - 根据战斗类型创建不同的 `BattleSession`
   - 实现不同战斗类型的特殊逻辑

3. **更新 `EnhancedBattleSessionManager`**：
   - 根据战斗类型管理战斗会话
   - 实现不同战斗类型的生命周期管理

**理由**：
- 对齐 C++ 逻辑行为，确保功能一致
- 提高代码可维护性

### 决策 5：协议兼容性

**决策**：协议枚举已与 C++ 对齐，Java 枚举更新后自动与协议对齐。

**协议枚举定义**（`CSToSS.proto`）：
```protobuf
enum BattleType {
    eBattleType_Free = 0;
    eBattleType_Room = 1;
    eBattleType_Match = 2;
    eBattleType_Guide1 = 3;
    eBattleType_Guide2 = 4;
}
```

**Java 枚举定义**（更新后）：
```java
public enum BattleType {
    FREE(0),
    ROOM(1),
    MATCH(2),
    GUIDE1(3),
    GUIDE2(4);
}
```

**协议解析代码示例**：
```java
// Protobuf 生成的 Java 代码会生成：
// CSToSS.CreateBattle.BattleType.eBattleType_Free
// 需要映射到 Java BattleType.FREE

public static BattleType fromProto(CSToSS.CreateBattle.BattleType protoType) {
    switch (protoType) {
        case eBattleType_Free: return BattleType.FREE;
        case eBattleType_Room: return BattleType.ROOM;
        case eBattleType_Match: return BattleType.MATCH;
        case eBattleType_Guide1: return BattleType.GUIDE1;
        case eBattleType_Guide2: return BattleType.GUIDE2;
        default: throw new IllegalArgumentException("Unknown proto battle type: " + protoType);
    }
}
```

**理由**：
- 协议已对齐 C++，Java 对齐后自动与协议对齐
- 需要添加协议枚举与 Java 枚举的映射代码

### 决策 6：AI 类型选择逻辑对齐

**决策**：根据 C++ `SSHero::ResetAI()` 逻辑，在 Java 中实现 AI 类型选择。

**C++ 逻辑**（`SSHero.cpp` 第 1946-1957 行）：
```cpp
void CSSHero::ResetAI() {
    if (TRUE == IfAI()) {
        ERobotAIType eAiType = eRobotAIType_Guide;
        EBattleType eBattleType = GetCurBattle()->GetBattleType();
        if (eBattleType == eBattleType_Free || eBattleType == eBattleType_Room) {
            eAiType = eRobotAIType_PvE;
        }
        else if (eBattleType == eBattleType_Match) {
            eAiType = eRobotAIType_Match;
        }
        else {
            eAiType = eRobotAIType_Guide;
        }
        m_pAI = new CSSAI_HeroRobot(this, eAiType);
    }
    else {
        m_pAI = new CSSAI_Hero(this);
    }
}
```

**Java 实现方案**：

1. **在 `BattleType` 枚举中添加 `toRobotAiType()` 方法**：
   ```java
   public int toRobotAiType() {
       return switch (this) {
           case FREE, ROOM -> 1;  // eRobotAIType_PvE
           case MATCH -> 2;          // eRobotAIType_Match
           case GUIDE1, GUIDE2 -> 0; // eRobotAIType_Guide
       };
   }
   ```

2. **在 `BattleSession` 中添加 `BattleInfo` 字段和 `getBattleInfo()` 方法**：
   - 在 `BattleSession` 中存储 `BattleInfo` 引用
   - 提供 `getBattleInfo()` 方法供 AI 逻辑使用

3. **修改 `RobotHeroBehaviorTreeFactory.createForHero()` 方法**：
   - 根据 `BattleSession` 获取 `BattleInfo`
   - 调用 `BattleInfo.BattleType.toRobotAiType()` 获取 AI 类型
   - 调用 `RobotAiConfigManager.getInstance().tryBuildBehaviorTreeForHero(heroUnit, aiType)`

**已完成实现**：
- ✅ 在 `BattleInfo.BattleType` 中添加 `toRobotAiType()` 方法
- ✅ 在 `BattleSession` 中添加 `battleInfo` 字段和 `getBattleInfo()`、`setBattleInfo()` 方法
- ✅ 在 `BattleSessionRuntimeFactory` 中创建 `BattleSession` 后调用 `setBattleInfo()`
- ✅ 修改 `RobotHeroBehaviorTreeFactory.createForHero()` 方法，根据战斗类型选择 AI 类型

**理由**：
- 完全对齐 C++ `SSHero::ResetAI()` 逻辑
- 确保 AI 行为在不同战斗类型下正确
- 提高代码可维护性

---

## Risks / Trade-offs

### 风险 1：BREAKING CHANGE

**风险**：所有引用 `BattleType` 的代码都会被破坏。

**缓解措施**：
- 提供详细的迁移指南
- 使用 IDE 重构工具批量更新引用
- 添加弃用注解（如果无法一次性更新所有代码）

### 风险 2：协议兼容性问题

**风险**：如果客户端使用旧的枚举值，可能导致解析错误。

**缓解措施**：
- 检查客户端代码，确认客户端使用的枚举定义
- 如果是 C++ 客户端，则已对齐，无需修改
- 如果是其他语言客户端，需要同步更新

### 风险 3：逻辑行为错误

**风险**：删除 `PVP`、`PVE` 等类型后，原处理逻辑可能出错。

**缓解措施**：
- 详细分析所有使用这些类型的代码
- 提供替代方案（如额外字段、战斗属性）
- 添加单元测试验证逻辑行为

### 风险 4：数据库迁移

**风险**：如果数据库中存储战斗类型枚举值，则需要数据迁移。

**缓解措施**：
- 检查数据库 schema，确认是否存储枚举值
- 如果需要，创建数据迁移脚本
- 在迁移脚本中映射旧值到新值

---

## Migration Plan

### 步骤 1：详细分析 C++ 代码

1. 分析 `CSSBattle.cpp` 中如何使用 `EBattleType`
2. 分析 `CSSGuideBattle.cpp` 中引导战斗的特殊逻辑
3. 分析 `SSHero.cpp` 中根据战斗类型的 AI 类型选择逻辑
4. 分析其他使用 `EBattleType` 的代码

### 步骤 2：更新枚举定义

1. 修改 `BattleInfo.BattleType` 枚举
2. 添加与协议枚举的映射代码
3. 添加文档注释，说明与 C++ 的对应关系

### 步骤 3：更新引用代码

1. 使用 IDE 重构工具，将所有 `BattleType.PVP` 等引用更新为新的枚举值
2. 更新所有相关逻辑（战斗创建、类型判断、特殊处理等）
3. 添加单元测试验证枚举值正确

### 步骤 4：更新逻辑行为

1. 根据 C++ 代码，实现不同战斗类型的逻辑行为
2. 创建 `GuideBattleSession` 类（可选）
3. 更新 `BattleService` 和 `EnhancedBattleSessionManager`

### 步骤 5：测试

1. 单元测试：验证枚举值正确、映射正确
2. 集成测试：验证不同战斗类型的逻辑行为正确
3. 协议测试：验证协议解析正确

### 步骤 6：数据库迁移（如果需要）

1. 创建数据迁移脚本
2. 将旧枚举值映射为新枚举值
3. 测试数据迁移正确

### 回滚策略

- 如果发现问题，可以回滚到旧枚举
- 保留旧枚举作为弃用（临时），逐步迁移

---

## Open Questions

1. **客户端兼容性**：客户端使用的枚举定义是什么？是否需要同步更新？
2. **数据库存储**：数据库中是否存储战斗类型枚举值？是否需要数据迁移？
3. **引导战斗逻辑**：Java 中是否需要实现引导战斗的特殊逻辑？还是可以忽略？
4. **PVP/PVE 区分**：删除 `PVP`、`PVE` 后，如何区分 PVP 和 PVE 战斗？是否需要额外字段？
5. **测试覆盖**：现有测试是否覆盖所有战斗类型？是否需要添加新的测试用例？

---

**创建日期**：2026-06-23  
**最后更新**：2026-06-23
