# BattleState 枚举迁移指南

## 概述

本文档描述如何从旧的战斗状态枚举迁移到新的 `BattleState` 枚举（与 C++ `ESSBattleState` 对齐）。

**变更日期**：2026-06-20 至 2026-06-23  
**影响范围**：所有使用战斗状态枚举的 Java 代码  
**兼容性**：BREAKING CHANGE - 需要修改所有引用代码

---

## 变更摘要

### 1. 枚举定义位置变更

| 项目 | 旧位置 | 新位置 |
|------|---------|---------|
| 枚举定义 | `BattleInfo.BattleStatus`（内部枚举） | `BattleState.java`（独立枚举文件） |
| 旧枚举文件 | `BattleState.java`（可能存在，内容不同） | 已删除或统一为新定义 |

### 2. 枚举值重命名

| 旧枚举值 | 新枚举值 | C++ 对应 | 说明 |
|-----------|-----------|-----------|------|
| `BattleStatus.WAITING` | `BattleState.SELECTING_HERO` | `eSSBS_SelectHero` | 等待状态改为英雄选择 |
| `BattleStatus.PREPARING` | `BattleState.SELECTING_HERO` | `eSSBS_SelectHero` | 准备状态改为英雄选择 |
| `BattleStatus.IN_PROGRESS` | `BattleState.IN_PROGRESS` | `eSSBS_Playing` | 名称不变，值改变 |
| `BattleStatus.PAUSED` | （已删除） | 无 | 暂停逻辑由 `SessionLifecycleState` 管理 |
| `BattleStatus.FINISHED` | `BattleState.FINISHED` | `eSSBS_Finished` | 名称不变，值改变 |
| `BattleStatus.ABORTED` | `BattleState.FINISHED` | `eSSBS_Finished` | 异常终止改为结束+额外字段 |
| `BattleStatus.CANCELLED` | `BattleState.FINISHED` | `eSSBS_Finished` | 取消改为结束+额外字段 |

### 3. 枚举值变更

| 枚举值 | 旧值 | 新值 | C++ 值 |
|---------|------|------|---------|
| `SELECTING_HERO` | 1 或 2 | **0** | 0 |
| `SELECTING_RUNE` | （不存在） | **1** | 1 |
| `LOADING` | 3 | **2** | 2 |
| `IN_PROGRESS` | 4 | **3** | 3 |
| `FINISHED` | 5 | **4** | 4 |

⚠️ **重要**：枚举值已改变！如果代码中使用了硬编码的数值，必须更新。

---

## 迁移步骤

### 步骤 1：更新导入语句

**旧代码**：
```java
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo.BattleStatus;
```

**新代码**：
```java
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
```

### 步骤 2：更新枚举引用

**旧代码**：
```java
BattleStatus status = battle.getBattleStatus();
if (status == BattleStatus.WAITING) {
    // 处理等待逻辑
}
```

**新代码**：
```java
BattleState state = battle.getBattleStatus(); // 注意：方法名未改变，但返回类型改变
if (state == BattleState.SELECTING_HERO) {
    // 处理英雄选择逻辑
}
```

### 步骤 3：更新枚举值

使用以下映射表更新所有枚举值：

| 旧枚举值 | 新枚举值 |
|-----------|-----------|
| `BattleStatus.WAITING` | `BattleState.SELECTING_HERO` |
| `BattleStatus.PREPARING` | `BattleState.SELECTING_HERO` |
| `BattleStatus.SELECTING_HERO` | `BattleState.SELECTING_HERO` |
| `BattleStatus.SELECTING_RUNE` | `BattleState.SELECTING_RUNE` |
| `BattleStatus.LOADING` | `BattleState.LOADING` |
| `BattleStatus.IN_PROGRESS` | `BattleState.IN_PROGRESS` |
| `BattleStatus.PAUSED` | （删除，使用 `SessionLifecycleState.PAUSED`） |
| `BattleStatus.FINISHED` | `BattleState.FINISHED` |
| `BattleStatus.ABORTED` | `BattleState.FINISHED` |
| `BattleStatus.CANCELLED` | `BattleState.FINISHED` |

### 步骤 4：处理已删除的状态

#### 4.1 处理 `WAITING` 状态

**旧逻辑**：等待玩家加入  
**新逻辑**：战斗创建后直接进入英雄选择阶段（`SELECTING_HERO`）

**代码示例**：
```java
// 旧代码
if (battle.getStatus() == BattleStatus.WAITING) {
    // 等待玩家加入
}

// 新代码
if (battle.getStatus() == BattleState.SELECTING_HERO) {
    // 英雄选择阶段（包含等待玩家加入的逻辑）
}
```

#### 4.2 处理 `CANCELLED` 状态

**旧逻辑**：战斗取消  
**新逻辑**：战斗结束（`FINISHED`）+ 额外字段记录取消原因

**代码示例**：
```java
// 旧代码
battle.setStatus(BattleStatus.CANCELLED);

// 新代码
battle.setStatus(BattleState.FINISHED);
battle.setCancelReason("Player disconnected"); // 添加额外字段
```

#### 4.3 处理 `PAUSED` 状态

**旧逻辑**：战斗暂停  
**新逻辑**：使用 `SessionLifecycleState.PAUSED` 管理会话生命周期

**代码示例**：
```java
// 旧代码
if (battle.getStatus() == BattleStatus.PAUSED) {
    // 处理暂停逻辑
}

// 新代码
if (session.getLifecycleState() == SessionLifecycleState.PAUSED) {
    // 处理会话暂停逻辑
}
```

### 步骤 5：更新协议相关代码

如果协议定义（`.proto` 文件）中使用枚举值，需要确保协议枚举值与 Java 枚举值一致。

**协议定义示例**（`GSToGC.proto`）：
```protobuf
enum BattleState {
    SELECTING_HERO = 0;
    SELECTING_RUNE = 1;
    LOADING = 2;
    IN_PROGRESS = 3;
    FINISHED = 4;
}
```

---

## 常见问题

### Q1：为什么删除 `WAITING` 状态？

**A**：C++ `ESSBattleState` 中无对应状态。战斗创建后直接进入英雄选择阶段，等待玩家加入的逻辑在英雄选择阶段内部处理。

### Q2：为什么删除 `CANCELLED` 状态？

**A**：C++ `ESSBattleState` 中无对应状态。战斗取消被视为一种特殊的结束状态，通过额外字段（如 `cancelReason`）记录取消原因。

### Q3：如何区分正常结束和取消结束？

**A**：在 `BattleInfo` 中添加额外字段（如 `cancelReason`、`endType`），用于区分不同结束类型。

```java
public class BattleInfo {
    private BattleState battleStatus;
    private String cancelReason; // 非空表示取消
    private EndType endType; // 枚举：NORMAL, CANCELLED, TIMEOUT
}
```

### Q4：枚举值改变会影响数据库存储吗？

**A**：如果数据库中存储的是枚举值（整数），则需要执行数据迁移，将旧值映射为新值。

**映射表**：
| 旧值 | 新值 |
|------|------|
| 1（WAITING） | 0（SELECTING_HERO） |
| 2（PREPARING） | 0（SELECTING_HERO） |
| 3（IN_PROGRESS） | 3（IN_PROGRESS） |
| 4（FINISHED） | 4（FINISHED） |
| 5（CANCELLED） | 4（FINISHED） |

### Q5：如何验证迁移正确？

**A**：运行以下测试：
- `BattleStateTest.java`：验证枚举值正确
- `BattleStateIntegrationTest.java`：验证状态转换正确
- `BattleStateDurationTest.java`：验证状态持续时间正确

---

## 代码示例

### 示例 1：创建战斗

**旧代码**：
```java
BattleInfo battle = new BattleInfo();
battle.setStatus(BattleStatus.WAITING);
```

**新代码**：
```java
BattleInfo battle = new BattleInfo();
battle.setStatus(BattleState.SELECTING_HERO);
battle.setSelectHeroDeadline(System.currentTimeMillis() + BattleService.SELECT_HERO_DURATION_MS);
```

### 示例 2：状态转换

**旧代码**：
```java
public void updateBattleStatus(BattleInfo battle) {
    if (battle.getStatus() == BattleStatus.WAITING) {
        if (battle.getAllPlayers().size() >= battle.getMinPlayers()) {
            battle.setStatus(BattleStatus.IN_PROGRESS);
        }
    }
}
```

**新代码**：
```java
public void updateBattleStatus(BattleInfo battle) {
    if (battle.getStatus() == BattleState.SELECTING_HERO) {
        // 英雄选择阶段逻辑
        if (battle.isHeroSelectionComplete()) {
            battle.setStatus(BattleState.SELECTING_RUNE);
        }
    } else if (battle.getStatus() == BattleState.SELECTING_RUNE) {
        // 符文选择阶段逻辑
        if (battle.isRuneSelectionComplete()) {
            battle.setStatus(BattleState.LOADING);
        }
    } else if (battle.getStatus() == BattleState.LOADING) {
        // 加载阶段逻辑
        if (battle.isLoadingComplete()) {
            battle.setStatus(BattleState.IN_PROGRESS);
        }
    }
}
```

### 示例 3：查询战斗状态

**旧代码**：
```java
public List<BattleInfo> getActiveBattles() {
    return battleRepository.findByStatusIn(
        Arrays.asList(BattleStatus.WAITING, BattleStatus.IN_PROGRESS)
    );
}
```

**新代码**：
```java
public List<BattleInfo> getActiveBattles() {
    return battleRepository.findByStatusIn(
        Arrays.asList(BattleState.SELECTING_HERO, BattleState.SELECTING_RUNE, 
                     BattleState.LOADING, BattleState.IN_PROGRESS)
    );
}
```

---

## 检查清单

在完成迁移后，请确认以下事项：

- [ ] 所有 `BattleStatus` 引用已更新为 `BattleState`
- [ ] 所有枚举值已正确映射
- [ ] 已删除的状态（`WAITING`、`CANCELLED`、`PAUSED`）已正确处理
- [ ] 协议定义已更新（如果使用枚举值）
- [ ] 数据库迁移已执行（如果存储枚举值）
- [ ] 所有测试通过
- [ ] 代码已编译通过
- [ ] 已完成集成测试

---

## 联系人

如有问题，请联系：
- **负责人**：[待填写]
- **代码审查人**：[待填写]
- **问题反馈**：[待填写]

---

**文档版本**：1.0  
**最后更新**：2026-06-23
