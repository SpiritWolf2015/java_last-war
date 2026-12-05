# match-matcher-count Specification

## Purpose

锁定 `GSToGC.BattleMatcherCount` 的 proto2 default 与两个匹配列表的人数刷新消息 ID（130），
保证客户端 `OnNetMsg_NotifyMatchNumber` 能刷新匹配界面的当前人数，且 `count` / `maxcount`
计算与下发时机不随消息 ID 修正而改变。

## Requirements

### Requirement: 匹配人数刷新 SHALL 使用 130 消息 ID

`GSToGC.BattleMatcherCount.msgid` SHALL 带 `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`；两个匹配列表 SHALL 以 `eMsgToGCFromGS_NotifyBattleMatherCount`（130）作为 `setMsgid` 与 `PostMsgToAll` 的 othermsgid，SHALL NOT 使用 0（`eMsgToGCFromGS_Begin`）。

#### Scenario: 人数刷新到达客户端

- **WHEN** 队伍加入、移除或匹配达成后下发 `BattleMatcherCount`
- **THEN** 消息 ID 与 `msgid` 字段 SHALL 均为 130，客户端 SHALL 进入 `OnNetMsg_NotifyMatchNumber` 并刷新 `cur/max`
- **AND THEN** `count` / `maxcount` 的计算与下发时机 SHALL 逐字不变，线格式其余部分不变

#### Scenario: 源码锁真红

- **WHEN** 检查两个匹配列表与 Java proto
- **THEN** 源码锁 SHALL 以真红验证「回退到 `eMsgToGCFromGS_Begin_VALUE` 或删除 default 即失败」
- **AND THEN** 本轮已由 `align-proto-msgid-defaults` 全量补齐其余 proto 字段的缺失 default，该范围约束随之解除
