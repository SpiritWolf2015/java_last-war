## ADDED Requirements

### Requirement: 匹配达成后 SHALL 建战，SHALL NOT 因真人数量不足而中止

匹配达成回调后，系统 SHALL 立即进入建战流程；参战单位包含 AI 补位（aiRobots），
SHALL NOT 以「真人玩家数量」为条件中止建战（对齐 C++ CCSBattleMgr::OnBattleMached）。

#### Scenario: 一名真人加 AI 补位时照常建战

- **WHEN** 匹配达成，真人为 1 名且 aiRobots 为 5 个，且 SceneServer 已就绪
- **THEN** createBattle SHALL 返回成功，向 SceneServer 发送 CSToSS.CreateBattle(16500)，
  并向玩家下发 BattleBaseInfo

#### Scenario: SceneServer 未就绪时不建战并节流告警

- **WHEN** 匹配达成但 SceneServer 尚无可用实例
- **THEN** SHALL NOT 建战，并按 5 秒节流记录 warn（含 mapId 与玩家 nsid 列表）

## REMOVED Requirements

### Requirement: 建战前要求至少 2 名真人玩家

**Reason**: 该门槛在 C++ 原件（CSBattleMgr_AskHandler.cpp:30-48）中并不存在，且未把 aiRobots
计入，导致单人 + AI 补位时建战被静默中止，玩家停留在匹配完成界面。

**Migration**: 匹配达成后直接建战；参战人数由 PlayerModel / SeatCount 与 AI 补位保证，
不再单独校验真人数量。
