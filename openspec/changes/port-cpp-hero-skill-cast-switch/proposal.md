## Why

Unity 客户端进入战斗后，英雄既打不出普攻也放不出技能。运行日志实证（2026-11-01 19:23 那一局，battleId=1、玩家 guid=2、英雄 objGuid=113）：

- 客户端确实发出了攻击请求：16395 AskUseSkill 共 8 次、16406 AskAutoAttack 共 28 次，全部成功 submit 进战斗队列
- 战斗线程内每次都被同一条判定拒绝：
  [BATTLE_SKILL] request not allowed: userId=2 skillId=1203401 remainCdMs=0 mp=100 needMp=30 lockedTarget=129 silenced=false blinded=false disarmed=false stunned=false controlled=false otherRunning=true
  8 次请求全部是 otherRunning=true，其余条件（CD、蓝量、沉默、缴械、眩晕）都正常

根因是 Java 把 C++ 的「同名技能正在运行才拒绝」写成了「只要有别的技能在运行就拒绝」，方向相反：

- C++ CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:213-222）：只有 m_pNowSkill 与请求技能同 ID 时才拒绝；当前技能处于前摇或引导中则排队；其余情况走 StopAllSkill() 后直接 Start()（SSAI_Hero.cpp:262-266）
- Java HeroSkillChaseSupport.isSkillRequestAllowed（第 36-38 行）用 skillManager.hasOtherRunningSkill(skillId)，其语义是「有不同名技能在 running 就拒绝」（SkillManager.java:429-432）
- Java SkillManager.startCastSkill（第 366-368 行）还有第二道同样的闸门：isAnySkillRunning() 且当前技能非 running 时直接返回 false，注释写着「对齐 C++：读条/释放互斥」，但 C++ 并没有这道拒绝，而是先打断再施放

后果：一旦英雄身上有任何一个技能处于 running（普攻技能在自动攻击下长期处于 running），后续所有技能与普攻请求被永久拒绝，玩家表现为「点了普攻没反应」。

## What Changes

- 请求准入判定 SHALL 对齐 C++：只有同名技能正在运行时才拒绝请求
- 施放入口 SHALL 对齐 C++ StopAllSkill()：请求新技能时先打断其它 running 技能，只有不可打断时才拒绝，SHALL NOT 仅因有别的技术在跑就拒绝
- 当前技能处于前摇（PREPARING）或引导（USING）时 SHALL 排队等它结束，而不是丢弃请求
- 保留 C++ 已有的拒绝项：被动失控状态、沉默（非普攻）、致盲（普攻）、缴械（普攻）、眩晕、CD、蓝量

## Capabilities

### New Capabilities
- hero-skill-cast-switch：英雄技能与普攻请求的准入、打断与排队规则（对齐 C++ CSSAI_Hero::AskUseSkill 与 StopAllSkill）

### Modified Capabilities
（无：现有 spec 中没有覆盖施放准入的能力）

## Impact

- 涉及架构约束 A6（完整复刻 C++ 语义）：本次是把自造的反向判定改回 C++ 语义，属于纠偏而非新增
- 涉及代码：
  - scene-server/.../battle/combat/HeroSkillChaseSupport.java（准入判定）
  - scene-server/.../skill/SkillManager.java（施放入口与 StopAllSkill）
  - 排队承载落在 BattleSession 的既有 HeroSkillChaseRuntime 或同等每玩家结构上，SHALL NOT 自造全局结构
- 影响面：英雄施放技能与普攻；AI 小兵走 AIController 的 normalAttack 分支，不受本次改动影响（日志中 1150101/1150301 一直在正常施放）
- 本 change 有 C++ 语义变更，按 .codebuddy/rules/移植文档沉淀规则.md 需回写 SceneServerAnalysis
