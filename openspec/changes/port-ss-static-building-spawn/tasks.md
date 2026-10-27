## 1. 静态建筑创建接入生产流程（对齐 C++ LoadMapConfigNpc）

- [x] 1.1 在 `BattleService#bootstrapBattleWorldIfNeeded` 内、**英雄创建循环之前**调用
      `session.getMapNpcManager().loadMapConfigNpc()`（对齐 C++ `SSBattle.cpp:324` 全员 loadComplete 之后、
      `SSBattle_Scene.cpp:21-33` 的 `AddNPC` 遍历）
- [x] 1.2 保持 C++ 顺序：静态建筑先于英雄入场；`isInProgressInitialized` 一次性保护不得被绕过
- [x] 1.3 不新增线程门禁：`BattleSession#registerUnit`（:1806-1815）内部已走 `gateHelper.guardVoid`
- [x] 1.5 修复 objGuid 段冲突（联调 19:02 暴露的回归）：英雄走 `session.nextSummonObjGuid()`
      （低 32 位带 0x80000000 标记），不再用 `(battleId<<32)|(idx+1)`；否则与静态建筑的
      `(battleId<<32)|objIdx` 撞号，实测 6 个建筑（含 2 个基地）被英雄覆盖、`units=14` 而非 20
- [x] 1.4 启动日志可见：`loadMapConfigNpc success: ... created=N static NPCs, baseBuildings=2` 与
      `[BASE] registered base building`

## 2. 祭坛兵入口的查表口径（同源次生缺口）

- [x] 2.1 `BattleSpawnSystem.java:141` 改为按创建端同源规则查表：
      `unitRegistry.getUnit(session.nextStaticNpcObjGuid(altarId))`
- [x] 2.2 只改这一行：main 下其余 71 处 `altarId` 用法统一用裸 objIdx 且自洽，不得一并改动

## 3. 单测

- [x] 3.1 战斗开局（bootstrap）后静态建筑被创建：units 增加、基地被登记进 `baseBuildingCampByGuid`
- [x] 3.2 祭坛兵入口能按 objIdx 找到祭坛 NPC（裸 objIdx 与静态 GUID 的对应关系）
- [x] 3.3 非基地建筑（箭塔/祭坛）不被登记为基地

## 4. 回归

- [x] 4.1 `mvn -pl scene-server test` 通过
- [ ] 4.2 Unity 客户端实测：能看到炮台/基地/祭坛，小兵开始刷新，炮台会攻击
