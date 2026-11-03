## 1. 锁定目标归属到 GameUnit

- [x] 1.1 `gameobject/unit/GameUnit.java`：新增锁定目标字段与读写方法（对齐 C++ `CSSGameUnit::GetLockedTargetGUID` / `ClearLockedTargetGUID`）
- [x] 1.2 `battle/world/PlayerRegistry.java`：删除 `playerLockedTargetObjGuid` 及相关读写方法
- [x] 1.3 `battle/world/BattleWorldLifecycleService.java`：`clearLockedTargetsReferencing` 改为在 `UnitRegistry` 存活单位范围内清理
- [x] 1.4 `ai/robot/` 下 24 个行为树节点改为直接读写当前 `unit` 的锁定目标
      （`RobotAbsorbAction`/`RobotHasTargetCondition`/`RobotUseSkillAction` 等；写入侧同样直写单位，
      因行为树节点只由 `RobotAiSystem.tick` 在 battle 线程驱动）
- [x] 1.5 `battle/combat/BattleCombatAppService.java#lockTarget`：新增 `resolveHero`（对齐 C++ `CSSUser::GetHero`），
      锁定目标 / 追击施法 / 自动普攻改为经该英雄的 AI 组件读写
- [ ] 1.5b `BattleCombatAppService` 的攻击处理分支（`handleAttackInBattle` 等）仍走 session
      —— 那里英雄可能缺席或已死，需要 session 侧「解析不到即 no-op」的语义，待评估后再定
- [x] 1.6 `battle/manager/BattleSession.java`：`getLockedTarget` / `setLockedTarget` 保留门禁，改为经英雄单位读写（对齐 C++ `AskLockTar` 的 `eEC_NullHero` 前置校验）

## 2. 自动攻击 / 站立攻击归属到 AIController

- [x] 2.1 新增 `ai/HeroAiController.java`（移植 C++ `CSSAI_Hero`）并挂到 `Hero`：承接自动攻击 / 站立攻击运行态
- [x] 2.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroAutoAttackRuntimes` / `heroStandAttackRuntimes` 两个 Map 及相关方法；两个 Runtime 类去掉冗余的 `playerGuid` 字段
- [x] 2.3 `battle/combat/HeroAutoAttackSupport.java` 与 `battle/system/BattleUnitTickSystem.java` 改为经单位 AI 读写
      （自动普攻 / 站立普攻 / 追击施法 / 按路径移动；`processAutoAttack` 去掉多余的 `playerGuid` 参数）
- [ ] 2.3b `battle/move/BattleMovementAppService.java` 的 clear 类调用点仍走 session（仅做清除，无读取开销）
- [x] 2.4 `battle/manager/BattleSession.java`：六个入口保留门禁，改为经英雄 AI 组件读写（新增 `resolveHeroAi`）

## 3. 按路径移动归属到机器人 AI

- [x] 3.1 新增 `ai/HeroRobotAiController extends HeroAiController`（移植 C++ `CSSAI_HeroRobot`）：承接按路径移动运行态与行为树根节点
- [x] 3.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroMoveByPathRuntimes` 及相关方法；`HeroMoveByPathRuntime` 去掉冗余的 `playerGuid` 字段
- [x] 3.3 `battle/manager/BattleSession.java`：`setMoveByPath` / `getMoveByPath` / `clearMoveByPath` 保留门禁，改为经机器人 AI 组件读写（新增 `resolveRobotAi`）
- [x] 3.4 `battle/system/RobotAiSystem.java`：删除 `playerRobotBehaviorTrees` / `playerRobotLastTickMillis` 两个 Map；行为树与心跳节流归位到机器人 AI 组件；只保留 `playerIsAiRobot` 玩家级标记
- [x] 3.5 `gameobject/unit/Hero.java`：`heroAi` 改非 final 并新增 `ensureRobotAi()`（对齐 C++ `CSSAI_HeroRobot : public CSSAI_Hero` 的升级语义）

## 4. 技能追击归属到 AIController

- [x] 4.1 `ai/HeroAiController.java`：承接技能追击运行态（对齐 C++ `CSSAI_Hero::m_pWantUseSkill` 与 `m_pcMoveTarPos`）
- [x] 4.2 `battle/world/BattlePlayerRuntimeService.java`：删除 `heroSkillChaseRuntimes` 及相关方法；`HeroSkillChaseRuntime` 去掉冗余的 `playerGuid` 字段
- [x] 4.3 `battle/manager/BattleSession.java`：`setWantUseSkill` / `getWantUseSkill` / `refreshWantUseSkillMoveTarget` / `clearWantUseSkill` 保留门禁，改为经英雄 AI 组件读写

## 5. 收尾

- [x] 5.1 `battle/world/BattlePlayerRuntimeService.java` 补类注释：写明只托管 PlayerRegistry 与 heroRuntimes，
      列出已迁出的三类状态及其 C++ 归属
- [x] 5.2 删除 `HeroSkillChaseRuntime` / `HeroMoveByPathRuntime` / `HeroAutoAttackRuntime` / `HeroStandAttackRuntime`，
      字段并入 `HeroAiController` / `HeroRobotAiController` 本体；
      布尔标记直接对齐 C++ `m_ifAutoAttack` / `m_ifStandAttack` / `m_bIfMoveByPath`
- [ ] 5.3 同步更新受影响的单元测试
- [ ] 5.4 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：details 条目、`08-Java迁移代码对照表.md`、`00-索引与写作约定.md`

## 6. 验证

- [ ] 6.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 6.2 `mvn -pl scene-server -am test-compile` 通过
- [ ] 6.3 `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,BattleUnitRegistrationConflictTest" test` 通过
- [ ] 6.4 `mvn -pl scene-server spotless:apply` -> `spotless:check` 通过
- [ ] 6.5 `mvn -pl scene-server test` 全量通过
- [ ] 6.6 `npx openspec validate --changes` 通过

