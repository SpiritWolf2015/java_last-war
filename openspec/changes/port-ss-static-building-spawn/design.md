# 静态建筑与祭坛兵刷新：把 LoadMapConfigNpc 接进生产流程

## 1. 现状（Java）

`BattleMapNpcManager#loadMapConfigNpc()`（`BattleMapNpcManager.java:183`）在 `src/main` **零调用点**，
唯一调用方是单测。唯一近似的生产装配点 `BattleSessionRuntimeFactory#configureSession()`（:176-181）只做了：

```java
mapNpcMgr.ensureNavMapLoaded(effectiveMapId, session.getNavMap());   // 只赋值 mapId/navMap
commonWildMonsterConfig.applyToSession(effectiveMapId, session);
```

因此基地 / 箭塔 / 祭坛 / 商店全部没有被创建，世界里只有英雄。

## 2. C++ 原件

- 触发点：`SSBattle.cpp:324`（`eSSBS_Loading` 且全员 `bIfLoadComplete` 之后）→ `LoadMapConfigNpc()`
- 实现：`SSBattle_Scene.cpp:21-33` 遍历 `GetMapObjCfg()`，按 `un32MapID` 匹配后
  `AddNPC(eObjTypeID, un32ObjIdx, cBornPos, cBorDir, n32CampID, 0)`
- 顺序：`LoadMapConfigNpc` 在英雄入场之前

## 3. 决策 1：落点选 bootstrapBattleWorldIfNeeded，而不是 configureSession

Java 侧与 C++「全员 loadComplete 之后」等价的链条是：
`BattleService:1135-1138`（全员 `getLoadComplete()`）→ `enterInProgress`:829 → `bootstrapBattleWorldIfNeeded`:865。
该方法已有 `battle.isInProgressInitialized()` 一次性保护，reenter 路径也会经过它，不会重复创建。

`configureSession()` 在建战时就执行，早于玩家加载完成，与 C++ 时序不一致，不采用。

## 4. 决策 2：线程门禁不新增

`BattleSession#registerUnit`（:1806-1815）内部已走 `gateHelper.guardVoid`，从 bootstrap（非 battle 线程）
调用 `loadMapConfigNpc()` 会被自动转发到 battle 线程，与同方法里已有的 `session.registerUnit(heroUnit)` 口径一致。

## 5. 决策 3：祭坛查表口径只改一行

`BattleSpawnSystem.java:141` 用协议传来的**裸 objIdx**（`VirtualThreadBattleMessageHandler:312` 的 `msg.getIndex()`，
map1001 为 2/3/7/8）查 `unitRegistry`，而静态建筑注册的 key 是
`(battleId << 32) | objIdx`（`BattleRuntimeContext:72`）→ 恒 null。
改为 `unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))`，与创建端
`BattleMapNpcManager:202` 同源。

main 下其余 71 处 `altarId` 用法（`altarBornSoldierStates`、`AltarBornNpcConfigManager#getConfig`、
`setAltarBrokenAboutSuperSolder`）统一用裸 objIdx 且自洽，**不动**。

## 6. 已排除的干扰项

- 配置不缺：`Loaded MapObjConfig: 38 configs across 3 maps`；`Load NPCCfg: total=52` 与 C++ 原件一致
- 下发不缺：`SightSystem#onUnitRegistered`(:441-454)、`SightNotifyService#buildAppearInfo`(:523-547) 对 NPC 无类型过滤
- AI 不缺：`AIController` 已支持 BUILDING（:33-38 / :110 / :451-455 / :1079-1082），C++ 对照 `SSAI_Building.cpp:15-33`
- 不影响既有下发路径：英雄走 bootstrap 手工拼 GOAppear(:1044-1054)，建筑走 registerUnit → onUnitRegistered
