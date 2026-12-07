# Design（排查笔记）

## 决定性实证

- C++ AI 心跳 `SSGameUnit.cpp:99-100` 每 tick 调 `m_pAI->HeartBeat`；Java `BattleUnitTickSystem:145` 每 tick → `AiBehaviorService.heartBeat`。两侧同节拍，此前文档「C++ 每秒一次 AI 心跳」属误述（1 秒门禁归 `CheckRecover`）。
- 开火节流：C++ `CSSSkill::IfSkillUsable()`（`SSSkill.cpp:306`，`:320` 调 `IfInCD()`）的 CD 判定在 `IfInCD():277` / `:288`，CD 写入在 `DoCoolDown():240-260`（普攻用 `n32CoolDown + n32ReleaseMilsec` 乘攻速，1150501 `n32CoolDown=1300`）；`SSSkill.cpp:232` 属 `IfSkillUsableWithNowTarget()` 的 `IfInReleaseSkillRange` 距离准入，不是 CD 判定。Java `SkillManager.startCastSkill:409` → `Skill.canCast` → `isInCooldown`（`Skill.java:1092/1338`），`SkillConfigManager.toSkillConfig:430` 把 `src.coolDown` 设进 `SkillConfig.cooldownTime`。⇒ Java 技能层已有 1300ms，AI 层 `attackInterval=1000`（`AIConfigUtils:20`）只是多余尝试。
- 释放距离：C++ `SSGameUnit.cpp:1197-1216` 普攻 `bIfNomalAttack` 分支用 `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist`；`SSGameObject.h:125` `GetObjCollideRadius()` 返回 `m_n32CollideRadius`（`SSNPC.cpp:114` 取自 `n32CollideRadius`，21004=150），与 `n32AttackDist=1450` 同单位。`CanWatch`（`Vector3D.h:49-53`）= `dx²+dz² < r²`。
- Java `UnitConfigManager.toWorldRadius:723-728` 把 `collideRadius` 除以 100（150→1.5）用于碰撞/寻路；`GameUnitUtils.getCollisionRadius` 返回该世界半径，**不能**直接加到 1450。故需保留 `SNPCCfg.collideRadius` 原始值。
- Java `AiBehaviorService.getDistance:1098` 是 XZ 平面欧氏距离；`selectTarget` 的 `maxLockRange`（`canChase=false` 时 = `attackRange`）、`executeCombat:702` 的 `distance > attackRange` 是唯一两处准入门禁（实施后接线为 `:297` / `:307` / `:718`）；`SkillManager.startCastSkill:409-432` 无 `releaseDist` 判定。

## 实施设计

1. `UnitConfig` 新增 `public int rawCollisionRadius`；`UnitConfigManager.toNpcConfig` 补 `cfg.rawCollisionRadius = src.collideRadius`（不改 `collisionRadius` 世界半径）。
2. `BattleAiFactory.applyBuildingRanges` 扩展：同一 `UnitConfig` 与 `BattleConfigLookup` 下，取 `lookup.getSkillConfig()`，遍历 `unitCfg.npcSkillList` 找第一个 `SkillConfig.isNormalAttack()`，`getCooldownTime() > 0` 时设 `attackInterval`（与 `HeroAutoAttackUtils.pickNormalAttackSkillId` 同款取法）；配置缺失保留 1000。
3. `AiBehaviorService` 新增私有 `isInAttackRange(GameUnit target, float distance)`：
   - 非 BUILDING：`return distance <= config.getAttackRange()`（与原 `maxLockRange` / `executeCombat` 判定逐字等价）；
   - BUILDING：`range = attackRange + resolveUnitConfig(target).rawCollisionRadius`，`return distance < range`（XZ 严格小于，对齐 `CanWatch`）；
   - `resolveUnitConfig` 经 `GameUnitUtils.getConfigLookup(owner).getUnitConfig().getConfig(target)`，复用既有进程级配置入口，不引全局反查表。
   - `selectTarget` 的 `<= maxLockRange`、`executeCombat` 的 `> attackRange` 改用 `isInAttackRange`；`canChase=true` 分支保持 chaseRange 语义不变。
4. 定向测试：CD 来自技能配置、原始碰撞半径落 `UnitConfig`、`isInAttackRange` 的 BUILDING/非 BUILDING 边界、源码锁；真红验证后跑门禁与运行实证。

## 待确认

- 真机全流程联调由用户实证给出，本轮以定向测试 + 生产落点 + 运行实证替代；
- `addedDist`（`IfInReleaseSkillRange` 第三参数）本轮按 0 处理，未逐句验证调用点传入值；
- `GetPursueDist()` 的 `GetSight` 分支仍属上一轮 change 的待确认项。
- `SSNPC.cpp:114-118` 在赋值 `m_n32CollideRadius` 后还有 `c_n32MiniCollideRadius` 下限收敛；Java 本轮只用 `Math.max(0, src.collideRadius)` 收敛负值，该下限值未实证、未对齐（doc-syncer 复核发现）。

## 验证结果（2026-12-07）

- 定向测试 `BattleBuildingAiParityTest` 7 例全绿：CD 驱动与非建筑不受影响、冷却为 0 / 非普攻 / 配置缺失回退 1000ms、D2 经 `codec.encode(SNPCCfg)` → `loadNpcCfgList` 解码得 `rawCollisionRadius=150` 且 `collisionRadius=1.50`、BUILDING 1450+150 严格小于边界与非 BUILDING `<=` 逐字保持、接线源码锁、C++ 配置值锁。
- 真红：同时注释 `applyAttackIntervalFromSkill` 调用 / `range += targetCfg.rawCollisionRadius` / `cfg.rawCollisionRadius` 赋值并把 `distance < range` 改为 `<=`，得 4 FAILURES；单独把 `<` 改为 `<=` 得 2 FAILURES（精确命中「SHALL 严格小于」断言）；恢复后 7 例重绿。
- 全量 `mvn test`：1806 例、0 failures / 0 errors；`python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`；`check_docs.py violations=0`；`openspec validate --changes --specs` 167 passed / 0 failed（3 条存量主 spec Purpose 占位符警告与本轮无关）。
- 运行实证（`python scripts/lastwar.py build` + `run`，battleId=89300）：本次启动 `Load NPCCfg: ok=52`、`Load NewSkillCfg: ok=268`；注入 `CreateBattle` 后 `[BattleSession-89300]` 的建筑 `AI 5 normalAttack(skill=1150501)` 4 次、`AI 8/10 normalAttack(skill=1150601)` 13 次，共 17 次，同塔相邻开火间隔约 1.30~1.34s（对齐 `n32CoolDown=1300`）；gate 侧 `Forwarded message 240/241 to client 1009` 共 3 条。本轮改动未造成建筑开火或技能状态下行回归。
