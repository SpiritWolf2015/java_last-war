## Context

`GSToGC.BattleStateChange`（msgId 10）是战斗阶段推进的唯一广播通道，`state` 取值与客户端
`e_BattleState`（`unity_lastwar/Assets/Scripts/GameDefine/GameDefine.cs:145-151`，0..4）一一对应。

C++ 侧：`SSBattle.h:136-140` 定义 `eSSBS_SelectHero=0 / SelectRune=1 / Loading=2 / Playing=3 /
Finished=4`，`SSBattle::SetBattleState` 后用 `sMsg.set_state(m_eBattleState)`
（`SSBattle.cpp:152`、`SSBattle.cpp:875`、`SSBattle_MsgPoster.cpp:227`）直接把该枚举值发到线上。
（`GSToGC.pb.h:554-561` 里那套 `free/waiting/...` 命名是另一套历史枚举，C++ 战斗广播并未按它取值。）

Java 侧 `scene-server/.../battle/model/BattleState.java:17-23` 的 code 同样是 0..4，与客户端一致；
`BattleReconnectAssembler.mapBattleState()`（:94）也是 0/1/2/3/4。
唯独 `BattleService.broadcastBattleStateChange` 的四个调用点写死了 4 / 3 / 5 / 7。

## Goals / Non-Goals

**Goals：**

- 加载完成后客户端能收到 `state=3(playing)` 并切到战斗场景。
- 全阶段（选人 / 选符文 / 加载 / 开打 / 结束）广播值都与客户端枚举一致。
- 消灭"同一映射两份实现"的结构性隐患。

**Non-Goals：**

- 不改 `GSToGC.proto` 里 `BattleState` 的编号（0..4 与客户端、C++ 线上值一致）。
- 不改战斗阶段时长、deadline、bootstrap 逻辑。
- 不改客户端。

## Decisions

**决策 1：把 `broadcastBattleStateChange` 的参数从 `int` 改成 `BattleState`，内部用 `getCode()`。**

理由：类型化后编译器就能挡住"再写一个 7"；留 `int` 参数只会让下一个调用点继续猜。
`BattleState.getCode()` 已是 0..4，与客户端和 C++ 线上值三方一致。

**决策 2：顺手让 `BattleReconnectAssembler.mapBattleState` 委托 `BattleState.getCode()`。**

理由：仓库里已经出现"两份映射、其中一份是错的"——正是本次事故的形态。
收敛成一份后，重连与广播不会再分叉。改动面只有 1 个方法体。

**决策 3：`FINISHED` 用 4，不再使用 7。**

理由：源码注释"客户端使用 7 表示结束"没有依据；客户端 `eBS_Finished=4`，
且 C++ `CSUserMgr_SSMsg.cpp:70` 用的是 `GSToGC::BattleState::finish`。

## Risks / Trade-offs

- **风险**：改完 `state` 后，客户端在加载阶段会收到 `2(loading)` 而不是以前的 `3`，
  行为路径会变（之前误走 "battle play" 分支）。
  **缓解**：这正是期望行为——`eBS_Loading` 分支才会在 `curState < GS_Loading` 时发
  `eGameEvent_Loading(NestState=GS_Play)`；用户需在 Unity 上复测一次完整流程。
- **风险**：若还有其他地方广播 `BattleStateChange`（`ReportGCMsgHandler.sendBattleStateChange`）
  用了错值，会残留同样的问题。
  **缓解**：实施时 grep 全部 `setState(` 调用点逐个核对，并补一条"映射唯一"的单测。

## Migration / Rollback

无数据迁移。回滚即恢复字面量（会重新出现加载完毕不进战斗）。
