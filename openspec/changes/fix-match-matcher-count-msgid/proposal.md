# Proposal: 修正匹配人数刷新消息 ID

## Why

用户 2026-12-05 实测：匹配时 AI 玩家进入房间后房间的数字没有变化、
「当前人数/最大人数」的当前人数不变。全库实测定位到协议层偏差：
- C++ `ThirdFunc/ProtoFile/GSToGC.proto` 的 `BattleMatcherCount.msgid` 带
  `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`（枚举值 130），
  `CMatchList_VsAI.cpp` / `CMatchList_Nomal.cpp` 用 `msg.msgid()` 下发；
  客户端 `CGLCtrl_GameLogic_MsgHandler.cs:374` 只在 case 130 处理
  `OnNetMsg_NotifyMatchNumber` → `eGameEvent_MatchNumber` →
  `TeamMatchSearchingWindow.ChangeMatchNumber(cur, max)` 写 `cur/max`。
- Java `common/src/main/proto/GSToGC.proto` 的 `BattleMatcherCount.msgid` **缺 default**，
  生成类默认取枚举首值 0（`eMsgToGCFromGS_Begin`）；`MatchListVsAI` 与
  `MatchRoomNomal` 据此把 `BATTLE_MATCHER_COUNT_MSG_ID` 与 `setMsgid` 都写成 0，
  并把「proto 中无对应枚举，C++ 取默认值 0」当成既有结论写进注释。客户端收不到
  130，人数永远不刷新。
- 实测 Java proto 的 `MsgID` 枚举其实有
  `eMsgToGCFromGS_NotifyBattleMatherCount = 130`，C# 生成类也有同名枚举；
  缺的只是 proto2 `optional` 枚举字段的 default 声明。

用户裁定：三项症状各建一个独立 change、连续做完；GSToGC.proto 只补
`BattleMatcherCount` 的 default（不全量对齐所有字段）。本 change 是第三个。

## What Changes

- 给 `common/src/main/proto/GSToGC.proto` 的 `BattleMatcherCount.msgid` 补
  `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`。
- `MatchListVsAI` / `MatchRoomNomal` 的 `BATTLE_MATCHER_COUNT_MSG_ID` 与
  `setMsgid` 改为 `eMsgToGCFromGS_NotifyBattleMatherCount`（值 130），
  据实订正注释中「无对应枚举、取默认值 0」的错误结论。
- 补定向测试与源码锁，锁定 `count` / `maxcount` 语义不变、消息 ID 为 130、
  回退到 0 即失败。
- 按 `cs` / `proto` token 回写服务器知识库。

## Capabilities

### New Capabilities
- `match-matcher-count`: 匹配人数刷新消息的 ID、字段语义与下发时机契约。

### Modified Capabilities
无。

## Impact

- `common`（proto 与生成类）、`central-server`（两个匹配列表与测试）；
  线格式的其余部分不变，仅修正一个消息的 ID 与 proto2 默认值声明。
- 按用户裁定 SHALL NOT 全量补齐其它 proto 字段的缺失 default。
