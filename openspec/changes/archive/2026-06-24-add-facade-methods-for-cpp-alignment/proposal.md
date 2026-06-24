## Why

在 C++ 到 Java 迁移过程中，`BattleSpawnSystem` 已实现 C++ `CSSBattle` 5.9 节的 6 个函数，但 Java 方法名与 C++ 不一致（如 `processGuideBornSoldier` vs `OnBornNPCFunc`）。这导致：
1. 代码审查时难以快速对齐 C++ 源码
2. `BattleSession` 等调用方无法直接使用方法名定位对应的 C++ 函数
3. 不符合"Java 方法名对齐 C++ 函数名"的迁移规范

## What Changes

- 在 `BattleMapNpcManager` 中添加 6 个门面方法，命名对齐 C++ `CSSBattle` 5.9 节函数名
- 门面方法内部委托给 `BattleSpawnSystem` 的现有实现
- 将 `BattleSpawnSystem` 的 2 个 `private` 方法改为 `public`，以支持委托调用
- 更新分析文档 `details/map-npc-management.md`，反映门面方法的存在

### 新增的门面方法（`BattleMapNpcManager`）

| C++ 函数名 | Java 门面方法 | 委托给 `BattleSpawnSystem` 的方法 |
|-------------|--------------|-----------------------------------|
| `OnBornNPCFunc()` | `onBornNpcFunc(long)` | `processGuideBornSoldier(long)` |
| `DoAltarBornMonster()` | `doAltarBornMonster(long)` | `processAltarBornSoldier(long)` |
| `CheckWildMonsterBorn()` | `checkWildMonsterBorn(long)` | `processCommonWildMonsterBorn(long)` |
| `DoWildMonsterBorn()` | `doWildMonsterBorn(CommonWildMonsterSpawnPoint)` | `startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint)` |
| `StartBornWildMonster()` | `startBornWildMonster(...)` | `spawnWildMonsterNpc(...)` |
| `DoWildMonsterDead()` | `doWildMonsterDead(NPC)` | `onWildMonsterDead(NPC)` |

## Capabilities

### New Capabilities
- `map-npc-manager-facade`: 在 `BattleMapNpcManager` 中提供对齐 C++ 命名的门面方法，用于地图 NPC 管理相关的出兵、野怪刷新、野怪死亡等操作的统一入口

### Modified Capabilities
<!-- 无现有 capability 需要修改 -->

## Impact

### 代码影响
- **修改文件**：
  - `BattleMapNpcManager.java` - 新增 6 个门面方法
  - `BattleSpawnSystem.java` - 将 `startCommonWildMonsterBorn()` 和 `spawnWildMonsterNpc()` 从 `private` 改为 `public`
  - `details/map-npc-management.md` - 更新文档，反映门面方法

### API 影响
- 对 `BattleSession` 等调用方：**无破坏性变更**。`BattleMapNpcManager` 已有 `spawnSystem` 引用，调用方可以继续使用现有方法，也可以选择使用新的门面方法
- 新的门面方法为 `public`，可被 `BattleSession` 直接调用（替代当前通过 `BattleMapNpcManager` 调用 `spawnSystem` 的方式）

### 依赖影响
- **无新依赖**

### 风险
- **低风险**：此变更为纯添加（新增门面方法），不修改现有实现逻辑
- **回归风险**：低，因为内部实现完全委托给已测试的 `BattleSpawnSystem` 方法
