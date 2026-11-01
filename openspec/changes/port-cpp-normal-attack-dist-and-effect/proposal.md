## Why

第三轮 Unity 联调（2026-11-01 21:31 那一局）反馈：普攻已经能释放，但两个表现与 C++ 不一致。

1. 普攻攻击距离明显比 C++ 服务器远。
   C++ 的普攻/追击判定用**单位战斗属性**：LookForEnemy 用 GetFPData(eEffectCAte_AttackDist)（SSAI_Soldier.cpp:139），
   行为树的 SkillInDist / SkillOutDist 也用它（SSBTreeCon_SkillInDist.cpp:13、SSBTreeCon_SkillOutDist.cpp:13），
   属性来源是 SFightProperty.n32AttackDist（SSGUParameterMgr.cpp:64，baseFp 下标 6）。
   Java 侧距离判定只用技能配置的 castRange（HeroSkillChaseSupport.isTargetOutOfRange），
   普攻技能的 castRange 远大于单位 AttackDist，于是打得到很远的目标。

2. 攻击特效不显示。
   目前没有任何日志能说明一次施放到底创建了哪些效果、下发了哪些 SkillModel 通知，
   只有服务器端的伤害效果记录（日志里 [SKILL_EFFECT] create: skillId=... effectIds=1）。
   表现类效果（Emit / Range / Leading）是否创建、是否下发通知，全靠日志才能定位，
   因此本 change 先补齐这条可观测性，再据实测结论决定缺的是配置解析还是通知链路。

## What Changes

- 普攻（NORMAL_ATTACK）的距离判定 SHALL 使用单位战斗属性 AttackDist，SHALL NOT 单用技能配置的 castRange
- 单位 SHALL 持有自己的 AttackDist（入场时按单位配置写入），其它技能仍按 castRange 判定
- 每次技能/普攻施放 SHALL 记录一条可观测日志：施放者、技能 ID、是否普攻、效果 ID 列表与各自类型，
  便于定位特效缺失是配置解析缺失还是通知未下发

## Capabilities

### New Capabilities
- normal-attack-distance：普攻距离判定使用单位 AttackDist 属性的规则
- skill-cast-effect-observability：技能施放的效果与通知可观测性（诊断能力）

### Modified Capabilities
（无）

## Impact

- 涉及架构约束 A6（完整复刻 C++ 语义）：距离判定改用 C++ 同数据源；诊断日志用于后续对齐
- 涉及代码：
  - scene-server/.../config/UnitConfigManager.java（getBaseAttackDist，baseFp 下标 6）
  - scene-server/.../gameobject/unit/GameUnit.java（attackDist 字段）
  - scene-server/.../battle/service/BattleService.java（英雄入场写入 attackDist）
  - scene-server/.../config/UnitConfigManager.java 的 NPC 配置应用分支（NPC 写入 attackDist）
  - scene-server/.../battle/combat/HeroSkillChaseSupport.java（普攻距离改用 AttackDist）
  - scene-server/.../skill/SkillManager.java 或 Skill.java（施放效果诊断日志）
- 影响面：普攻命中/追击判定；技能施放日志量（DEBUG 级别，量可控）
- 本 change 有 C++ 语义变更，按 .codebuddy/rules/移植文档沉淀规则.md 需回写 SceneServerAnalysis
