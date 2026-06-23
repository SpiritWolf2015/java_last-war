# Proposal: 对齐 C++ EBattleType 枚举

## 变更概述

**变更名称**: `align-battle-type-enum-with-cpp`  
**变更类型**: 枚举对齐、代码更新  
**优先级**: 高  
**预期工作量**: 3-4 天  

### 摘要

对齐 Java `BattleInfo.BattleType` 枚举与 C++ `EBattleType` 枚举，确保枚举值和命名完全一致，并更新所有相关逻辑以匹配 C++ 行为。

---

## 动机

### 当前状态

1. **C++ 枚举定义**（`SSBattle.h` 第119-126行）：
   ```cpp
   enum EBattleType {
       eBattleType_Free,     // 自由中
       eBattleType_Room,     // 房间中
       eBattleType_Match,    // 匹配中
       eBattleType_Guide1,   // 引导1中
       eBattleType_Guide2,   // 引导2中
   };
   ```

2. **Java 枚举定义**（`BattleInfo.java` 第52-58行）：
   ```java
   public enum BattleType {
       PVP(1),    // PVP战斗
       PVE(2),    // PVE战斗
       SOLO(3),   // 单人战斗
       TEAM(4),   // 团队战斗
       ARENA(5),  // 竞技场
       DUNGEON(6) // 副本
   }
   ```

3. **协议枚举定义**（`CSToSS.proto` 第445-452行）：
   ```protobuf
   enum BattleType {
       eBattleType_Free = 0;
       eBattleType_Room = 1;
       eBattleType_Match = 2;
       eBattleType_Guide1 = 3;
       eBattleType_Guide2 = 4;
   }
   ```

### 问题

1. **命名不一致**：
   - C++ 使用 `eBattleType_Free`、`eBattleType_Room` 等
   - Java 使用 `PVP`、`PVE`、`SOLO` 等
   - 协议使用 `eBattleType_Free`、`eBattleType_Room` 等（与 C++ 对齐）

2. **枚举值不对应**：
   - C++ 和协议使用值 0-4
   - Java 使用值 1-6
   - 导致协议解析错误

3. **枚举成员不匹配**：
   - C++ 有 `Free`、`Room`、`Match`、`Guide1`、`Guide2`
   - Java 有 `PVP`、`PVE`、`SOLO`、`TEAM`、`ARENA`、`DUNGEON`
   - 完全不匹配

4. **逻辑行为可能不一致**：
   - C++ 中根据 `EBattleType` 有不同的行为（如引导战斗、匹配战斗等）
   - Java 中的 `BattleType` 可能未实现对应逻辑

### 目标

1. 统一 `BattleType` 枚举为与 C++ `EBattleType` 完全对齐（命名、值、成员）
2. 更新所有引用代码，确保行为对齐 C++
3. 确保协议枚举与 Java 枚举值一致

---

## 影响分析

### 受影响的代码

1. **枚举定义**：
   - `BattleInfo.java` 中的 `BattleType` 内部枚举
   - `CSToSS.proto` 中的 `BattleType` 枚举（已对齐，需确认）
   - 其他协议文件（如 `GSToGC.proto`）中可能使用的战斗类型枚举

2. **使用 BattleType 的类**：
   - `BattleInfo.java`：战斗类型字段
   - `BattleService.java`：创建战斗、战斗类型判断
   - `EnhancedBattleSessionManager.java`：战斗会话管理
   - `BattleEntryAppService.java`：战斗入口服务
   - 所有 Handler 和 Service 中引用战斗类型的代码

3. **协议相关代码**：
   - 协议解析代码（如 `CSToSS.proto` 的 Java 生成代码）
   - 协议构建代码（如构建响应消息）

### 潜在风险

1. **BREAKING CHANGE**：
   - 所有引用 `BattleType` 的代码都会被破坏
   - 需要批量更新引用

2. **协议兼容性问题**：
   - 如果客户端使用旧的枚举值，可能导致解析错误
   - 需要协调客户端升级

3. **逻辑行为变化**：
   - 删除 `PVP`、`PVE` 等类型后，原处理逻辑可能出错
   - 需要提供替代方案

---

## 初步方案

### 方案 1：完全对齐 C++（推荐）

**描述**：将 Java `BattleType` 枚举完全对齐 C++ `EBattleType`。

**步骤**：
1. 修改 `BattleInfo.BattleType` 枚举，改为：
   ```java
   public enum BattleType {
       FREE(0),     // 自由战斗
       ROOM(1),     // 房间战斗
       MATCH(2),    // 匹配战斗
       GUIDE1(3),   // 引导1战斗
       GUIDE2(4);   // 引导2战斗
   }
   ```

2. 更新所有引用代码：
   - `PVP` → `MATCH`（如果是匹配战斗）
   - `PVE` → `FREE` 或 `ROOM`（根据具体情况）
   - `SOLO` → `FREE`（单人自由战斗）
   - 等等

3. 更新逻辑行为：
   - 根据 C++ 代码，实现不同战斗类型的逻辑
   - 如引导战斗特殊处理、匹配战斗的匹配逻辑等

**优点**：
- 完全对齐 C++，便于理解和维护
- 避免枚举值映射的复杂性
- 与协议枚举一致

**缺点**：
- 需要大量代码更新
- 可能需要重新设计战斗类型分类逻辑

### 方案 2：映射表方案

**描述**：保留 Java `BattleType` 枚举，但添加与 C++ 的映射表。

**步骤**：
1. 保留 `BattleInfo.BattleType` 枚举不变
2. 添加映射表：
   ```java
   public static final Map<BattleType, EBattleType> JAVA_TO_CPP = ...;
   public static final Map<EBattleType, BattleType> CPP_TO_JAVA = ...;
   ```

3. 在协议转换时使用映射表

**优点**：
- 不需要大量代码更新
- 保留现有逻辑

**缺点**：
- 维护映射表的复杂性
- 容易出错
- 不符合对齐目标

### 方案 3：混合方案

**描述**：部分对齐 C++，保留部分 Java 枚举。

**步骤**：
1. 添加 C++ 对应的枚举值到 Java 枚举
2. 保留现有枚举值作为扩展
3. 使用预留字段或额外字段区分

**优点**：
- 平衡对齐和兼容性

**缺点**：
- 枚举定义复杂
- 不符合完全对齐目标

---

## 决策建议

**推荐方案 1**（完全对齐 C++），理由：
1. 与之前完成的 `BattleState` 枚举对齐一致
2. 完全对齐 C++，减少维护成本
3. 与协议枚举一致，避免协议解析错误

---

## 下一步

1. **详细分析 C++ EBattleType 使用逻辑**：
   - 分析 `CSSBattle.cpp` 中如何使用 `EBattleType`
   - 分析 `CSSGuideBattle.cpp` 中引导战斗的特殊逻辑
   - 分析 `SSHero.cpp` 中根据战斗类型的 AI 类型选择逻辑

2. **创建详细设计文档**：
   - 枚举映射表
   - 代码更新清单
   - 逻辑行为对齐方案

3. **创建任务列表**：
   - 枚举更新任务
   - 代码更新任务
   - 测试任务
   - 文档更新任务

---

## 时间线

| 阶段 | 预计时间 | 说明 |
|------|----------|------|
| 详细分析 | 1 天 | 分析 C++ 代码逻辑 |
| 详细设计 | 0.5 天 | 创建设计文档 |
| 枚举更新 | 0.5 天 | 更新枚举定义 |
| 代码更新 | 1-2 天 | 更新所有引用代码 |
| 测试 | 0.5-1 天 | 单元测试、集成测试 |
| 文档更新 | 0.5 天 | 更新文档 |
| **总计** | **3-4 天** | |

---

## 相关人员

- **提出人**：用户
- **负责人**：待指定
- **代码审查人**：待指定

---

**创建日期**：2026-06-23  
**最后更新**：2026-06-23
