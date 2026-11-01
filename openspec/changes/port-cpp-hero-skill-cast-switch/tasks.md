## 1. 准入判定改同名判定（scene-server）

- [x] 1.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/SkillManager.java：
      新增 hasSameRunningSkill(int skillId)（与既有 hasOtherRunningSkill 相邻），语义为「当前 running 技能与入参同 ID」。
- [x] 1.2 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/HeroSkillChaseSupport.java：
      isSkillRequestAllowed 第 36-38 行的 hasOtherRunningSkill 判定改为 hasSameRunningSkill，
      对齐 C++ SSAI_Hero.cpp:213-218；hasOtherRunningSkill 仅保留在诊断日志里。

## 2. 施放前 StopAllSkill（scene-server）

- [x] 2.1 scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/SkillManager.java：
      startCastSkill 中「isAnySkillRunning() 且当前技能非 running 则 return false」改为对齐 C++ 的打断流程：
      对其它 running 技能逐个 interrupt()，仍有 running 的视为不可打断并返回 false，否则继续 canCast 与 startCast。
- [x] 2.2 不可打断时 SHALL 记录一条含请求技能 ID 与当前技能 ID 的日志（英文），便于联调定位。

## 3. 前摇 / 引导排队（scene-server）

- [x] 3.1 排队位落在每单位 SkillManager（nextSkillId / nextTargetObjGuid，对齐 C++ m_nextSkill），
      消费点是 SkillManager.heartBeat（当前技能结束后自动施放），SHALL NOT 放进全局结构；
      BattleCombatAppService.handleSkillAttackInBattle 在 PREPARING/USING 时写入排队位。
- [x] 3.2 新增 SkillCastSwitchTest 覆盖「前摇中请求被排队并在结束后施放」以及不留下死字段（排队位被消费）。

## 4. 测试与验证

- [x] 4.1 先导出 JDK 21（export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 且把 bin 加入 PATH）。
- [x] 4.2 跑 mvn -pl scene-server test 覆盖既有追击施法语义，确认不回归（BattleCombatAppServiceTargetingTest 在全量内）。
- [x] 4.3 新增定向测试 SkillCastSwitchTest（scene-server/src/test/.../skill/）：覆盖「A 技能 running 且可打断时请求 B 被施放」
      「不可打断时拒绝」「同名判定」「排队被消费」四条场景，4 个测试通过。
- [x] 4.4 跑全量 mvn -pl scene-server test 通过（1025 个：既有 1021 + 新增 4）。
