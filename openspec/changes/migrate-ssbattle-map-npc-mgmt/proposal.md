## Context

C++ `CSSBattle`（SSBattle.h）的 **5.9 地图与 NPC 管理** 模块包含 11 个函数，负责战场地图加载、静态/动态 NPC 出生、野怪刷新、建筑死亡处理等核心逻辑。

这些函数在 C++ 中分布在以下实现文件：
- `SSBattle.cpp`：`LoadMapData()`
- `SSBattle_Scene.cpp`：`LoadMapConfigNpc()`、`DoAltarBornMonster()`、`CheckWildMonsterBorn()`、`DoWildMonsterBorn()`、`StartBornWildMonster()`、`SetWildNPCGroupCurEnemy()`
- `SSBattle_Func.cpp`：`DoNPCBuildDead()`、`DoWildMonsterDead()`、`OnBornNPCFunc()`、`InitBattleParamCfg()`

Java 侧目前已有部分对应实现，但存在以下问题：
1. **逻辑分散**：地图加载、NPC 出生、野怪刷新逻辑散落在多个 System/Service 类中，缺少统一的战场地图与 NPC 管理入口。
2. **与 C++ 行为不完全对齐**：C++ 的野怪刷新逻辑（配置驱动、时间点检查、存活检测）在 Java 侧可能有实现差异。
3. **缺少文档化**：Java 侧的地图与 NPC 管理逻辑没有像 C++ 那样集中说明。

## Goals / Non-Goals

**Goals:**

1. 将 C++ 5.9 节的所有函数逻辑移植到 Java，确保行为对齐。
2. 在 Java 侧建立统一的地图与 NPC 管理模块（ `BattleMapNpcManager` 或类似职责类）。
3. 为移植后的逻辑补充单元测试，覆盖地图加载、NPC 出生、野怪刷新、建筑死亡等场景。
4. 更新 `SceneServerAnalysis/details` 文档，记录 Java 实现的设计决策和迁移提示。

**Non-Goals:**

- 不改变现有 Java 代码的整体架构（如 System/Component 拆分方式）。
- 不修改协议消息格式（仅确保下行消息内容与 C++ 一致）。
- 不处理 5.9 节以外的函数（如 5.10 GameObject 管理、5.11 移动系统等）。

## Scope

本 proposal 覆盖 C++ `SSBattle.h` 5.9 节的全部 11 个函数：

| 函数名 | 实现文件 | 说明 |
|--------|----------|------|
| `LoadMapData(UINT32 un32MapID)` | `SSBattle.cpp` | 加载地图数据（地图配置、静态阻挡、三角阻挡） |
| `LoadMapConfigNpc()` | `SSBattle_Scene.cpp` | 加载地图静态 NPC（基地、炮塔、祭坛） |
| `DoAltarBornMonster(TIME_MILSEC tUTCMilsec)` | `SSBattle_Scene.cpp` | 祭坛出兵心跳 |
| `CheckWildMonsterBorn(TIME_MILSEC tUTCMilsec)` | `SSBattle_Scene.cpp` | 检查野怪刷新 |
| `DoWildMonsterBorn(EWMLevel el, TIME_MILSEC tUTCMilsec)` | `SSBattle_Scene.cpp` | 执行野怪刷新 |
| `StartBornWildMonster(INT32 pointId, const SGameWildMonsterCfg& wmcfg)` | `SSBattle_Scene.cpp` | 在指定野怪点出生野怪 |
| `DoNPCBuildDead(CSSNPC* pNPC, CSSGameUnit* pUnit)` | `SSBattle_Func.cpp` | 建筑类 NPC 死亡处理 |
| `DoWildMonsterDead(CSSNPC* pNPC)` | `SSBattle_Func.cpp` | 野怪死亡处理 |
| `SetWildNPCGroupCurEnemy(CSSGameUnit* pcMasterObj, CSSGameUnit* pcReasonGO)` | `SSBattle_Scene.cpp` | 设置野怪当前敌人 |
| `OnBornNPCFunc(TIME_TICK tTickSpan)` | `SSBattle_Func.cpp` | 普通出兵逻辑 |
| `InitBattleParamCfg()` | `SSBattle_Func.cpp` | 初始化战斗参数配置 |

## Impact

- **新增文件**：
  - `BattleMapNpcManager.java`（地图与 NPC 管理核心类）
  - `BattleMapNpcManagerTest.java`（单元测试）
  - `SceneServerAnalysis/details/map-npc-management.md`（分析文档）

- **修改文件**：
  - `BattleSession.java`：将地图加载、NPC 出生等逻辑委托给 `BattleMapNpcManager`
  - 相关 System 类：如 `NpcSpawnSystem`、`WildMonsterSystem` 等（如果存在）

- **风险**：
  - 地图阻挡数据加载需要与 Java 侧导航网格/阻挡系统对接，可能存在接口差异。
  - 野怪刷新逻辑依赖配置表，需确认 Java 侧配置表结构是否与 C++ 一致。
  - 祭坛出兵逻辑与玩家阵营、祭坛状态相关，需确保状态同步正确。

## References

- C++ 接口分析文档：`java_last-war/docs/cpp/cppSrc/SSBattle.h接口分析.md`（5.9 节）
- C++ 实现文件：
  - `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `SceneServer/SSBattleMgr/SSBattle_Scene.cpp`
  - `SceneServer/SSBattleMgr/SSBattle_Func.cpp`
- Java 现有相关类：
  - `BattleSession.java`
  - `NpcSpawnSystem.java`（如果存在）
  - `WildMonsterSystem.java`（如果存在）
