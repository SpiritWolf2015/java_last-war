## Why

Unity 客户端里英雄被敌方小兵打死后再也不复活，只能躺尸到战斗结束。运行日志实证（2026-11-01 19:23 那一局，battleId=1、玩家 guid=2、英雄 objGuid=113）：

- 19:23:40.350 Unit 113 died
- 19:23:40.355 Unit 113 killed by 133
- 此后到 19:25 服务停止，没有任何 revived 记录，也没有任何复活相关通知

Java 侧缺的是 C++ 的两段机制：

1. C++ 对死亡单位仍然走心跳：CSSGameUnit::OnGameUnitHeartBeat（SSGameUnit.cpp:83-89）第一件事就是判断 IsDead() 为真时调用 CheckDeadState()，其后才做状态检查与 AI 心跳。
   Java GameUnit.onHeartBeat（第 917-920 行）开头就是 isAlive 或 alive 为假时直接 return，死亡单位的 checkDeadState() 永远不会被调用，复活判定连入口都没有。
2. C++ 英雄死亡满复活时间自动复活：CSSHero::CheckDeadState（SSHero.cpp:1846-1850）判定死亡时长大于等于 GetFPData(eEffectCate_ReliveTime) 时调用 AskRebornHero。
   复活时间来自单位战斗属性 n32ReliveSecond（SSGUParameterMgr.cpp:55，配置字段 n32BaseReliveTime），Java 侧已解析为 SFightProperty.reliveSecond，在 baseFp 下标 11。
   Java Hero.checkDeadState（第 244-248 行）只有「血量小于等于 0 且未死则 die()」，没有复活分支；beginReliving() 唯一的调用点是被动技能 PassiveEffectRelive，且没有任何心跳去检查 reliveEndTimeMillis 到期。

## What Changes

- 死亡单位的心跳 SHALL 对齐 C++：先执行死亡状态检查，再结束本次心跳，不再一进门就 return
- 英雄死亡 SHALL 进入回生计时（死亡时刻加 reliveSecond），到期 SHALL 自动复活
- 复活动作 SHALL 对齐 C++ CSSBattle::AskRebornHero（SSBattle_AskHandler.cpp:131-150）：
  通知 NotifyHeroReborn、阵营为 CAMP_1 时设置朝向、切回 Free 状态、复位到出生点、满血满蓝、同步状态
- 复活时间 SHALL 取自单位战斗属性（baseFp 下标 11），SHALL NOT 硬编码

## Capabilities

### New Capabilities
- hero-auto-relive：英雄死亡后按配置复活时间自动复活的完整链路（计时、到期判定、复活动作与通知）

### Modified Capabilities
（无）

## Impact

- 涉及架构约束 A6（完整复刻 C++ 语义）：本次是把 C++ 已有但 Java 缺失的机制补齐
- 涉及代码：
  - scene-server/.../gameobject/unit/GameUnit.java（死亡心跳入口）
  - scene-server/.../gameobject/unit/Hero.java（复活判定与复活时长字段）
  - scene-server/.../config/UnitConfigManager.java（baseFp 下标 11 的读取方法）
  - scene-server/.../battle/recovery/BattleRecoveryAppService.java（自动复活编排，复用既有买活编排的复位与通知）
  - scene-server/.../battle/manager/BattleSession.java（只做单行委托与线程门禁）
  - scene-server/.../battle/service/BattleService.java（创建英雄时写入复活时长）
- 影响面：仅英雄；NPC 死亡走刷新或销毁链路，不受影响（C++ 的 CheckDeadState 只有 CSSHero 有实现）
- 本 change 有 C++ 语义变更，按 .codebuddy/rules/移植文档沉淀规则.md 需回写 SceneServerAnalysis
