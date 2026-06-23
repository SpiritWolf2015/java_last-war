## Context

C++ `CSSBattle` 的 5.9 节"地图与 NPC 管理"包含 11 个函数。经过代码探索，Java 侧已有 `BattleSpawnSystem.java` 覆盖了其中 6 个函数（出兵逻辑、野怪刷新、野怪死亡）。

**已覆盖（由 `BattleSpawnSystem` 实现）**：
1. `OnBornNPCFunc()` → `BattleSpawnSystem.processGuideBornSoldier()`
2. `DoAltarBornMonster()` → `BattleSpawnSystem.processAltarBornSoldier()`
3. `CheckWildMonsterBorn()` → `BattleSpawnSystem.processCommonWildMonsterBorn()`
4. `DoWildMonsterBorn()` → `BattleSpawnSystem.startCommonWildMonsterBorn()`
5. `StartBornWildMonster()` → `BattleSpawnSystem.spawnWildMonsterNpc()`
6. `DoWildMonsterDead()` → `BattleSpawnSystem.onWildMonsterDead()`

**未覆盖（需要新增）**：
1. `LoadMapData()` — 地图加载（阻挡数据）
2. `LoadMapConfigNpc()` — 静态 NPC 加载
3. `DoNPCBuildDead()` — 建筑死亡处理
4. `SetWildNPCGroupCurEnemy()` — 野怪敌人设置
5. `InitBattleParamCfg()` — 战斗参数初始化

## Goals / Non-Goals

**Goals:**

1. 新增 `BattleMapNpcManager` 类，覆盖未实现的 5 个 C++ 函数。
2. 确保 `BattleMapNpcManager` 与 `BattleSpawnSystem` 职责清晰划分。
3. 为新增方法补充单元测试。
4. 更新 `SceneServerAnalysis/details/map-npc-management.md` 文档。

**Non-Goals:**

- 不重复 `BattleSpawnSystem` 已覆盖的逻辑。
- 不改变 Java 侧已有的 System/Component 架构拆分方式。
- 不修改协议消息格式。

## Decisions

### Decision 1：模块组织方式

**决策**：在 Java 侧新增 `BattleMapNpcManager` 类（位于 `battle.manager` 包），**仅覆盖未实现的 5 个 C++ 函数**。

**理由**：
- `BattleSpawnSystem` 已覆盖出兵、野怪刷新、野怪死亡逻辑，属于"运行态 Spawn 系统"。
- `BattleMapNpcManager` 定位为"地图与 NPC 管理"：地图加载、静态 NPC 加载、建筑死亡、野怪敌人设置、参数初始化。
- 职责划分清晰：`BattleSpawnSystem` 负责心跳驱动的出生/刷新，`BattleMapNpcManager` 负责地图/NPC 管理。

### Decision 2：地图加载对齐（`LoadMapData`）

**决策**：在 `BattleMapNpcManager` 中新增 `loadMapData(int mapId)` 方法，对齐 C++ `LoadMapData()`。

**C++ 逻辑**：
1. 根据 `un32MapID` 获取 `SMapCfg` 地图配置。
2. 获取 `MapStaticData` 地图静态数据。
3. 将静态阻挡、三角阻挡加入 `m_pMoveMgr`。

**Java 对齐要点**：
- Java 侧已有 `GridNavMap`（导航网格），需确认接口是否支持"加入静态阻挡"。
- 若 Java 侧地图加载已在其他地方实现，则 `loadMapData()` 仅作为门面，委托给现有实现。

**风险**：C++ 的 `MapStaticData` 和 `CSSMoveMgr` 阻挡接口与 Java 侧可能不完全对齐，需逐接口确认。

### Decision 3：静态 NPC 加载对齐（`LoadMapConfigNpc`）

**决策**：在 `BattleMapNpcManager` 中新增 `loadMapConfigNpc()` 方法，对齐 C++ `LoadMapConfigNpc()`。

**C++ 逻辑**：
- 根据 `SMapObjCfg` 地图对象配置，遍历所有静态 NPC（基地、炮塔、祭坛）。
- 调用 `AddNPC()` 创建 NPC 对象。

**Java 对齐要点**：
- Java 侧需读取对应的地图配置表（确认配置表名和结构）。
- 调用 `BattleWorldLifecycleService.registerUnit()` 创建 NPC。

### Decision 4：建筑死亡处理对齐（`DoNPCBuildDead`）

**决策**：在 `BattleMapNpcManager` 中新增 `doNpcBuildDead(NPC npc, GameUnit killer)` 方法，对齐 C++ `DoNPCBuildDead()`。

**C++ 逻辑**：
- 若为祭坛兵，更新祭坛出兵数量（`m_cpAltarSev->MinusAltarSolderNumWhenDead()`）。
- 若为祭坛本身，清理祭坛信息（`m_cpAltarSev->RemoveAltarInfoWhenDead()`），触发超级兵提示和出兵逻辑。

**Java 对齐要点**：
- 祭坛状态管理由 `BattleSpawnSystem.AltarBornSoldierState` 维护。
- `doNpcBuildDead()` 需与 `BattleSpawnSystem` 联动，更新祭坛出兵状态。

### Decision 5：野怪敌人设置对齐（`SetWildNPCGroupCurEnemy`）

**决策**：在 `BattleMapNpcManager` 中新增 `setWildNpcGroupCurEnemy(GameUnit master, GameUnit reasonGo)`，对齐 C++ `SetWildNPCGroupCurEnemy()`。

**C++ 逻辑**：
- 设置野怪的当前敌人（用于 AI 仇恨）。

**Java 对齐要点**：
- Java 侧野怪 AI 由 `AIController` 驱动，需确认是否有敌人设置接口。
- 若已有，则确保行为一致；若无，则新增。

### Decision 6：战斗参数初始化对齐（`InitBattleParamCfg`）

**决策**：在 `BattleMapNpcManager` 中新增 `initBattleParamCfg()`，对齐 C++ `InitBattleParamCfg()`。

**C++ 逻辑**：
- 初始化战斗参数配置（野怪刷新延迟、出兵间隔等）。
- 设置 `m_SSVMMgr` 的野怪刷新延迟。
- 设置 `m_SolderSev` 的出生 CD。

**Java 对齐要点**：
- Java 侧 `BattleSession` 已有 `battleRushDelayMillis`（对齐 `eDelay_Solder`）。
- 需确认 `BattleSpawnSystem` 是否已初始化野怪刷新延迟，若未初始化则在 `initBattleParamCfg()` 中设置。

## Risks / Trade-offs

**[Risk] 地图阻挡接口不对齐**
- C++ 使用 `CSSMoveMgr` 管理阻挡，Java 侧使用 `GridNavMap`。
- **Mitigation**：逐接口确认，必要时新增适配层。

**[Risk] 配置表结构不一致**
- 静态 NPC 配置在 C++ 和 Java 侧可能不同。
- **Mitigation**：与配置表负责人确认，确保 Java 侧配置表与 C++ 一致。

**[Risk] 与 BattleSpawnSystem 职责边界不清**
- **Mitigation**：明确 `BattleMapNpcManager` 负责"管理"（加载、初始化、死亡处理），`BattleSpawnSystem` 负责"运行态出生/刷新"。

**[Risk] 重构引入回归**
- **Mitigation**：为每个新增方法补充单元测试；合并前全量运行现有测试套件。

## Open Questions

1. **Java 侧 `GridNavMap` 是否支持"加入静态阻挡"接口？** 需要确认 `LoadMapData()` 的 Java 对应实现位置。
2. **Java 侧的静态 NPC 配置表名是什么？** 需要与 C++ `SMapObjCfg` 对齐。
3. **Java 侧 `AIController` 是否有敌人设置接口？** 需要与 C++ `SetWildNPCGroupCurEnemy()` 对齐。

## Migration Plan

1. 新增 `BattleMapNpcManager` 类（位于 `battle.manager` 包），覆盖未实现的 5 个函数。
2. 逐函数实现：
   - `loadMapData(int mapId)` — 对齐 `LoadMapData()`
   - `loadMapConfigNpc()` — 对齐 `LoadMapConfigNpc()`
   - `doNpcBuildDead(NPC npc, GameUnit killer)` — 对齐 `DoNPCBuildDead()`
   - `setWildNpcGroupCurEnemy(GameUnit master, GameUnit reasonGo)` — 对齐 `SetWildNPCGroupCurEnemy()`
   - `initBattleParamCfg()` — 对齐 `InitBattleParamCfg()`
3. 将 `BattleSession` 中的相关逻辑委托给 `BattleMapNpcManager`。
4. 为新增方法补充单元测试。
5. 更新 `SceneServerAnalysis/details/map-npc-management.md` 文档。
6. 全量运行测试，确保无回归。
