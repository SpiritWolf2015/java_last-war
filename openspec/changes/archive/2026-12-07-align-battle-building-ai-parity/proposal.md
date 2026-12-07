# Proposal（对齐建筑 AI 的开火节流与释放距离边界）

## Why

上一轮 `fix-battle-building-ai-range` 修好建筑索敌/攻击半径后，留了两个 P2 待确认项，本轮做逐句对抗验证并对齐：

1. **开火节流**：C++ `CSSAI_Building::HeartBeat` 每次 `IfSkillUsable()`，由技能 CD（`SkillCfg_manager.xml` 1150501 `n32CoolDown=1300`）决定开火频率；Java `AiBehaviorService.executeCombat` 用 `AIConfigUtils.attackInterval=1000` 节流 `attack()`。实证 Java `SkillManager.startCastSkill` → `Skill.canCast` 已有 `isInCooldown` 兜底（1300ms），故实际频率一致，但 AI 层每 1000ms 仍做一次必然被拒的 `attack()` 调用，节流值未与技能配置对齐。
2. **释放距离边界**：C++ `CSSGameUnit::IfInReleaseSkillRange`（`SSGameUnit.cpp:1197-1216`）普攻用 `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist` 做 `CanWatch`（XZ 平方距离严格小于）；`n32AttackDist=1450` 来自 `SSGUParameterMgr.cpp:68`，21004 `n32CollideRadius=150`。Java 只用 `attackRange=1450` 在 AI 决策门禁里 `<=` 准入，且 `SkillManager.startCastSkill` 无第二层技能距离校验 ⇒ 少 150 有效射程、比较符差一个边界点。

## What Changes

- `UnitConfig` 新增 `rawCollisionRadius`，`UnitConfigManager.toNpcConfig` 从 `SNPCCfg.collideRadius` 赋原始值（Java 既有 `collisionRadius` 是 `toWorldRadius` 除以 100 后的世界半径，单位不同，不可用于此判定）。
- `BattleAiFactory` 的建筑配置装配追加：从 `UnitConfig.npcSkillList` 取第一个 `isNormalAttack()` 的 `SkillConfig.getCooldownTime()` 设 `attackInterval`。
- `AiBehaviorService` 新增私有 `isInAttackRange(target, distance)`：BUILDING 分支按 `attackRange + target.rawCollisionRadius` 且严格小于（对齐 `CanWatch`）；非 BUILDING 分支逐字保持既有 `<=` 语义（`selectTarget` / `executeCombat` 改用它）。
- 不改协议、线程模型、`BattleSession`、C++ / Unity 只读源、非建筑 AI 策略。

## Capabilities

### New Capabilities
- `battle-building-ai-parity`：建筑 AI 开火节流与普攻释放距离边界的 C++ 对齐契约。

### Modified Capabilities
无。

## Impact

- `scene-server`：`config/UnitConfig.java`、`config/UnitConfigManager.java`、`ai/factory/BattleAiFactory.java`、`ai/AiBehaviorService.java` + 新增测试。
- 本轮为纯语义对齐，不新增功能；G4 场景资源缺口属 Unity 侧事实，本轮不动。
