---
status: current
owner: lastwar-docs
token: ss
updated: 2026-12-08
---

# 地图与 NPC 管理模块分析文档

> 本文档记录 Java `BattleMapNpcManager` 的设计决策、关键函数、算法语义、技术细节，以及与 C++ 5.9 节的对齐情况和已知差异。

## 1. 概述

C++ `CSSBattle` 的 5.9 节"地图与 NPC 管理"包含 11 个函数。Java 侧的实现分为两个类：

| 职责 | Java 类 | 对齐的 C++ 函数 |
|------|---------|------------------|
| 地图加载、静态 NPC 加载、建筑死亡处理、野怪敌人设置、战斗参数初始化 | `BattleMapNpcManager` | `LoadMapData()`, `LoadMapConfigNpc()`, `DoNPCBuildDead()`, `SetWildNPCGroupCurEnemy()`, `InitBattleParamCfg()` |
| 出兵逻辑、野怪刷新、野怪死亡处理 | `BattleSpawnSystem` | `OnBornNPCFunc()`, `DoAltarBornMonster()`, `CheckWildMonsterBorn()`, `DoWildMonsterBorn()`, `StartBornWildMonster()`, `DoWildMonsterDead()` |

## 2. 设计决策

### 2.1 模块组织方式

**决策**：将 5.9 节的 11 个函数拆分为两个类：
- `BattleSpawnSystem`：负责运行态的出生/刷新逻辑（心跳驱动）
- `BattleMapNpcManager`：负责地图/NPC 管理（加载、初始化、死亡处理）

**理由**：
- `BattleSpawnSystem` 已有大量运行态状态（祭坛出兵状态、野怪刷新点等），属于"系统"层
- `BattleMapNpcManager` 定位为"管理器"，负责一次性初始化和事件处理
- 职责清晰：`BattleSpawnSystem` 驱动心跳，`BattleMapNpcManager` 处理管理事件

### 2.2 与 `BattleSpawnSystem` 的边界

- `BattleSpawnSystem` 负责：
  - 祭坛出兵心跳（`processAltarBornSoldier()`）
  - 野怪刷新心跳（`processCommonWildMonsterBorn()`）
  - 引导出兵心跳（`processGuideBornSoldier()`）
  - 野怪死亡回写（`onWildMonsterDead()`）
  - 祭坛兵死亡回写（`onAltarBornSoldierDead()`）

- `BattleMapNpcManager` 负责：
  - 地图数据加载（`loadMapData()`）
  - 静态 NPC 加载（`loadMapConfigNpc()`）
  - 建筑死亡处理（`doNpcBuildDead()`）
  - 野怪敌人设置（`setWildNpcGroupCurEnemy()`）
  - 战斗参数初始化（`initBattleParamCfg()`）

- 交互方式：
  - `BattleUnitEventBridgeService` 在 NPC 死亡时调用 `BattleMapNpcManager.doNpcBuildDead()`
  - `BattleMapNpcManager.doNpcBuildDead()` 内部调用 `BattleSpawnSystem` 的方法更新运行状态

## 3. 关键函数与算法语义

### 3.1 `loadMapData(int mapId)`（对齐 C++ `LoadMapData()`）

**C++ 逻辑**（见 SSBattle.cpp:497-530）：
1. 根据 `un32MapID` 获取 `SMapCfg` 地图配置
2. 获取 `MapStaticData` 地图静态数据
3. 将静态阻挡、三角阻挡加入 `m_pMoveMgr`

**Java 实现**：
- 通过 `ApplicationContextProvider.getBean(NavMapManager.class)` 获取 Spring 管理的 `NavMapManager`
- `NavMapManager.getNavMap(mapId)` 从 C++ `.map` 二进制文件加载静态阻挡数据，构造 `GridNavMap`
- `GridNavMap` 自动包含 `staticBlocked` 方块阻挡和 `staticTriBlocks` 三角阻挡
- 将 `GridNavMap` 通过 `session.setNavMap(navMap)` 设置到 `BattleSession`

**技术细节**：
- `NavMapManager` 是 `@Component`（Spring Bean），而 `BattleMapNpcManager` 非 Spring 管理，通过 `ApplicationContextProvider` 桥接获取
- 地图文件格式：`[int32 mapId][int32 width][int32 height][byte[width*height] block]`（对齐 C++ `MapStaticData`）
- `MapFileNavMapLoader.loadFromFile()` 自动从方块阻挡派生三角阻挡（对齐 C++ `SSCfgMgr::LoadMapStaticData`）
- 若 `NavMapManager` 不可用（未初始化），fallback 到 `GridNavMap.createDefaultBattleMap()`

**TODO**：
- 读取地图配置 `SMapCfg`（Java 侧配置表名待确认，用于地图元信息如名字、大小）
- 读取地图静态 NPC 配置 `SMapObjCfg`（后续由 `loadMapConfigNpc()` 消费）

### 3.2 `loadMapConfigNpc()`（对齐 C++ `LoadMapConfigNpc()`）

**C++ 逻辑**（见 SSBattle_Scene.cpp）：
1. 根据 `SMapObjCfg` 地图对象配置，遍历所有静态 NPC（基地、炮塔、祭坛）
2. 调用 `AddNPC()` 创建 NPC 对象，设置位置和方向

**Java 实现**：
- 当前返回 `false`，因为 Java 侧尚不存在对应 C++ `SMapObjCfg` 的配置表管理器
- 实现方案已文档化（见代码中的 TODO 实现计划）：
  1. 创建 `MapObjConfigManager`，从 `map/SS_MapObjConfig.xml` 加载配置
  2. 遍历配置，为每个静态 NPC 调用 `session.registerUnit(npc)` 创建 NPC
  3. 祭坛类 NPC（`eNPCChild_BUILD_Altar`）需要标记 `markAsAltarBuildingForIcon()`

**技术细节**：
- 需要 `UnitConfigManager` 提供按 `unitTypeId` 获取基础属性的能力
- NPC 创建流程参考 `BattleSpawnSystem.spawnAltarBornNpc()`：
  1. `new NPC(objGuid, npcTypeId, name, camp, ...)`
  2. 设置位置、方向
  3. `session.registerUnit(npc)`（内部会调用 `UnitConfigManager.applyTo()` 配置属性）

### 3.3 `doNpcBuildDead(NPC npc, GameUnit killer)`（对齐 C++ `DoNPCBuildDead()`）

**C++ 逻辑**（见 SSBattle_Func.cpp:38-66）：
1. 若 NPC 的 `belongAltar` > 0（祭坛兵死亡）：
   - 委托 `m_cpAltarSev->MinusAltarSolderNumWhenDead(belongAltar)` 减少出兵计数
2. 若 NPC 是建筑且 `eNPCChild_BUILD_Altar`（祭坛本体死亡）：
   - 将祭坛从 altar info 中移除 `m_cpAltarSev->RemoveAltarInfoWhenDead(objGuid)`
   - 获取该祭坛对应的路径ID和祭坛索引 `GetSSAltarBelongPathCfg(mapId, objGuid, altarIdx)`
   - 若 pathId > 0 且 altarIdx 非空：
     - 广播 "超级兵即将出发" 提示 `BroadTipsByType(eTips_SuperNPCBorn)`
     - 设置超级兵出兵标记 `m_SolderSev->SetAltarBrokenAboutSuperSolder(pathId, objGuid, altarIdx)`

**Java 实现**：
- 已实现祭坛兵死亡处理：调用 `BattleSpawnSystem.onAltarBornSoldierDead(npc)`
- 已实现祭坛本身死亡处理：调用 `BattleSpawnSystem.removeAltarBornSoldierState((int) altarObjGuid)`
- TODO 4.4：获取 pathId 和 altarIdx（需要从 `AltarBornNpcConfigManager` 查询）
- TODO 4.5：广播 "超级兵即将出发" 提示（需要在 `BattleNotifyService` 中添加 `broadcastGameTips` 方法）
- TODO 4.6：设置超级兵出兵标记（需要在 `BattleSpawnSystem` 中添加 `setAltarBrokenAboutSuperSolder` 方法）

### 3.4 `setWildNpcGroupCurEnemy(GameUnit master, GameUnit reasonGo)`（对齐 C++ `SetWildNPCGroupCurEnemy()`）

**C++ 逻辑**（见 SSBattle_Scene.cpp:337-389）：
1. 若 masterObj 为 null → 返回 false
2. 若不是野怪 NPC（`!pNpc->IfWildNPC()`）→ 返回 false
3. 若 reasonGo 不为 null：
   - 若 reasonGo 对 master 不是敌人（`!pcReasonGO->IfEnemy(pcMasterObj)`）→ 返回 false
   - 设置当前敌人 `SetCurEnemyGUID()`，将 reasonGo 所在组加入仇人列表
4. 若 reasonGo 为 null → 清除当前敌人（野怪归位 `eGuardState_Sleep`）

**Java 实现**：
- 已实现参数校验和野怪判断（`npc.getObjectType() == GameObjectType.MONSTER`）
- 已实现敌我判断（通过 `GameObjectCamp` 比较阵营）
- TODO 5.5：设置/清除敌人仇恨目标，需要通过 AI Controller 实现：
  - `ai.setTargetEnemy(reasonGo)` 设置攻击目标
  - `ai.clearTargetEnemy()` 清除攻击目标，野怪进入巡逻/归位状态

### 3.5 `initBattleParamCfg()`（对齐 C++ `InitBattleParamCfg()`）

**C++ 逻辑**：
1. 初始化野怪刷新延迟（`m_SSVMMgr->SetWildMonsterDelayBorn()`）
2. 初始化出兵间隔（`m_SolderSev->SetNPCNextBornCDMisec()`）

**Java 实现**：
- 已委托给 `CommonWildMonsterConfigManager.getInstance().applyToSession(mapId, session)`
- 该函数会设置野怪等级延迟和战斗冲线延迟，已对齐 C++ 行为

## 4. 与 C++ 5.9 节的对齐情况和已知差异

### 4.1 已对齐的函数

以下函数已由 `BattleSpawnSystem` 实现，`BattleMapNpcManager` 提供对齐 C++ 命名的门面方法：

| C++ 函数名 | Java 门面方法（BattleMapNpcManager） | Java 实现（BattleSpawnSystem） |
|-------------|--------------------------------------|-------------------------------|
| `OnBornNPCFunc()` | `onBornNpcFunc(long)` | `processGuideBornSoldier(long)` |
| `DoAltarBornMonster()` | `doAltarBornMonster(long)` | `processAltarBornSoldier(long)` |
| `CheckWildMonsterBorn()` | `checkWildMonsterBorn(long)` | `processCommonWildMonsterBorn(long)` |
| `DoWildMonsterBorn()` | `doWildMonsterBorn(CommonWildMonsterSpawnPoint)` | `startCommonWildMonsterBorn(CommonWildMonsterSpawnPoint)` |
| `StartBornWildMonster()` | `startBornWildMonster(...)` | `spawnWildMonsterNpc(...)` |
| `DoWildMonsterDead()` | `doWildMonsterDead(NPC)` | `onWildMonsterDead(NPC)` |

**设计说明**（方案 C：门面方法委托）：
- `BattleMapNpcManager` 作为对外 API 的统一入口，提供对齐 C++ 命名的门面方法
- 门面方法内部委托给 `BattleSpawnSystem` 的对应实现，不修改内部逻辑
- 此设计保持 `BattleSpawnSystem` 的独立性和职责清晰，同时提供符合迁移规范的 API 命名

### 4.2 部分对齐的函数

以下函数已由 `BattleMapNpcManager` 实现，但部分逻辑待完善：

1. `LoadMapData()` - 骨架已实现，待完善地图静态数据加载
2. `LoadMapConfigNpc()` - 骨架已实现，待完善静态 NPC 配置读取
3. `DoNPCBuildDead()` - 基本逻辑已实现，待完善超级兵提示和出兵逻辑
4. `SetWildNPCGroupCurEnemy()` - 骨架已实现，待完善野怪 AI 敌人设置
5. `InitBattleParamCfg()` - 已委托给 `CommonWildMonsterConfigManager`，基本对齐

### 4.3 已知差异

1. **地图静态数据加载**：
   - C++ 使用 `CSSCfgMgr::GetSSCfgInstance().GetMapStaticDataByMapID()` 读取地图静态数据
   - Java 侧可能使用不同的配置管理器，需要进一步确认

2. **超级兵提示和出兵逻辑**：
   - C++ 使用 `BroadTipsByType(eTips_SuperNPCBorn)` 触发提示
   - C++ 使用 `m_SolderSev->SetAltarBrokenAboutSuperSolder()` 触发超级兵出兵
   - Java 侧尚未实现这些逻辑，需要后续添加

3. **野怪 AI 敌人设置**：
   - C++ 使用 `SetWildNPCGroupCurEnemy()` 设置野怪当前敌人
   - Java 侧 `AIController` 可能已有类似接口，需要进一步确认

## 5. 迁移提示

1. **配置表对齐**：需要确保 Java 侧的配置表结构与 C++ 一致，特别是静态 NPC 配置和地图静态数据。

2. **接口对齐**：需要确保 Java 侧的 `GridNavMap`、`BattleWorldLifecycleService`、`AIController` 等接口与 C++ 的行为一致。

3. **测试覆盖**：建议为 `BattleMapNpcManager` 的每个方法补充单元测试，特别是地图加载、静态 NPC 创建、建筑死亡处理等场景。

## 6. 集成点与数据流

### 6.1 生产环境初始化流程

```
EnhancedBattleSessionManager.createBattleWithId()
  → BattleSessionRuntimeFactory.createStartedRuntime()
    → configureSession()
      ├─ battleSession.setMapId(mapId)          // 仅存储 mapId
      ├─ navMapManager.getNavMap(mapId)          // 加载 .map 二进制文件
      ├─ battleSession.setNavMap(navMap)
      ├─ mapNpcMgr.ensureNavMapLoaded(mapId, navMap)  // 同步内部状态
      └─ CommonWildMonsterConfigManager.applyToSession(mapId, session)  // 野怪配置
```

### 6.2 `setMapId()` 设计原则

`BattleSession.setMapId()` 仅存储 mapId 值，**不触发任何副作用**（不调用 `loadMapData`/`initBattleParamCfg` 等）。原因：

1. **避免重复初始化**：`configureSession()` 已通过 `NavMapManager` 和 `CommonWildMonsterConfigManager` 完成初始化
2. **测试隔离**：测试代码直接调用 `setMapId(1000)` 不应触发 XML 配置中的野怪刷怪点加载
3. **职责清晰**：setter 是纯数据操作，初始化是工厂的职责

### 6.3 `ensureNavMapLoaded()` vs `loadMapData()`

| 方法 | 用途 | navMap 来源 |
|------|------|-------------|
| `ensureNavMapLoaded(mapId, navMap)` | 工厂流程中使用，接受已创建的 navMap | 工厂传入 |
| `loadMapData(mapId)` | 独立调用时使用，通过 `ApplicationContextProvider` 获取 | `NavMapManager` |

## 7. 后续工作

1. `loadMapData()`：读取 `SMapCfg` 地图元信息（Java 侧暂无对应配置表）
2. `loadMapConfigNpc()`：创建 `MapObjConfigManager` 读取 `SS_MapObjConfig.xml`（暂无此 XML）
3. `broadcastGameTips()`：编译 `GSToGC.GameTips` protobuf 消息
4. 补充 `doNpcBuildDead()` 中超级兵出兵逻辑的完整 tick 实现（`processSuperSolderBorn`）
5. 常规小兵波次（`processSoldierWave`）尚未实现；C++ 考古结论见 `09-出兵系统-小兵刷新触发与出生点.md`（`SSSolderSev` + `CSSBattle::OnBornNPCFunc` 的波次语义、全局单 CD 被逐 path 覆盖的 bug-兼容行为、死代码清单）
