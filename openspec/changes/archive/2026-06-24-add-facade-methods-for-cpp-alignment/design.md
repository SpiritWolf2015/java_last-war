## Context

在 C++ `CSSBattle` 到 Java 的迁移过程中，`BattleSpawnSystem` 已实现 C++ 5.9 节的 6 个函数：
- `OnBornNPCFunc()` → `processGuideBornSoldier(long)`
- `DoAltarBornMonster()` → `processAltarBornSoldier(long)`
- `CheckWildMonsterBorn()` → `processCommonWildMonsterBorn(long)`
- `DoWildMonsterBorn()` → `startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint)`
- `StartBornWildMonster()` → `spawnWildMonsterNpc(...)`
- `DoWildMonsterDead()` → `onWildMonsterDead(NPC)`

但 Java 方法名与 C++ 不一致，导致：
1. 代码审查时难以快速对齐 C++ 源码
2. 调用方（如 `BattleSession`）无法通过方法名直接定位对应的 C++ 函数
3. 不符合"Java 方法名对齐 C++ 函数名"的迁移规范

`BattleMapNpcManager` 已持有 `BattleSpawnSystem` 的引用（`spawnSystem` 字段），可作为统一的门面入口。

## Goals / Non-Goals

**Goals:**
- 在 `BattleMapNpcManager` 中添加 6 个门面方法，命名对齐 C++ `CSSBattle` 5.9 节函数名
- 门面方法内部委托给 `BattleSpawnSystem` 的现有实现，不修改内部逻辑
- 更新分析文档，反映门面方法的存在
- 确保代码可编译、无回归

**Non-Goals:**
- 不修改 `BattleSpawnSystem` 的内部实现逻辑
- 不将 `BattleSpawnSystem` 合并到 `BattleMapNpcManager`
- 不重命名 `BattleSpawnSystem` 的现有方法（保持内部实现的清晰命名）
- 不修改 `BattleSession` 等调用方的代码（调用方可以选择使用新门面方法或继续使用现有方式）

## Decisions

### 决策 1：采用方案 C（门面方法委托）

**选择**：在 `BattleMapNpcManager` 中添加对齐 C++ 命名的门面方法，内部委托给 `BattleSpawnSystem`。

**备选方案**：
- **方案 A**：仅重命名 `BattleSpawnSystem` 的方法 →  rejected：Java 方法名会失去清晰性（如 `doWildMonsterBorn` 不如 `startCommonWildMonsterBorn` 清晰）
- **方案 B**：合并到 `BattleMapNpcManager` → rejected：`BattleSpawnSystem` 有 680 行 + 5 个内部类 + 6 个运行态状态，合并后单文件过大，职责模糊

**理由**：
- 高内聚：对外的 API（`BattleMapNpcManager`）使用 C++ 对齐的命名
- 实现清晰：内部实现保留 Java 风格的方法名，职责明确
- 符合规范：Java 方法名使用 `camelCase`，同时对齐 C++ 语义
- 低风险：纯添加，不修改现有实现逻辑

### 决策 2：修改 `BattleSpawnSystem` 的方法可见性

**选择**：将 `startCommonWildMonsterBorn()` 和 `spawnWildMonsterNpc()` 从 `private` 改为 `public`。

**理由**：
- 这两个方法是 `BattleSpawnSystem` 的内部实现细节，但门面方法需要委托调用它们
- 改为 `public` 不会影响现有调用方（`BattleSession` 不直接调用这两个方法）
- 如果未来需要限制访问，可以考虑改为 `package-private`，但当前阶段改为 `public` 更简单

### 决策 3：门面方法的命名规则

**选择**：使用" C++ 原名 + Java `camelCase` 风格"的混合方式。

**命名映射**：
| C++ 函数名 | Java 门面方法 |
|-------------|--------------|
| `OnBornNPCFunc()` | `onBornNpcFunc(long)` |
| `DoAltarBornMonster()` | `doAltarBornMonster(long)` |
| `CheckWildMonsterBorn()` | `checkWildMonsterBorn(long)` |
| `DoWildMonsterBorn()` | `doWildMonsterBorn(CommonWildMonsterSpawnPoint)` |
| `StartBornWildMonster()` | `startBornWildMonster(...)` |
| `DoWildMonsterDead()` | `doWildMonsterDead(NPC)` |

**理由**：
- 保留 C++ 的动词（`on`、`do`、`check`、`start`），便于对齐
- 使用 Java 的 `camelCase` 风格，符合 Java 规范
- NPC 改为 `Npc`（Java 缩写规范）

## Risks / Trade-offs

### Risk 1：增加一层薄委托，可能有微小性能开销
- **缓解**：Java 内联优化会消除大部分委托开销，实际影响可忽略

### Risk 2：门面方法和 `BattleSpawnSystem` 方法并存，可能导致调用方混淆
- **缓解**：在门面方法的 Javadoc 中明确标注对齐的 C++ 函数名，并更新分析文档

### Risk 3：修改 `BattleSpawnSystem` 的方法可见性，可能破坏封装
- **缓解**：仅修改 2 个方法的可见性，且这两个方法仅被 `BattleSpawnSystem` 自身和新的门面方法调用

### Trade-off：方案 C  vs 方案 A
- **方案 C 优点**：高内聚，对外 API 统一，内部实现清晰
- **方案 C 缺点**：需要写一层薄委托（约 30 行代码）
- **结论**：缺点可接受，优点显著

## Open Questions

无
