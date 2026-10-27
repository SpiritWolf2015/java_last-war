## Why

联调时进战斗场景**只待了约 20~30 秒就弹出"战斗结束"**，与 C++ 服务器明显不同。

原因不是协议没打通，而是**结束条件还是"阶段 D 最小闭环"占位实现**（`BattleService.java:507-519`）：

```java
// 正式开打后：胜负判定（最小版本：某一方全部英雄 HP<=0 则另一方胜）
Integer winnerTeamId = determineWinnerTeamIfAny(battle);
...
// 阶段D最小闭环：超时自动结算
if ((now - startTime) >= IN_PROGRESS_AUTO_FINISH_MS) {   // 30_000L，BattleService.java:56
    finishBattle(battle, now, "autoTimeout");
}
```

`IN_PROGRESS_AUTO_FINISH_MS = 30_000L` 的注释自己就写了「后续会替换为真正的胜负判定/投降/全灭规则」。

C++ 原件**没有"打满 X 秒就结束"这条规则**，结束只由三类事件触发（`SceneServer/SSBattleMgr/`）：

1. **基地被摧毁**（主规则，`SSBattle_Func.cpp:313-329`）
   `CheckBattleFinish(CSSNPC* pNPC, CSSGameUnit* pcReasonGO)`：
   死亡对象必须是 `IfNPC_Building()` 且 `eNPCCateChild == eNPCChild_BUILD_Base`，
   再经 `CSSCfgMgr::CheckObjIdIsBaseBuild(mapId, objGUID, pathId)`（`SSCfgMgrExt.cpp:633-652`，
   在 `m_MapSolderBaseInfoCfg` 里按 `baseBuildIdxCfg` 反查 pathId）命中且 `pathId > 0`，
   才 `Finish(eBattleEnd_Normal, pcReasonGO->GetCampID())`——胜者 = 摧毁者所在阵营。
   基地在 `AddNPC` 时进 `m_BuildingBaseSet`（`SSBattle.cpp:1460`）。
2. **全员离线保护时间到**（`SSBattle.cpp:465-487`）
   全员离线 → `m_BattleFinishProtectTime = now + m_BattleFinshProtectTimeSpan`；
   超时 → `Finish(eBattleEnd_Normal, 0)`。
   默认 60000（`SSWorkThreadMgr.cpp:24`），`conf/SSKernel/SSKernelCfg.xml` 配 6000。
3. **GM / 引导**：`OnMsgFromGC_AskQuickBattleEnd`（`SSBattleMgr_GCMsg.cpp:285-295`）、
   `DoGuideBattleEnd`（`SSGuideBattle.cpp:424/504`）。

`Finish` 本身（`SSBattle.cpp:635-646`）做四件事：
`FinishCallScript()` → `PostMsgToCS_BattleEnd(win)`（`SSToCS.FinishBattle` 带每用户战绩）→
记录 `m_tBattlePlayTime` → `SetBattleState(eSSBS_Finished)` → `PostMsgToGC_BattleResult(win)`。

Java 侧 `finishBattle` 的**收尾**其实已比较完整（广播 BattleFinish、通知 OB、上报 CS、endBattle），
缺的是**触发条件**，另外有两个字段级偏差：

- `BattleFinish.bulidguid` Java 填的是 `battleId`（`BattleService.java:582`），
  C++ 填的是**败方基地的 objGUID**（`SSBattle_MsgPoster.cpp:84-90`）
- 缺 `GSToGC.BroadcastBatteleRes`（MsgId 57 `BroadCurBattleResult`）战绩广播
  （C++ `PostMsgToGC_BattleResultHeroInfo`，`SSBattle_MsgPoster.cpp:283-310`）

## What Changes

按依赖关系分三期（详见 design.md / tasks.md）：

- **阶段一（先决条件盘点）**：确认并补齐"基地建筑"在战斗世界里的存在——
  基地 NPC 是否由 `BattleMapNpcManager` 从 `MapObjCfg` 刷出、
  `SS_SoldierWaypoints` / 基地索引（C++ `m_MapSolderBaseInfoCfg` 的 `baseBuildIdxCfg`）是否可读；
  缺哪个补哪个，这是"推基地结束"能成立的前提
- **阶段二（结束规则）**：
  - 删除 `IN_PROGRESS_AUTO_FINISH_MS` 的 30 秒超时结算（C++ 无此规则）
  - 新增 `BattleFinishRulesService`：移植 `CheckBattleFinish`（基地被摧毁 → 胜者 = 摧毁者阵营）
  - 新增全员离线保护（可配 `lastwar.battle.finish-protect-ms`，默认 60000，
    与 `BattlePhaseDurationConfig` 同款配置风格）
  - `determineWinnerTeamIfAny` 的"全灭"判定：C++ 没有这条，本 change 直接移除（不保留兜底）
- **阶段三（结算报文对齐）**：
  - `BattleFinish.bulidguid` 改为败方基地 objGUID
  - 补 `BroadcastBatteleRes`（MsgId 57）战绩广播
  - 补 `AskQuickBattleEnd`（16412）GM 快速结束入口

## Capabilities

### New Capabilities

- `battle-finish-rules`：战斗结束的触发条件（基地被摧毁 / 全员离线保护 / GM 快速结束）
  与结束时的结算报文内容，全部对齐 C++ `CSSBattle::Finish`

### Modified Capabilities

（无。`battle-state-management` 只约束 `BattleState` 枚举与 C++ `eSSBS_*` 的对应关系。）

## Impact

- 新增 `scene-server/.../battle/finish/BattleFinishRulesService.java` 与配套配置类
- 改 `scene-server/.../battle/service/BattleService.java`（去掉超时结算、改 bulidguid、补战绩广播）
- 可能改 `BattleMapNpcManager` / 新增基地索引读取（阶段一结论决定）
- 行为影响：**打满 30 秒自动结束会消失**，战斗会一直持续到基地被推掉或全员离线超时——
  这正是 C++ 的行为；联调时若想快速收场，用阶段三的 GM `AskQuickBattleEnd`
- 风险：若阶段一发现基地根本没刷出来，则"推基地结束"无法生效，战斗会打到全员离线保护超时
  （默认 60 秒）才结束；因此阶段一必须先做完并验证
- 回归：`mvn -pl scene-server test`、全量 `mvn test`、`mvn clean install -DskipTests`，
  再用 Unity 客户端实测：开局后不再 30 秒自动结束；GM 结束能正常收场并弹出结算
