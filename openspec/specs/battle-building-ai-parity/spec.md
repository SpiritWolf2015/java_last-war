# battle-building-ai-parity Specification

## Purpose

锁定建筑 AI 开火节流与普攻释放距离边界的 C++ 对齐契约：AI 层节流值取自 SNPCCfg 普攻技能的 `n32CoolDown`（而非 `AIConfigUtils` 固定默认），释放距离按 `IfInReleaseSkillRange` 计入目标 `GetObjCollideRadius()` 原始碰撞半径并用 `CanWatch` 的严格小于判定；非建筑策略与协议、线程模型保持既有语义不变。

## Requirements

### Requirement: 建筑 AI SHALL 按技能冷却节流开火，且普攻释放距离 SHALL 计入目标碰撞半径并严格小于
服务端 SHALL 对齐 C++ `CSSSkill::IfSkillUsable` 与 `CSSGameUnit::IfInReleaseSkillRange` 的边界语义，消除 AI 层节流值与技能配置脱节、以及释放距离少一个目标碰撞半径的偏差。

#### Scenario: 开火节流来自技能冷却（D1）

- **WHEN** `BattleAiFactory` 为 BUILDING 装配 AI 配置且 `UnitConfig.npcSkillList` 含普攻技能
- **THEN** SHALL 取第一个 `SkillConfig.isNormalAttack()` 的 `getCooldownTime()` 设 `attackInterval`（1150501/1150601 为 1300ms）
- **AND THEN** 配置缺失或冷却为 0 时 SHALL 保留既有默认 1000ms，非建筑策略 SHALL NOT 受影响

#### Scenario: 原始碰撞半径保留（D2）

- **WHEN** `UnitConfigManager.toNpcConfig` 从 `SNPCCfg` 构造 `UnitConfig`
- **THEN** SHALL 把 `src.collideRadius` 原始值写入 `UnitConfig.rawCollisionRadius`，SHALL NOT 改动 `collisionRadius`（`toWorldRadius` 除以 100 的世界半径）

#### Scenario: 释放距离边界与 CanWatch（D3）

- **WHEN** `AiBehaviorService` 为 BUILDING 判定目标是否在攻击距离内
- **THEN** SHALL 用 `attackRange + target.rawCollisionRadius`（1450+150），且 XZ 距离严格小于该值（对齐 `CanWatch` 的 `dx²+dz² < r²`）
- **AND THEN** 非 BUILDING 策略 SHALL 逐字保持 `distance <= attackRange` 的既有语义

#### Scenario: 门禁接线与回归边界（D4）

- **WHEN** `selectTarget` 与 `executeCombat` 做距离准入
- **THEN** SHALL 经 `isInAttackRange` 单点判定，`canChase=true` 的 chaseRange 分支 SHALL NOT 被改动
- **AND THEN** SHALL NOT 改协议、线程模型或 `BattleSession` 承载业务
