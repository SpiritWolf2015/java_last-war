## Why

Java 当前的 AI 架构与 C++ 不一致：NPC 类保留了 `processAI` 抽象方法，但所有实现都是空实现（因为 AI 逻辑已统一到 `AIController`）。这导致代码冗余且架构不清晰。需要完全对齐 C++ 的 `CSSGameUnit::OnHeartBeat()` 架构，使 Java 代码更清晰地反映 C++ 的设计意图。

## What Changes

- **重命名** `GameUnit.processHeartbeat()` 为 `onHeartBeat(long, long)`，对齐 C++ `CSSGameUnit::OnHeartBeat()`
- **更新** 所有调用 `processHeartbeat()` 的地方，改为调用 `onHeartBeat()`
- **修改** `NPC` 类覆写 `onHeartBeat()`，在其中调用 `aiController.heartBeat()`（对应 C++ 的 `m_pAI->HeartBeat()`）
- **删除** `NPC.processAI()` 抽象方法和所有实现（包括 `BattleMapNpcManager`、`BattleSpawnSystem`、`SkillEffectFactory` 中的匿名内部类实现）
- **修改** `GameUnit.onHeartBeat()`，移除其中的 AI 调用逻辑（移到 `NPC.onHeartBeat()` 中）
- **修改** `Hero` 类，将 `processHeartbeat()` 重命名为 `onHeartBeat()`，确保不调用 AI 逻辑
- **新增** 单元测试验证 `NPC.onHeartBeat()` 正确调用 `AIController.heartBeat()`

## Capabilities

### New Capabilities
- `heartbeat-architecture-alignment`: 对齐 C++ 心跳架构，统一 GameUnit/NPC/Hero 的心跳处理逻辑，删除冗余的 processAI 抽象方法

### Modified Capabilities

（无现有 capability 的需求变更）

## Impact

- **代码文件**:
  - `GameUnit.java`: 新增 `onHeartBeat()` 方法，修改 `processHeartbeat()` 移除 AI 调用
  - `NPC.java`: 覆写 `onHeartBeat()`，删除 `processAI()` 抽象方法
  - `Hero.java`: 修改 `processHeartbeat()` 确保不调用 AI 逻辑
  - `BattleMapNpcManager.java`: 删除 `createStaticNpc()` 中的 `processAI()` 空实现
  - `BattleSpawnSystem.java`: 删除 `createMonsterNpc()` 等方法中的 `processAI()` 空实现
  - `SkillEffectFactory.java`: 删除 `createSummonNpc()` 中的 `processAI()` 空实现

- **测试文件**:
  - 所有包含 NPC 匿名内部类的测试文件需要删除 `processAI()` 实现

- **架构影响**:
  - 对齐 C++ 的 `CSSGameUnit::OnHeartBeat()` → `CSSNPC::OnHeartBeat()` → `m_pAI->HeartBeat()` 调用链
  - 消除 Java 中的冗余抽象方法 `processAI()`
  - 使 Java 代码更清晰地反映 C++ 的设计意图
