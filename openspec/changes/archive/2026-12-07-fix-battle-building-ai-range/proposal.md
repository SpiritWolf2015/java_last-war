# Proposal（补齐建筑 AI 索敌/攻击半径，并锁定 SNPCCfg 配置链）

## Why

用户 #4「我在的阵营箭塔还是没有实例化出来，没看到有我方箭塔攻击」。
考古实证：C++ `SSAI_Building.cpp` 的箭塔 AI 依赖 `m_pNormalAttackSkill` 与
`CSSNPC::LookForEnemy`，索敌半径取 `GetSight()` = `NPCCfg.n32GuardDist`。
Java 侧建筑 AI 骨架完整（`BattleWorldLifecycleService` 装配 `AiBehaviorService`、
`BattleUnitCombatService.heartBeat` 驱动、`NpcStrategyType.BUILDING` 站桩语义），
但 `BattleAiFactory.buildNpcConfig()` 只按 `NpcAiKind` 返回
`AIConfigUtils.createBuildingDefault()`，其默认 `detectionRange=300` /
`attackRange=150`，**未消费 NPCCfg 的 `n32GuardDist=1450` / `n32AttackDist=1450`**。
运行日志实证：AI `normalAttack` 473 条 / 60 个单位，静态建筑 objGuid 1..14 命中 0 次。

本轮先抓 `SNPCCfg` 下发实证坐实 G2：`21004 skillList=[1150501,0,0,0,0]`、
`guardDist=1450`、`attackDist=1450`、`maxHP=2000`；`21005 skillList=[1150601,...]`；
`SkillConfig(1150501).isNormalAttack()=true`；`Load NPCCfg: ok=52 bad=0 total=52`、
`Load NewSkillCfg: ok=268 bad=0 total=268`。**G2 不是根因**，配置链完全可用；
根因收敛到 G1。本轮以 G1 为主修复，并把 G2 的配置链以源码锁/契约测试固定下来。

## What Changes

- `BattleAiFactory.buildNpcConfig` 对 `NpcAiKind.BUILDING` 追加按 `UnitConfig`
  覆盖 `detectionRange`（`guardDist`）与 `attackRange`（`getBaseAttackDist()`），
  经 `GameUnitUtils.getConfigLookup(npc)` 取配置，不改 DI 装配与 `AIConfigUtils` 默认值。
- 新增定向测试：建筑 AI 半径来自 NPCCfg、非建筑 AI 不受影响、配置缺失回退默认、
  SNPCCfg 配置链源码锁（G2 回归保护）。
- 不改协议、线程模型、`BattleSession`、C++ / Unity 只读源。
- 真红验证 + 运行实证（gate 日志出现建筑攻击状态、scene 日志出现建筑 objGuid 的 normalAttack）。

## Capabilities

### New Capabilities
- `battle-building-ai-range`：建筑 AI 索敌/攻击半径与 SNPCCfg 普攻技能配置链契约。

### Modified Capabilities
无。

## Impact

- `scene-server`：`ai/factory/BattleAiFactory.java` + 新增测试；
  不改配置下发、`UnitConfigManager`、`SkillConfigManager` 或其他 AI 策略。
- 本轮只修 #4 的服务端攻击缺失；客户端实例化/ReplaceID 与战局真机联调留后续确认。
