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
2. 能否识别"这个 NPC 是基地"？（NPC 配置的子类型 / `SS_AltarConfig` / `MapObjCfg` 哪个可读）
3. 基地与 pathId 的映射从哪读？（C++ 是 `m_MapSolderBaseInfoCfg`，对应哪份 XML）

若第 1 条为否，先把基地刷出来（否则后面全是空谈）。

## 4. 决策 2：移除 30 秒超时，而不是把它调大

把它调成"很长"看似安全，但会留下一条 C++ 没有的规则：真到那个点会莫名结束。
直接删除更符合"完整移植"。联调需要快速收场时走 GM `AskQuickBattleEnd`（阶段三），
那本来就是 C++ 提供的口子。

## 5. 决策 3：全灭判定降级为兜底，而不是直接删

C++ 没有"全灭即结束"（英雄死了会复活继续打）。但 Java 目前没有复活链路，
如果连全灭都不判，可能出现"双方都死了但战斗不结束"的僵局。

折中：保留为**兜底**（只在基地规则尚未生效时起作用），并在日志里区分 reason；
等复活链路补齐后可再评估是否彻底移除。
（这条要在 tasks 里明确标注为"临时兜底，非原件行为"。）

## 6. 决策 4：新增 BattleFinishRulesService，而不是继续堆在 BattleService

`BattleService` 已经很大，且结束规则涉及"基地集合 + 离线状态 + 配置"三类状态，
按 `BattleSession` 拆分规则第 4 条落到独立 service（`battle/finish` 包）。

## 7. 决策 5：全员离线保护时长做成配置

C++ 的 `m_BattleFinshProtectTimeSpan` 默认 60000、配置文件里 6000（两者不一致）。
Java 做成 `lastwar.battle.finish-protect-ms`，默认取 C++ 代码默认值 60000，
与既有 `BattlePhaseDurationConfig` 的写法保持一致（非法值回退默认并 warn）。

## 8. 验收

- 单测：基地死亡 → 结束且 winner = 摧毁者阵营；非基地建筑死亡 → 不结束；
  全员离线 → 保护期内不结束、超过保护期结束且 winner=0
- 联调：开局后不再 30 秒自动结束；GM 结束能正常收场并弹出结算
