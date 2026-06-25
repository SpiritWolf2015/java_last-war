# 心跳架构对齐：C++ OnHeartBeat() 到 Java onHeartBeat() 迁移记录

> **更新时间**：2026-06-24  
> **对应改造**：align-cpp-heartbeat-architecture  
> **状态**：进行中（编译验证已完成，单元测试待修复）

---

## 1. 改造背景

Java 当前的 AI 架构与 C++ 不一致：
- C++ 架构：`CSSGameUnit::OnHeartBeat()` → `CSSNPC::OnHeartBeat()` → `m_pAI->HeartBeat()`
- Java 原有架构：`GameUnit.processHeartbeat()` + `NPC.processAI()` 抽象方法

问题：
1. Java 中 `NPC.processAI()` 是抽象方法，但所有实现都是空实现（因为 AI 逻辑已统一到 `AIController`）
2. 方法命名不一致：`processHeartbeat` vs C++ 的 `OnHeartBeat`
3. 代码冗余且架构不清晰

---

## 2. 改造内容

### 2.1 方法重命名

| 类 | 原方法 | 新方法 | 对齐 C++ |
|---|---|---|---|
| `GameUnit` | `processHeartbeat(long, long)` | `onHeartBeat(long, long)` | `CSSGameUnit::OnHeartBeat()` |
| `NPC` | 重写 `onHeartBeat(long, long)` | 重写 `onHeartBeat(long, long)` | `CSSNPC::OnHeartBeat()` |
| `Hero` | `processHeartbeat(long, long)` | `onHeartBeat(long, long)` | `CSSHero::OnHeartBeat()` |

### 2.2 AI 逻辑迁移

**C++ 调用链**：
```
CSSGameUnit::OnHeartBeat(t, span)
  → CSSNPC::OnHeartBeat(t, span)
    → m_pAI->HeartBeat(t, span)
```

**Java 改造后调用链**：
```
GameUnit.onHeartBeat(currentTime, deltaTime)
  → NPC.onHeartBeat(currentTime, deltaTime)  // NPC 重写
    → aiController.heartBeat(currentTime, tickSpan)  // AI 逻辑
```

**关键修改**：
1. `GameUnit.onHeartBeat()` - 只保留恢复、移动、死亡检查逻辑（不调用 AI）
2. `NPC.onHeartBeat()` - 调用父类逻辑 + 调用 `aiController.heartBeat()`
3. `Hero.onHeartBeat()` - 调用父类逻辑（不调用 AI，因为英雄是玩家控制的）
4. 删除 `NPC.processAI()` 抽象方法和所有实现

### 2.3 文件修改清单

#### 主代码文件
- `GameUnit.java` - 重命名方法，移除 AI 调用逻辑
- `NPC.java` - 重写 `onHeartBeat()`，删除 `processAI()` 抽象方法
- `Hero.java` - 重命名方法
- `BattleMapNpcManager.java` - 删除 `processAI()` 空实现
- `BattleSpawnSystem.java` - 删除 `processAI()` 空实现
- `SkillEffectFactory.java` - 删除 `processAI()` 空实现

#### 测试文件（18个）
所有包含 NPC 匿名内部类的测试文件需要删除 `processAI()` 实现，并将 `processHeartbeat()` 调用改为 `onHeartBeat()`。

---

## 3. JavaDoc 注释更新

### 3.1 GameUnit.onHeartBeat()

```java
/**
 * 处理心跳（对齐 C++ CSSGameUnit::OnHeartBeat()）
 * <p>C++ 逻辑：检查生命周期 → 检查死亡状态 → 检查异常状态 → 调用 m_pAI->HeartBeat()
 * <p>Java 实现：恢复逻辑 → 移动逻辑 → 死亡检查（AI 逻辑移到 NPC.onHeartBeat() 中）
 */
@Override
public void onHeartBeat(long currentTime, long deltaTime) {
    // ...
}
```

### 3.2 NPC.onHeartBeat()

```java
/**
 * 处理心跳（对齐 C++ CSSNPC::OnHeartBeat()）
 * <p>C++ 逻辑：检查生命周期 → 调用 m_pAI->HeartBeat()
 * <p>Java 实现：调用父类逻辑 → 调用 aiController.heartBeat()（对应 C++ 的 m_pAI->HeartBeat()）
 */
@Override
public void onHeartBeat(long currentTime, long deltaTime) {
    // ...
}
```

### 3.3 Hero.onHeartBeat()

```java
/**
 * 处理心跳（对齐 C++ CSSHero::OnHeartBeat()）
 * <p>英雄是玩家控制的，不需要 AI 逻辑
 */
@Override
public void onHeartBeat(long currentTime, long deltaTime) {
    // ...
}
```

---

## 4. 编译验证

### 4.1 编译状态

- **第一次编译**：失败
  - 错误：`NPC.java` 直接访问 `GameUnit.aiController` private 字段
  - 修复：使用 `getAiController()` getter 方法
  
- **第二次编译**：失败
  - 错误：`NPC.java` 找不到 `AIController` 类
  - 修复：添加 `import com.gzc.just.play.last.war.sceneserver.ai.AIController;`
  
- **第三次编译**：成功 ✅

### 4.2 单元测试状态

- **测试编译**：失败
  - 错误：16 处测试代码中直接实例化抽象类 `NPC`
  - 需要修复：将 `new NPC(...)` 改为 `new NPC(...) { }` 匿名内部类
  
- **待修复测试文件**：
  1. `RobotBuyItemAbsorbPrepareSkillTest.java` (1处)
  2. `AltarBornSoldierSpawnTest.java` (2处)
  3. `AIManagerTest.java` (2处) ✅ 已修复
  4. `BattleUnitTickSystemTickTest.java` (1处)
  5. `VirtualThreadBattleMessageHandlerGoodsAbsorbTest.java` (1处)
  6. `AIControllerNpcStrategyTest.java` (1处)
  7. `RobotHighFreqNodesSemanticTest.java` (6处)
  8. `BattleWorldLifecycleServiceTest.java` (2处)

---

## 5. 架构对齐验证

### 5.1 C++ 与 Java 对应关系

| C++ 类/方法 | Java 类/方法 | 状态 |
|---|---|---|
| `CSSGameUnit::OnHeartBeat()` | `GameUnit.onHeartBeat()` | ✅ 已对齐 |
| `CSSNPC::OnHeartBeat()` | `NPC.onHeartBeat()` | ✅ 已对齐 |
| `CSSHero::OnHeartBeat()` | `Hero.onHeartBeat()` | ✅ 已对齐 |
| `m_pAI->HeartBeat()` | `aiController.heartBeat()` | ✅ 已对齐 |
| `NPC::ProcessAI()` | (已删除) | ✅ 已删除 |

### 5.2 调用链对比

**C++ 调用链**：
```
Battle.HeartBeat()
  → for each unit:
    → CSSGameUnit::OnHeartBeat(t, span)
      → if (CSSNPC* npc = dynamic_cast<CSSNPC*>(unit)):
        → CSSNPC::OnHeartBeat(t, span)
          → m_pAI->HeartBeat(t, span)
```

**Java 调用链**：
```
BattleUnitTickSystem.tick()
  → for each unit:
    → unit.onHeartBeat(currentTime, deltaTime)
      → if (unit instanceof NPC):
        → NPC.onHeartBeat(currentTime, deltaTime)
          → super.onHeartBeat()  // GameUnit.onHeartBeat()
          → aiController.heartBeat(currentTime, tickSpan)
```

---

## 6. 后续工作

- [ ] 修复单元测试中的 NPC 实例化问题（16处）
- [ ] 运行单元测试验证无 regression
- [ ] 手动测试验证：静态 NPC AI 行为不变
- [ ] 手动测试验证：野怪 NPC AI 行为不变
- [ ] 手动测试验证：召唤 NPC AI 行为不变
- [ ] 手动测试验证：英雄行为不变（无 AI 逻辑执行）

---

## 7. 参考资料

- C++ 源码：`SSGameUnit.h/cpp`、`SSNPCHandler.h/cpp`、`SSHero.h/cpp`
- Java 源码：`GameUnit.java`、`NPC.java`、`Hero.java`
- 改造提案：`openspec/changes/align-cpp-heartbeat-architecture/proposal.md`
- 任务跟踪：`openspec/changes/align-cpp-heartbeat-architecture/tasks.md`
