# Spec Delta

## MODIFIED Requirements

### Requirement: 引导战下发 SHALL 在全局 actor 内完成且协议 SHALL 保持冻结与缺口留待确认

建战 SHALL 在命令体内组 `CSToSS.CreateBattle`（`battleid`/`mapid`/`battletype`/`userinfo`/`aiRobotList`）、下发 `BattleBaseInfo` 与 `BattleSeatPosInfo`、推进玩家状态并登记 SS 承载计数；本 change SHALL NOT 改动任何 `.proto` 字段与 msgId。`UpdateGuideBattleStep`(8231) 消费侧 SHALL 由 `port-cpp-guide-step-completion`(F2) 的唯一认领者承接且发送侧 SHALL 零命中，`GuideAward`(302) 奖励 SHALL 由 `port-cpp-guide-battle-award`(F3) 的引导结算服务承接且 SS 侧 SHALL 零发送；`NotifySSGuideBattleEnd`(16434) 与 Unity 真机全流程 SHALL 留【待确认】。

#### Scenario: S5 下发形态与状态推进 SHALL 对齐 C++ CCSBattle::Start

- **WHEN** 一次成功建战
- **THEN** `CSToSS.CreateBattle` SHALL 携带 `battletype=Guide1|Guide2` 与单真人 seat=1、`BattleBaseInfo`/`BattleSeatPosInfo` SHALL 经 `CSToGS.OrderPostToGC` 下发、玩家 SHALL 置 Async 并写入 battleId、SS SHALL `addBattleNum(1)`；漏任一项 SHALL 令 `GuideBattleCreationServiceTest#s5_createBattleShallCarryGuideTypeAndNotifyClient` FAIL

#### Scenario: S6 协议冻结与零消费缺口 SHALL 留待确认

- **WHEN** 复核本 change 改动清单与 `design.md`/`tasks.md` 的【待确认】段
- **THEN** 四个 `.proto` 文件 SHALL 零改动（`git diff --name-only -- '*.proto'` 为空）、生产源码 SHALL NOT 出现 16434 的发送调用；8231 消费侧 SHALL 恰好一个认领者且生产源码 SHALL NOT 出现 8231 发送调用（F2），302 SHALL 仅由引导结算服务组包且 SS 侧 SHALL 零发送（F3）；2.6 中已实施部分由 F2/F3 销项、16434 与 3.1 SHALL 明确登记为【待确认】；往生产源码加 16434 发送或删掉【待确认】段 SHALL 令 `GuideBattleEntryContractTest#s6_protocolShallStayFrozenAndGapsShallRemainPending` FAIL，往 proto 追加字段 SHALL 令真红门禁的 proto 冻结检查 FAIL
