## Context

匹配达成的回调链：MatchRoomNomal.update() 抵达 Finish 档（或真人满员）→ buildAiRobots() 构造 AI 补位表
→ BattleMatchedHandler.onBattleMatched(type, mapId, teamList, aiRobots)
→ MatchmakingService.onBattleMatched 收集真人玩家 → createBattle(players, mapId, aiRobots)
→ sendCreateBattleToScene（CSToSS.CreateBattle = 16500）→ SceneServer 建战（CreateBattleHandler、
BattleMessageService.handleCreateBattle）→ 回 SSToCS.CreateBattleResponse(8300) 并下发
GSToGC.NotifyBattleBaseInfo(8) → 客户端发 16386 AskEnterBattle 进入战斗。

当前 createBattle 的首行校验 players.size() < 2 把 AI 排除在外，单人场景必然 return false，
整条链在第一跳就断了。

C++ 对照：CCSBattleMgr::OnBattleMached（CSBattleMgr_AskHandler.cpp:30-48）只做
GetMiniBattleNumSS() 判空，有 SceneServer 就 new CCSBattle(type, eBattleType_Match, ssid,
GenerateBattleID(), mapID, pListMap, aiRobots) 并 Start()；没有 SceneServer 才给真人回
AskRet(eMsgToGSToCSFromGC_AskQuickBattle, eEC_NullSceneServer)。无人数门槛。

## Goals / Non-Goals

**Goals:**

- 移除与 C++ 原件不符的真人数量门槛，让单人 + AI 补位也能建战。
- 保留 SceneServer 就绪判断与节流告警（原件 GetMiniBattleNumSS() 的等价分支）。
- 用测试锁住「人数不足不再中止建战」这一行为。

**Non-Goals:**

- 不补齐 C++ 中「无 SceneServer 时给玩家回 AskRet(eEC_NullSceneServer)」的回执（Java 侧目前只
  记 warn），本次保持现状，列入 Open Questions。
- 不改动 AI 补位表的构造、不下发逻辑。
- 不修复本次打通后才可能暴露的下游缺口（BattleBaseInfo 内容、16386 之后的选英雄/加载流程）。

## Decisions

**决策 1：整体删除人数门槛，而不是把 aiRobots 计入后保留 min 2 的判定。**

用户明确要求完全对齐 C++。C++ 没有任何人数校验，靠 PlayerModel / SeatCount 与 AI 补位保证满员；
Java 侧额外设门槛既偏离原件又引入了「单人无法开局」的回归。删除后最贴近原件语义。

**决策 2：保留 hasServerConfig(SCENE_SERVER) 分支与 5 秒节流日志。**

这是原件 GetMiniBattleNumSS() 判空的等价实现，删掉会让 SceneServer 未就绪时静默丢单，
保留可继续定位环境问题。

**决策 3：测试用反射调用私有 createBattle 并 mock CentralServerConnector。**

onBattleMatched 需要真实 CsMatchPlayer 与 MatchMgr 联动，构造成本高；直接针对本次改动点
（createBattle 的人数判定）做最小验证：mock 掉 connector 与 ServerConnectionManager，
断言 1 名真人 + 5 个 AI 时返回 true。

## Risks / Trade-offs

- [风险] 删除门槛后，若上游异常导致 players 为空也会尝试建战 →
  **缓解**：onBattleMatched 只在匹配达成时调用，teamList 已保证非空；sendCreateBattleToScene
  本身对空列表是幂等发送，且 SceneServer 侧有 battleId 校验。
- [风险] 下游（SceneServer 建战、BattleBaseInfo、16386）此前从未在单人场景跑通，可能暴露新缺口 →
  **缓解**：tasks 中按跳列出验证项，逐跳核对日志，缺口另开 change。
- [风险] 少人开局影响正式体验 → **缓解**：正式环境仍由匹配房间的时间阶梯控制，真人有机会先凑队。

## Migration Plan

1. 删除 createBattle 的人数门槛。
2. 新增测试，mvn -pl central-server test 通过。
3. 全量 mvn install -DskipTests，重启 all-in-one。
4. 单人开始匹配，按 tasks 第 3 组逐跳核对日志。

## Open Questions

- 是否要补齐 C++ 的「无 SceneServer 时回 AskRet(eEC_NullSceneServer)」，让玩家侧有明确提示？
- 单人 + AI 场景下 SceneServer 的 CreateBattle 是否需要携带 AI 的完整属性（英雄/等级），
  当前 aiRobots 只带座位与阵营。
