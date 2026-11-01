## Why

第二轮 Unity 联调（2026-11-01 20:53 那一局，battleId=1、玩家 guid=3）仍然失败，且复活表现与 C++ 不一致：

1. 普攻仍然释放不出。上一轮只改了技能请求入口 HeroSkillChaseSupport，**漏掉了普攻自己的门禁**：
   HeroAutoAttackSupport.isAutoAttackAllowed 末尾仍用 hasOtherRunningSkill，语义是「有别的技术在 running 就禁止普攻」，
   与 C++ CSSAI_Hero::AskStartAutoAttack（SSAI_Hero.cpp:135-176）的「同名才拒」相反。
   英雄只要放过任意一个技能，普攻就被永久禁掉。
2. 技能施放仍会失败。日志实证：
   20:53:45.615 [BATTLE_SKILL] start failed after enemy target resolved: userId=3 skillId=1200101 target=122
   即 skillManager.startCastSkill 返回 false。原因是我上一轮把「StopAllSkill 遇到不可打断技能」当成拒绝条件，
   而 C++ 在 AskUseSkill 的施放路径（SSAI_Hero.cpp:248-266）调用 StopAllSkill() 时**丢弃返回值**，
   只在移动 / 自动攻击 / 吸附入口（SSAI_Hero.cpp:63、95、162、316）检查它。Java 比 C++ 更严格，导致施放被拒。
3. 复活后原地复活、几乎空血、魔法值极低，与 C++ AskRebornHero（SSBattle_AskHandler.cpp:131-150）不一致：
   - ResetPos 落空：全库没有任何地方给 HeroRuntime 写 bornX / bornZ（grep 无 setBornX 调用），
     上一轮的复位分支依赖 HeroRuntime，实际取不到出生点，于是原地复活
   - 只回血不回蓝：revive(100) 只按 maxHealth 设血量，Mana 不恢复；C++ 是 FullHP 加 FullMP

## What Changes

- 普攻门禁 SHALL 与技能请求一致：只有同名技能正在运行才拒绝自动攻击
- 施放路径 SHALL 对齐 C++：先 StopAllSkill()，但 SHALL NOT 因为遇到不可打断的技能就拒绝本次施放（丢弃返回值）
- 复活 SHALL 对齐 C++ AskRebornHero：复位到英雄自己的出生点（C++ GetHeroBornPos），并同时满血与满蓝
- 出生点 SHALL 在英雄入场时落到英雄身上，SHALL NOT 依赖从未被赋值的 HeroRuntime.born

## Capabilities

### New Capabilities
（无）

### Modified Capabilities
- hero-skill-cast-switch：修正「不可打断的技能在跑」这一情形——施放路径 SHALL 尝试打断后继续，而不是拒绝
- hero-auto-relive：复活 SHALL 复位到英雄出生点，并同时满血与满蓝

## Impact

- 涉及架构约束 A6（完整复刻 C++ 语义）：两处都是把上一轮的自造/过严判定改回 C++ 语义
- 涉及代码：
  - scene-server/.../battle/combat/HeroAutoAttackSupport.java（普攻门禁）
  - scene-server/.../skill/SkillManager.java（施放路径不再因不可打断拒绝）
  - scene-server/.../gameobject/unit/Hero.java（出生点字段）
  - scene-server/.../battle/recovery/BattleRecoveryAppService.java（自动复活复位与满血蓝）
  - scene-server/.../battle/service/BattleService.java（入场时写入出生点）
- 影响面：英雄普攻、技能施放、死亡自动复活；买活沿用同一出生点来源（顺带修好 HeroRuntime.born 从未赋值的隐患）
- 本 change 有 C++ 语义变更，按 .codebuddy/rules/移植文档沉淀规则.md 需回写 SceneServerAnalysis
