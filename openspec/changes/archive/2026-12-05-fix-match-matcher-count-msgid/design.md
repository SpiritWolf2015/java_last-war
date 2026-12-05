# Design（2026-12-05 · 匹配人数刷新消息 ID）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| C++ proto | `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:129` 有 `eMsgToGCFromGS_NotifyBattleMatherCount = 130`；`BattleMatcherCount.msgid` 在 `:513` 带 `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`，字段为 `count` / `maxcount` |
| C++ 下发 | `CMatchList_VsAI.cpp:19-23` / `:35-39` / `:90-94` 与 `CMatchList_Nomal.cpp:132-134` / `:155-157` / `:206-208` 构造 `BattleMatcherCount` 后 `PostMsgToAll(msg, msg.msgid())`；VsAI 的 `set_count(mUserCount)`、`set_maxcount(PlayerModel[0])`，Nomal 的 `count` 带 `mMustCount[mCurRoomTime]` 下限、`maxcount` 为 `SeatCount` |
| 客户端 | `CGLCtrl_GameLogic_MsgHandler.cs:374` case 130 调 `OnNetMsg_NotifyMatchNumber`（`:986-995`）广播 `eGameEvent_MatchNumber(count, maxcount)`；`TeamMatchSearchingWindow.cs:56/116` 订阅并写 `cur/max` |
| Java proto | `common/src/main/proto/GSToGC.proto:134` 有 `eMsgToGCFromGS_NotifyBattleMatherCount = 130`，但 `:518` 的 `BattleMatcherCount.msgid` 无 default → protobuf 生成类默认 0（`eMsgToGCFromGS_Begin`） |
| Java 现状 | `MatchListVsAI.java:38` 与 `MatchRoomNomal.java:33` 的 `BATTLE_MATCHER_COUNT_MSG_ID = eMsgToGCFromGS_Begin_VALUE`；两处 `setMsgid(eMsgToGCFromGS_Begin)`、`postMsgToGc(0, payload)`；`MatchListVsAI` 的类注释把「无对应枚举、C++ 取默认值 0」写成结论 |
| 两个匹配列表 | `MatchListVsAI.postMatcherCount()`（178-185）与 `MatchRoomNomal` 的 278-287 行；后者 `setCount(count)` 的 `count` 计算与 C++ `CMatchList_Nomal` 对应，本 change 不动 |
| proto 全局偏差 | Java `GSToGC.proto` 相对 C++ 普遍缺 `[default = ...]`，用户裁定本轮只补 `BattleMatcherCount`，其余留档不改 |
| 知识库 | `cs` → `docs/cppToJava/servers/central/`；`proto` → `docs/cppToJava/servers/common/`（跨服/协议结论按 `移植文档沉淀规则.md` 归 common） |

## 决策

### D1 · proto 补 default

只给 `BattleMatcherCount.msgid` 补
`[default = eMsgToGCFromGS_NotifyBattleMatherCount]`，与 C++ 原件逐字一致；
SHALL NOT 全量补齐其它字段。生成类默认值随之变为 130，但代码仍显式
`setMsgid(eMsgToGCFromGS_NotifyBattleMatherCount)`，不依赖隐式默认。

### D2 · 两处下发改 130

`MatchListVsAI` / `MatchRoomNomal` 的 `BATTLE_MATCHER_COUNT_MSG_ID` 改为
`GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount_VALUE`（130），
`setMsgid` 改为 `GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleMatherCount`。
`count` / `maxcount` 的计算与 `PostMsgToAll` 的时机逐字不变。
据实订正 `MatchListVsAI` 的类注释（原文把错误默认值当成 C++ 语义）。

### D3 · 测试与知识库

补「消息 ID 为 130、msgid 为 130、count/maxcount 语义不变」的定向测试与
源码锁（回退到 0 即 FAIL）；`mvn test` + `check_all.py` 12 步 +
`openspec validate --changes` 全绿。tasks 勾齐后按 `cs` / `proto` token
派 `doc-syncer` 回写知识库再归档。

## Risks / Trade-offs

- **[proto 生成]** 改 proto 后需 `mvn install -pl common`（或 `-am` 触发重新生成），
  否则其它模块看不到新默认值；本 change 的代码显式设 msgid，不依赖生成类默认值。
- **[范围]** 其余 proto 字段缺失 default 是已知系统性偏差，按用户裁定不在本轮处理，
  design 与知识库留档。

## 实施复核（2026-12-05 · 收尾前）

- `common/src/main/proto/GSToGC.proto:518` 已补
  `[default = eMsgToGCFromGS_NotifyBattleMatherCount]`；执行 `mvn -pl common install -DskipTests`
  后生成类 `BattleMatcherCount` 构造器由 `msgid_ = 0` 变为 `msgid_ = 130`（实测
  `GSToGC.java:37822`）。
- `MatchListVsAI` / `MatchRoomNomal` 的 `BATTLE_MATCHER_COUNT_MSG_ID` 与 `setMsgid`
  均改为 130；`MatchListVsAI` 的错误类注释据实订正，`count` / `maxcount` 与下发时机未动。
- 新增 `BattleMatcherCountMsgIdTest`（4 例：proto default、两处帧头/帧体 msgid、
  `count` / `maxcount` 语义、源码锁），`MatchListVsAITest` 旧断言演进为「应以 130 广播 /
  SHALL NOT 以 0 广播」。定向测试首次因 `FakePlayer` 也收集 `MatchTeam` 的组队广播导致
  `msgIds.size()` 为 6 而失败，改为按 `indexOf(130)` 定位对应 payload 后通过。
- 验证：`mvn test`（8 模块）exit=0；`python scripts/ci/check_all.py` 12 步
  `ALL CHECKS PASSED`；`openspec validate --changes` `1 passed, 0 failed`。
- 知识库按 `cs` / `proto` 两个 token 分别回写 `docs/cppToJava/servers/central/details/06-*.md`
  与 `docs/cppToJava/servers/common/details/03-*.md`，各自登记最近 `00-索引.md`。
  主 agent 复核后订正了 4 处行号引用与瞬时状态措辞，避免归档后过时。

## 架构原则对照

- 冻结线格式：只补 proto2 的 default 声明与修正消息 ID，不改字段结构。
- 路由唯一归属：130 仍只由两个匹配列表的人数下发使用。
