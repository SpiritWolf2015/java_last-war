## Context

C++ 侧技能施放的准入与互斥在 CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:181-275），顺序是：

1. IfPassitiveState() 则拒绝（eEC_AbsentOrderPriority）
2. 沉默 eEffectCate_Silence 大于 0 则拒绝
3. 吸附中则拒绝
4. GetSkillByID 为空则拒绝（eEC_CanNotFindTheSkill）
5. pSkill->IfSkillUsable() 不满足则拒绝（缴械 / 眩晕 / CD / 资源不足，靠返回值区分）
6. m_pNowSkill 与请求技能同 ID 则拒绝（SSAI_Hero.cpp:213-218）
7. 当前技能处于前摇（IfSkillBeforeHit()）或引导（eSkillState_Using）则排队：m_nextSkill = pSkill（SSAI_Hero.cpp:219-222）
8. 其余情况：IfSkillUsableWithNowTarget() 距离不足则追击施法（m_pWantUseSkill 加 MoveToTar）；可行则 CancleAttack()、StopAllSkill()、m_pNowSkill = pSkill、pSkill->Start()（SSAI_Hero.cpp:248-270）

也就是说：C++ 只在同名技能运行时拒绝，其它运行中的技能一律先打断再施放。

Java 现状两处与 C++ 相反：

- HeroSkillChaseSupport.isSkillRequestAllowed（36-38 行）用 skillManager.hasOtherRunningSkill(skillId)，语义是「有不同名技能 running 就拒绝」，等于把第 6 条写反
- SkillManager.startCastSkill（366-368 行）在 isAnySkillRunning() 且当前技能非 running 时直接返回 false，等于在第 8 条前加了一道 C++ 没有的拒绝门

Java 侧已有的可打断能力：Skill.interrupt()（要求 config.isInterruptible() 且 state.canBeInterrupted()）、Skill.forceEnd()、Skill.tryCancelForMove()；SkillState 已有 PREPARING / RELEASING / USING / LASTING / END，可对应 C++ 的前摇与引导。

## Goals / Non-Goals

**Goals:**
- 请求准入只对同名技能 running 拒绝
- 新技能施放前按 C++ StopAllSkill() 打断其它 running 技能；不可打断时才拒绝本次请求
- 当前技能处于 PREPARING 或 USING 时，把请求排队等当前技能结束，而不是丢弃
- 保留 C++ 全部既有拒绝项，不新增拒绝项

**Non-Goals:**
- 不改技能状态机本身（PREPARING/RELEASING/USING/LASTING 的推进逻辑）
- 不改普攻的索敌规则（TargetSelectionService 只认锁定目标是既有决策，不在本 change 内）
- 不改动 AI 小兵的 AIController 分支
- 不引入全局注册表或 ID 前缀之类的自造结构

## Decisions

### 决策 1：准入判定改为同名判定

HeroSkillChaseSupport.isSkillRequestAllowed 中把 hasOtherRunningSkill(skillId) 换成「同名 running 才拒绝」。
在 SkillManager 上新增 hasSameRunningSkill(int skillId)（与既有 hasOtherRunningSkill 相邻放置，保持单一职责），
保留 hasOtherRunningSkill 仅供诊断日志使用，SHALL NOT 再作为拒绝条件。

### 决策 2：施放前 StopAllSkill，不可打断才拒绝

SkillManager.startCastSkill 中把
「isAnySkillRunning() 且当前技能非 running 则返回 false」
改为对齐 C++：

1. 请求技能自身已在 running，交给既有逻辑（同名重复施放由决策 1 拦住）
2. 存在其它 running 技能，逐个 interrupt()；interrupt 后仍处于 running 的技能视为不可打断，返回 false
3. 全部可打断或没有其它 running 技能，继续原有 canCast 与 startCast

Skill.interrupt() 已经有「是否可打断」的判定（isInterruptible() 与 state.canBeInterrupted()），
直接复用，SHALL NOT 新增第二套可打断判定。

### 决策 3：前摇 / 引导期间排队

C++ 的 m_nextSkill 需要一个每玩家的承载位。Java 侧既有 HeroSkillChaseRuntime（追击施法 wantUseSkill）结构，
排队 SHALL 落在同类每玩家结构上，由 BattleSession 持有，SHALL NOT 放进静态 Map。

排队位的消费点 SHALL 是当前 running 技能结束时，即在技能推进到 END 或 FREE 的同一处检查并立即施放排队技能。
若现有技能结束路径没有统一收口，本 change 只做最小承载并在 tasks 中标注该消费点为必须项，
SHALL NOT 留下「写入但永不消费」的死字段。

## Risks / Trade-offs

- 打断可能中断正在生效的技能：这是 C++ 的既定行为（StopAllSkill），与旧行为（一律拒绝）相比风险更低，旧行为是永久卡死
- 排队位若消费点遗漏会变成死字段：按规则 SHALL NOT 留下死字段，若实现时发现没有统一结束收口，优先放弃排队、改为「前摇/引导期间按 C++ 语义走打断」，并在 tasks 中说明取舍
- 影响既有测试：BattleCombatAppServiceTargetingTest 覆盖了「超出距离进入追击施法」，本 change 改动准入与施放闸门，需要同步跑该测试确认不回归

## Architecture Principles Compliance

1. SRP：准入判定留在 HeroSkillChaseSupport，施放闸门与打断留在 SkillManager，职责不混
2. OCP：通过在既有类内调整判定实现，不新增平行实现
3. LSP：不涉及继承
4. DIP：依赖既有 Skill 与 SkillManager 抽象，不引入具体实现耦合
5. ISP：新增方法只暴露查询语义，不扩大接口面
6. LoD：调用方只与 SkillManager 交互，不直接遍历 skills 集合
7. CARP：不涉及继承复用
8. A1（BattleSession 边界）：BattleSession 只提供每玩家排队位的存取，SHALL NOT 承载判定逻辑
9. A2（Spring 单例）：不涉及
10. A3（VirtualExecutors）：不涉及，无新增异步
11. A4（Nacos）：不涉及
12. A5（路由唯一归属）：不涉及消息路由
13. A6（完整复刻 C++、不抄死代码）：本 change 的核心。所有判定以 C++ SSAI_Hero.cpp:181-275 为准；排队位若实现必须有消费点，否则不实现
14. A7（ID 对齐 C++）：不涉及
15. A8（线格式）：不涉及
16. A9（外部源码只读）：只读取 cpp_lastwar 作为依据，改动全在 java_last-war
