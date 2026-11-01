## Context

C++ 的距离有两套数据源，Java 只实现了其中一套：

- 单位战斗属性 eEffectCAte_AttackDist（SFightProperty.n32AttackDist，baseFp 下标 6，SSGUParameterMgr.cpp:64）：
  用于普攻索敌与行为树的距离判定（SSAI_Soldier.cpp:139、SSBTreeCon_SkillInDist.cpp:13、SSBTreeCon_SkillOutDist.cpp:13），
  并作为英雄属性下发（SSHero.cpp:1984 的 attackrange）。
- 技能配置里的释放距离：用于技能自身的施放距离校验（IfSkillUsableWithNowTarget）。

Java 现状：HeroSkillChaseSupport.isTargetOutOfRange 只取 cfg.getCastRange()，
普攻技能的 castRange 远大于单位 AttackDist，于是英雄普攻能打到明显更远的目标。

特效侧现状：Java 已有完整的效果类型（FlyEffect 会发 NotifySkillModelEmit、RangeEffect 发 NotifySkillModelRange、
LeadingEffect 发 NotifySkillModelLeading），但没有任何日志说明一次施放实际创建了哪些效果。
运行日志里只有服务器端的伤害效果记录，因此无法判断「特效不显示」是效果没创建、没下发，还是客户端没解析。

## Goals / Non-Goals

**Goals:**
- 普攻距离判定改用单位 AttackDist（C++ 同数据源）
- 英雄与 NPC 都在入场时按单位配置写入 AttackDist
- 补一条施放诊断日志，能把「创建了哪些效果、哪些表现类效果」暴露出来

**Non-Goals:**
- 不改其它技能（非普攻）的距离判定，仍用技能配置 castRange
- 不改效果本身的实现（FlyEffect / RangeEffect / LeadingEffect 保持现状）
- 不在本 change 内修改客户端表现或协议字段
- 不引入 C++ 的单位碰撞半径（Java 侧没有 GetObjCollideRadius 对应实现，距离公式只取 AttackDist）

## Decisions

### 决策 1：AttackDist 落到单位上

UnitConfig 增加 getBaseAttackDist()（baseFp 下标 6，与既有 getBaseMaxHp 同模式）。
GameUnit 增加 attackDist 字段与读写方法；英雄在 BattleService 入场时写入，
NPC 在 UnitConfigManager 应用配置处写入（与 maxHp / moveSpeed 同一处）。

### 决策 2：普攻距离用 AttackDist，其它技能沿用 castRange

HeroSkillChaseSupport.isTargetOutOfRange 增加分支：
技能类型为 NORMAL_ATTACK 且单位的 attackDist 大于 0 时用 attackDist，否则沿用 cfg.getCastRange()。
这样普攻与 C++ 的 LookForEnemy / SkillInDist 同口径，其它技能不受影响。

### 决策 3：施放诊断日志

在技能开始施放并创建效果的位置记录一条 DEBUG 日志（对齐 C++ TraceHeroSkill 的诊断习惯）：
battleId、caster、skillId、是否普攻、效果 ID 列表与各自类型、目标 objGuid。
只加日志，不改行为。

## Risks / Trade-offs

- 普攻距离变短后，英雄需要更靠近目标才能出手，可能表现为「追击距离变长」：这正是 C++ 的行为
- AttackDist 配置缺失时为 0，此时回退到 castRange，避免直接把普攻距离判成 0 导致完全打不到
- 诊断日志在 DEBUG 级别，每 tick 高频施放时会有日志量，但仅联调期需要，可后续降级

## Architecture Principles Compliance

1. SRP：距离判定留在 HeroSkillChaseSupport，属性读取留在 UnitConfig，单位持有自己的 AttackDist
2. OCP：新增分支而不是替换既有判定
3. LSP：不涉及继承
4. DIP：判定只依赖 GameUnit 与 SkillConfig 抽象
5. ISP：新增读写方法语义单一
6. LoD：判定不跨层访问配置
7. CARP：不涉及继承复用
8. A1（BattleSession 边界）：不涉及 BattleSession
9. A2（Spring 单例）：不涉及
10. A3（VirtualExecutors）：不涉及
11. A4（Nacos）：不涉及
12. A5（路由唯一归属）：不涉及消息路由
13. A6（完整复刻 C++、不抄死代码）：依据 SSGUParameterMgr.cpp:64、SSAI_Soldier.cpp:139、SSBTreeCon_SkillInDist.cpp:13；诊断日志必须有明确用途，不做无消费的埋点
14. A7（ID 对齐 C++）：不涉及
15. A8（线格式）：不涉及
16. A9（外部源码只读）：仅读取 cpp_lastwar
