## Why

单人（1 名真人 + 5 个 AI 补位）匹配达成后，流程停在匹配完成界面：客户端既没有进入加载场景，
也没有进入战斗。日志显示建战被一道人数门槛拦下：

OnBattleMached: type=Nomal mapId=1001 players=1 aiRobots=5
创建战斗时玩家数量不足: 1

随后既没有向 SceneServer 发 CreateBattle，也没有向客户端下发 BattleBaseInfo，房间直接
finished and removed，玩家被静默踢回。

该门槛来自 MatchmakingService.createBattle() 的 players.size() < 2 判断，有两个问题：
一是 players 只统计真人，完全没把 aiRobots 算进去；二是 C++ 原件根本没有这道校验——
CCSBattleMgr::OnBattleMached（CSBattleMgr_AskHandler.cpp:30-48）只判断 SceneServer 是否可用，
有则直接 new CCSBattle(...) 并 Start()。这是一处移植偏差，导致单人联调永远无法开局。

## What Changes

- 删除 createBattle() 中 players.size() < 2 的人数门槛及其 warn 日志，对齐 C++ 原件语义。
- 保留 SceneServer 就绪判断（hasServerConfig(SCENE_SERVER)）与 5 秒节流告警——这是原件中
  GetMiniBattleNumSS() 的等价分支。
- 新增测试：真人 1 名 + AI 补位时 createBattle 不再因人数返回 false。

## Capabilities

### New Capabilities

- match-battle-creation: 匹配达成后建战的前置条件——AI 补位计入参战单位，不因真人数量不足而中止

### Modified Capabilities

<!-- 无 spec 级行为变更：仅移除与 C++ 原件不符的额外门槛 -->

## Impact

- central-server：MatchmakingService.createBattle（删除校验），行为从「单人不开局」变为「照常建战」。
- 下游（SceneServer 建战、BattleBaseInfo 下发、客户端 16386 进入战斗）首次被真实触发，
  需要逐跳验证；本次改动只打通第一跳，后续缺口另行开 change 处理。
- 不改动 proto、不改动客户端、不改动匹配房间的人数/时间模型。
