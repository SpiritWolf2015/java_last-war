## 1. 普攻门禁（scene-server）

- [x] 1.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/HeroAutoAttackSupport.java：
      isAutoAttackAllowed 末尾的 hasOtherRunningSkill 改为 hasSameRunningSkill，
      对齐 C++ CSSAI_Hero::AskStartAutoAttack（SSAI_Hero.cpp:135-176）。

## 2. 施放路径 StopAllSkill（scene-server）

- [x] 2.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/SkillManager.java：
      startCastSkill 仍先调用 stopAllSkillExcept，但不再把返回值当拒绝条件，
      对齐 C++ AskUseSkill 施放路径丢弃返回值（SSAI_Hero.cpp:248-266）。
- [x] 2.2 更新 SkillCastSwitchTest：原「不可打断则拒绝」场景改为「不可打断仍尝试施放」。

## 3. 复活出生点与满血蓝（scene-server）

- [x] 3.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/Hero.java：
      增加 bornX / bornY / bornZ / bornAngle 与 bornPosInitialized 及读写方法。
- [x] 3.2 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleService.java：
      入场时用 calcHeroSpawn 的结果调用 hero.setBornPos，对齐 C++ GetHeroBornPos。
- [x] 3.3 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/recovery/BattleRecoveryAppService.java：
      autoRebornHero 用英雄出生点复位，并显式满血与满蓝，对齐 C++ ResetPos 加 FullHP 加 FullMP。
- [x] 3.4 更新 HeroAutoReliveTest：断言复活后满血、满蓝、位置为出生点。

- [x] 3.5 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/passive/effect/PassiveEffectRelive.java：
      trigger 只对 NPC 进入回生态，onHeartBeat 只对 NPC 做复活回补，
      对齐 C++ CSSPassiveEffect_Relive::Trigger（SSPassitiveEffect_Relive.cpp:19-23）的 TryCastToNPC 分支；
      同步更新 PassiveSkillSystemTest 与 BattlePassiveTickSystemTickTest 用真正的 NPC 验证被动回生，
      并新增「英雄不被被动回生复活」的测试。

## 4. 测试与验证

- [x] 4.1 先导出 JDK 21（export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 且把 bin 加入 PATH）。
- [x] 4.2 跑 HeroAutoReliveTest 与 SkillCastSwitchTest 定向测试通过（3 加 4）。
- [x] 4.3 跑全量 mvn -pl scene-server test 确认既有测试不回归（1028 个通过）。
- [ ] 4.4 联调：Unity 复测普攻可释放、英雄死亡后在出生点满血满蓝复活。
