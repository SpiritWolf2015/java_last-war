# battle-static-and-economy-sync Specification

## Purpose

约束战斗开局经济与时间同步的正常路径：初始个人 CP 与 CurCP、出门装倒计时 BattleDelayTime、rush 解锁时的游戏计时起点 BattleSpanTime 均须与 C++ CSSBattle 一致；静态建筑由客户端场景预置，服务端 SHALL NOT 下发其 GOAppear（详见 battle-building-sight-sync）。

## Requirements

### Requirement: 战斗开局 SHALL 对齐 C++ 下发初始 CP、出门装倒计时与游戏计时起点
正常开局路径 SHALL 复刻 C++ `CSSBattle` 的 `ChangeCP` / `SyncCpToCl` / `SyncBattleDelayTime` / `SyncBattleSpanTime` 四条开局同步，SHALL NOT 只在重连快照路径下发时间快照。**修改说明**：订正 D4 的错误定性——同一 Unity exe 连 C++ 服务器箭塔正常显示，问题是 Java 错误下发了建筑 GOAppear，不是客户端资源包缺失。

#### Scenario: 英雄初始 CP 与 CurCP 下发（D1）

- **WHEN** `bootstrapBattleWorldIfNeeded` 创建入场英雄
- **THEN** 英雄 `personalCp` SHALL 初始化为 `c_n32DefaultPerCp * 1000 = 400000`
- **AND THEN** SHALL 经 `sendMsgToSelfAndOB` 下发 `NotifyCurCP`(49)，`person_cp=400000`（客户端 `/1000` 显示 400）
- **AND THEN** `BattleGoodsRuleUtils.consumeBuyGoodsCp` 的 `hero.getPersonalCp() >= cost` 判定 SHALL 不再因初始 0 拒绝购买

#### Scenario: 开局出门装倒计时（D2）

- **WHEN** 战斗进入 IN_PROGRESS 且英雄入场完成
- **THEN** SHALL 向所有玩家下发 `NotifyBattleDelayTime`(235)，`delayTime` 取 `SS_DelayConfig.xml` 的 `BatmanDelay`（map 1001 为 15000）
- **AND THEN** 客户端 `GamePlayCtrl.BattleDelayTimeBegin(15)` SHALL 启动 15 秒倒计时

#### Scenario: 解锁时下发游戏计时起点（D3）

- **WHEN** battle tick 推进到 `battleRushDelayMillis` 到点、`battleRushNpcUnlocked` 首次置真
- **THEN** SHALL 对所有玩家下发 `NotifyBattleSpanTime`(129)，`spanTime` 为服务器绝对毫秒
- **AND THEN** 客户端 `GameTimeData.UpdatePlayTime` SHALL 启动 `starCount`，游戏时间不再恒 `00:00`
- **AND THEN** 解锁广播 SHALL 只在首次解锁发生一次，SHALL NOT 每 tick 重发

#### Scenario: 静态建筑实例化责任边界（D4）

- **WHEN** `loadMapConfigNpc` 按 `MapObjCfg.xml` 创建 14 条静态建筑
- **THEN** 服务端 SHALL 保持 14 条配置与 C++ `MapObjCfg.xml` 一致（含 `ReplaceID` 语义：客户端地图场景预置）
- **AND THEN** 这些建筑 SHALL NOT 出现在 `GOAppear` / `DisappearInfo` 中（对齐 C++ `CSSNPC::IfNotNeedSynSight`），避免客户端动态加载不存在的 `Monsters/Jianta_B` / `Altar_B` 并报 `Handle Error msgid: 12`
- **AND THEN** 建筑的 HPMP / State / AltarIcon 等状态快照 SHALL 继续按 C++ `OnAppearInSight` 无条件下发
