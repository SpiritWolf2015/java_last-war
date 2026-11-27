## Why

Unity 联调实测：进战斗后半小时，地图上**没有炮台 / 基地 / 祭坛，也没有小兵**。

根因不在数据、不在下发，而在**驱动没接**：

```
BattleMapNpcManager.loadMapConfigNpc()   // BattleMapNpcManager.java:183
```

**全仓库 `src/main` 零调用点**，唯一调用方是单测（`BattleMapNpcManagerTest.java:112/120/146/386/407/427`）。
唯一近似的生产装配点 `BattleSessionRuntimeFactory.configureSession()`（:176-181）只做了两件事：

```java
mapNpcMgr.ensureNavMapLoaded(effectiveMapId, session.getNavMap());   // 只赋值 mapId/navMap，不建 NPC
commonWildMonsterConfig.applyToSession(effectiveMapId, session);
```

C++ 的触发点是 `SSBattle.cpp:324`（`eSSBS_Loading` 且全员 `bIfLoadComplete` 之后）→
`LoadMapConfigNpc()`（`SSBattle_Scene.cpp:21-33`）遍历 `GetMapObjCfg()` 按 `un32MapID` 匹配后
`AddNPC(eObjTypeID, un32ObjIdx, cBornPos, cBorDir, n32CampID, 0)` 建基地/箭塔/祭坛/商店。
Java 侧没有对应触发点。

日志实证（`logs/scene-server.log` 2026-10-27，battleId=1793074690286，mapId=1001）：

- `BATTLE_TICK` 起始 `units=6`（只有 6 个英雄，0 个静态建筑）
- `grep 'loadMapConfigNpc' = 0`、`grep '[BASE] registered' = 0`、`grep 'static-npc' = 0`
- 但 `Loaded MapObjConfig: 38 configs across 3 maps`、`Load NPCCfg: total=52`
  （与 C++ `conf/CSBattleMgr/NPCCfg.xml` 的 52 条一致，含 21004/21006/21008）
  → **配置与分类数据都不缺，纯粹是没人调用**

连带后果：

1. 炮台/箭塔不存在 → 看不见、不攻击（`AIController` 的 BUILDING 策略、`SightSystem`/`SightNotifyService`
   对 NPC 均无类型过滤，属"建出来就会显示、就会打"）
2. 祭坛不存在 → 祭坛兵（小兵）无源；且 `BattleSpawnSystem.java:141` 还有第二处缺口
3. 基地不存在 → 推基地结束战斗永不触发，结算 `bulidguid` 恒 0
   （`BattleMapNpcManager#baseBuildingCampByGuid` 为空，本次 `battle-finish-rules` 的连带影响）

第二处缺口（同源，必须一起修）：

```java
// BattleSpawnSystem.java:141
GameUnit altarUnit = unitRegistry.getUnit(altarId);   // altarId 是协议裸 objIdx（map1001: 2/3/7/8）
```

`altarId` 来自 `VirtualThreadBattleMessageHandler.java:312` 的 `msg.getIndex()`，是 `SS_MapObjConfig.xml`
的 ObjIdx 同域值；而静态建筑注册进 `unitRegistry` 的 key 是
`BattleRuntimeContext.nextStaticNpcObjGuid(objIdx) = (battleId << 32) | objIdx` —— 两者不同域，
`getUnit` 恒返回 null。即使第一处修好，祭坛兵仍出不来。

## What Changes

- 在 `BattleService#bootstrapBattleWorldIfNeeded`（:865，对应 C++ `loadComplete` 后的时点）内、
  **英雄创建循环之前**调用 `session.getMapNpcManager().loadMapConfigNpc()`，对齐
  C++ `LoadMapConfigNpc` 先于英雄入场的顺序；该方法已有 `isInProgressInitialized()` 一次性保护
- `BattleSpawnSystem.java:141` 改为按创建端同源规则查表：
  `unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))`
  （`BattleSession.java:2157` 是与 `BattleMapNpcManager.java:202` 同源的 public 委托）。
  **只改这一行**：main 下其余 71 处 `altarId` 用法统一用裸 objIdx 且自洽，不得一并改动
- 补定向测试：战斗开局后静态建筑被创建（含基地登记日志）、祭坛兵状态能被登记
- 无需额外线程门禁：`BattleSession#registerUnit`（:1806-1815）内部已走 `gateHelper.guardVoid`，
  从 bootstrap 调用会被自动转发到 battle 线程

## Capabilities

### New Capabilities

- `battle-static-building-spawn`：战斗开局按 `MapObjCfg` 创建静态建筑（基地 / 箭塔 / 祭坛 / 商店）
  并注册进战斗世界，是祭坛兵刷新与"推基地结束"的前置

### Modified Capabilities

- `battle-finish-rules`：基地存在后"推基地结束"才可能触发，结算 `bulidguid` 才有值（规则本身不变）

## Impact

- 改 `scene-server/.../battle/service/BattleService.java`（bootstrap 内加一次调用）
- 改 `scene-server/.../battle/system/BattleSpawnSystem.java`（1 行查表口径）
- 行为影响：开局后世界里会多出十余个静态建筑（`BATTLE_TICK units` 从 6 起显著增大），
  客户端将看到炮台/基地/祭坛；小兵开始刷新；炮台开始攻击（AI 与视野链路无需改动）
- 风险：建筑创建后 `npcCate=3` 会使其 `objectType` 变为 BUILDING，AI 分型、站桩、仇恨口径随之改变；
  需实测确认 `SSAI_Building` 语义（C++ `SSAI_Building.cpp:15-33`：无普攻技能的塔不开火、地图塔不打野怪）
- 回归：`mvn -pl scene-server test`、`BattleMapNpcManagerTest`、`BattleFinishRulesServiceTest`，
  再 Unity 实测：能看到炮台与小兵，炮台会攻击
