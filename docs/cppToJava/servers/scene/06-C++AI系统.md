## 1. 模块边界与核心文件

- **AI 基类**：`SceneServer/SSBattleMgr/SSAI.h/.cpp`
- **英雄 AI（玩家输入 + 自动战斗）**：`SceneServer/SSBattleMgr/SSAI_Hero.h/.cpp`
- **不同 NPC AI**：`SSAI_Soldier.*`、`SSAI_Wild.*`、`SSAI_Building.*` 等
- **机器人英雄 AI（行为树）**：`SSAI_HeroRobot.h/.cpp`
- **行为树框架**：`SSBTreeNode.h`、`SSBTreeSelector.h`、`SSBTreeSequence.h`
- **行为树条件节点**：`SSBTreeCon_*.h/.cpp`
- **行为树动作节点**：`SSBTreeAct_*.h/.cpp`

AI 系统的入口在单位心跳：

- `CSSGameUnit::OnGameUnitHeartBeat(...)` → `m_pAI->HeartBeat(...)`

---

## 2. AI 在 C++ 场景服中的定位：谁驱动、谁发命令

### 2.1 单位与 AI 的关系

- 每个 `CSSGameUnit` 持有 `m_pAI`（多态指针）
- Hero/NPC 会创建不同 AI 实例
- AI 的职责是：**在合适的时机调用“Ask 系列接口”去发指令**（移动/普攻/技能/锁定/回城/购买/吸附等）

### 2.2 Hero 的特殊性

C++ 的 `CSSAI_Hero` 不只是“自动寻敌”，它还承载：

- 玩家输入（`AskMoveDir/AskMoveTar/AskStopMove/AskUseSkill/AskLockTarget...`）的校验与执行
- 自动攻击/追击逻辑（与普攻距离/技能距离/冷却相关）

因此你会看到很多 `CSSHero` 的对外接口最终落到 `CSSAI_Hero`：

- `CSSHero::AskMoveDir` → `((CSSAI_Hero*)m_pAI)->AskMoveDir(...)`
- `CSSHero::AskUseSkill` → `((CSSAI_Hero*)m_pAI)->AskUseSkill(skillId)`

---

## 3. 机器人英雄：`CSSAI_HeroRobot` 的行为树架构

- **文件**：`SSAI_HeroRobot.h/.cpp`

`CSSAI_HeroRobot : CSSAI_Hero`，也就是说：机器人英雄仍复用 Hero AI 的“发命令/执行命令”能力，只是决策方式换成 **行为树**。

### 3.1 行为树构建：从配置加载节点

构造函数里做了两件关键事：

1) **加载地图路径**：
   - `GetRobotAIPath(mapId, campId)` → `m_path`（多条路线，每条是 `vector<CVector3D>`）

2) **加载行为树节点**：
   - `GetRobotAICfgVec()` 遍历配置
   - 找 `parentId==0` 的作为 `m_pBTreeRoot`
   - `CreateTreeNode(id,type,modelId,params)` 生成 Selector/Sequence/Condition/Action
   - 建立父子关系：`parent->AddChild(child)`

### 3.2 `CSSBTreeNode::AddChild` 的“执行顺序策略”

- **文件**：`SSBTreeNode.h`

`AddChild` 做了一个非常关键的约束：

- `Action` 节点永远放在后面
- `Condition` 节点倾向放在前面
- 复合节点（Selector/Sequence）插在 Action 前面

但这里**不要把它误读成“标准 BT 的普通子节点排序”**。它真正服务的是后续 `Selector/Sequence::Travel(...)` 的私有语义：

- `Condition` 先充当 guard
- `Action` 在遍历阶段先被缓存为候选动作，不立即执行
- 复合子树负责决定当前帧是否命中，以及最终产出哪个 action

因此同一父节点下的顺序更准确的理解是：

- **先判 guard / 再跑复合判断 / 最后产出动作**

### 3.3 节点编号速查：`modelId` → 文件/语义

- **文件**：`SSAI_HeroRobot.cpp` 的 `CreateCondition/CreateAction`

C++ 机器人行为树是“配置驱动”的：配置里 `nodeType` 决定 Selector/Sequence/Condition/Action，而 `modelId` 决定具体条件/动作类。

- **Condition（800xx）常见节点**：
  - `80034`：`SSBTreeCon_PrepareSkill`（构造候选技能表）
  - `80015`：`SSBTreeCon_SkillNotCD`（过滤掉 CD 中技能）
  - `80018`：`SSBTreeCon_SkillInDist`（距离内技能/普攻检查）
  - `80022`：`SSBTreeCon_SkillOutDist`（距离外判定，常用于“需要追击/走位”分支）
  - `80023`：`SSBTreeCon_HasEnemyHero`（以 `parameters[0]*100` 为半径找敌方英雄并锁定目标）
  - `80010`：`SSBTreeCon_TransHome`（当前 running 技能是否为回城 `c_transHomeSkillID`）
  - `80037`：`SSBTreeCon_AutoAttacking`（是否处于自动普攻流程）
  - `80038`：`SSBTreeCon_UsingSkill`（是否处于施法）

- **Action（900xx）动作节点**：
  - `90003`：`SSBTreeAct_UseSkill`（最终落到 `AskUseSkill/AskUseGoods`）
  - `90006`：`SSBTreeAct_NormalAttack`（普攻）
  - `90002`：`SSBTreeAct_BuyItem`（按英雄配置的购买序列购买装备）
  - `90005`：`SSBTreeAct_MoveByPath`（按 `RobotAIPath` 路点移动）
  - `90004`：`SSBTreeAct_TransHome`（回城）
  - `90009`：`SSBTreeAct_Absorb`（吸附/捕获怪）

你如果要新增/修改机器人逻辑，最关键的定位方式就是：先在配置里找到 `modelId`，再回到 `CreateCondition/CreateAction` 看它被映射到哪个 `SSBTreeCon_*` / `SSBTreeAct_*`。

---

## 4. 两个关键条件节点示例：技能准备与技能距离

### 4.1 `CSSBTreeCon_PrepareSkill`：准备候选技能列表

- **文件**：`SSBTreeCon_PrepareSkill.cpp`

该条件节点不是“检查某个 bool”，而是：

- 清空 `pAI->GetSkillVec()`
- 把三类技能都塞进候选列表：
  1) **物品技能**：从 `Hero.GoodsRuntimeData[]` 中收集（有数量且有 skill）
  2) **英雄技能**：`Hero.GetSkillArr()`，跳过回城技能 `c_transHomeSkillID`，跳过普攻
     - 并根据怒气状态过滤技能槽（

       - 
	非怒气：前 2 个；怒气：2~3）
  3) **吸附技能**：`Hero.GetAbsorRunTimeArr()` 中已绑定 NPC 的技能

最后返回：`skillVec` 是否非空。

**算法意义**：这一步把“当前帧机器人能放的技能全集”放出来，后续条件再做 CD/距离/类型过滤。

### 4.2 `CSSBTreeCon_SkillInDist`：按距离过滤技能

- **文件**：`SSBTreeCon_SkillInDist.cpp`

- 先取锁定目标：`battle->GetGameUnitByGUID(hero.lockedTargetGUID)`
- 两种模式：
  - `parameters[0] == 1`：检查普攻距离 `eEffectCAte_AttackDist` 是否可达
  - `parameters[0] == 2`：遍历 `skillVec`，用 `skill->cpsCfg->fReleaseDist` 过滤掉“当前不在施法距离”的技能

最后返回：过滤后的 `skillVec` 是否非空。

**算法意义**：把“可用技能”缩到“可打到目标”的子集，为后续“选一个技能释放”做准备。

---

## 5. 一个关键动作节点示例：`CSSBTreeAct_UseSkill`

- **文件**：`SSBTreeAct_UseSkill.cpp`

该动作做的事情是：

1) 设置 `LastActionTime`
2) 取准备技能 `pAI->GetPrepareSkill()`（通常是 `skillVec[0]`）
3) 根据 `parameters[0]` 决定“目标语义”
   - 1：把锁定目标改成自己（相当于对自己施法/回城等）
   - 2：要求锁定目标是敌方
   - 3：要求锁定目标是友方
   - 4：无条件可释放
4) 判断是否是物品技能：若 `hero.goodsSkillMap` 中存在该技能，则 `AskUseGoods(gridId)`；否则 `AskUseSkill(skillId)`
5) 如有必要恢复旧的 `lockedTargetGUID`

**算法意义**：把“决策树动作”统一转译为 Hero AI 的 Ask 接口，让机器人与玩家走同一套技能系统。

---

## 6. 行为树与 Hero AI 的组合：为什么这样设计

这种设计的好处是：

- 决策层（行为树）只做“选什么动作”
- 执行层（`CSSAI_Hero`）复用：
  - 技能可用性校验（状态/距离/目标类型/消耗/CD）
  - 追击、移动、普攻节奏
  - 与战斗/消息/视野的联动

因此你在 C++ 里看到的机器人 AI，并不是单独一套“技能释放系统”，而是“选择要调用哪个 `AskX`”。

---

## 7. Java 对照与差异（AI）

### 7.1 最新进度（截至 2026-04-02）


Java 场景服目前出现了两条 AI 路线，其中“机器人战斗 AI”已经从“硬编码最小闭环”推进到“支持配置驱动树 + 子集节点对齐”：

- **机器人战斗 AI（已接入 battle tick）**
  - 承载点：`battle/system/RobotAiSystem`
  - 决策框架：`ai/BehaviorTree` + `ai/robot/*`
  - **配置驱动（已落地）**：
    - 配置入口：`RobotAiConfigManager.loadRobotAICfgList(...)` / `loadRobotAIPathCfgList(...)`
    - 构建入口：`RobotAiConfigManager.tryBuildBehaviorTreeForHero(...)`
    - 行为树工厂：`RobotHeroBehaviorTreeFactory.createForHero(...)`
    - 关键门禁：仅当 `BattleSession.isPlayerAi(playerGuid)==true` 时才启用配置树（避免非 AI 玩家/单测被 RobotAICfg 影响）。
  - **已补齐的常用 `modelId` 子集**（对应 C++ `SSAI_HeroRobot::CreateCondition/CreateAction` 的高频节点，截至 2026-02-11）：
    - Condition：`80005(Control)`、`80006(Dead)`、`80007(Moving)`、`80009(Attacking)`、`80010(TransHome)`、`80013(BeHurted)`、`80017(NotSilence)`、`80022(SkillOutDist)`、`80023(HasEnemyHero)`、`80024(EnemyHeroHPLower)`、`80025(HasTarget)`、`80034(PrepareSkill)`、`80015(SkillNotCD)`、`80018(SkillInDist)`、`80037(AutoAttacking)`、`80038(UsingSkill)`
    - Action：`90001(Wait/Idle)`、`90002(BuyItem)`、`90003(UseSkill)`、`90004(TransHome)`、`90005(MoveByPath)`、`90006(NormalAttack)`、`90009(Absorb)`
  - **回归用例**：已补齐/修复 `RobotSkillSelectionTest`、`RobotConfigDrivenBehaviorTreeTest`、`RobotConfigDrivenModelIdMappingTest`，并新增 `RobotBuyItemAbsorbPrepareSkillTest`，确保“配置树能构建 + 能发出关键 Ask 输入消息”；`RobotHighFreqNodesSemanticTest` 也已继续扩展 `HasTarget(80025)` 的定向回归。
  - **目标选择差异已补齐（锁定目标 vs 仇恨/类型优先级）**：
    - 锁定目标优先；无锁定目标时按 C++ `CSSGameUnit::GetHateLevel` 的类型优先级选敌，同优先级取最近。
  - **已补齐（2026-04-13，`HasTarget(80025)` 每拍重选最近目标）**：`RobotHasTargetCondition` 已去掉“旧锁定合法就直接成功”的快路径，对齐 C++ `SSBTreeCon_HasTarget` 的“每次扫描范围内合法候选、按距离取最近并覆写 `LockedTarget`”语义；定向回归已补齐“旧锁定超距切最近”与“旧锁定仍合法但不是最近时也切最近”两条边界。
  - **已补齐（2026-04-13，`TransHome(80010/90004)` 常量技能 + `MoveByPath(90005)` 持续推进）**：
    - `RobotTransHomeCondition` / `RobotTransHomeAction` 已改为固定使用 `RobotAiConstants.TRANS_HOME_SKILL_ID(100001)`，不再依赖 `RobotAICfg.xml` 的 `p0/n32Value`；这与 C++ `c_transHomeSkillID` 以及线上 `80010/90004` 配置值为 `0` 的事实保持一致。
    - `HeroMoveByPathRuntime` 已接入 `BattlePlayerRuntimeService` 托管，`BattleSession` 暴露 `set/get/clearMoveByPath(...)` facade，`BattleUnitTickSystem.processHeroMoveByPath(...)` 则按 C++ `CSSAI_HeroRobot::HeartBeat(...)` 的思路在到达当前路点后续推下一路点、到达末尾时清理运行态并发 `AskStopMove`。
    - `BattleMovementAppService` 的手动 `moveTo/MoveDir/stopMove` 与 `BattleCombatAppService.attack(...)` 已补齐对 `MoveByPath` 运行态的主动打断，避免脚本路径移动与手动输入/攻击抢控制权。
    - 回归已补齐到 `RobotHighFreqNodesSemanticTest`（固定回城技能、heartbeat 路径续推）、`RobotConfigDrivenBehaviorTreeTest`（起手路点选择）与 `BattlePlayerRuntimeServiceTest`（运行态托管），本轮定向回归 43 条全部通过。
  - **Hero 主动施法 / 持续追击施法链（已补齐，2026-04-02）**：

    - Java 已新增 `HeroSkillChaseRuntime` 作为 Hero 级 want-use-skill 运行态，并由 `BattlePlayerRuntimeService` 统一托管。
    - `BattleCombatAppService` 现已对齐 C++ `AskUseSkill(...)` 的主干语义：若当前技能超距，不再立即失败，而是 `setWantUseSkill(...) + moveToPosition(...)` 进入持续追击施法态。
    - `BattleUnitTickSystem` 现已补入 `processHeroWantUseSkill(...)`，按 C++ `WantUseSkillHeartBeat(...)` 的思路在每帧检查目标/距离，并以 500ms 节奏刷新追击，进入施法距离后自动 `startCastSkill(...)`。
    - battle 内部自投递的节拍损耗也已首轮收口：`BattleSession.submitMessage(...)` / `submitCommand(...)` 在 battle 线程内直接处理，避免机器人 action 或 handler 内部再次入队导致额外跨拍；回归 `BattleActorRuntimeTest`、`HeroWantUseSkillChaseTest`、`BattlePlayerRuntimeServiceTest`、`RobotSkillSelectionTest` 均已通过。

- **通用 NPC AI（已形成最小闭环，2026-02-11）**

  - 承载点：`ai/AIController` + `gameobject/unit/GameUnit.aiController`
  - 驱动收口：由 `GameUnit.processHeartbeat(...)` 在 battle tick 内驱动（避免旁路线程/定时器）。
  - 场景单位查询：`AIController.updateEnemiesInRange()` 已基于 `UnitRegistry` 做“同 battle 容器内单位集合”的范围扫描（不再依赖全局单例）。
  - 行为落点：移动走 `GameUnit.moveToPosition(...)`，技能/普攻走 `SkillManager.startCastSkill(...)`，避免旁路直接写伤害。
  - **已补齐（2026-04-13，NPC AI 长尾第二轮）**：`AIController.updateThreatTable()` 已从“全表每拍衰减”收口为“可见目标保留 threat 基线、离场旧目标才衰减并清表”，更贴近 C++ `LookForEnemy + GetHateLevel` 的轻量选敌模型；`tryUseSkill()` 已改为稳定优先级选择，不再依赖 `SkillManager` 的 `HashMap` 枚举顺序，并允许 `self/no-target` 特殊技能进入候选；`processStateMachine()` 现已真正进入 `CASTING/STUNNED` 运行态，并在恢复后按当前目标/归位锚点回到 `COMBAT/RETURN/IDLE`。定向回归已扩展到 `AIControllerNpcStrategyTest` / `AIControllerChaseBoundaryTest`。



### 7.2 与 C++ 的关键差异（仍需对齐）

- **Hero battle 节拍长尾（已继续收口，2026-04-03）**：`BattleLifecycleCoordinator` 的总 phase 已从 `robot -> unit -> passive -> effect -> spawn -> sight` 调整为 `robot -> unit -> effect -> passive -> spawn -> sight`，重新对齐 C++ `move -> unit/AI -> effect -> passive -> sight` 中 battle 级 `effect -> passive` 的先后关系；同时 `BattleUnitTickSystem` 现在会在 unit heartbeat 内即时派发 `PassiveSkillTriggerType.HEART_BEAT`，`PassiveSkillManager.tick(...)` 只保留 keeped long-time passive 的推进，缩小了 Java 被动粒度与 C++ `OnPassitiveSkillHeartBeat(...)` 的差异。
- **伤害致死被动顺序（已补齐，2026-04-03）**：`GameUnit.takeFinalDamageWithPassive(...)` 现已改成 `DIE / TARGET_DIE` 先于 `HURTED / NORMAL_ATTACK_HURT / SKILL_HURT`，对齐 C++ `DoChangeHP(...)` 内部先触发死亡链、再回到 `ApplyHurt(...)` 末尾触发受击链的语义。
- **节点级额外节流（已首轮清理，2026-04-03）**：Java 机器人节点里原先附加的 `350/450/500/800/850ms` 硬节流已从 `MoveByPath`、`MoveToLockedTarget`、`AcquireTarget`、`HasEnemyHero`、`StopMove`、`PrepareSkill`、`AutoAttack`、`UseSkill`、`BuyItem`、`Absorb`、`FuryExpersion`、`PutAltarMonster` 等高频节点中移除；当前仅保留 C++ 已证实存在的 battle 级节拍（如 Hero want-use-skill 追击 500ms 刷新、move fail backoff 300ms、技能配置自身 CD/prepare/release）。
- **时间源混用（已继续收口，2026-04-03）**：`BattleCombatAppService` 与 `SkillManager` 的关键冷却/伤害时间口径已改为优先复用 `BattleSession.currentBattleTimeMillis`，避免机器人节点按 battle time 判断而技能/攻击链仍按 wall-clock 落点。
- **UseSkill 参数语义（已补齐）**：`UseSkill(90003)` 已对齐 C++ `parameters[0]` 的目标语义（1=对自己、2=敌方、3=友方、4=不校验），并在技能来自物品槽时改走 `AskUseGoods(16390)`。


- **PrepareSkill 候选集（已补齐，2026-03-26）**：对齐 C++ `PrepareSkill(80034)` 的同帧候选构造语义：Java 现合并 `SkillManager` 已学习技能 + HeroCfg 技能槽（含“怒气槽位过滤”）+ Hero 运行时物品槽/吸附槽，并按 `skillId` 去重；同时已放开 `canTargetEnemy` 限制（允许 enemy/ally/self/no-target）。配合 `SkillInDist` 的“无锁定目标时仅保留 no-target/self 技能”过滤，避免自施法/无目标技能在战斗分支里误抢占优先级。
- **SkillNotCD / SkillHasCost 语义拆分（已补齐，2026-03-12）**：对齐 C++ `SkillNotCD(80015)` 与 `SkillHasCost(80016)` 的职责边界：Java 现改为 `RobotSkillNotCdCondition` 仅过滤冷却中技能，新增 `RobotSkillHasCostCondition` 单独过滤 `mana/health` 消耗，并把默认硬编码技能链同步为 `PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist -> UseSkill`。
- **BuyItem / Absorb 守门条件（已补齐，2026-03-16）**：新增 `RobotHasItemToBuyCondition(80003)` 与 `RobotHasEmptyAbsorbSlotCondition(80032)`，分别对齐 C++ 的“购买序列当前位置仍有物品”与“3 级开第一吸附槽 / 7 级开第二吸附槽”语义；同时收紧 `RobotBuyItemAction`，避免购买序列越界后回绕到列表开头。
- **已补齐（2026-03-24，NoEnemy 系列与吸附占用判定）**：配置树新增 `RobotNoEnemyHeroCondition(80019)`、`RobotNoEnemyCondition(80026)`、`RobotHasAbsorbMonsterCondition(80027)`，分别对齐“范围内无敌方英雄”“范围内无任意敌方单位”“任一吸附槽存在怪物”的 C++ 语义；并将映射回归扩展到 `RobotConfigDrivenModelIdMappingTest`，语义回归扩展到 `RobotHighFreqNodesSemanticTest`。
- **已补齐（2026-03-26，吸附执行态与真实 CP 成本）**：配置树新增 `RobotAbsorbingCondition(80033)`、`RobotHasCpForAbsorbCondition(80044)`，分别对齐 C++ `Absorbing` 与 `HasCpForAbsorb` 节点；其中 `80044` 已接入 `SNPCCfg.n32ConsumeCP` 的真实成本模型，并兼容祭坛归属怪吸附成本翻倍语义。

- **已补齐（2026-03-24，目标/资源侧长尾条件）**：配置树新增 `RobotHasSelfAltarCondition(80028)`、`RobotRandomCondition(80029)`、`RobotLevelBiggerCondition(80030)`、`RobotCpBiggerCondition(80031)`；分别对齐 C++“己方祭坛筛选并锁定目标”“随机门槛”“等级门槛”“个人CP门槛”语义，并补齐映射回归与语义回归。
- **已补齐（2026-03-24，战斗判定侧长尾条件）**：配置树新增 `RobotEnemyTargetHpLowerThanHitCondition(80036)`、`RobotNotBeHurtCondition(80040)`、`RobotSkillTypeCheckCondition(80041)`、`RobotCheckAttackTargetCondition(80043)`；分别对齐 C++“锁定敌方目标血量阈值”“时间窗内未受伤”“候选技能按类型过滤”“攻击目标与锁定目标一致性”语义，并在回归中覆盖关键边界。
- **已补齐（2026-03-25，怒气/回城/野怪类型侧长尾条件）**：配置树新增 `RobotFullFuryCondition(80035)`、`RobotHeroInSpringCondition(80039)`、`RobotMonsterTypeCondition(80042)`；分别对齐 C++“怒气满值且不在怒气运行态”“出生点 500 半径内判定”“锁定野怪 small/big 类型过滤（排除祭坛归属怪）”语义，并在回归中覆盖关键边界。**补充收口（2026-04-03）**：Java 当前仍以 `mana` 近似 `FuryValue`，但已把 Fury 满值判断统一收口到 `Hero.hasFullFuryValue()`，供 `RobotFullFuryCondition(80035)` 与 `AskGasExplosion(16400)` 共用，避免 AI/battle 各自重复维护一套代理逻辑；同时 `90007 FuryExpersion -> AskGasExplosion(16400)` 在成功爆气后已升级为按 **`FuryState -> FuryValue -> NotifySkillInfo -> NotifyHeroInfo`** 顺序下发独立怒气协议链。`BattleUnitTickSystem` 也已接入 `Hero.checkFuryRunTimeout(...)` 后续的 `NotifySkillInfo` 补发，对齐 C++ `CheckFuryRunEnd + ResetSelfSkillCoolDown` 在怒气运行态超时结束后的私有槽位 remap/冷却重置语义；重连分支继续通过 `BattleSession.sendReconnectHeroPrivateSnapshots(...)` 单播补发当前 `NotifySkillInfo/FuryValue/FuryState` 等私有快照。




- **已补齐（2026-03-25，开局/兵力/血量/技能类型侧条件）**：配置树新增 `RobotGameInStartTimeCondition(80001)`、`RobotHeroNumLowerCondition(80011)`、`RobotSelfHPLowerCondition(80012)`、`RobotHaveSkillByTypeCondition(80014)`；分别对齐 C++“开局随机等待窗”“半径内敌我英雄数量比较”“自身血量百分比阈值”“按目标类型白名单过滤候选技能”语义，并在回归中覆盖关键边界。
- **已补齐（2026-03-25，购买/定身/保护友军侧条件）**：配置树新增 `RobotHasCpToBuyItemCondition(80004)`、`RobotRestrainCondition(80008)`、`RobotFriendHeroHurtedCondition(80020)`、`RobotEnemyHeroAttackFriendHeroCondition(80021)`；分别对齐 C++“购买序列 CP 门槛”“Restrain 状态”“友军受击后锁定敌方英雄”“攻击友军敌方英雄进入观察圈”语义，并在回归中覆盖关键边界。
- **已补齐（2026-03-27，购买长尾语义）**：`RobotHasCpToBuyItemCondition(80004)` 已进一步复用 `UnitConfigManager.buildGoodsBuyPlan(...)`，从“真实表里原价”升级为“补差价后的真实购买成本”；`VirtualThreadBattleMessageHandler.handleBuyGoods(...)` 则去掉了过紧的 `HeroCfg.buyItemList` 手动购买白名单，补齐 `TryDownCompose/TryUpCompose` 等价购买计划、`bUniqueID/un32UniqueTypeID` 唯一限制、`n32OverlapTimes` 叠堆插入、`bUsedAfterBuyed/bUsedDestory` 自动使用，以及成功后的 `NotifyGoodsInfo + NotifyCurCP + NotifyHeroInfo` 同步。定向回归已扩展到 `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`、`RobotHighFreqNodesSemanticTest`、`UnitCollisionConfigFromCsCfgTest`，`80004 -> 90002 -> AskBuyGoods` 的购买主链现已完成二次收口。
- **节点覆盖面差距**：C++ 条件节点 `80001~80044` 与动作节点 `90001~90009` 已在 Java 配置树映射闭环（含 `90007/90008`）；本轮已继续补齐 `AskSellGoods/AskMoveGoods` 与 `NotifyGoodsInfo.ifComposed/state` 的最小展示/输入闭环，后续主要收口方向转为更细粒度的物品状态机联动细节，而非协议主链缺口。














### 7.3 建议的对齐优先级（下一步）

- **补齐 self/no-target 技能的距离与目标链路（已补齐）**：`SkillInDist` 已支持“无锁定目标时仅保留 no-target/self 候选”，`SkillOutDist` 在无锁定目标时不再驱动追击；并在 `UseSkill` 增加了与 `SkillConfig(canTargetSelf/requiresTarget)` 的兼容性校验，新增回归 `RobotSelfNoTargetSkillChainTest`。
- **通用 NPC AI 分型主干（已补齐，2026-03-12）**：`BattleSession.registerUnit` 已改为按 `Soldier/Wild/Building` 自动挂载策略化 `AIController`；`Soldier` 已沿 `occupyPath` 巡逻并在超距后回最近路径线段，`Wild` 已改为 `CurEnemyGUID` 唤醒 + 超距回出生点清仇恨，`Building` 使用站桩配置（不巡逻/不追击）。
- **Wild/Building 边界补齐（2026-03-12）**：`Wild` 仅接受 `Hero` 作为唤醒目标（非 Hero 攻击来源会在 AI 心跳中清空 `CurEnemyGUID`）；`Building` 增加代码级禁止移动保护（即使配置误开 `canChase/canPatrol` 也保持站桩）。
- **Building 召唤例外补齐（2026-03-12）**：对齐 C++ `LookForEnemy(..., ifChooseWildMonster)` 语义：普通建筑忽略 `Wild`，召唤建筑（`masterGuid>0`，对应 C++ `FatherHeroGUID>0`）允许攻击 `Wild`；并将该过滤收口到威胁选目标阶段，避免旁路威胁表条目绕过策略过滤。
- **机器人 fallback 战斗决策树第一轮扩面（已补齐，2026-04-14）**：`RobotHeroBehaviorTreeFactory` 已从“最小跑通版”扩成显式战斗决策树，补入 `TransHome` 撤退、`MoveByPath(mode=2)` 撤退、直接施法、重选目标施法、技能超距追击、普攻续打、普攻追击与 `AcquireTarget` 兜底分支；并通过 `RobotSkillSelectionTest`、`RobotHighFreqNodesSemanticTest`、`RobotConfigDrivenBehaviorTreeTest` 共 45 条定向回归锁定优先级和节点语义。

- **已补齐（2026-04-14，`AttackHeartBeat(...) + DoStandNormalAttack(...)` Hero 普攻执行器主干）**：Java 已不再把普通攻击当作 direct-damage shortcut；`HeroAutoAttackRuntime` 已扩成 `PURSUE/USE_SKILL` 两态，并新增追击目标点与 500ms move refresh 节流字段，`HeroAutoAttackSupport` 统一承接 `AskStartAutoAttack + AttackHeartBeat` 的最小闭环，`BattleUnitTickSystem.processHeroAutoAttack(...)` 在 Hero 心跳里持续推进自动普攻，进入射程后自动回落到 `SkillManager.startCastSkill(1001, ...)`。同时 Java 还新增独立 `HeroStandAttackRuntime` 与 `BattleUnitTickSystem.processHeroStandNormalAttack(...)`，把 `DoStandNormalAttack / m_ifStandAttack` 站立普攻兜底挂到 `auto-attack` 之后、`move-by-path` 之前，并显式限定只对非 AI Hero 生效，对齐 `CSSAI_HeroRobot::DoStandNormalAttack(...)` 空覆写；主动施法、普通攻击起手、手动移动、单位注销与 cooldown 尾窗清理链也已同步补齐。定向回归 `BattleCombatAppServiceTargetingTest`、`BattleMovementAppServiceTest`、`BattlePlayerRuntimeServiceTest` 与 `BattleUnitTickSystemTickTest` 已验证 auto-attack 主链、stand fallback、AI 排除与 unit 微节拍顺序。继续验收的长尾，现主要转为更细的 effect/passive/视野补发单拍顺序噪声。












---

## 8. 2026-11-03 补充：玩家英雄意图状态的 C++ 归属与 Java 落点对齐

> 本节只增不改，不重编号。对应 openspec change `align-cpp-hero-intent-state-ownership`（已实施，未归档），
> commits `f0e2ceee` → `f4c8b440`（58 文件，+1820 / -738）。完整论证见
> `details/06.1.1-AI-CSSAI_Hero与CSSAI_HeroRobot的Java落点.md`。

### 8.1 C++ 的四层归属（行号均为 `grep -n` 实测）

```
CSSBattle                        ← 只有单位表 / 玩家表 / 地图状态，没有玩家意图
  └─ CSSGameUnit                 ← GetLockedTargetGUID / ClearLockedTargetGUID
       └─ m_pAI : CSSAI          ← SSAI.h:41 m_eAttackState / :44 m_pcMoveTarPos / :45 m_tLastCheckMoveTarTime
            └─ CSSAI_Hero        ← SSAI_Hero.h:32 m_ifAutoAttack / :35 m_pWantUseSkill / :43 m_ifStandAttack
                 └─ CSSAI_HeroRobot（SSAI_HeroRobot.h:26）
                                 ← :30 m_pBTreeRoot / :31 m_bIfMoveByPath / :33 m_un8ChoosedPath
                                   / :34 m_un16PathIndex / :35 m_bIfPathForward / :40 m_tActionTime
```

两个容易记错的点：

- `m_eAttackState` / `m_pcMoveTarPos` / `m_tLastCheckMoveTarTime` 在**基类 `SSAI.h`**，不在 `SSAI_Hero.h`；
- 行为树根节点 `m_pBTreeRoot` 与按路径移动状态 `m_bIfMoveByPath` 是**同一个类**的成员，不要拆成两个组件。

### 8.2 为什么 Java 此前会走偏

Java 曾把这五类状态放进 battle 级 service 的 `Map<playerGuid, ...>`，并让四个 Runtime 类各自带一个 `playerGuid` 字段。
这不是「选择了集中管理」，而是**缺 `CSSAI_Hero` / `CSSAI_HeroRobot` 两层**：既有 `AIController` 只给 NPC 创建
（`BattleWorldLifecycleService.java:90`），全库 `main` 下也没有任何 `extends AIController`。
「用 Map + 自带 key 的运行态类模拟对象字段」正是自造结构的典型指纹（违反 A6）。

另一处易错判断：`CSSHero::m_bAutoAttack`（`SSHero.h:245`）连同 `GetAutoAttack()` / `SetAutoAttack()`
**全库零读写调用点**（仅 `SSHero.cpp:33` 构造初始化 + 声明/定义），属死代码，不得用作「自动普攻击在 Hero 上」的依据。

### 8.3 Java 补齐后的落点

- `gameobject/unit/GameUnit.java`：`lockedTargetObjGuid`（锁定目标，落在基类而非 `Hero`）
- `ai/HeroAiController.java`（新增）：自动普攻 / 站立普攻 / 追击施法的扁平字段
- `ai/HeroRobotAiController.java`（新增，`extends HeroAiController`）：行为树 + 按路径移动
- 删除：`HeroAutoAttackRuntime` / `HeroStandAttackRuntime` / `HeroSkillChaseRuntime` / `HeroMoveByPathRuntime`
- `RobotAiSystem` 的两个 battle 级 Map 归位到机器人 AI 组件，只保留 `playerIsAiRobot` 一个玩家级标记
- `BattleSession` 保留门禁，形态为「门禁 + 解析英雄 + 单行委托」

### 8.4 仍未收敛

- `BattleCombatAppService` 攻击处理分支与 `BattleMovementAppService` 的 clear 类调用点仍走 session（tasks `1.5b` / `2.3b`）；
- 站立普攻尾窗判定基准：C++ 比普攻技能 CD（`SSAI_Hero.cpp:822` / `:831`），Java 记时间戳；
- `RobotAiSystem#playerIsAiRobot` 仍是按玩家 guid 索引的 Map，而 C++ `IfAI` 是 Hero 字段（`SSHero.h:636` / `:639`），可再归位。（已于 2026-11-03 由 change `align-cpp-hero-ifai-ownership` 闭环，见第 9 节。）

---

## 9. 2026-11-03 追加：`CSSHero::IfAI` 的 C++ 归属与 Java 落点（change `align-cpp-hero-ifai-ownership`）

> 本节只增不改，不重编号。对应 openspec change `align-cpp-hero-ifai-ownership`（已实施未归档）。
> 完整论证见 `details/06.1.1-AI-CSSAI_Hero与CSSAI_HeroRobot的Java落点.md` 第 13 节、
> `08-Java迁移代码对照表.md` 第 22 节。本节同时闭合 8.4 的最后一条「`playerIsAiRobot` 可再归位」。

### 9.1 C++ 的两份真值与传递链（行号均为 `grep -n` 实测）

```
SSBattleUserInfo.ifAI（SSBattle.h:88，玩家级；:96 构造初始化 FALSE、:103 参与空座位判定）
   └─ SSBattle.cpp:356  if (m_asBattleUserInfo[i].ifAI)
        └─ AddHero(..., TRUE)（:358-359；形参 SSBattle.cpp:1487 / 声明 SSBattle.h:339）
             └─ new CSSHero(..., ifAI)（:1500）
                  └─ m_bIfAI(IfAI)（SSHero.cpp:31，形参 :29）
```

英雄字段三件套：`bool m_bIfAI`（`SSHero.h:636`）、`bool IfAI()`（`:639`）、`void SetIfAI(bool)`（`:643`）。

### 9.2 `IfAI` 在 C++ 到底干什么

1. **AI 英雄吞掉外部操作指令**：`SSHero.h:589/595/601/607/613/619/628` 七处 ask handler
   （`AskMoveDir` / `AskStopMove` / `AskUseSkill` / `AskMoveTar` / `AskStartAutoAttack` / `AskAbsorbMonster` / `AskGasExpersion`）
   一律 `if (IfAI()) return eNormal;`——由 AI 驱动的英雄不接受来自上层的操作命令。
2. **区分真人与机器人，用于发消息 / 记日志 / 走不同分支**：`SSBattleMgr_GCMsg.cpp:150/177/230/238/272/365`、
   `SSBattleMgr_GCGuideMsg.cpp:58`、`SSBattle_Log.cpp:19/45`、`SSAI_Hero.cpp:36/47/416/551`、
   `SSGameUnit.cpp:546/1124/1145/1164/1179`、`SSGuideBattle.cpp:57/119/498`、`SSNPC.cpp:411`、
   `SSHero.cpp:439/884/1996/2295`、`SSBattle.cpp:485/678/937`。
3. **运行期可切换，不只是构造期常量**：掉线超 30 秒且未加载完成 → `ResetAIAtOnUserOffline`
   （`SSBattle.cpp:481-489` → `:702-708`）执行 `SetIfAI(TRUE)` + `ResetAI()`；重连进入 Playing 时
   `SSBattle_MsgPoster.cpp:311-314` 若 `IfAI()` 则 `SetIfAI(FALSE)` + `ResetAI()`，把英雄交还玩家。

存在性判定：全库排除 `CommonCPlus/` 与 `ThirdFunc/` 后 `grep -rn "IfAI"` 共 **49 处**命中、散布 11 个文件，
**不是死代码**，可以作为移植依据（对照 `m_bAutoAttack` 那种零调用点的反例）。

### 9.3 Java 归位后的落点

- **英雄级**：`Hero#isAiControlled()`（`gameobject/unit/Hero.java:1000`），实现为 `getHeroAi() instanceof HeroRobotAiController`；
  另有 `demoteRobotAi()`（`:1009`，降级回基类并丢弃行为树 / 按路径移动运行态）与既有的 `ensureRobotAi()`（`:1015`）
- **玩家级**：`PlayerRegistry#playerIsAiRobot`（`battle/world/PlayerRegistry.java:32`），与 `playerIsObserver`（`:22`）同类——
  因为它在英雄创建之前就要有值，且 OB 玩家没有英雄
- **`RobotAiSystem`**：零 Map，只驱动行为树（三个按玩家 guid 索引的 Map 至此全部归位）
- **两条硬约束**：升级触发条件读玩家级（`RobotAiSystem.java:120`，用英雄级会死锁）；
  对外判定为「英雄级 OR 玩家级」（`:93` / `:97`）

### 9.4 仍未收敛

- C++ ask handler 的「AI 英雄吞掉外部指令」语义，Java 侧是否有等价门禁未核实（本 change 未涉及）；
- 掉线 30 秒托管 / 重连回收在 Java 是否有对应入口未核实，且 C++ 改 `IfAI` 后必调 `ResetAI()`，
  Java 的 `ensureRobotAi()` / `demoteRobotAi()` 只换组件，等价性未比对。



## 附录（2026-11-10）：AI 域 POJO 贫血化治理的 C++ 对齐结论

> openspec change `pojo-anemia-gap-audit` 批 5b / 6 / 7；纯 Java 贫血化治理、C++ 侧零语义变更、行为不变，
> 按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1 回写。完整登记、C++ 原件绝对路径见
> `details/10.1.1-POJO贫血化治理-C++语义对齐结论与Java落点.md` 与 `08-Java迁移代码对照表.md` §23。

- **仇恨等级（批 6）**：`battle/target/DefaultHatePolicy` 由 `InBattlePojo` 改判 `InBattleService`
  （无状态策略对象，57 行策略体含 `session.getUnit(atkGuid)` 跨对象查询原样保留、零逻辑改动），
  对齐 C++ `CSSGameUnit::GetHateLevel`（`SSGameUnit.cpp:355`）的 `eHateLevel_First/Second…` 主干类型优先级，
  Java 以 1/2/3/4/6/7/8 对齐。调用链 `TargetSelectionService:108` 经 `HatePolicy` 接口调用不变。
- **NPC AI 类型分派（批 7）**：新增 `battle/system/NpcAiKindService`（`resolveAiKind` / `isSoldier` 静态判定），
  承接 `BattleUnitBehaviorService.resolveAiKind`（:407-408 委托）与已删除的 `NPC.isSoldier()`，
  对齐 C++ `IfSolider()` / `CSSAI_Soldier` / `CSSAI_Wild` 分派语义；`resolveAiKind` 按 `GameObjectType`
  （BUILDING / SOLDIER / MONSTER）、`belongAltar`（>0 归 Soldier）、`npcCate`（3→BUILDING / 2→SOLDIER /
  1→按祭坛归属 Soldier/Wild）分派，`isSoldier` = `resolveAiKind(unit) == SOLDIER`。
  生产调用点在 `AIController`（:125 / :453）、`BattleAiFactory`（:37）、`BattleSession`（:3023）。逐句迁移、行为不变。
- **NPC 出生点 / 路径 / 头顶图标（批 5b）**：`NPC.getWmBornPos/setWmBornPos/getOccupyPath/setOccupyPath/
  setHoldNpcState` 经更严规则复核为值对象防御性拷贝（`getWmBornPos` / `getOccupyPath` 深拷贝 +
  `unmodifiableList`）与多字段 setter（含 `null` 兜底 / 两态 if），控制流 ≤ 3、无时间 / 随机源、
  读方法不写自身字段，属盘点误报，**零生产代码改动**、原地保留。C++ 对齐注释保留：
  `SetWMBornPos`（`SSBattle_Scene.cpp:357`）、`GetWMBornPos`（`SSAI_Wild.cpp:88` 等）、
  `CSSAI_Soldier::SetOccupyPath`（`SSAI_Soldier.cpp:20`，调用 `SSBattle_Func.cpp:139` / `SSBattle_Scene.cpp:456`）、
  `SetHoldNPCState`（`SSBattle_AskHandler.cpp:281`）。
## 10. 2026-12-06 补充：英雄能力域注入与配置驱动行为树「进攻」分支

> openspec change `fix-battle-hero-phase-and-movement` 批次 C（#2，已完成 A/B/C 三批、活动待归档）。
> 本节只登记与 §3「机器人英雄：`CSSAI_HeroRobot` 的行为树架构」/ §7「Java 对照与差异」相关的
> 本轮结论；上文 §1~§9 与附录原文一律不动、不重编号。C++ / 配置只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`。细节沉淀
> `details/06.1.3-AI-英雄能力域注入与配置驱动行为树进攻分支.md`、
> `details/06.3.1-AI-执行器与机器人行为树.md` 文末指针；对照表 `08-Java迁移代码对照表.md` §35.3。

- **现象 #2 根因（装配期能力域缺失）**：`BattleUnitFactory.createHero` 漏传
  `BattleCapabilityBundle`（同文件 `createNpc` 已传）⇒ 英雄
  `identity` / `configLookup` / `messageGateway` / `playerIntent` 全 null ⇒
  `RobotHeroBehaviorTreeUtils.createForHero` 的 `identity != null && config != null` 前置不满足，
  静默回退 Java 兜底树 `HeroRobotBT`（索敌 20 米内追击、出生点相距约 16000 世界单位 ⇒ 恒 Idle）；
  配置树 `HeroRobotBT-Cfg` 的「进攻」分支用不上、动作 `submitMessage` 一律 FAILURE。
  小兵 / 野怪由 `createNpc` 创建且带能力域，故只有它们有 `AiBehaviorService MoveTar`。
  `GameUnitUtils.getBehaviorAccess` 的新建 service 兜底掩盖了其它能力域缺失。
- **§3 配置加载的 C++ 原件实证**：`conf/CSBattleMgr/RobotAICfg.xml:1389-1423`——
  `un32ID=10000`「进攻」Selector、`10001`「进攻等待」Sequence
  （`10002` 条件 80007 请求移动中 + `10003` 动作 90001 等待）、
  `10004` 动作 90005 `n32Value=1`「进攻寻路」；`RobotAIPathCfg` 按 (mapId, camp) 提供路径点。
  同一 XML 按三种 aiType 各加载一次（609 条，0=Guide / 1=PvE / 2=Match，`tasks.md` 3.1）。
- **Java 落点**：`RobotAiConfigManager.tryBuildBehaviorTreeForHero(hero, aiType)`（`:213`）按
  `cfgByAiType` 构建 `BehaviorTree("HeroRobotBT-Cfg", ...)`（`:279`）；
  `RobotHeroBehaviorTreeUtils.resolveAiTypeFromBattle`（`:84-100`）经
  `BattleTypeUtils.toRobotAiType`（`:61-71`，MATCH→2）选 aiType；
  `RobotMoveByPathAction`（`:68-71`）组 `AskMovePos` 并 `session.submitMessage(...)`；
  `RobotAiSystem`（`:133`）挂树、`BattleUnitTickSystem` 每 tick 驱动。
- **修复**：`BattleUnitFactory.createHero` 传入 `battleContext`（对齐 design D4
  「由本工厂在装配期注入战斗级依赖」与 `createNpc` 写法），一行改动；
  不改行为树、不改配置加载、不改线程模型，`BattleSession` 仍只做薄转发。
- **回归 / 实证**：`BattleUnitFactoryHeroContextTest`（2 例，真红移除注入 `Failures: 2`）；
  `battleId=12345` 局 `Unit 114~118 started moving (TARGET/TARGET+PATH), speed=720`
  及英雄伤害效果、无相关 ERROR（修复前无英雄移动记录）；全量 `mvn test` 1770 例 0 失败。
- **【待确认】（规则 5）**：客户端 16387/16409 上行真机未闭环（`design.md` 剩余口径，
  需 Unity 联调日志核 `VirtualStickUI` / `LocalPlayer`）；609 条 / 197 条为既有排查日志实证；
  `n32NodeID` / `n32Value` 与 Java 节点类型 / mode 未逐项对抗验证。
  SHALL NOT 写成「客户端移动已联调通过 / 整份配置已逐节点对齐」。
- 越界发现（仅登记）：change 行文 `AskMovePos(16410)` 与 `GCToSS.proto:35` 实测 16409 不符，
  16410 是 `AskAlwaysAutoAtk`（`:36`）；不改 change 原文、不改代码。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
