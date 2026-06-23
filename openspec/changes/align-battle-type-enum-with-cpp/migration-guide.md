# 迁移指南：BattleType 枚举对齐 C++ EBattleType

## 概述

本次变更将 Java `BattleInfo.BattleType` 枚举完全对齐 C++ `EBattleType` 枚举，包括命名、值和成员。

## 变更内容

### 1. 枚举值变化

| 旧 Java 枚举 | 旧值 | 新 Java 枚举 | 新值 | C++ 枚举 | 说明 |
|--------------|------|--------------|------|----------|------|
| `PVP` | 1 | `MATCH` 或 `ROOM` | 2 或 1 | `eBattleType_Match` 或 `eBattleType_Room` | 根据具体情况选择 |
| `PVE` | 2 | `FREE` 或 `ROOM` | 0 或 1 | `eBattleType_Free` 或 `eBattleType_Room` | 根据具体情况选择 |
| `SOLO` | 3 | `FREE` | 0 | `eBattleType_Free` | 单人自由战斗 |
| `TEAM` | 4 | `MATCH` 或 `ROOM` | 2 或 1 | `eBattleType_Match` 或 `eBattleType_Room` | 根据具体情况选择 |
| `ARENA` | 5 | `MATCH` | 2 | `eBattleType_Match` | 竞技场匹配战斗 |
| `DUNGEON` | 6 | `ROOM` 或 `GUIDE1` | 1 或 3 | `eBattleType_Room` 或 `eBattleType_Guide1` | 根据具体情况选择 |

### 2. 新枚举定义

```java
public enum BattleType {
    FREE(0),     // 自由战斗（对齐 C++ eBattleType_Free）
    ROOM(1),     // 房间战斗（对齐 C++ eBattleType_Room）
    MATCH(2),    // 匹配战斗（对齐 C++ eBattleType_Match）
    GUIDE1(3),   // 引导1战斗（对齐 C++ eBattleType_Guide1）
    GUIDE2(4);   // 引导2战斗（对齐 C++ eBattleType_Guide2）
}
```

### 3. 协议枚举映射

协议枚举已与 C++ 对齐，Java 枚举更新后自动与协议对齐。

```protobuf
enum BattleType {
    eBattleType_Free = 0;
    eBattleType_Room = 1;
    eBattleType_Match = 2;
    eBattleType_Guide1 = 3;
    eBattleType_Guide2 = 4;
}
```

### 4. 新增方法

#### `BattleType.fromProto(int protoValue)`
从协议枚举值转换为 Java 枚举。

```java
BattleType type = BattleType.fromProto(2); // 返回 MATCH
```

#### `BattleType.toProto()`
将 Java 枚举转换为协议枚举值。

```java
int protoValue = BattleType.MATCH.toProto(); // 返回 2
```

#### `BattleType.fromCode(int code)`
从枚举值转换为 Java 枚举（兼容旧代码）。

```java
BattleType type = BattleType.fromCode(2); // 返回 MATCH
```

#### `BattleType.toRobotAiType()`
对齐 C++ `ERobotAIType` 枚举，根据战斗类型返回对应的 AI 类型。

```java
int aiType = BattleType.FREE.toRobotAiType(); // 返回 1（PvE AI）
int aiType = BattleType.MATCH.toRobotAiType(); // 返回 2（Match AI）
int aiType = BattleType.GUIDE1.toRobotAiType(); // 返回 0（Guide AI）
```

## 迁移步骤

### 步骤 1：更新枚举引用

将所有 `BattleType.PVP`、`BattleType.PVE` 等旧枚举引用更新为新枚举。

**示例**：

```java
// 旧代码
if (battle.getBattleType() == BattleType.PVP) {
    // PVP 逻辑
}

// 新代码（如果是匹配战斗）
if (battle.getBattleType() == BattleType.MATCH) {
    // 匹配战斗逻辑
}

// 新代码（如果是房间战斗）
if (battle.getBattleType() == BattleType.ROOM) {
    // 房间战斗逻辑
}
```

### 步骤 2：更新协议解析代码

协议枚举已与 C++ 对齐，Java 枚举更新后自动与协议对齐。

**示例**：

```java
// 旧代码（可能不正确）
BattleType type = BattleType.fromCode(createBattle.getBattletype().getNumber());

// 新代码（使用 fromProto() 方法）
BattleType type = BattleType.fromProto(createBattle.getBattletype().getNumber());
```

### 步骤 3：更新 AI 类型选择逻辑

如果需要 根据战斗类型选择 AI 类型，使用 `toRobotAiType()` 方法。

**示例**：

```java
// 旧代码（可能不正确）
int aiType = RobotAiConfigManager.AI_TYPE_MATCH; // 默认 Match AI

// 新代码（根据战斗类型选择 AI 类型）
BattleType battleType = battle.getBattleType();
int aiType = battleType.toRobotAiType();
```

## 代码示例

### 示例 1：创建战斗

```java
// 创建自由战斗
BattleInfo battle = enhancedBattleSessionManager.createBattleWithId(
        battleId,
        BattleType.FREE, // 自由战斗
        mapId,
        maxPlayers
);

// 创建匹配战斗
BattleInfo battle = enhancedBattleSessionManager.createBattleWithId(
        battleId,
        BattleType.MATCH, // 匹配战斗
        mapId,
        maxPlayers
);
```

### 示例 2：根据战斗类型选择 AI 类型

```java
// 在 RobotHeroBehaviorTreeFactory.createForHero() 中
var session = RobotBtUtil.sessionOf(heroUnit);
if (session != null) {
    Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(heroUnit.getObjectId());
    if (playerGuid != null && playerGuid > 0 && session.isPlayerAi(playerGuid)) {
        // 对齐 C++ SSHero::ResetAI()：根据战斗类型选择 AI 类型
        int aiType = resolveAiTypeFromBattle(session);
        BehaviorTree cfgTree = RobotAiConfigManager.getInstance().tryBuildBehaviorTreeForHero(heroUnit, aiType);
        if (cfgTree != null) {
            return cfgTree;
        }
    }
}
```

### 示例 3：协议枚举映射

```java
// 协议枚举 → Java 枚举
BattleType type = BattleType.fromProto(createBattle.getBattletype().getNumber());

// Java 枚举 → 协议枚举
int protoValue = battleType.toProto();
```

## 常见问题

### 问题 1：如何判断战斗是 PVP 还是 PVE？

C++ 中不直接区分 PVP 和 PVE，而是根据战斗类型（Free、Room、Match、Guide）来区分。

- 如果需要判断是否为 PVP 战斗，可以检查战斗类型是否为 `MATCH` 或 `ROOM`
- 如果需要判断是否为 PVE 战斗，可以检查战斗类型是否为 `FREE`

### 问题 2：如何判断战斗是单人还是团队？

C++ 中不直接区分单人和团队，而是根据战斗类型（Free、Room、Match、Guide）来区分。

- 如果需要判断是否为单人战斗，可以检查战斗类型是否为 `FREE`
- 如果需要判断是否为团队战斗，可以检查战斗类型是否为 `MATCH` 或 `ROOM`

### 问题 3：引导战斗有什么特殊逻辑？

引导战斗（`GUIDE1` 或 `GUIDE2`）使用特殊的 `GuideBattleEventRule` 来控制：
- 英雄无敌状态
- 建筑可受击状态
- 按事件阶段动态改变可受击目标集合

## 参考文档

- [设计文档](./design.md)
- [任务清单](./tasks.md)
- [C++ 枚举分析](../docs/cpp/cppSrc/SSBattle.h接口分析.md)
