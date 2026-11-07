> 前置：本仓库默认 `JAVA_HOME` 指向 JDK 11，所有 `mvn` 命令前必须先
> `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 本 change 为分期 change：全部批次（第 1 批、3c、3a、3b、5.2d、4、5a、5b、6、7a、7b-1、
> 7b-2a、7b-2b、7b-3）均已完成并勾选，change 已归档并同步主 spec。

## 1. 调研与方案定稿

- [x] 1.1 全库核实 pojo 层候选规模（6 个类 / 121 个业务方法）、各方法调用点分布、
      `GameUnit` 的 `BattleUnitContext` 依赖、`DebuffEffect` 零实例化事实，按组定稿 7 个批次，
      产物落在 `openspec/changes/battle-pojo-anemia/design.md`

## 2. 第 1 批（本轮 · 试点）：`BattleUserInfo` 战绩组贫血化

- [x] 2.1 `battle/model/BattleUserInfo.java`：删除 `addKill` / `addDeath` / `addAssist` /
      `addDestroyBuilding` / `addLastHit` 5 个业务方法，保留 `getXxx` / `setXxx` 访问器；
      类声明补 `implements InBattlePojo` 与 import；落点 `battle/model/`
- [x] 2.2 `battle/system/BattleUnitEventBridgeService.java`：新增
      `recordKill` / `recordDeath` / `recordAssist` / `recordDestroyBuilding` / `recordLastHit`
      5 个 service 方法，经 `BattleUserInfo` 访问器做等价计数变更；落点 `battle/system/`
- [x] 2.3 改该类内部 4 处调用点（`:238` / `:256` / `:263` / `:267`）为调用自身新方法；
      落点 `battle/system/`
- [x] 2.4 `battle/manager/BattleSession.java:1474`：`playerStats.addAssist()` 改为
      经已有 `unitEventBridgeService` 字段单行委托，保持 `hero.setAssistCount(...)` 与
      `hero.addAssist()` 分支不变；落点 `battle/manager/`（A1：只加 facade 委托）
- [x] 2.5 全库 grep 复核：`BattleUserInfo` 类型的 `addKill` / `addDeath` / `addAssist` /
      `addDestroyBuilding` / `addLastHit` 调用零残留；`GameUnit` / `Hero` 的同名方法未被误改；
      `canUseHero(int)` 按 D1 判为只读值查询保留，零调用点登记到批次 2 核实

## 3. 契约测试与定向回归（本轮）

- [x] 3.1 `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`：把
      `BattleUserInfo` 加入 `POJO_CLASSES`，新增「pojo 层实现类无业务方法」静态断言
      （遍历声明方法，排除访问器与纯值计算后应为空）
- [x] 3.2 保留既有 10 个用例（恰好一个层次契约、controller / service / dao 单层声明、
      契约为空标记、pojo 不反向依赖、依赖单向、两场战斗隔离）不削弱
- [x] 3.3 `mvn -pl scene-server "-Dtest=BattleLayerContractTest,BattleUnitEventBridgeServiceTest,BattleSessionTest,GameUnitTest,HeroTest" test`
      （按实际存在的测试类名调整），验收全绿

## 4. 验证（本轮）

- [x] 4.1 每个 `mvn` 命令前置 JDK 21 导出（见文件头）
- [x] 4.2 `mvn -pl scene-server test`（模块全量）
- [x] 4.3 全模块 `mvn test`
- [x] 4.4 `mvn -pl scene-server spotless:apply` → `spotless:check`；`mvn checkstyle:check`
      本次改动文件无新增 WARN；`git diff --check` 无行尾空白
- [x] 4.5 `openspec validate battle-pojo-anemia --strict` 与 `openspec validate --changes` 通过
- [x] 4.6 勾选第 1 批 tasks、写验证记录；后续批次保持未勾、change 保持活动不归档
- [x] 4.7 本地提交（不 push）

## 5. 后续批次（暂不实施，保持未勾）

- [x] 5.1 批次 2（已在 7b-3 完成，见 D18）：`BattleInfo` 补 `InBattlePojo` 声明；
      `addBattleUser` 按容器 add 原语登记、`removeBattleUser` 于 7b-2a 删除；
      `fromProto` / `fromCode` 经核实为嵌套枚举 `BattleType` 的静态方法，不计入
      `BattleInfo` 实例方法，全量清单已按此修正
- [x] 5.2 批次 3 按 design D8 拆为 3a / 3b / 3c；`sumDamageTakenForRobotAi` 与
      `getRecentHeroAttackerObjGuidsForRobotAi` 按 D1 判为只读值查询保留，
      `clearRecentDamageTakenRecords` 归 3a
- [x] 5.2a 批次 3a（本轮）：`GameUnit` 伤害 / 治疗计算链 8 个方法的全部逻辑外移到
      `BattleUnitCombatService`，采用 D9 渐进委托缝；落点 `battle/combat/`
- [x] 5.2a.1 新建 `battle/world/BattleCombatAccess.java`（第 10 个能力域窄接口），
      `BattleUnitContext` 增加 extends；`BattleUnitContextContractTest` 的
      `CAPABILITY_INTERFACES` 9 → 10 并更新文案
- [x] 5.2a.2 `BattleUnitCombatService implements BattleCombatAccess`，承接
      `takeDamage`×2 / `takeFinalDamage`×2 / `takeFinalDamageWithPassive`×3 / `heal`
      的完整实现（逐句对齐迁移前 GameUnit，隐式 this 换显式 unit）
- [x] 5.2a.3 `GameUnit` 补 5 个 setter、5 个私有方法转 public、新增纯访问器
      `getShieldValueRaw()`；8 个方法体改为一行参数转发（不含任何计算 / 分支）
- [x] 5.2a.4 新增 `combatAccess()` 与 `standaloneCombat` 兼容缝，保证未注入战斗上下文的
      standalone 单测行为不变；`BattleSession` 实现 8 个单行委托（A1）
- [x] 5.2a.5 全库复核 `getXxx()` 副作用：`getShieldValue()` 会按系统时间刷新护盾过期，
      service 改用 `getShieldValueRaw()`（见 D9）
- [x] 5.2b 批次 3b（本轮）：`GameUnit` 死亡复活多态链（6 个）迁入
      `BattleUnitCombatService`，`instanceof` 复现多态；落点 `battle/combat/`（见 design D10）
- [x] 5.2b.1 service 新增 `die`×2 / `revive` / `reviveTo` / `checkDeadState`；
      `BattleCombatAccess` 与 `BattleSession` 同步新增 5 个能力方法与单行委托
- [x] 5.2b.2 删除 `Hero.die(GameUnit)` override 与 `Hero` / `NPC` 的
      `checkDeadState()` override；`GameUnit.checkDeadState()` 由 service 按类型分发；
      41 个测试内部类的空 override 桩批量移除
- [x] 5.2b.3 `NPC.onDeath()` 转 public（测试 override 同步）；`GameUnit` 补
      `setLastMpChangeReason`、`notifyDead` / `notifyRevived` 转 public
- [x] 5.2d 委托缝收口（本轮）：删除 `GameUnit` 的 13 个业务 / 转发方法与
      `standaloneCombat` 字段，保留 public 纯访问器 `getCombatAccess()`；
      92 个调用点改走 `unit.getCombatAccess()`（见 design D10）
- [x] 5.2d.1 改写 service 内部 2 处 `unit.die(attacker)` 为调用自身方法
- [x] 5.2d.2 改写后 8 条测试行超 120 字符，按「断在 `, ` 之后」折行修复
- [x] 5.2c 批次 3c（本轮）：复活状态计时 2 个方法贫血化 + 注入范式 D7 落地
- [x] 5.2c.1 新建 `battle/combat/BattleUnitCombatService.java`（`implements InBattleService`），
      承接 `beginReliving` / `endReliving`；落点 `battle/combat/`
- [x] 5.2c.2 `gameobject/unit/GameUnit.java` 补 `setReliving` / `setReliveEndTimeMillis`
      访问器，删除 `beginReliving` / `endReliving` 两个业务方法；落点 `gameobject/unit/`
- [x] 5.2c.3 `battle/world/BattleLifecycleAccess.java` 新增 2 个能力方法；
      `battle/manager/BattleSession.java` 持有无状态 service 并实现单行委托（A1）；
      不改 BUC extends、不改 9 接口契约测试
- [x] 5.2c.4 改 `passive/effect/PassiveEffectRelive.java`、`gameobject/unit/Hero.java`
      的 `checkDeadState` 与 3 个测试调用点走 `unit.getSession()`
- [x] 5.2c.5 `BattleLayerContractTest` 的 `SERVICE_CLASSES` 纳入 `BattleUnitCombatService`
- [x] 5.3 批次 4（本轮）：`GameUnit` 生命 / 法力 / 护盾组（6 个）并入
      `BattleUnitCombatService`；落点 `battle/combat/`（见 design D11）
- [x] 5.3.1 service 新增 `clearShield` / `applyShield` / `restoreHealth`×2 /
      `consumeHealth` / `restoreMana`；`BattleCombatAccess` 与 `BattleSession`
      同步新增 6 个能力方法与单行委托
- [x] 5.3.2 `GameUnit` 删除 6 个方法，补 `getShieldExpireTimeMillis` /
      `setLastManaConsumeTimeMillis` / `setManaRecoverAccumulator`，
      `notifyManaRestored` 转 public；`updateShieldState` 按 D11 保留为状态刷新原语
- [x] 5.3.3 `onHeartBeat` 的 2 处 bare 恢复调用改走 `getCombatAccess()`；
      service 内部 3 处 `clearShield` 与 `consumeHealth` 的 `die` 改调自身方法
- [x] 5.3.4 24 个调用点改走 `unit.getCombatAccess()`；`SkillManagerTest` 的
      Mockito verify 迁移到 `BattleCombatAccess` mock
- [x] 5.4a 批次 5a（本轮）：`GameUnit` 移动组拆为 5a / 5b，完成 5a 的 4 个独立入口
      迁移；落点 `battle/move/`（见 design D12）
- [x] 5.4a.1 新建 `battle/move/BattleUnitMovementService.java` 与
      `battle/world/BattleMovementAccess.java`（第 11 个能力域窄接口）；
      `BattleUnitContext` 增加 extends，`BattleUnitContextContractTest` 10 → 11
- [x] 5.4a.2 `BattleSession` 增加 4 个单行委托与 `movementService` 字段（A1）
- [x] 5.4a.3 `GameUnit` 删除 `stopMove`×2 / `teleportTo` / `markPathFindFailed`，
      补 16 个纯访问器；`MoveMode` 转 public、`notifyMoved` 转 public，
      新增 `getMovementAccess()` 纯访问器
- [x] 5.4a.4 GameUnit 内部 15 处 bare `stopMove`、`BattleUnitCombatService` 内 3 处、
      外部 18 处调用点改走 `unit.getMovementAccess()`
- [x] 5.4a.5 11 处 Mockito `verify(unit).stopMove(...)` / `markPathFindFailed(...)`
      迁到 `BattleMovementAccess` mock；`eq(unit)` 修 matcher 混用
- [x] 5.4b 批次 5b（本轮）：`UnitMovementState` 值对象一次抽出 21 个移动字段，
      迁起步链 8 个（`startMove` / `moveToPosition` / `moveToPositionWithPath` /
      `startForceMove`×3 / `tryStartForceMove`）、`updateMove`（222 行）与 11 个 helper；
      收敛 16 个临时访问器为 `getMovement()` 后端委托（见 design D13）
- [x] 5.4b.1 新建 `battle/model/UnitMovementState.java`（21 字段 + 3 常量）；
      `GameUnit` 删除 20 字段声明改为持有 `movement` 并暴露 `getMovement()`，
      保留代码里的字段引用改为 `movement.<F>`
- [x] 5.4b.2 生成式迁移：逐方法收集参数名、保护字符串字面量与注释，把
      `this.<F>` / bare `<F>` 改为 `state.<F>`、GameUnit 方法改为 `unit.xxx()`、
      helper 改为自调用；19 个方法体写入 `BattleUnitMovementService`（951 行）
- [x] 5.4b.3 静态设施 `A_STAR` / `A_STAR_OPTIONS` / `createAStarOptions()` /
      `REPATH_THROTTLE_MS` / `DYNAMIC_BLOCK_NEAR_RANGE` 迁入 service；
      `ImpactType` / `DEFAULT_UNIT_RADIUS` 以 `GameUnit.` 限定
- [x] 5.4b.4 `BattleMovementAccess` 补齐 8 个起步方法与 `updateMove`；
      `BattleSession` 增 9 个单行委托；`GameUnit.onHeartBeat` 与 `NPC` 的 bare 调用收口
- [x] 5.4b.5 23 处调用点改走 `getMovementAccess()`；8 处 Mockito verify 迁到
      `BattleMovementAccess` mock；`GameUnitMoveBoundaryTest` 反射调用改走窄接口
- [x] 5.4b.6 清理删字段后残留的孤立 Javadoc / 连续空行，折行 12 条超长行，
      checkstyle 从 37 条（25 条新增）回到 12 条存量
- [x] 5.5 批次 6（本轮）：13 个活属性修正方法迁入 `BattleUnitCombatService` /
      `BattleCombatAccess`；9 个零调用死方法与 `effect/DebuffEffect.java` 清理（见 design D14）
- [x] 5.5.1 全库核实三组调用点：属性修正 14 个（`addCooldownReducePermille` 零调用），
      控制效果 6 个与视野计数器 2 个零调用；`DebuffEffect` 类零引用
- [x] 5.5.2 13 个活方法并入 service / 窄接口（不新增窄接口），`BattleSession` 增 13 个
      单行委托；`modifyAttribute` 的 19 个 case 逐句对齐，`case SPEED` 走 `getSpeed/setSpeed`，
      `addAttackSpeed` 保留 `setAttackSpeed` 的通知链
- [x] 5.5.3 删除 9 个死方法与 `effect/DebuffEffect.java`；保留控制效果 / 视野计数器字段、
      setter 与只读查询（`isStunned` / `isSightInvisible` 等）
- [x] 5.5.4 57 处调用点改走 `getCombatAccess()`；回退 `HeroAttributeTest` 被误改的 7 处
      （`HeroAttribute` 是独立辅助类，非 GameUnit 子类）；13 条超长行折行
- [x] 5.6 批次 7a（本轮）：`GameUnit` 侧剩余 9 个业务方法清零（见 design D15）
- [x] 5.6.1 `BattleUnitCombatService` 承接 `changePersonalCp` / `changeTeamCp` /
      `addKill` / `recordKillIfNeeded` / `notifyAttackSpeedChanged` / `recoverHealth` /
      `recoverMana` / `heartBeat`，私有 `updateControlStates` 随 `heartBeat` 迁入且
      不暴露到窄接口；落点 `battle/combat/`
- [x] 5.6.2 `BattleCombatAccess` 新增 8 个能力方法，`BattleSession` 增 8 个单行委托（A1）；
      不新增窄接口，`BattleUnitContextContractTest` 的 11 接口清单不变
- [x] 5.6.3 `GameUnit` 删除 9 个业务方法，`notifyKillAchieved` 转 public，补 8 个纯访问器
      （`getStunEndTime` / `getSilenceEndTime` / `getRootEndTime` / `getBlindEndTime` /
      `getHealthRecoverAccumulator` / `getLastDamageTakenTimeMillis` /
      `getManaRecoverAccumulator` / `getLastManaConsumeTimeMillis`）
- [x] 5.6.4 `BattleUnitTickSystem` 的 `unit.heartBeat(...)` 改走
      `unit.getCombatAccess().heartBeat(unit, ...)`；`GameUnit.onHeartBeat` 的 2 处 bare
      恢复调用、`setAttackSpeed` 的 `notifyAttackSpeedChanged` 改走窄接口
- [x] 5.6.5 `Skill` / `PassiveSkillInstance` / `BattleSpecialActionAppService` /
      `BattleGoodsRuleService` 与 `GameUnitTest` 的调用点改走 `getCombatAccess()`；
      全库 grep 复核 9 个方法定义在 `GameUnit` 零残留，其余同名 `heartBeat` 属其它对象不误改
- [x] 5.7 批次 7b 按用户确认拆为 7b-1 / 7b-2 / 7b-3；本轮完成 7b-1（见 design D16）
- [x] 5.7.1 `BattleCombatAccess` 新增 `initialize` / `destroy` / `onHeartBeat` 3 个能力方法
      （复用既有窄接口，不新增第 12 个），`BattleSession` 增 3 个单行委托（A1）；
      `BattleUnitContext` extends 与契约测试 11 接口清单不变
- [x] 5.7.2 `BattleUnitCombatService` 承接 3 个生命周期方法并按 `instanceof` 复现
      GameUnit 基础 / Hero offline / NPC AI 心跳差异化，逐句对齐迁移前实现
- [x] 5.7.3 删除 `GameObject` 的 3 个 abstract 声明与 `GameUnit` / `Hero` / `NPC` 的
      9 个 override；`NPC` 移除不再使用的 `AIController` import
- [x] 5.7.4 生产 3 处（`BattleUnitTickSystem` / `UnitRegistry` / `BattleWorldLifecycleService`）
      与测试 232 处调用点改走 `unit.getCombatAccess()`；脚本跳过注释 / DisplayName /
      方法定义，排除 11 个非单位 receiver，补改误排除的 `child` / `ai`
- [x] 5.7.5 删除 44 行冗余 `doNothing().when(x).initialize()` stub 与 10 个文件的
      `doNothing` import；`UnitRegistry.registerUnit` 对 `getCombatAccess()` 判空，
      消除 mock 单位触发的 `registerUnit initialize failed` error 日志
- [x] 5.7.6 删除 3 个测试内部类 override（DummyUnit / TestNPC），`NPCTest.testAIProcessing`
      断言改 verify `mockAIController.heartBeat(...)`；`GameObjectTest` 测试桩去 `@Override`
- [x] 5.8 批次 7b-2 按用户确认拆为 7b-2a / 7b-2b；本轮完成 7b-2a（见 design D17）
- [x] 5.8.1 `BattleLayerContractTest` 新增 `D1_ALLOWED_METHODS`，按类显式登记 18 个
      D1 原语 / 只读值查询 / 纯值计算 helper（GameUnit 15 + Hero 3），附 D1/D8/D11 依据
- [x] 5.8.2 `isAccessorOrValueQuery` 改为「显式登记 OR 前缀白名单」，未登记方法仍拦；
      新增第 12 个用例校验登记项存在且不冗余
- [x] 5.8.3 删除 3 个零调用死代码：`Hero.snapshotGoodsPassiveUniqueIds`、
      `BattleInfo.removeBattleUser`、`GameUnit.removeListener`（后者 3 处调用全属
      `MoveManager.removeListener` 同名误计）；清理 `GameUnit` 3b 遗留孤立 Javadoc
- [x] 5.8.4 10 个仅测试调用方法按 D6 登记到 7b-2b（8 个 Hero + 2 个 NPC），
      本轮不删不迁；实证 6 个测试文件依赖与 `gainExperience` → `levelUp` 连锁
- [x] 5.8.5 `spotless:apply` 把 `BattleInfo.java` 统一为 CRLF（项目标准形态），
      git diff 仍为 `0 7` 无行尾噪音
- [x] 5.9 批次 7b-2b（本轮）：35 个业务方法迁入 `BattleUnitBehaviorService`，见 design D18
- [x] 5.9.1 新建 `BattleUnitBehaviorAccess`（第 12 个窄接口，35 个方法）与
      `BattleUnitBehaviorService`（`implements InBattleService, BattleUnitBehaviorAccess`）
- [x] 5.9.2 `BattleUnitContext` extends 新接口，`BattleUnitContextContractTest` 11 → 12；
      `BattleSession` 增 35 个单行委托（A1）；`GameUnit` 加 `getBehaviorAccess()` 纯访问器
- [x] 5.9.3 删除 4 个类 35 个业务方法；补 6 组受击记录 getter、`classifyHurtSourceType`
      改 public static、NPC 加 `setHasAI` / `getNpcTypeConfig`；静态常量经 `Hero.XXX` 限定
- [x] 5.9.4 132 行调用点改走 `getBehaviorAccess()`；修复 4 处链式 receiver 误改、
      35 处委托误改、51 行无参多逗号；10 个仅测试调用方法迁移保留覆盖
- [x] 5.9.5 4 个测试文件的 mock 补 `lenient().when(getBehaviorAccess())` 兜底；
      `GameObjectTest` 改用访问器组合、`NPCTest` 去失效 override
- [x] 5.10 批次 7b-3（本轮）：见 design D18
- [x] 5.10.1 `GameObject` / `GameUnit` / `Hero` / `NPC` / `BattleInfo` 补 `implements InBattlePojo`
- [x] 5.10.2 `POJO_CLASSES` 2 → 7 类；`SERVICE_CLASSES` 纳入 `BattleUnitBehaviorService`；
      `D1_ALLOWED_METHODS` 登记 `BattleInfo.addBattleUser`；契约测试 12 + BUC 5 全绿
- [x] 5.10.3 修正全量清单偏差（`fromProto` / `fromCode` 为枚举方法、`removeBattleUser` 已删）
- [x] 5.11 每批按第 3 / 4 节范式跑定向回归与静态校验，逐批勾选

## 6. 收尾（全部批次完成后）

- [x] 6.1 全部批次勾选、同步主 spec `battle-pojo-anemia`、归档 change
- [x] 6.2 归档说明注明「纯 Java 重构，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      不同步 SceneServerAnalysis」
- [x] 6.3 本地提交（不 push）


## 验证记录（2026-11-07，第 1 批）

- **2.x 实证**：`BattleUserInfo` 的 5 个业务方法已删除并 `implements InBattlePojo`；
  5 个 `recordXxx` 方法并入既有 `BattleUnitEventBridgeService`；内部类 4 处调用点与
  `BattleSession:1474` 改调 service。全库 grep 复核 `BattleUserInfo` 上方法定义零残留；
  剩余 `addKill` / `addAssist` 调用均属 `GameUnit` / `Hero` 的同名方法，未误改。
- **3.3**：`BattleLayerContractTest` 10 → 11 用例（新增「pojo 层实现类不承载业务逻辑」、
  `POJO_CLASSES` 纳入 `BattleUserInfo`）；定向 **75 用例全绿**（契约 11 /
  `BattleUnitEventBridgeServiceTest` 6 / `GameUnitTest` 39 / `HeroTest` 19）。
- **4.2**：`mvn -pl scene-server test` → **1085 tests / 0 failures / 0 errors**。
- **4.3**：全模块 `mvn test` → 9 模块 Reactor 全部 `SUCCESS`。
- **4.4**：`spotless:apply` → `spotless:check` 通过、`git diff --check` 无错误；
  `checkstyle:check` 仍为 12 条存量违规（与 Change 2 相同的 5 个文件），本轮 4 个改动文件
  **零新增 WARN**；4 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，`git diff --stat` 4 files / +58 −28。
- **4.5**：`openspec validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **4.6**：第 1 批 tasks 已勾选；5.x / 6.x 保持未勾，change 保持活动、暂不归档。
- **4.7**：与 artifacts 同一批本地提交完成，未 push。
- **口径修正**：`canUseHero(int)` 经核实为基于自身字段的只读值查询（零调用点、C++ 对齐占位），
  按 D1 保留在 pojo 并在 2.5 登记；spec / design 已同步为「访问器 + 只读值查询」口径。

## 验证记录（2026-11-07，批次 3c）

- **D7 注入范式落地**：复用 `BattleLifecycleAccess` 新增 2 个能力方法；`BattleSession`
  持有无状态 `BattleUnitCombatService` 并单行委托（A1）；`BattleUnitContext` 的 extends
  列表与 9 窄接口契约测试均未改动，`BattleUnitContextContractTest` 5 用例全绿。
- **5.2c 实证**：`GameUnit` 删除 `beginReliving` / `endReliving`，补 `setReliving` /
  `setReliveEndTimeMillis`；`PassiveEffectRelive`（2 处）、`Hero.checkDeadState`（1 处）
  与 3 个测试调用点改走 `unit.getSession()`；全库 grep 复核两方法定义零残留。
- **定向**：**101 用例全绿**（契约 11 / BUC 契约 5 / `BattleUnitEventBridgeServiceTest` 6 /
  `GameUnitTest` 39 / `HeroTest` 19 / `NPCTest` 15 / 复活相关 6）。
- **模块 / 全模块**：`mvn -pl scene-server test` → 1085 / 0；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  `checkstyle:check` 仍为 12 条存量违规（与前两轮相同的 5 个文件），本轮 10 个改动
  Java 文件**零新增 WARN**；10 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D7 / D8、批次 3 拆 3a / 3b / 3c、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 把 5.2 拆成 5.2a / 5.2b / 5.2c，本轮只勾 5.2c 相关项，
  change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 3a）

- **5.2a 实证**：`BattleUnitCombatService` 承接 8 个方法约 270 行逻辑；`GameUnit` 同位置
  只剩一行参数转发（全库 grep 复核无残留计算 / 分支）。新增 `BattleCombatAccess` 第 10 个
  窄接口，`BattleUnitContextContractTest` 5 用例全绿（9 → 10 接口断言通过）。
- **行为等价修复**：`getShieldValue()` 带 `updateShieldState(System.currentTimeMillis())`
  副作用，直接替换字段访问会让历史时间戳护盾被判过期；改新增纯访问器
  `getShieldValueRaw()` 后 `LifeStealEffectTest` 护盾全吸收场景恢复正确（见 design D9）。
- **standalone 兼容缝**：`combatAccess()` 在 `getSession()` 为空时回退到本场无状态 service，
  5 个依赖 standalone 单位的测试文件零改动；过渡态登记到 5.2d 与 3b 一并收口。
- **定向 / 模块 / 全模块**：定向 178 用例（首轮暴露 9 处 null-session，修复后全绿）；
  `mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；`checkstyle:check`
  仍为 12 条存量违规（同前 5 个文件），本轮 6 个 Java 文件**零新增 WARN**；
  6 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D9、两张批次表 3a / 3c 状态、Goals / Non-Goals / D7 / Risks /
  Open Questions 同步；tasks 展开 5.2a 子项并新增 5.2d 委托缝收口任务，
  change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 3b + 5.2d）

- **5.2b 实证**：`BattleUnitCombatService` 承接 `die`×2 / `revive` / `reviveTo` /
  `checkDeadState` 约 200 行逻辑；`Hero.die` override 与 `Hero` / `NPC` 的
  `checkDeadState` override 全部删除，多态由 service 内 `instanceof` 分支复现；
  41 个测试内部类的 override 桩移除，`NPC.onDeath()` 与测试 override 转 public。
- **5.2d 实证**：`GameUnit` 删除 **13 个**业务 / 转发方法与 `standaloneCombat` 字段，
  全库 grep 复核零残留、12 处剩余匹配均为 service Javadoc 文本引用；
  92 个调用点统一改走 `unit.getCombatAccess()`；`GameUnit` 至此无业务方法，
  只剩字段、构造器、访问器与只读值查询。
- **定向 / 模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  checkstyle 一度因改写行超长涨到 20 条，折行后回到 **12 条存量违规**（同前 5 个文件），
  本轮 68 个 Java 文件**零新增 WARN**、全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D10、两张批次表 3a / 3b / 3c 状态、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 展开 5.2b 与 5.2d 子项，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 4）

- **5.3 实证**：`BattleUnitCombatService` 承接 6 个方法约 110 行逻辑；`GameUnit` 删除
  6 个方法（全库 grep 零残留），补 3 个纯访问器并把 `notifyManaRestored` 转 public；
  `updateShieldState` 按 D11 保留为 public 状态刷新原语（被 getter 与 service 共用）。
- **调用点**：24 处改走 `unit.getCombatAccess()`；`onHeartBeat` 的 2 处 bare 恢复调用、
  service 内部 3 处 `clearShield` 与 `consumeHealth` 的 `die` 一并收口；
  `SkillManagerTest` 的 Mockito verify 迁到 `BattleCombatAccess` mock。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  `checkstyle:check` 仍为 12 条存量违规（同前 5 个文件），本轮 15 个 Java 文件
  **零新增 WARN**、全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D11、批次表批次 4 状态、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 展开 5.3 子项，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 5a）

- **5.4a 实证**：`BattleUnitMovementService` 承接 `stopMove`×2 / `teleportTo` /
  `markPathFindFailed`；`GameUnit` 删除 4 方法（全库 grep 零残留），补 16 个纯访问器，
  `MoveMode` 与 `notifyMoved` 转 public，新增 `getMovementAccess()` 纯访问器。
- **窄接口**：`BattleMovementAccess` 成为第 11 个能力域窄接口，
  `BattleUnitContextContractTest` 的 10 → 11 接口断言全绿。
- **调用点**：GameUnit 内部 15 处 bare `stopMove`、combat service 内 3 处、
  外部 18 处统一改走 `unit.getMovementAccess()`；11 处 Mockito verify 迁到
  `BattleMovementAccess` mock，`eq(unit)` 修 `InvalidUseOfMatchers`。
- **实施调整**：原定 5a 抽 `UnitMovementState` 值对象，实测后调整到 5b 与整体迁移
  一次完成（避免两次改写约 900 行字段引用、且 `speed` 字段与参数同名易误改），
  已在 design D12 登记理由与 5b 收敛要求。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  `checkstyle:check` 仍为 12 条存量违规（同前 5 个文件），本轮 18 个 Java 文件
  **零新增 WARN**、全 UTF-8 无 BOM / 纯 CRLF；唯一超 120 字符行是存量 LOGGER
  字符串字面量（ignorePattern 排除，不在本轮 diff 中）。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D12、批次表拆 5a / 5b、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 展开 5.4a 子项并新增 5.4b，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 5b）

- **5.4b 实证**：`UnitMovementState` 承接 21 字段与 3 常量；`GameUnit` 删除 20 个字段声明、
  19 个移动方法（全库 grep 零残留），改为持有 `movement` 并暴露 `getMovement()`；
  16 个临时访问器收敛为 `movement.<F>` 后端委托。
- **生成式迁移**：19 个方法体（起步链 8 + `updateMove` + 11 helper，约 800 行）由脚本
  提取转换，逐方法收集参数名、保护字符串与注释；漏改的 bare 引用由编译兜住。
  `BattleUnitMovementService` 达 951 行，承载完整移动状态机。
- **接线**：`BattleMovementAccess` 补齐 9 个能力方法，`BattleSession` 增 9 个单行委托；
  `onHeartBeat` / `NPC` bare 调用、23 处外部调用点、8 处 Mockito verify、
  1 处反射测试全部改走窄接口。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  checkstyle 从 37 条（25 条本轮新增）清理到 **12 条存量违规**，零新增 WARN；
  20 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D13、两张批次表 5b 状态、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 展开 5.4b 子项，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 6）

- **5.5 实证**：13 个活属性方法迁入 `BattleUnitCombatService`，`BattleCombatAccess` 补齐
  13 个能力方法、`BattleSession` 增 13 个单行委托；`GameUnit` 删除 22 个方法（13 活 + 9 死，
  全库 grep 零残留），`effect/DebuffEffect.java` 删除；控制效果 / 视野计数器字段、setter 与
  只读查询保留。
- **死代码核实**：`DebuffEffect` 类名只在自身文件出现；`BuffInstance` 的 `isDebuffEffect()` /
  `applyDebuffEffect()` 是 EffectConfig / BuffInstance 的方法，与该类无关；`BattleEffectFactory`
  不创建 DebuffEffect。用户已确认把 D6 登记到批次 7 的清理提前到本轮。
- **误伤回退**：`attribute/HeroAttribute` 是独立辅助类，批量脚本误改 `HeroAttributeTest` 7 处，编译报错后回退。
- **调用点**：57 处改走 `getCombatAccess()`；13 条改写后超长行折行。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；`checkstyle:check`
  从 25 条（13 条新增）回到 **12 条存量违规**，零新增 WARN；9 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D14、批次表批次 6 状态、Goals / Non-Goals / Risks /
  Open Questions 同步；tasks 展开 5.5 子项并从 5.6 移除已完成的死代码清理条目，
  change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 7a）

- **5.6 实证**：`BattleUnitCombatService` 承接 9 个方法（8 个 public 能力方法 +
  私有 `updateControlStates`）；`BattleCombatAccess` 新增 8 个能力方法、`BattleSession`
  增 8 个单行委托（A1）。`GameUnit` 删除 9 个业务方法（全库 grep 定义零残留）、
  `notifyKillAchieved` 转 public、补 8 个纯访问器。未新增窄接口，
  `BattleUnitContextContractTest` 的 11 接口清单保持不变。
- **调用点**：`BattleUnitTickSystem:121` 的 `heartBeat` 改走 `getCombatAccess()`；
  `GameUnit.onHeartBeat` 内 2 处 bare 恢复、`setAttackSpeed` 内 `notifyAttackSpeedChanged`
  改走窄接口；`Skill:1308` / `PassiveSkillInstance:225` /
  `BattleSpecialActionAppService:60` / `BattleGoodsRuleService:192,193,207,208` /
  `GameUnitTest:355` 改走 `getCombatAccess()`。全库 grep 核实 `SkillManager` / `Skill` /
  `AIController` / `BuffManager` 各自的 `heartBeat` 属其它对象，不在改写范围。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 9 模块 `SUCCESS`。
- **静态**：`spotless:check`、`git diff --check` 无错误；checkstyle 因 `GameUnit` 删方法后
  连续空行一度涨到 13 条，折叠后回到 **12 条存量违规**、零新增 WARN；
  10 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 通过。
- **回写**：design 新增 D15、分批方案拆 7a / 7b、Goals / Non-Goals / Risks /
  Open Questions 同步；proposal 已完成批次补 7a；tasks 展开 5.6 子项并勾选、
  新增 5.7（7b）/ 5.8（通用验证），change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 7b-1）

- **5.7 实证**：`BattleCombatAccess` 新增 3 个能力方法、`BattleSession` 增 3 个单行委托（A1）；
  `BattleUnitCombatService` 承接 `initialize` / `destroy` / `onHeartBeat` 与私有 `heartbeatCommon`
  并按 `instanceof` 复现 Hero / NPC 差异化；`GameObject` 删除 3 个 abstract 声明、
  `GameUnit` / `Hero` / `NPC` 删除 9 个 override（全库 grep 定义零残留）。
  未新增窄接口，`BattleUnitContextContractTest` 的 11 接口清单不变。
- **调用点**：生产 3 处与测试 232 处改走 `unit.getCombatAccess().xxx(unit, ...)`；
  全库复核残余均为非单位 receiver（`tree` / `sightSystem` / `gameObject`）或已随测试内部类
  override 一并删除，另补改误排除的 `child` / `ai` 两个 `TestGameUnit` 变量。删除 44 行冗余
  Mockito stub、10 个 `doNothing` import、3 个测试内部类 override；
  `NPCTest.testAIProcessing` 断言改 verify AI 心跳。
- **UnitRegistry 判空**：`registerUnit` 对 `getCombatAccess()` 判空后跳过占位单位初始化，
  `registerUnit initialize failed` error 日志降为 **0 条**（真实单位恒非 null，生产零影响）。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1085 / 0 failures / 0 errors**；
  全模块 `mvn test` → 9 模块 `SUCCESS`；压缩空行后模块全量复跑仍 1085 / 0。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；
  checkstyle 因删 stub / 删 `@Override` 留下连续空行一度涨到 28 条（16 条新增），
  压缩 3+ 连续换行后回到 **12 条存量违规**（scene-server）+ 2 条（central-server 存量），
  零新增 WARN；67 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D16、分批方案拆 7b-1 / 7b-2 / 7b-3、Goals / Non-Goals / Risks /
  Open Questions 同步；proposal 已完成批次补 7b-1；tasks 把 5.7 展开为 7b-1 子项并勾选、
  新增 5.8（7b-2）/ 5.9（7b-3）/ 5.10，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 7b-2a）

- **5.8 实证**：`BattleLayerContractTest` 新增 `D1_ALLOWED_METHODS`（GameUnit 15 + Hero 3
  共 18 个 D1 原语显式登记），`isAccessorOrValueQuery` 改为「登记 OR 前缀白名单」；
  新增第 12 个用例校验登记项存在且不冗余，契约测试 11 → **12 用例全绿**。
- **死代码**：删除 `Hero.snapshotGoodsPassiveUniqueIds` / `BattleInfo.removeBattleUser` /
  `GameUnit.removeListener` 3 个零调用方法（全库含字符串零引用）；`removeListener` 的 3 处
  点调用经核实全属 `MoveManager.removeListener` 同名误计。顺手清理 `GameUnit` 3b 遗留的
  孤立 Javadoc 与 `// 内部方法` 标题。
- **10 个仅测试调用方法**：按 D6 登记到 7b-2b，本轮不删不迁；实证 6 个测试文件依赖
  （含 C++ 对齐的经验升级 / 金币 / 连杀 / 战斗力 / 引导战复活场景）与
  `gainExperience` → `levelUp` 连锁，删除会损失覆盖或需改写无关测试。
- **行尾**：`BattleInfo.java` 原为纯 LF，`spotless:apply` 统一为 CRLF 后 `git diff --numstat`
  仍为 `0 7`（仅删 7 行，无行尾噪音）；`BattleLayerContractTest` 移除未使用的 `NPC` import。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1086 / 0 failures / 0 errors**（新增 1 个
  契约用例）；全模块 `mvn test` → 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 保持
  **12 条存量违规**（scene-server）+ 2 条（central-server 存量），零新增 WARN；
  4 个 Java 文件全 UTF-8 无 BOM / 纯 CRLF，3 个 md 纯 LF 无 BOM。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **回写**：design 新增 D17、分批方案拆 7b-2a / 7b-2b、Goals / Non-Goals / Risks /
  Open Questions 同步；proposal 已完成批次补 7b-2a；tasks 把 5.8 展开为 7b-2a 子项并勾选、
  新增 5.9（7b-2b）/ 5.10（7b-3）/ 5.11，change 保持活动不归档。
- **提交**：与 artifacts 同一批本地提交，未 push。

## 验证记录（2026-11-07，批次 7b-2b + 7b-3 收尾）

- **5.9 实证**：新建 `BattleUnitBehaviorAccess`（35 个方法，第 12 个窄接口）与
  `BattleUnitBehaviorService`（35 个方法 + 2 个 private helper）；`BattleUnitContext` extends、
  `BattleUnitContextContractTest` 11 → 12、`BattleSession` 增 35 个单行委托、
  `GameUnit` 加 `getBehaviorAccess()`。删除 4 个类 35 个业务方法，全库 grep 定义零残留。
- **依赖处理**：`GameUnit` 补 6 组受击记录 getter、`classifyHurtSourceType` 改 public static；
  `NPC` 加 `setHasAI` / `getNpcTypeConfig`；Hero 道具槽数组经 Lombok getter 访问；
  `setHoldNpcState` 内联清理避免 service↔setter 递归。
- **调用点**：132 行改走 `getBehaviorAccess()`；修复 4 处链式 receiver 误改、35 处委托误改、
  51 行无参多逗号；`BattleSession` 委托逗号空格；4 个测试文件 mock 补 lenient stub。
  10 个仅测试调用方法迁移保留覆盖。
- **5.10 实证**：5 个类补 `implements InBattlePojo`；`POJO_CLASSES` 2 → 7、
  `SERVICE_CLASSES` 纳入新 service、`D1_ALLOWED_METHODS` 登记 `BattleInfo.addBattleUser`；
  `pojoClassesHaveNoBusinessMethods()` 对 7 类全通过，契约测试 12 + BUC 5 用例全绿。
- **模块 / 全模块**：`mvn -pl scene-server test` → **1086 / 0 failures / 0 errors**；
  全模块 `mvn test` → 9 模块 `SUCCESS`。
- **静态**：`spotless:apply` → `check` 通过、`git diff --check` 无错误；checkstyle 因委托
  逗号空格一度涨到 29 条（17 条新增），修复后回到 **12 条存量**（scene-server）
  + 2 条（central-server 存量），零新增 WARN；Java 文件全 UTF-8 无 BOM / 纯 CRLF。
- **openspec**：`validate battle-pojo-anemia --strict` 通过；`--changes` 14 passed / 0 failed。
- **归档**：全部 tasks 勾选；`openspec archive battle-pojo-anemia` 生成主 spec
  `battle-pojo-anemia` 并移入 `changes/archive/`；主 spec Purpose 由 TBD 补成真实描述；
  纯 Java 重构无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步 SceneServerAnalysis。
- **回写**：design 新增 D18、分批表 7b-2a/2b/3 全部标已完成、Goals / Non-Goals / Risks /
  Migration / Open Questions 同步；proposal 已完成批次补 7b-2b / 7b-3 并注明归档；
  tasks 全部勾选、追加本记录。
- **提交**：文档 + 归档 + 代码同一批本地提交，未 push。