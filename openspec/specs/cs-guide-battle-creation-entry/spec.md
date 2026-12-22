# cs-guide-battle-creation-entry Specification

## Purpose

定义引导战（GUIDE1 / GUIDE2）CS 建战入口的可判定契约：8240 请求 SHALL 经 GS 的 `ReportGCMsg`(8195) 唯一入口转发到 CS，建战 SHALL 在全局 actor 内复用单点发号器并完整复刻 C++ 校验链与 First/Second 两分支，协议 SHALL 保持冻结且零消费缺口留【待确认】。

## Requirements

### Requirement: 引导战建战请求 SHALL 从 GC 经 GS 唯一入口转发到 CS 且 SHALL NOT 产生永不触发的处理器

`GCToCS.AskCSCreateGuideBattle`(8240) SHALL 经 GateServer 的 `GSToCS.ReportGCMsg`(8195) 包装转发到 CentralServer，`ReportGCMsgHandler` SHALL 按 `othermsgid=8240` 分发；GS 转发白名单、GS 侧 8240 反序列化器与 CS 入口分发 SHALL 齐备，SHALL NOT 新建独立的 `@MessageHandler(8240)`。

#### Scenario: S1 GS 转发与 CS 入口链路 SHALL 完整就绪

- **WHEN** 检查 `CentralMessageForwarder` 的 `@GcForward.msgIds`、`GateServerDeserializerConfig` 的 8240 反序列化器、`ReportGCMsgHandler` 的 8240 分发分支
- **THEN** 三者 SHALL 齐备且全库 SHALL NOT 存在独立 `@MessageHandler(8240)`；移除任一项 SHALL 令 `GuideBattleForwardingContractTest#s1_gsForwardingShallCover8240` 或 `GuideBattleEntryContractTest#s1_csEntryShallDispatch8240ViaReportGCMsg` FAIL

### Requirement: 引导战发号 SHALL 复用单点发号器且 SHALL 只在全局 actor 可达路径取号

建战 SHALL 复用唯一的 `BattleIdGenerator.next()`；所有生产取号调用点 SHALL 位于全局 actor 可达路径（periodicTask 或经 `commandSink` 投递的具名命令体内），`ReportGCMsgHandler` 与 GS 转发器 SHALL NOT 直接取号或写战斗状态。

#### Scenario: S2 发号收口 SHALL 兑现 6.1 且可被真红拒绝回退

- **WHEN** 全库扫描生产 `battleIdGenerator.next()` 调用点，并检查引导战入口与命令源码
- **THEN** 每个调用点 SHALL 落在全局 actor 可达路径，`GuideBattleCreationService#create` SHALL 经 `GuideBattleCommand` 进入 actor，handler SHALL 只做反序列化与投递；把 `next()` 上移到 handler SHALL 令 `GuideBattleEntryContractTest#s2_nextShallOnlyReachGlobalActorPaths` FAIL

### Requirement: 引导战建战 SHALL 完整复刻 C++ 校验链与 First/Second 两分支

建战 SHALL 依次校验 mapId 在配置表、玩家 `GetBattleID()>0` 拒绝、`GetMapLogicCfg(mapId)` 非空、存在可用 SceneServer、玩家 `BattleType == Free`，任一失败 SHALL 回 `GSToGC.AskRet`(askid=8240) 且 SHALL NOT 发号；`ntype=first` SHALL 建 Guide1 单人战、`ntype=second` SHALL 按 `PlayerModel` 补 AI 建 Guide2，其它值 SHALL 拒绝。

#### Scenario: S3 校验链 SHALL 逐项拒绝且不发号

- **WHEN** 分别以非法 mapId、已在战、无可用 SceneServer、非 Free 状态、缺 `GetMapLogicCfg` 调用建战
- **THEN** 每条 SHALL 回对应 `AskRet` 错误码、SHALL NOT 消耗 battleId、SHALL NOT 下发 `CreateBattle`；去掉任一校验 SHALL 令 `GuideBattleCreationServiceTest#s3_validationChainShallRejectAndReplyAskRet` FAIL

#### Scenario: S4 First/Second 两分支 SHALL 带正确战斗类型且 Guide2 补 AI

- **WHEN** `ntype=first` 与 `ntype=second` 分别建战，`PlayerModel=[1,2]`
- **THEN** First SHALL 下发 `battletype=Guide1` 且无 AI 座位；Second SHALL 下发 `battletype=Guide2` 且按 `i + totalAi * PlayerModel.size()` 规则补 AI 座位；`ntype=other` SHALL 被拒绝；改错 battletype 或漏补 AI SHALL 令 `GuideBattleCreationServiceTest#s4_firstAndSecondShallBuildGuide1Guide2WithAiFill` FAIL

### Requirement: 引导战下发 SHALL 在全局 actor 内完成且协议 SHALL 保持冻结与缺口留待确认

建战 SHALL 在命令体内组 `CSToSS.CreateBattle`（`battleid`/`mapid`/`battletype`/`userinfo`/`aiRobotList`）、下发 `BattleBaseInfo` 与 `BattleSeatPosInfo`、推进玩家状态并登记 SS 承载计数；本 change SHALL NOT 改动任何 `.proto` 字段与 msgId。`UpdateGuideBattleStep`(8231) 消费侧 SHALL 由 `port-cpp-guide-step-completion`(F2) 的唯一认领者承接且发送侧 SHALL 零命中，`GuideAward`(302) 奖励 SHALL 由 `port-cpp-guide-battle-award`(F3) 的引导结算服务承接且 SS 侧 SHALL 零发送；`NotifySSGuideBattleEnd`(16434) 与 Unity 真机全流程 SHALL 留【待确认】。

#### Scenario: S5 下发形态与状态推进 SHALL 对齐 C++ CCSBattle::Start

- **WHEN** 一次成功建战
- **THEN** `CSToSS.CreateBattle` SHALL 携带 `battletype=Guide1|Guide2` 与单真人 seat=1、`BattleBaseInfo`/`BattleSeatPosInfo` SHALL 经 `CSToGS.OrderPostToGC` 下发、玩家 SHALL 置 Async 并写入 battleId、SS SHALL `addBattleNum(1)`；漏任一项 SHALL 令 `GuideBattleCreationServiceTest#s5_createBattleShallCarryGuideTypeAndNotifyClient` FAIL

#### Scenario: S6 协议冻结与零消费缺口 SHALL 留待确认

- **WHEN** 复核本 change 改动清单与 `design.md`/`tasks.md` 的【待确认】段
- **THEN** 四个 `.proto` 文件 SHALL 零改动（`git diff --name-only -- '*.proto'` 为空）、生产源码 SHALL NOT 出现 16434 的发送调用；8231 消费侧 SHALL 恰好一个认领者且生产源码 SHALL NOT 出现 8231 发送调用（F2），302 SHALL 仅由引导结算服务组包且 SS 侧 SHALL 零发送（F3）；2.6 中已实施部分由 F2/F3 销项、16434 与 3.1 SHALL 明确登记为【待确认】；往生产源码加 16434 发送或删掉【待确认】段 SHALL 令 `GuideBattleEntryContractTest#s6_protocolShallStayFrozenAndGapsShallRemainPending` FAIL，往 proto 追加字段 SHALL 令真红门禁的 proto 冻结检查 FAIL
