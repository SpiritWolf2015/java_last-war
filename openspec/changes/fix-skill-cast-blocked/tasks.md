## 1. 技能配置字节布局对齐 C++ SSNewSkillCfg

- [x] 1.1 CS 编码：`NEW_SKILL_CFG_SIZE` 1240→1224，`encodeNewSkill` 各字段偏移按 C++ 表重写（含 bIfImpact / eSkillTargetCate 顺序）
- [x] 1.2 CS 解码：`decodeNewSkill` 同步修正
- [x] 1.3 SS 解码：`SkillConfigManager#parseNewSkillCfg` 的 upgradeLevel / normalAttack / releaseWay / cooldown / releaseMs / lastMs / targetCate / instant 八处偏移修正
- [ ] 1.4 【待确认】确认 `bIfImpact`(64) 是否可等价作为 Java 的瞬发判据
- [ ] 1.5 后续：补解析 `bIsConsumeSkill`(9) / `eUseWay`(52) / `n32TriggerRate`(56) / `bIfCheckTarState`(63)

## 2. 可观测性（失败不再静默）

- [ ] 2.1 `parseNewSkillCfg` 增加一条 INFO：skillId + 关键字段解析结果，便于下次一眼看出是否再错位
- [ ] 2.2 `BattleCombatAppService` 四处失败分支（:113 普攻分流 / :117 notAllowed / :123 invalid / :141 追击）补日志
- [ ] 2.3 `Skill#canCast` 失败（CD / MP / CP / 控制）补日志

## 4. 联调缺陷修复（玩家可感知：普攻无效 / 回城瞬发 / CD 到期不同步）

- [x] 4.1 【P0-1】普攻断链：`ReportGCMsgHandler` 新增 `MSG_ID_ASK_AUTO_ATTACK = 16406` 与 `handleAutoAttack`（`GCToSS.AutoAtk` 无业务字段，不解析消息体），switch 落点接入
- [x] 4.2 【P0-1】`VirtualThreadBattleMessageProcessor` 新增 `eMsgToGSToSSFromGC_AskAutoAttack_VALUE` 分支，落到 `handlePlayerAttack(playerId, 0L, HeroAutoAttackSupport.NORMAL_ATTACK_SKILL_ID)`（1001），对齐 C++ `AskStartAutoAttack`
- [x] 4.3 【P0-2】`Skill#startCast` 起始状态判据改为对齐 C++ `SSSkill.h:86-87 IfHasPreTime()`：`hasPreTime = prepare > 0 || release > 0`，仅 `!hasPreTime && isInstant()` 才直接 `enterReleasing`；`advanceImmediateStateTransitions` 的两条 0ms 短路保持不变
- [x] 4.4 【P1-3】`BattleCombatAppService` 技能请求被拒分支补 debug：skillId / 剩余 CD / 当前 MP / 需求 MP / 锁定目标 / 控制状态 / 是否有其它技能在跑
- [x] 4.5 【P1-3】`BattleCombatAppService#handleNormalAttackInBattle` 三个失败分支（无目标 / 目标不可攻击 / 目标非敌方）各补一条 debug
- [x] 4.6 【P1-4】`BattleUnitTickSystem#processUnitSkill` 增加英雄技能「剩余 CD 由 >0 变为 0」边沿检测，命中补发 `session.notifySkillInfoChanged`；单位移除时清理跟踪态

## 3. 测试与回归

- [x] 3.1 `SkillConfigManagerComplexEffectCfgParseTest` 按 C++ 布局构造字节并补 releaseWay 断言
- [x] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 Unity 实测：技能能释放、回城能读条
