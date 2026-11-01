# match-battle-creation Specification

## Purpose

定义匹配达成后建战的前置条件：AI 补位属于参战单位，建战 SHALL NOT 因真人数量不足而中止
（对齐 C++ CCSBattleMgr::OnBattleMached），仅当 SceneServer 不可用时才暂缓。
## Requirements
### Requirement: 匹配达成后 SHALL 建战，SHALL NOT 因真人数量不足而中止

匹配达成回调后，系统 SHALL 立即进入建战流程；参战单位包含 AI 补位（aiRobots），
SHALL NOT 以「真人玩家数量」为条件中止建战（对齐 C++ CCSBattleMgr::OnBattleMached）。
建战请求 SHALL 实际送达 SceneServer 并被其建战处理器接收，SHALL NOT 只以发送调用返回成功
作为建战成功的判据。

#### Scenario: 一名真人加 AI 补位时照常建战

- **WHEN** 匹配达成，真人为 1 名且 aiRobots 为 5 个，且 SceneServer 已就绪
- **THEN** createBattle SHALL 返回成功，向 SceneServer 发送 CSToSS.CreateBattle(16500)，
  并向玩家下发 BattleBaseInfo

#### Scenario: 建战请求 SHALL 被 SceneServer 收到并处理

- **WHEN** central-server 已按实例选路确定承载的 SceneServer 实例并发出 CSToSS.CreateBattle(16500)
- **THEN** 该 SceneServer SHALL 收到 16500 并进入建战处理（日志 SHALL 出现对端收到 16500 的记录），
  SHALL NOT 出现仅 central 侧打印发送成功而 SceneServer 侧无任何接收记录的形态

#### Scenario: SceneServer 未就绪时不建战并节流告警

- **WHEN** 匹配达成但 SceneServer 尚无可用实例
- **THEN** SHALL NOT 建战，并按 5 秒节流记录 warn（含 mapId 与玩家 nsid 列表）

