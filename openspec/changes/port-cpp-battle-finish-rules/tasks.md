## 阶段一：先决条件盘点（基地是否存在 / 能否识别）

- [x] 1.1 确认战斗世界是否刷出基地 NPC：查日志/代码里 `BattleMapNpcManager` 从
      `MapObjCfg` 刷出的静态 NPC 是否包含基地（C++ `eNPCChild_BUILD_Base`）
- [x] 1.2 基地 NPC 的创建与注册：静态 NPC 的 objGUID SHALL 直接取配置的 `objIdx`
      （对齐 C++ `AddNPC`，`SSBattle.cpp:1428-1432`），并在日志里能一眼看到 base 注册
- [x] 1.3 判据来源已定：NPC 子类型 `npcCate==3 && npcCateChild==11`（C++ `eNPCChild_BUILD_Base`）；
      新增 `NPC#isBaseBuilding()`，与既有 `isAltarBuildingForIcon()`（child==10）同构；
      child 常量提到共享位置（`GuideBattleEventRule` 的私有常量改为引用）
- [x] 1.4 基地与 pathId 的映射来源已定：C++ `m_MapSolderBaseInfoCfg` 来自 `SS_MapBaseConfig.xml` 的
      `<BaseID>`（`SSCfgMgrExt.cpp:633-652`）。新增 `MapBaseConfigManager` 并暴露
      `findBasePathId(mapId, objIdx)`；只认 `MapObjCfg` 的 objIdx，不认自增 GUID
- [x] 1.6 修正 `map/SS_MapObjConfig.xml` 文件头注释（21002=商店 / 21006·21007=基地 /
      21008·21009=祭坛，原件 `NPCCfg.xml`），并修正 `BattleMapNpcManager.java:164`
      「SS_MapObjConfig.xml 为空占位」的过时注释
- [x] 1.7 静态 objIdx 唯一性防御：配置加载期校验同一 mapId 内 objIdx 重复则报错；
      `UnitRegistry.registerUnit` 遇到已存在 GUID 打 error 不再静默覆盖
      （对齐 C++ `AddNPC` 查重失败 `eEC_GameObjectAlreadyExist`）
- [x] 1.8 基地集合（C++ `m_BuildingBaseSet`）：基地创建时登记 objGUID + 阵营，供结算找败方基地
- [x] 1.5 结论写回 design.md：若阶段一无法完成，阶段二/三不启动（否则"推基地结束"是空谈）

## 阶段二：结束规则移植

- [x] 2.1 新增 `scene-server/.../battle/finish/BattleFinishRulesService.java`
- [x] 2.2 删除 `BattleService.IN_PROGRESS_AUTO_FINISH_MS` 的 30 秒超时结算分支
      （`BattleService.java:516-519`；常量一并删除）
- [x] 2.3 移植 `CheckBattleFinish`：死亡对象是建筑 + 基地子类型 + 命中 base 索引且
      pathId>0 → `finishBattle(..., winner=摧毁者阵营)`
- [x] 2.4 维护"基地集合"（C++ `m_BuildingBaseSet`）：基地创建时登记、摧毁时移除
- [x] 2.5 移植全员离线保护：全员离线 → 记 `protectDeadline = now + finishProtectMs`；
      有人回来则清零；超过 deadline → `finishBattle(..., winner=0)`
- [x] 2.6 新增配置 `lastwar.battle.finish-protect-ms`（默认 6000，对齐 C++ 线上生效值
      `conf/SSKernel/SSKernelCfg.xml:17`；非法值回退默认并 warn），风格同 `BattlePhaseDurationConfig`；
      离线检查带 10s 节流（C++ `CheckPlayTimeout` 的 `MaxBattleTimeout`，`SSBattle.cpp:442`）
- [x] 2.7 删除 `determineWinnerTeamIfAny` 的"全灭"判定：移除其在 heartbeat 里的调用分支与
      方法本身（`BattleService.java:507-515` 附近），代码注释写明"C++ 无此规则，已按原件移除"，
      不保留任何兜底

## 阶段三：结算报文对齐

- [x] 3.1 `BattleFinish.bulidguid` 改为**败方基地的 objGUID**（对齐
      `SSBattle_MsgPoster.cpp:84-90`），不再填 battleId
- [x] 3.2 补 `GSToGC.BroadcastBatteleRes`（MsgId 57 `BroadCurBattleResult`）战绩广播，
      字段对齐 `PostMsgToGC_BattleResultHeroInfo`（`SSBattle_MsgPoster.cpp:283-310`）：
      nickname / camp / level / objguid / kills / deadTimes / assist / totalCp / lastHit / heroId
- [x] 3.3 补 `AskQuickBattleEnd`（16412）GM 快速结束入口，对齐
      `OnMsgFromGC_AskQuickBattleEnd`（`SSBattleMgr_GCMsg.cpp:285-295`）

## 单测

- [x] 4.1 基地被摧毁 → SHALL 结束且 winner = 摧毁者阵营
- [x] 4.2 非基地建筑（炮塔等）被摧毁 → SHALL NOT 结束
- [x] 4.3 全员离线：保护期内 SHALL NOT 结束；超过保护期 SHALL 结束且 winner = 0
      （默认保护窗 6000ms + 10s 节流）
- [x] 4.4 打满 30 秒（或任意时长）且无人推基地 → SHALL NOT 自动结束
- [x] 4.6 一方全部英雄死亡（全灭）→ SHALL NOT 结束战斗（C++ 无此规则）
- [x] 4.5 结算报文：`BattleFinish.bulidguid` 是败方基地 objGUID；
      `BroadcastBatteleRes` 每个座位一条 resinfo

## 回归

- [x] 5.1 `mvn -pl scene-server test` 通过
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 5.4 Unity 客户端实测：开局后不再 30 秒自动结束；GM 结束能正常收场并弹出结算

## 6. Spec 文档校验修正（`/openspec:validate`）

> 现状：`openspec validate --changes` 报本 change 失败 ——
> `battle-finish-rules/spec.md` 有两个 ADDED requirement "must contain SHALL or MUST"。
> 原因是校验器检查的是 **requirement 正文首行**（不是标题）：这两条的标题里有 SHALL，
> 但正文第一行是背景描述、没有 normative 动词。修正方式是把首行重排成含 SHALL 的断言句，
> 语义不增不减。与实现解耦，可单独做。

- [x] 6.1 `### Requirement: 基地被摧毁 SHALL 结束战斗，胜者为摧毁者所在阵营`：
      正文首行由"当死亡对象是建筑、NPC 子类型为基地（C++ `eNPCChild_BUILD_Base`），"
      重排为"当死亡对象是建筑且 NPC 子类型为基地（C++ `eNPCChild_BUILD_Base`）时，SHALL 结束战斗，
      胜者为摧毁者所在阵营；"原首行内容顺延到下一行，SHALL NOT 丢弃任何判据描述
- [x] 6.2 `### Requirement: 全员离线 SHALL 先经过保护时间再结束，且无胜者`：
      正文首行由"对齐 `SSBattle.cpp:465-487`：全员离线时记录 `protectDeadline = now + finishProtectMs`；"
      重排为"全员离线时 SHALL 先经过保护时间再结束战斗，且无胜者；
      对齐 `SSBattle.cpp:465-487`：全员离线时记录 `protectDeadline = now + finishProtectMs`；"
- [x] 6.3 跑 `openspec validate --changes`，本 change SHALL 为 `✓`
