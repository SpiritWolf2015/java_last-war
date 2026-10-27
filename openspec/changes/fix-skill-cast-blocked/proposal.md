## Why

Unity 联调实测：英雄只能移动，**任何技能都放不出来，包括回城**。

已排除的环节（均有日志实证，`logs/scene-server.log` 2026-10-27）：

- 消息未注册：否。16395 经 GS `ReportGCMsg` 外层转发，scene 侧只注册外层
  （`SceneServerDeserializerConfig`），内层由 handler 自解析
- handler 缺失：否。`ReportGCMsgHandler.java:118` → `handleUseSkill`:391 →
  `VirtualThreadBattleMessageProcessor` → `BattleCombatAppService#attack`:40
- 技能配置为空：否。12:21:23.147 `[BattleSession] 学习技能: 1204401`，配置已到位
  （CS 经 `NotifyNewSkillCfgList(16404)` 下发，`CsCfgFanoutService.java:105`）
- SkillManager 未初始化：否。`UnitRegistry#registerUnit`:77-79 创建

断点在"起手判定"之后，三条候选根因：

**（1）技能请求一律退化成"追击"，追击意图又被移动清掉（证据最强）**

```java
// BattleCombatAppService.java:144
shouldEnterWantUseSkill -> rememberWantUseSkill(...)   // 只记意图 + 移动，不起手
// BattleMovementAppService.java:153
handleDirectionalMove(...) -> session.clearWantUseSkill(userId)   // 无条件清
```

日志里 12:21:23.149 起手后紧接着"单位开始移动(TARGET)"（走 wantUseSkill 追击分支），
随后 12:21:34/35 同样，且被 16387 移动消息覆盖；Unity 摇杆约 60ms 一条 16387，
任一条都会把追击施法意图清掉 → 永远兑现不了。

C++ 对照：`CSSAI_Hero::AskMoveDir`（`SSAI_Hero.cpp:56`）**只在 `AskUseSkill` 内清 `m_pWantUseSkill`**，
移动仅置 `m_ifMoveDir`。Java 多清了一处，需先逐行核对 C++ 再定改法。

**（2）起手失败全部静默，掩盖真实失败原因（排查阻塞项）**

`BattleCombatAppService.java:106/117/123/134` 失败直接 return，:137 仅 debug；
`Skill#canCast`（`Skill.java:1107`）蓝量不足也静默 false。一次复现无法区分是 CD、蓝量、目标还是距离。

**（3）回城技能【待确认】**

- C++ 回城是技能不是独立消息：`SSBTreeAct_TransHome.cpp:8` → `AskUseSkill(c_transHomeSkillID)`，
  `SSAI_HeroRobot.h:23` `c_transHomeSkillID = 100001`；`GCToSS.proto` 内无 Recall/Teleport 消息
- Java `RobotAiConstants.TRANS_HOME_SKILL_ID = 100001` 同路径
- 但 **C++ 侧也查不到 `un32ID=100001` 的技能配置**（`conf/CSBattleMgr/NewSkill/` 全表无该 ID，
  `SkillCfg_manager.xml` 最小为 1100001）
  → 不能断定"Java 缺配置"，需先核实 C++ 原件里回城是否真的可用（可能机器人专用、或由表现层兜底），
  避免照抄 C++ 侧的死路径

## What Changes

- 逐行核对 C++ `CSSAI_Hero::AskMoveDir` / `AskUseSkill` 对 `m_pWantUseSkill` 的清理时机，
  据此收敛 Java 的清理点（移动路径不得无条件清施法意图）
- 在 `BattleCombatAppService` 的 4 处失败分支与 `Skill#canCast` 补 warn 日志
  （skillId / 当前 MP / 目标 / 距离 / castRange / CD），让失败原因可观测
- 回城：先出【待确认】结论（C++ 原件是否可用），确认后再决定是补配置还是照 C++ 维持不可用；
  **在结论出来前不新增 100001 配置**
- 补定向测试：连续移动消息不应清掉已记录的 wantUseSkill；技能失败分支有日志可断言

## Capabilities

### New Capabilities

- `battle-skill-cast`：技能请求的起手判定与"追击施法意图"的生命周期，
  以及失败原因的可观测性

### Modified Capabilities

（无）

## Impact

- 改 `battle/combat/BattleCombatAppService.java`（起手/清理/日志）、
  `battle/move/BattleMovementAppService.java`（清理时机）
- 风险：放宽"移动不清意图"可能改变追击手感，需与 C++ 语义逐条对齐后再改；
  加日志属低风险
- 回归：`mvn -pl scene-server test`，`BattleCombatAppService`/`BattleMovementAppService` 相关测试，
  再 Unity 实测：边移动边放技能能否起手
