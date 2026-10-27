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

## 3. 测试与回归

- [x] 3.1 `SkillConfigManagerComplexEffectCfgParseTest` 按 C++ 布局构造字节并补 releaseWay 断言
- [x] 3.2 全量 `mvn test` BUILD SUCCESS
- [ ] 3.3 Unity 实测：技能能释放、回城能读条
