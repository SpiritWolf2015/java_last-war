# battle-building-ai-range Specification

## Purpose

对齐 C++ `CSSAI_Building` / `CSSNPC::GetSight` 的配置驱动语义：建筑 AI 按 NPCCfg 的 `n32GuardDist` 索敌、`n32AttackDist` 开火，并锁定 SNPCCfg 下发到普攻技能解析的配置链不得回退。

## Requirements

### Requirement: 建筑 AI SHALL 按 NPCCfg 的守卫/攻击距离索敌与开火，且普攻技能配置链 SHALL 保持可用
服务端 SHALL 对齐 C++ `CSSAI_Building` / `CSSNPC::LookForEnemy` 的配置驱动语义，使箭塔在 `n32GuardDist` 内索敌、在 `n32AttackDist` 内开火；SNPCCfg 下发到普攻技能解析的链路 SHALL NOT 回退。

#### Scenario: 建筑 AI 半径来自 NPCCfg（D1）

- **WHEN** `BattleAiFactory.createForUnit` 为 `NpcAiKind.BUILDING` 的 NPC 装配 `AiBehaviorService`
- **THEN** SHALL 经 `GameUnitUtils.getConfigLookup(npc)` 读 `UnitConfig`，用 `guardDist` 覆盖 `detectionRange`、用 `getBaseAttackDist()` 覆盖 `attackRange`
- **AND THEN** 21004/21005 的 `detectionRange` 与 `attackRange` SHALL 均为 1450，`canChase` 保持 false（站桩开火）

#### Scenario: 非建筑与配置缺失回退（D2）

- **WHEN** NPC 为 SOLDIER / WILD / DEFAULT，或 `UnitConfig` 缺失、`guardDist`/`getBaseAttackDist()` 为 0
- **THEN** SHALL 保留 `AIConfigUtils` 既有默认配置，SHALL NOT 改动其他 AI 策略或 `AIConfigUtils` 默认值

#### Scenario: SNPCCfg 普攻技能配置链（D3，回归保护）

- **WHEN** CS 下发 `NotifyNPCCfgList`(16393) 与 `NotifyNewSkillCfgList`
- **THEN** `CsCfgManager.loadNpcCfg` SHALL 从 `un32SkillType1..5` 填 `SNPCCfg.skillList`，`UnitConfigManager.toNpcConfig` SHALL 赋给 `UnitConfig.npcSkillList`，`SkillConfigManager.toSkillConfig` SHALL 用 `src.ifNomalAttack` 设置 `normalAttack`
- **AND THEN** `HeroAutoAttackUtils.resolveNormalAttackSkillId` 对 21004 SHALL 解析出 1150501（实测 `present=true, normalAttack=true`），配置链 SHALL NOT 被本轮改动破坏

#### Scenario: 广播与状态同步出口不变（D4）

- **WHEN** 建筑 AI 发起普攻
- **THEN** SHALL 经既有 `SkillManager.startCastSkill` 与 `SkillStateSyncSystem` 下发技能状态，SHALL NOT 改协议、线程模型或 `BattleSession` 承载业务
