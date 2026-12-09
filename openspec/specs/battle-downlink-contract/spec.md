# battle-downlink-contract Specification

## Purpose

约束战斗内下行消息的唯一性与配置边界：同一观察者同一唯一 ID 的 RangeEffect 只下发一次，BuffEffect 只由 Buf 型技能模型产生且 effectid 为客户端 SkillCfg_buff.xml 的 un32ID；客户端断连后由 Gate 上报离线以清理 netinfo，AI 玩家不登记无效 netinfo。

## Requirements

### Requirement: 视野下行消息 SHALL 对同一观察者、同一唯一 ID 只下发一次，且 BuffEffect 只由 Buf 型技能模型产生

`SightSystem` 的立即 Appear 与补发路径 SHALL 共用 `playerVisibleObjGuids` 判重；`SightNotifyService` SHALL 只对由 `SSkillModelBufCfg` 转换的 `EffectConfig` 下发 `GSToGC.BuffEffect`，`effectid` 取该模型的 `skillModelID`。

#### Scenario: RangeEffect 不重复下发（D1）
- **WHEN** battle tick 已注册 watcher，且某 `RangeSightObject` 经 `registerOrUpdateRangeModel` 入视野
- **THEN** 同一 `GSToGC.RangeEffect.uniqueid` 对同一 watcher SHALL 恰好下发一次
- **AND THEN** 客户端 `EffectManager.AddEffect` SHALL NOT 报 "already exsited"

#### Scenario: 非 Buf 模型不下发 BuffEffect（D2）
- **WHEN** 某 `EffectConfig` 由 `SkillModelAccountCfg` 等非 Buf 模型转换且被落到 `EffectType.BUFF`
- **THEN** `buildBuffMsg` SHALL 返回 null，SHALL NOT 下发 `GSToGC.BuffEffect`
- **AND THEN** 客户端 `BuffManager.RemoveBuff` SHALL NOT 因 `BuffConfigInfo` 为 null 触发 `NullReferenceException`

#### Scenario: Buf 模型仍按 C++ 口径下发（D2）
- **WHEN** `EffectConfig` 由 `toBufEffectConfig` 从 `SSkillModelBufCfg` 转换
- **THEN** `BuffEffect.effectid` SHALL 等于 `skillModelID`（客户端 `SkillCfg_buff.xml` 的 `un32ID`）
- **AND THEN** appear/disappear 的 state 0/1 SHALL 保持既有语义

### Requirement: 客户端断开 SHALL 触发 Scene 侧 netinfo 清理，且 AI 玩家 SHALL NOT 登记无效 netinfo

Gate 观测到客户端连接失效 SHALL 上报既有 `GSToSS.UserOffLine(16388)`；建战期 SHALL 仅在 `gsid > 0 && gcnid > 0` 时登记 `guid -> (gsid,gcnid)`。

#### Scenario: 断连后不再按旧 netinfo 广播（D3）
- **WHEN** GateNettyServer 的客户端连接 inactive 且 sessionId 有效
- **THEN** SHALL 向 `ConnectionServerType.SCENE_SERVER` 发送 `GSToSS.UserOffLine` 携带该 nsid
- **AND THEN** `GSUserOfflineHandler` SHALL 清 netinfo 并标记战斗内离线，gate SHALL NOT 持续报 `Client N not found or disconnected`

#### Scenario: AI 玩家不登记 netinfo（D4）
- **WHEN** `CSToSS.CreateBattle` 的 `CreateBattleUserInfo` 为 AI 且 `usernetinfo.n32GCNSID == 0`
- **THEN** `BattleMessageService` SHALL NOT 调用 `updateUserNetInfo`
- **AND THEN** SHALL NOT 产生 `updateUserNetInfo ignored invalid args` WARN

#### Scenario: 进战竞态由客户端重试覆盖（D4）
- **WHEN** `AskEnterBattle` 早于 `CreateBattle` 登记 netinfo 到达，`resolveGuidByNetInfo` 返回 null
- **THEN** SHALL 回 `AskRet(2)` 让客户端重试，且 SHALL 以 INFO 记录 "deferred to client retry" 而非 WARN
