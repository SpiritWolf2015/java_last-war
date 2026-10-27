# 战斗结束规则：从"30 秒最小闭环"移植为 C++ 的推基地 / 全员离线

## 1. 现状盘点（Java）

`BattleService.processBattleHeartbeat` 的 IN_PROGRESS 分支（`BattleService.java:507-519`）：

```java
Integer winnerTeamId = determineWinnerTeamIfAny(battle);   // 某方全灭 -> 另一方胜
if (winnerTeamId != null) { finishBattle(...); return; }
if ((now - startTime) >= IN_PROGRESS_AUTO_FINISH_MS) {     // 30_000
    finishBattle(battle, now, "autoTimeout");
}
```

两条规则 C++ 都没有：C++ 既没有"全灭即结束"，也没有"打满 X 秒结束"。

`finishBattle` 的收尾部分（`BattleService.java:562-607`）已经做了：
广播 `FINISHED` 状态、广播 `BattleFinish`、通知 OB、`reportFinishBattleToCentral`、`endBattle`。
这部分保留，只修字段与补消息。

## 2. C++ 原件的三条触发路径

| 路径 | 位置 | 胜者 |
|---|---|---|
| 基地被摧毁 | `SSBattle_Func.cpp:313-329` | 摧毁者阵营 `pcReasonGO->GetCampID()` |
| 全员离线保护超时 | `SSBattle.cpp:465-487` | 0（无胜者） |
| GM / 引导 | `SSBattleMgr_GCMsg.cpp:285-295`、`SSGuideBattle.cpp:424/504`、`SSBattleMgr_CSGMMsg.cpp:108` | 视入口 |

基地判定的两个门槛（缺一不可）：

1. 死亡的是建筑且子类型是 `eNPCChild_BUILD_Base`（`FBAll_Const.h:1111`）
2. `CheckObjIdIsBaseBuild(mapId, objGuid, pathId)` 命中且 `pathId > 0`
   ——它在 `m_MapSolderBaseInfoCfg[mapId]` 里按 `baseBuildIdxCfg == objidx` 反查 pathId
   （`SSCfgMgrExt.cpp:633-652`）

`m_BuildingBaseSet` 在 `AddNPC` 时填充（`SSBattle.cpp:1460`），
`PostMsgToGC_BattleResult` 用它找败方基地 objGUID（`SSBattle_MsgPoster.cpp:84-90`）。

## 3. 决策 1：先做阶段一（基地是否存在），它是阶段二能否成立的前提

"推基地结束"要成立，战斗世界里必须真的有基地建筑，且能判定"这个是基地"。
Java 侧 `BattleMapNpcManager` 的注释提到会从 `MapObjCfg` 刷"基地、炮塔、祭坛"，
但`eNPCChild_BUILD_Base` 这类 NPC 子类型以及 `baseBuildIdxCfg` 索引目前没有对应实现。

阶段一不做任何结束逻辑改动，只回答三个问题并在缺时补齐：

1. 基地 NPC 有没有被刷进战斗世界？（日志里查 `npcId`，或新增一条 base 注册日志）

> 结论（已核实）：配置侧有且已刷出。`map/SS_MapObjConfig.xml` 379 行真实数据，
> map1001 ObjIdx1=21006 / ObjIdx6=21007，map1002 ObjIdx15=21006 / ObjIdx20=21007，
> 与 C++ `MapObjCfg.xml` 逐条一致，也正对上 `SS_MapBaseConfig.xml` 的 BaseID 1/6/15/20。
> `BattleMapNpcManager.java:164` 那条「SS_MapObjConfig.xml 为空占位」的注释已过时，本次一并修正。
2. 能否识别"这个 NPC 是基地"？（NPC 配置的子类型 / `SS_AltarConfig` / `MapObjCfg` 哪个可读）
3. 基地与 pathId 的映射从哪读？（C++ 是 `m_MapSolderBaseInfoCfg`，对应哪份 XML）

若第 1 条为否，先把基地刷出来（否则后面全是空谈）。

## 4. 决策 2：移除 30 秒超时，而不是把它调大

把它调成"很长"看似安全，但会留下一条 C++ 没有的规则：真到那个点会莫名结束。
直接删除更符合"完整移植"。联调需要快速收场时走 GM `AskQuickBattleEnd`（阶段三），
那本来就是 C++ 提供的口子。

## 5. 决策 3：直接删除全灭判定，不保留兜底

C++ 没有"全灭即结束"（英雄死了会复活继续打）。Java 的 `determineWinnerTeamIfAny` 与
"30 秒超时"同属阶段 D 占位实现，按完整移植原则一并删除，不再保留"基地规则未生效时的兜底"。

兜底本身就是一条 C++ 没有的规则：留着会掩盖基地规则（阶段一/二）没生效的事实，
让战斗在联调时"看起来能收场"。宁可暴露问题——战斗会一直打到全员离线保护超时才结束——
也不要被兜底悄悄收场。快速收场走 GM `AskQuickBattleEnd`（阶段三），与决策 2 的处理方式一致。

## 6. 决策 4：新增 BattleFinishRulesService，而不是继续堆在 BattleService

`BattleService` 已经很大，且结束规则涉及"基地集合 + 离线状态 + 配置"三类状态，
按 `BattleSession` 拆分规则第 4 条落到独立 service（`battle/finish` 包）。

## 7. 决策 5：全员离线保护时长做成配置

C++ 的 `m_BattleFinshProtectTimeSpan` 代码默认 60000（`SSWorkThreadMgr.cpp:24`），
但 `Init()` 读 `conf/SSKernel/SSKernelCfg.xml:17` 覆盖为 **6000**，线上生效值是 6000。
Java 做成 `lastwar.battle.finish-protect-ms`，默认取**线上实际值 6000**，
与既有 `BattlePhaseDurationConfig` 的写法保持一致（非法值回退默认并 warn）。

另需照抄 C++ `CheckPlayTimeout` 的 10s 节流（`SSBattle.cpp:442`，`MaxBattleTimeout=10_000`）：
心跳是 1s 一次，但全员离线检查每 10s 才做一次。

## 7.1 决策 6：静态 NPC 的 objGUID 直接用配置的 objIdx

C++ `AddNPC` 在 `un32ObjIdx >= 1` 时不重新生成 GUID，直接把 objIdx 当 objGUID 用
（`SSBattle.cpp:1428-1432`），所以 `CheckObjIdIsBaseBuild(mapId, objGUID, pathId)` 拿到的 objGUID
就是 `SS_MapBaseConfig.xml` 里的 `<BaseID>`（map1001: 1/6，map1002: 15/20，map1000: 100/105）。

Java 现状是 `session.nextSummonObjGuid()` 自增（`BattleMapNpcManager.java:187`），objIdx 创建完即丢弃，
按 C++ 写法判定会永远 false。因此改为静态 NPC 直接用 `cfg.objIdx()` 作 objGUID。
冲突面已核：动态单位 GUID = `(battleId << 32) | (0x80000000 | seq)`，battleId 生成器从 1000 起
（`EnhancedBattleSessionManager.java:41`）恒 > 0，与 objIdx（1..111）在 64 位上天然隔离。

副作用（顺带修好）：`doNpcBuildDead()` 拿 `(int) npc.getObjectId()` 当 altarId 查
`AltarBornNpcCfg`（键是配置里的 AltarID=objIdx），自增 GUID 永远查不中，推祭坛→超级兵这条链目前是死的；
GUID 改回 objIdx 后该截断与 C++（`SSBattle_Func.cpp:60-61` 同样是 UINT64→INT32）语义一致，链路自动恢复。

## 7.2 决策 7：基地判据按 NPC 子类型，不硬编码 objTypeId

C++ 判据是 `IfNPC_Building() && eNPCCateChild == eNPCChild_BUILD_Base(11)`（`FBAll_Const.h:1101-1113`），
从不硬编码 typeId。Java 照抄为 `NPC#isBaseBuilding()`（`npcCate == 3 && npcCateChild == 11`），
与既有 `isAltarBuildingForIcon()`（child==10）同构。

**不要**按 `map/SS_MapObjConfig.xml` 文件头注释判定——它把 21002 写成基地、21006/21007 写成祭坛，
与 C++ `NPCCfg.xml` 相反（21002=shop_2 商店 child=12，21006/21007=Base_A/Base_B child=11，
21008/21009=Altar_A/Altar_B child=10）。本次一并修正该注释。
判定不能省掉 `child == 11`：21002 的 npcCate 也是 3（child=12），只判 npcCate 会把商店判成基地。

## 7.3 决策 8：内部 GUID 带 battleId 高位，对外下发一律还原成 objIdx

C++ 里建筑 objGUID 就是 `MapObjCfg.un32ObjIdx`（1/6/15/20…），客户端建筑实体也是按 objIdx 建的
（`JxBlGame.cs:286-289`）：场景子物体名即 objIdx，`AllEntitys` / `GetEntity` 都以它为键，
`BattleFinish.bulidguid` 用它查实体播基地爆炸（`PlayState.cs:203-227`），
`BroadcastBuildingDestory.buildingguid` 查不到就整条丢弃（`CGLCtrl_GameLogic_MsgHandler.cs:2606-2610`）。

Java 侧不能照搬裸 objIdx：`UnitRegistry.UNIT_TO_SESSION` 是**进程级全局**的 objguid→session 反查表，
约 45 处调用（伤害/AI 选敌/buff/被动/技能结算都走它），靠 GUID 高位带 battleId 才不跨战斗撞 key。

因此取双轨：

- 内部索引：`(battleId << 32) | objIdx`（`BattleRuntimeContext#nextStaticNpcObjGuid`），
  还原 objIdx 一律走 `staticObjIdxOf`
- 对外下发：`BattleRuntimeContext#clientVisibleObjGuid(unit)` —— 建筑剥成裸 objIdx，其余单位原样。
  已覆盖 GOAppear / 单位消失 / DeadState / FreeState / HP·MP Change / `BattleFinish.bulidguid`

注意内部路由参数（如 `sendMsgToAllWatcher(objGuid, ...)` 的第一个参数）仍用内部 GUID，不参与转换。

## 7.4 遗留项（本次不做，单开 fix）

1. `NPC#isAltarBuildingForIcon()` 仍按 `objectType == GameObjectType.BUILDING` 判定，而静态建筑 NPC 的
   objectType 是 NPC → 恒 false，祭坛死亡→超级兵这条链仍未生效。判据应改为与 `isBaseBuilding()` 同构
   （只看 `npcCate` / `npcCateChild`）。本次只改基地判定，避免牵动祭坛既有行为。
2. `GSToGC.BroadcastBuildingDestory`（MsgId 58 附近，含 buildingguid / building_camp / killer_guid /
   killer_camp）Java 侧尚未实现；新增时 buildingguid 走 `clientVisibleObjGuid`，killer_guid 不转（英雄）。
3. CS 与 SS 各有一份完整 struct 布局表（`CsCfgCodecs` ↔ `UnitConfigManager.parseHeroCfg/parseNpcCfg`，
   含 HERO_CFG_SIZE=392 / NPC_CFG_SIZE=464 与全部偏移），无编译期或测试约束，建议提到 common 共享。
4. `allowGuideBuildingBeHurt(long)` 整条链（EnhancedBattleSessionManager → BattleSession →
   BattleHurtRuleService → GuideBattleEventRule.hurtableBuildingGuids）零生产调用方，C++ 无对应原件
   （`SSGuideBattle.cpp:85-113` 只按 typeId+child 匹配），属死代码。

## 8. 验收

- 单测：基地死亡 → 结束且 winner = 摧毁者阵营；非基地建筑死亡 → 不结束；
  全员离线 → 保护期内不结束、超过保护期结束且 winner=0；
  一方全部英雄死亡 → 不结束（C++ 无"全灭即结束"）
- 联调：开局后不再 30 秒自动结束；GM 结束能正常收场并弹出结算
