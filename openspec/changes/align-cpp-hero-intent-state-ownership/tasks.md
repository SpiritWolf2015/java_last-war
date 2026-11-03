## 1. 锁定目标归属到 GameUnit

- [x] 1.1 `gameobject/unit/GameUnit.java`：新增锁定目标字段与读写方法（对齐 C++ `CSSGameUnit::GetLockedTargetGUID` / `ClearLockedTargetGUID`）
- [x] 1.2 `battle/world/PlayerRegistry.java`：删除 `playerLockedTargetObjGuid` 及相关读写方法
- [x] 1.3 `battle/world/BattleWorldLifecycleService.java`：`clearLockedTargetsReferencing` 改为在 `UnitRegistry` 存活单位范围内清理
- [ ] 1.4 `ai/robot/` 下 21 处 `session.getLockedTarget(playerGuid)` / `setLockedTarget` 改为走当前 `unit`
- [ ] 1.5 `battle/combat/BattleCombatAppService.java` 等以 userId 为入口的调用点：先解析 heroObjGuid 再读写
- [x] 1.6 `battle/manager/BattleSession.java`：`getLockedTarget` / `setLockedTarget` 保留门禁，改为经英雄单位读写（对齐 C++ `AskLockTar` 的 `eEC_NullHero` 前置校验）

## 2. 自动攻击 / 站立攻击归属到 AIController

- [ ] 2.1 `ai/AIController.java`：新增自动攻击 / 站立攻击运行态字段（对齐 C++ `CSSAI_Hero::m_ifAutoAttack` / `m_ifStandAttack`）
- [ ] 2.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroAutoAttackRuntimes` / `heroStandAttackRuntimes` 两个 Map 及相关方法
- [ ] 2.3 `battle/combat/`（`BattleCombatAppService`、`HeroAutoAttackSupport`）、`battle/move/BattleMovementAppService.java` 调用点改为走单位 AI
- [ ] 2.4 `battle/manager/BattleSession.java`：`setAutoAttack` / `getAutoAttack` / `clearAutoAttack` / `setStandAttack` / `getStandAttack` / `clearStandAttack` 保留门禁，改单行委托

## 3. 按路径移动归属到机器人 AI

- [ ] 3.1 robot AI 运行态：承接按路径移动状态（对齐 C++ `CSSAI_HeroRobot::m_bIfMoveByPath`）
- [ ] 3.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroMoveByPathRuntimes` 及相关方法
- [ ] 3.3 `battle/manager/BattleSession.java`：`setMoveByPath` / `getMoveByPath` / `clearMoveByPath` 保留门禁，改单行委托

## 4. 技能追击归属到 AIController

- [ ] 4.1 `ai/AIController.java`：承接技能追击运行态（对齐 C++ `CSSAI_Hero::m_pWantUseSkill` 与 `m_pcMoveTarPos`）
- [ ] 4.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroSkillChaseRuntimes` 及相关方法
- [ ] 4.3 `battle/manager/BattleSession.java`：`setWantUseSkill` / `getWantUseSkill` / `refreshWantUseSkillMoveTarget` / `clearWantUseSkill` 保留门禁，改单行委托

## 5. 收尾

- [ ] 5.1 `battle/world/BattlePlayerRuntimeService.java` 只剩 `heroRuntimes` 与 `PlayerRegistry` 映射，补类注释说明职责收敛
- [ ] 5.2 删除已无引用的 `HeroSkillChaseRuntime` / `HeroMoveByPathRuntime` / `HeroAutoAttackRuntime` / `HeroStandAttackRuntime`（若字段已并入单位与 AI）
- [ ] 5.3 同步更新受影响的单元测试
- [ ] 5.4 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：details 条目、`08-Java迁移代码对照表.md`、`00-索引与写作约定.md`

## 6. 验证

- [ ] 6.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 6.2 `mvn -pl scene-server -am test-compile` 通过
- [ ] 6.3 `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,BattleUnitRegistrationConflictTest" test` 通过
- [ ] 6.4 `mvn -pl scene-server spotless:apply` -> `spotless:check` 通过
- [ ] 6.5 `mvn -pl scene-server test` 全量通过
- [ ] 6.6 `npx openspec validate --changes` 通过

