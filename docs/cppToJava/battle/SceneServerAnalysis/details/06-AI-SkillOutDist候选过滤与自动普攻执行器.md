## 背景与范围

这篇文档专门沉淀 **`SkillOutDist(80022)` 的候选技能集合过滤语义，以及 `AutoAttacking(80037)` / `NormalAttack(90006)` 与 C++ 自动普攻执行器之间的关系**。

它重点解释：

- `PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist/SkillOutDist` 这条候选技能过滤链里，`80022` 到底扮演什么角色
- `CSSAI_Hero::AskStartAutoAttack()` / `CSSAI::AttackHeartBeat(...)` / `CSSAI_Hero::HeartBeat(...)` 怎样把“开始普攻”变成一个持续运行态
- 为什么 `AutoAttacking(80037)` 不能等价成 `Attacking(80009)`
- Java 这一轮怎样用 `RobotSkillMemory + HeroAutoAttackRuntime + BattleCombatAppService` 做最小语义收口

本文不展开：

- `Selector/Sequence` 组合节点语义（已在其他 AI `details` 文档沉淀）
- 普攻伤害公式与技能状态机细节（这里只关注 AI 执行器与节点语义）

---

## 结论摘要

- **`SkillOutDist(80022)` 在 C++ 里有两种模式。** `mode=1` 看普攻距离是否超距；`mode=2` 不是看 `selectedSkill`，而是对 `m_skillVec` 做“只保留超距技能”的候选集合过滤。
- **`PrepareSkill -> SkillNotCD -> SkillHasCost -> SkillInDist/SkillOutDist` 是一条连续的候选集合收缩链。** `80022(mode=2)` 的输入语义天然是“当前候选技能集合”，不是“某个单独技能”。
- **`AutoAttacking(80037)` 与 `Attacking(80009)` 在 C++ 里是两层状态。** 前者是 `m_ifAutoAttack` 是否已开启，后者是普攻技能 `ifRunning` 是否正在跑。
- **`NormalAttack(90006)` 在 C++ 里不是一次性出手动作，而是 `AskStartAutoAttack()` 的入口。** 真正的追击、进距、出手、切目标、目标死亡清理由后续 `AttackHeartBeat(...)` 与 `HeartBeat(...)` 驱动。
- **Java 这一轮已经把 `80022(mode=2)` 收口到 `RobotSkillMemory.candidateSkillIds` 过滤。** 同时保留 `mode!=1/2` 的 fallback `selectedSkill` 判距兜底，避免一下子打坏现有 fallback 树。
- **Java 这一轮已经把 `80037/90006` 收口到独立 `HeroAutoAttackRuntime + HeroAutoAttackSupport`。** `RobotAutoAttackingCondition` 不再复用 skill sync；`RobotAutoAttackAction` / `BattleCombatAppService.handleNormalAttackInBattle(...)` 会建立 runtime；`BattleUnitTickSystem.processHeroAutoAttack(...)` 会持续推进自动普攻 heartbeat；主动移动、切技能、清锁敌与单位注销都会清掉 runtime。
- **Java 已补齐 C++ `eAttackState_Pursue/UseSkill` 的最小两态执行器。** `HeroAutoAttackRuntime` 现已显式保存 `PURSUE/USE_SKILL`、追击目标点与 500ms move refresh 时间戳；超距时追击、进距后停移并回落到 `SkillManager.startCastSkill(1001, ...)` 已由专项回归验证通过。
- **Java 已补齐 `DoStandNormalAttack(...) / m_ifStandAttack` 的最小承载。** 现已新增独立 `HeroStandAttackRuntime` 承接 `m_ifStandAttack` 尾态，并把 Hero unit 微节拍收口为 `want-use-skill -> auto-attack -> stand-fallback -> move-by-path -> skill`；其中 stand fallback 仅对非 AI Hero 生效，对齐 `CSSAI_HeroRobot::DoStandNormalAttack(...)` 空覆写，且已由非 AI 起手、AI 排除、cooldown 尾窗清理三条定向回归锁定。



---

## 关键类与职责

### 1. `CSSBTreeCon_PrepareSkill`

负责构建 `CSSAI_HeroRobot::m_skillVec`：

- 物品技能
- 英雄技能（排除回城与普攻）
- 吸附技能

它的语义不是简单布尔判断，而是给后续节点准备一份“本帧可考虑的技能候选集合”。

### 2. `CSSBTreeCon_SkillNotCD` / `CSSBTreeCon_SkillHasCost`

这两个节点继续在 `m_skillVec` 上做过滤：

- `SkillNotCD(80015)`：过滤掉 CD 中技能
- `SkillHasCost(80016)`：过滤掉当前付不起消耗的技能

它们说明 C++ 的技能决策链是 **节点级集合过滤**，而不是一开始就锁定某个技能再逐步判定。

### 3. `CSSBTreeCon_SkillInDist` / `CSSBTreeCon_SkillOutDist`

两者是一对镜像节点：

- `SkillInDist(mode=2)`：只保留当前已在施法距离内的候选技能
- `SkillOutDist(mode=2)`：只保留当前仍超距的候选技能

因此 `80022(mode=2)` 的真正含义是：

> **告诉后续分支“当前还有哪些技能因为超距而不能立刻放，需要转入追击/走位动作”。**

### 4. `CSSBTreeCon_AutoAttacking`

这个节点非常薄，只看：

- `pAI->IfAutoAttacking()`

而 `IfAutoAttacking()` 对应的是 Hero AI 内部的 `m_ifAutoAttack` 运行态，不是普攻 skill 当前有没有进入 `ifRunning`。

### 5. `CSSBTreeAct_NormalAttack`

动作也非常薄，只做：

- `pAI->SetLastActionTime(...)`
- `pAI->AskStartAutoAttack()`

也就是说，`90006` 的语义重点不是“当场打一刀”，而是“**把 Hero 丢进自动普攻执行器**”。

### 6. `CSSAI_Hero` / `CSSAI`

这两层共同组成 C++ 自动普攻执行器：

- `CSSAI_Hero::AskStartAutoAttack()`：入口与起手门禁
- `CSSAI::AttackHeartBeat(...)`：追击 / 进距 / 普攻 skill 驱动
- `CSSAI_Hero::HeartBeat(...)`：在 Hero 总心跳里维护 `m_ifAutoAttack`
- `CSSAI::IfAttacking()`：读取 `m_pAttackSkill->ifRunning`

这也是 `80037` 与 `80009` 分开的根本原因。

### 7. Java `RobotSkillMemory`

Java 当前行为树黑板，用来承接：

- `candidateSkillIds`
- `selectedSkillId`

这一轮 `SkillOutDist(mode=2)` 已正式改为过滤 `candidateSkillIds`，与 `PrepareSkill/SkillNotCD/SkillHasCost/SkillInDist` 形成完整的 Java 对齐链。

### 8. Java `HeroAutoAttackRuntime`

本轮扩厚后的 Hero 级自动普攻运行态，对齐 C++ `m_ifAutoAttack + m_eAttackState + m_tLastCheckMoveTarTime` 的最小承载点：

- `playerGuid`
- `targetObjGuid`
- `startedAtMillis`
- `AttackState.PURSUE / USE_SKILL`
- `targetX / targetZ`
- `lastMoveIssueTimeMillis`
- `retarget(...) / enterPursue(...) / markMoveIssued(...) / enterUseSkill()`

它已经不再只是“是否已进入自动普攻流程”的布尔替身，而是能承接最小 `AttackHeartBeat` 两态推进与锁敌重绑。

### 9. Java `BattleCombatAppService` / `HeroAutoAttackSupport` / `BattleUnitTickSystem` / `RobotAutoAttackAction` / `RobotAutoAttackingCondition`

这几个类共同承接 Java 侧 `80037/90006`：

- `RobotAutoAttackAction`：行为树动作入口，起手时先标记 `HeroAutoAttackRuntime` 再提交 `AskAttack`
- `BattleCombatAppService.handleNormalAttackInBattle(...)`：在 battle combat 主链里确认目标合法后建立/刷新 auto attack runtime，并立刻执行一次自动普攻 heartbeat
- `HeroAutoAttackSupport.processAutoAttack(...)`：统一 battle 入口与 tick 心跳里的自动普攻推进；超距则追击、进距则停移并启动 `1001`
- `BattleUnitTickSystem.processHeroAutoAttack(...)`：把自动普攻 heartbeat 正式接入 Hero 主流水线
- `RobotAutoAttackingCondition`：读取 `HeroAutoAttackRuntime` 判定，不再复用 skill sync


---

## 核心函数与调用链

### 1. C++ `80022(mode=2)` 的候选过滤主链

`CSSBTreeCon_PrepareSkill::Travel(...)`
→ `CSSBTreeCon_SkillNotCD::Travel(...)`
→ `CSSBTreeCon_SkillHasCost::Travel(...)`
→ `CSSBTreeCon_SkillOutDist::Travel(...)`

其中 `SkillOutDist(mode=2)` 的真实逻辑是：

- 读取当前 `LockedTarget`
- 遍历 `m_skillVec`
- 对每个技能取 `fReleaseDist`
- **若目标仍超出该技能施法距离，则保留**
- **若目标已经进入该技能施法距离，则从候选集合删除**
- 最终以“过滤后集合是否非空”作为节点结果

这说明它回答的问题不是“当前选中的技能是否超距”，而是：

> **“当前还剩哪些候选技能需要靠追击才能释放？”**

### 2. C++ `90006 -> AskStartAutoAttack -> AttackHeartBeat` 主链

`CSSBTreeAct_NormalAttack::Action(...)`
→ `CSSAI_Hero::AskStartAutoAttack()`
→ `CSSAI::AttackHeartBeat(...)`
→ `CSSAI_Hero::HeartBeat(...)` 后续持续驱动

`AskStartAutoAttack()` 关键步骤：

- 若已 `m_ifAutoAttack=true`，直接返回
- 若手动移动中 / 吸附中 / 被 restrain，拒绝进入
- `CheckAttackTarget()` 校验当前 `LockedTarget`
- `StopAllSkill()` 打断其他技能链
- 清理 `m_ifMoveDir / m_ifStandAttack`
- 设置：
  - `m_ifAutoAttack = TRUE`
  - `m_eAttackState = eAttackState_Pursue`
  - `m_tLastCheckMoveTarTime = 0`
- 立即执行一次 `AttackHeartBeat(...)`

这里最重要的点是：

- **状态先建立，再进入 heartbeat**
- 所以 `90006` 的“成功”语义是“进入 auto attack 流程”，不是“本拍一定已经完成一次普攻伤害”

### 3. C++ `80037` 与 `80009` 的分层

`CSSBTreeCon_AutoAttacking::Travel(...)`
→ `pAI->IfAutoAttacking()`

`CSSBTreeCon_Attacking::Travel(...)`
→ `pAI->IfAttacking()`
→ `m_pAttackSkill != NULL && m_pAttackSkill->ifRunning`

因此：

- `80037`：**自动普攻流程态**
- `80009`：**普攻 skill 正在运行态**

在 C++ 里两者通常相关，但绝不等价：

- 刚 `AskStartAutoAttack()` 完成时，`m_ifAutoAttack` 已经是 true，`ifRunning` 可能还没进入
- 两次普攻出手的间隙里，`m_ifAutoAttack` 仍为 true，但 `ifRunning` 可能已经结束
- 切技能时会先打断 `m_ifAutoAttack`，因此二者清理时机也不同

### 4. Java 本轮对齐主链

`RobotAutoAttackAction.tick(...)`
→ `session.setAutoAttack(...)`
→ `session.submitMessage(AskAttack)`
→ `VirtualThreadBattleMessageProcessor.handlePlayerAttack(...)`
→ `BattleCombatAppService.handleNormalAttackInBattle(...)`
→ `session.setLockedTarget(...) + session.setAutoAttack(...)`
→ `HeroAutoAttackSupport.processAutoAttack(...)`

随后在 Hero 心跳里：

`BattleUnitTickSystem.processHeroAutoAttack(...)`
→ `HeroAutoAttackSupport.processAutoAttack(...)`
→ `resolveCurrentTarget(...)`
→ 超距：`runtime.enterPursue(...) + moveToPosition(...)`
→ 进距：`runtime.enterUseSkill() + stopMove(false) + SkillManager.startCastSkill(1001, ...)`

同时：

`RobotAutoAttackingCondition.tick(...)`
→ `session.getAutoAttack(...)`
→ 校验锁定目标 / 敌我关系 / 目标存活 / Hero 可操作性
→ 成功或清理失效 runtime

再配合：

- `BattleMovementAppService.moveByDirection/moveTo(...)`：主动移动时清理 auto attack runtime
- `BattleCombatAppService.handleSkillAttackInBattle(...)`：技能链一旦进入有效执行/追击主链，就清理 auto attack runtime
- `BattleCombatAppService.lockTarget(...)`：清锁定目标时清理 auto attack runtime；切换到新锁敌时重绑已有 runtime 并回到 `PURSUE`
- `BattleSession.unregisterUnit(...)`：Hero 离场/注销时同步清理 auto attack runtime


---

## 算法语义 / 技术细节

### 1. `80022(mode=2)` 的输入必须是“候选集合”

如果把它写成“按 `selectedSkillId` 判超距”，会丢掉两层关键信息：

- 这条节点在 C++ 里本来就是集合过滤的一环
- 同一拍内可能还保留多个“超距但可追”的技能

因此 Java 这轮把它改成：

- 读取 `RobotSkillMemory.candidateSkillIds`
- 删除已经进入施法距离的技能
- 保留仍超距的技能
- 用过滤后集合首项刷新 `selectedSkillId`

这样 `SkillInDist(mode=2)` 与 `SkillOutDist(mode=2)` 才真正形成互补。

### 2. `80037` 不能继续复用 skill sync

之前 Java 近似为：

- `unit.isInSkillSyncState() && skillId == 1001`

这个近似的问题是：

- 它描述的是“当前普攻 skill 正在 USING”
- 描述不了“已进入自动普攻流程，但此刻只是追击中/出手间隙”

所以会把 `80037` 错判成 `80009`。

本轮改成 `HeroAutoAttackRuntime` 后，Java 至少把这两个概念拆开了：

- `Attacking(80009)` 仍看 normal attack skill sync
- `AutoAttacking(80037)` 改看独立 runtime

### 3. `90006` 起手要先标状态，再进消息链

C++ `AskStartAutoAttack()` 的重要语义是：

- 先设置 `m_ifAutoAttack=true`
- 再执行 `AttackHeartBeat(...)`

因此 Java `RobotAutoAttackAction` 这轮也先：

- `session.setAutoAttack(...)`
- 再 `submit AskAttack`

它不是为了伪造成功，而是为了保持同样的“**进入流程态**”语义。

### 4. 当前 Java 已有“最小两态执行器”，但仍不是完整 C++ 自动普攻执行器

C++ 完整执行器里包含：

- `eAttackState_Pursue / eAttackState_UseSkill`
- `AttackHeartBeat(...)` 的 500ms 目标位置刷新
- `CheckAttackTarget()` 在锁敌切换时的 target 重绑定
- `DoStandNormalAttack(...)` 与 `m_ifStandAttack`

Java 本轮已经补上前三项的最小闭环：

- `HeroAutoAttackRuntime.AttackState.PURSUE / USE_SKILL`
- `HeroAutoAttackSupport.AUTO_ATTACK_MOVE_REFRESH_MS = 500` 的追击刷新节流
- `resolveCurrentTarget(...) + runtime.retarget(...)` 的锁敌重绑

但仍保留的工程化差异主要是：

- 还没有显式搬出 `DoStandNormalAttack(...) / m_ifStandAttack` 的空闲兜底站立普攻层
- 仍然复用 Java 既有 `SkillManager.startCastSkill(...)` 与 battle phase，而不是逐字复制 C++ Hero AI 类层次

因此更准确的定性应改为：

> **`AttackHeartBeat` 的最小追击/进距闭环已补齐，但站立普攻兜底与更细的 Hero 心跳微节拍仍保留工程化差异。**


---

## 为什么这样设计

### 1. 候选技能过滤链能把“该不该追”与“追哪类技能”拆开

`PrepareSkill -> NotCD -> HasCost -> InDist/OutDist` 的设计，让 C++ 机器人树可以：

- 先拿到“本拍可考虑的技能集合”
- 再根据距离把“能直接放的技能”与“必须追击才能放的技能”分流

这样行为树不需要在每个节点里自己重做一套技能选择逻辑。

### 2. 自动普攻流程态与 skill running 态分离，能稳定承接“追击中 / 间隙中 / 切目标”

若只看 `m_pAttackSkill->ifRunning`，就很难表达：

- 已经进入自动普攻，但当前只是追目标
- 刚出完一刀，下一刀还没开始
- 锁定目标刚切换，需要下个 heartbeat 重绑目标

所以 C++ 才把 `m_ifAutoAttack` 独立出来。

### 3. `90006` 做“起状态”，执行器做“跑过程”，能让行为树保持薄而稳定

行为树动作只负责“决定我要开始普攻”，后续：

- 追击
- 进距
- 出手
- 清理
- 切目标

都交给 Hero 执行器。

这让 BT 节点可以保持非常薄，也让玩家输入和机器人行为更容易共用同一套 Hero AI 主链。

---

## 优点 / 局限 / 坑点

### 优点

- **C++ 语义非常清晰**：`80022(mode=2)` 明确是集合过滤，`80037/80009` 明确是两层状态。
- **Java 这轮收口面仍然小，但收益继续放大**：不仅保住黑板过滤与 runtime 托管，还把 `PURSUE -> USE_SKILL` 最小执行器、500ms 追击刷新和锁敌重绑补到了 `BattleCombatAppService + HeroAutoAttackSupport + BattleUnitTickSystem`。
- **测试可验证性更强**：现在已经能用定向回归把“battle 入口起手 / tick 追击进距 / 锁敌重绑”一起钉住。

### 局限

- **Java 当前仍没有完整 `DoStandNormalAttack(...) / m_ifStandAttack` 层。** 站立普攻兜底与空闲 Hero 行为仍未逐字对齐 C++。
- **Java 仍然是工程化收口，而非类层次平移。** `HeroAutoAttackRuntime` 已能表达最小执行器，但没有把 C++ Hero AI 的所有局部字段、返回码与 phase 细枝末节全部照搬。

### 迁移时最容易踩的坑

- 把 `80022(mode=2)` 继续当成 `selectedSkillId` 判距节点，漏掉候选集合过滤语义
- 把 `80037` 和 `80009` 继续实现成同一件事
- 忘记 `AskStartAutoAttack()` 在 C++ 里仍要求先有合法 `LockedTarget`，从而把“无锁敌直接进入追击”误写成 battle 入口默认行为
- 把 `90006` 又退回成“一次普通攻击消息”或 direct-damage shortcut，丢掉 runtime + tick + skill state machine 的统一结构
- 忘记在技能输入、主动移动、清锁敌或单位注销时打断 auto attack runtime，导致旧状态残留
- 因为这轮测试全过，就误判 Java 已经完整复制了 `AttackHeartBeat`；实际上当前只补齐了最小追击/进距闭环，站立普攻层仍待继续验收


---

## Java 迁移提示

1. **必须保住的语义**
   - `80022(mode=2)` 过滤 `candidateSkillIds`
   - `80037` 独立于 `80009`
   - `90006` 起手的是 auto attack runtime，不是一次性伤害动作

2. **允许保留的工程化差异**
   - Java 可以继续把 auto attack runtime 托管在 `BattlePlayerRuntimeService`，不必把所有状态都塞回 Hero 对象
   - Java 可以先保留 fallback `mode=0` 的 `selectedSkill` 判距兜底，等后续真的补全配置树/执行器后再进一步收窄

3. **下一轮最值得继续验收的点**
   - `AttackHeartBeat(...)` 与 `DoStandNormalAttack(...)` 在技能切换、死亡、控制态切换时的更细取消矩阵边界
   - effect/passive/视野补发等跨 phase 链路，是否仍会受到 Hero 微节拍调整的单拍顺序噪声影响
   - Java `BattlePlayerRuntimeService/BattleSession` facade 与 C++ `CSSAI_Hero` 局部字段/返回码之间的工程化差异，是否还需要继续收口



---

## 源码定位

### C++

- `SceneServer/SSBattleMgr/SSBTreeCon_PrepareSkill.cpp`
- `SceneServer/SSBattleMgr/SSBTreeCon_SkillNotCD.cpp`
- `SceneServer/SSBattleMgr/SSBTreeCon_SkillHasCost.cpp`
- `SceneServer/SSBattleMgr/SSBTreeCon_SkillInDist.cpp`
- `SceneServer/SSBattleMgr/SSBTreeCon_SkillOutDist.cpp`
- `SceneServer/SSBattleMgr/SSBTreeCon_AutoAttacking.cpp`
- `SceneServer/SSBattleMgr/SSBTreeAct_NormalAttack.cpp`
- `SceneServer/SSBattleMgr/SSAI.cpp`
- `SceneServer/SSBattleMgr/SSAI_Hero.cpp`
- `SceneServer/SSBattleMgr/SSAI_HeroRobot.cpp`

### Java

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotSkillMemory.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotSkillOutDistCondition.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotAutoAttackingCondition.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotAutoAttackAction.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroAutoAttackRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroStandAttackRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattlePlayerRuntimeService.java`

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleCombatAppService.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/HeroAutoAttackSupport.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystem.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/move/BattleMovementAppService.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotHighFreqNodesSemanticTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotSkillSelectionTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattlePlayerRuntimeServiceTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleCombatAppServiceTargetingTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystemTickTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/move/BattleMovementAppServiceTest.java`


---

## 11. 2026-10-28 补充：普攻 skillId 不是全局常量，而是"单位配置表里 bIfNomalAttack 的那一条"

> commit `a624023d`。本节补充的是"普攻到底是哪个技能"这个前置语义，不改动 §1~§10 已有结论。

### 11.1 C++ 事实

- 普攻技能在装载单位配置表时确定，**不是全局常量**：
  - `CSSNPC::LoadNPCCfg`（`SSNPC.cpp:73`）遍历 `m_cpsNPCCfg->aun32SkillList[]`，
    `if (cpsCfg->bIfNomalAttack) m_pNormalAttackSkill = m_aspSkillArr[i];`（`SSNPC.cpp:94`）。
  - 英雄同理，在技能表装载循环里 `if (cpsCfg->bIfNomalAttack)`（`SSHero.cpp:856`）。
- 下游大量逻辑靠 `bIfNomalAttack` 分叉，而不是靠"skillId == 某个常量"：
  - `SSSkill.cpp:23`：沉默（Silence）只拦非普攻；`:28`：缴械（Disarm）只拦普攻。
  - `SSBTreeCon_PrepareSkill.cpp:21`：行为树准备技能时显式排除普攻（`FALSE == bIfNomalAttack`）。
  - `SSGameUnit::IfInReleaseSkillRange`（`SSGameUnit.cpp:1208`）：**普攻用 `eEffectCAte_AttackDist`
    （单位 FP）判定射程，非普攻才用 `pCfg->fReleaseDist`**（`:1216-1220`）。
- 实测：CS 下发的 `SkillCfg_manager.xml` 共 268 条技能里**没有 skillId=1001**；
  英雄 10021 的普攻是 `1101101`。

### 11.2 Java 侧的错误与修复

- 错误：战斗主链路把普攻当成固定 `skillId=1001`（`HeroAutoAttackSupport.NORMAL_ATTACK_SKILL_ID`），
  `ensureSkill(1001)` 恒返回 null；日志实证 198 条
  `[BATTLE_SKILL] request not allowed ... skillId=1001 remainCdMs=-1 needMp=-1`。
- 修复落点：
  - `HeroAutoAttackSupport#resolveNormalAttackSkillId(session, unit)`：英雄走
    `UnitConfigManager.getHeroSkillList(heroTypeId)`、NPC 走 `getConfig(unit).npcSkillList`，
    再按 `SkillConfig.isNormalAttack()` 挑选。
  - `SkillConfig` 新增 `normalAttack` 字段（对齐 C++ `bIfNomalAttack`）；
    **不用 `skillType` 判定**——C++ `ESkillType` 的 1 是 `ESkillType_Plus`，会和普攻撞车。
  - 16406/16394 改为 `skillId=0` 走普攻入口（`VirtualThreadBattleMessageProcessor`、
    `BattleUnitTickSystem` 同步调整）。
- 回归：`HeroAutoAttackSupportTest`（普攻 ID 解析 + "1001 不是普攻"的反例）、
  `VirtualThreadBattleMessageProcessorRoutingTest` 补 16406 路由用例。

### 11.3 C++ 的「自动找目标」其实在行为树条件节点里（`CSSBTreeCon_HasTarget`）

上一节说「C++ 没有自动索敌分支」，指的是 `CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）内部没有。
但 C++ **确实有自动索敌**，位置在机器人行为树：

```cpp
// SSBTreeCon_HasTarget.cpp
pHero->GetCurBattle()->FindAroundGU(pHero->GetCurPos(), (FLOAT)m_parameters[0]*100, vecAreaObj);  // 半径 = 配置参数 x 100
// m_parameters[1]：1=建筑 / 2=英雄 / 3=小兵 / 4=野怪，按类型过滤敌方
float dist = pHero->GetCurPos().GetWatchDistSqr(pGU->GetCurPos());
distMap[dist] = pGU;
...
if(distMap.size() > 0){ pHero->SetLockedTargetGUID(distMap.begin()->second->GetObjGUID()); return TRUE; }
```

同类节点还有 `SSBTreeCon_HasEnemyHero.cpp:17`、`SSBTreeCon_HasSelfAltar.cpp:21`、`SSBTreeCon_FriendHeroHurted.cpp:23`，
都是「找到就 `SetLockedTargetGUID`」。也就是说：

- **C++ 的自动索敌只服务 `CSSAI_HeroRobot`（机器人 / AI 英雄）**；真人的目标来自客户端点击（`AskStartAutoAttack` 入口 `SSAI_Hero.cpp:135`）。
- **索敌半径是行为树配置参数 x 100，不是任何硬编码常量**——所以 `DEFAULT_MAX_ACQUIRE_RANGE = 60.0` 既不是 C++ 常量也不是配置值，是 Java 自造。
- 排序用 `GetWatchDistSqr` 取最近，与类型过滤参数共同决定候选集。

### 11.4 迁移提示

- 任何"用固定 skillId 表示普攻/回城"的写法都要改成**按配置标记解析**；
  回城同理（C++ 有 `c_transHomeSkillID` 常量，但技能本身仍在配置表里）。
- 普攻射程走单位 FP 的 `AttackDist`，不要复用技能的 `fReleaseDist`。
  这一点与【待确认】里的索敌范围问题直接相关（见下）。

---

## 【待确认】（2026-10-28 新增）

1. **技能起手但无效果尚未实证**：已加 `[SKILL_EFFECT]` 日志，等下次联调确认。
2. **机器人自造节点 `RobotAcquireTargetAction` 已裁决保留，扫描半径 60.0 → 2000.0（commit `88037038`）**——本节保留排序语义差等遗留【待确认】：
   - 已定稿部分（commit `80c65b7b`）：**普攻/技能侧的自动索敌兜底已删除**——`TargetSelectionService` 里
     的 `DEFAULT_MAX_ACQUIRE_RANGE = 60.0` 与常量一并移除，普攻第一道门改为「无锁定目标即不打」。
     依据：`CSSAI_Hero::CheckAttackTarget()`（`SSAI_Hero.cpp:487-498`）要求 `GetLockedTargetGUID() >= 1`
     且单位存在，否则 `eEC_NotEnemy`；`DoStandNormalAttack`（`SSAI_Hero.cpp:649`，`:651` 判 `> 0`）同理；
     技能侧 `SSSkill.cpp:80` 取 `GetLockedTargetGUID()`，`NULL` 即失败。失败可观测：新增
     `[BATTLE_TARGET] no attack target`，reason 分 no-locked-target / locked-target-missing /
     locked-target-dead / locked-target-not-enemy。
   - **已定稿（commit `88037038`）**：机器人专用入口 `TargetSelectionService#findNearestEnemyByHate` 与自造节点
     `RobotAcquireTargetAction`（C++ 无对应 action）**保留不删**——裁决理由是无联调证据前不改变机器人行为；
     只把扫描半径由 `ACQUIRE_SCAN_RANGE = 60.0`（世界单位 = 0.6 米）**对齐为 2000.0**（20 米），
     依据 C++ `RobotAICfg.xml` 80025 的 `parameters[0]=20` × 100。
     注：`findNearestEnemyByHate` 内 `maxRange * maxRange` 直接比世界坐标平方距离（无 ×100），
     所以该常量的单位是**世界单位**而非米。
   - 遗留【待确认】：**排序语义差**——Java 是「仇恨优先、同仇恨按距离」，C++ `SSBTreeCon_HasTarget`
     是纯最近优先（`distMap.begin()` + `GetWatchDistSqr`）。改半径不等于语义对齐。
   - **已修正（不再待定，commit `1c3db908`）**：兜底行为树的索敌半径硬编码 `DEFAULT_SCAN_RADIUS_FACTOR`
     由 **1（=1 米）改为 20（=20 米）**（`RobotHeroBehaviorTreeFactory.java:20`，用于 `:97/:124/:135/:161/:169`
     五处 `RobotHasTargetCondition` / `RobotNoEnemyCondition`）。C++ 真值：`conf/CSBattleMgr/RobotAICfg.xml`
     中 `n32FunctionID=80025`（`CSSBTreeCon_HasTarget`）的 8 处 `n32Value` **全部为 `20,<类型>`**（如 `:6022`
     `20,2`、`PostScript` 写作「半径(?)米内有敌方英雄」），`FindAroundGU` 里 `*100` → 2000 世界单位 = 20 米。
     ⇒ **配置树（主路径）本来就是 20 米，与 C++ 一致；只有兜底树是 1 米**，差 20 倍，属兜底路径缺陷，现已修正。
     注意别写成「机器人索敌失效」——只有配置树不可用（AI 玩家但无可用 `RobotAICfg` 树）时才会走兜底树。
     **已裁决（2026-10-28）**：**保留兜底树**、采用「改 20」方案（commit `1c3db908`）；不去树的理由是配置树不可用时仍需一条可用路径。
   - **已分离的两件事**（不要混改）：普攻**射程**判定用单位 FP 的 `eEffectCAte_AttackDist`
     （`SSGameUnit.cpp:1216-1220`），本次改动未触碰任何距离判定。
   - 完整定稿口径（含 AUTO 释放档例外、四档释放方式对照、Java 落点）见
     `05-技能系统-目标解析与释放方式(AUTO与锁定目标).md`；本条只保留机器人侧的开放项。
3. **小兵是否会真的开始普攻没有测试证据**：现有用例只 tick 一只小兵、敌方远在 6000+ 外，
   未覆盖小兵进入攻击距离后的普攻链路（与 probe-skill-effect 的普攻修复重叠）。

---

## 一句话记忆法

> **`80022(mode=2)` 负责把“还得追才能放的技能”留在候选集合里，`80037` 负责回答“我是不是已经进入自动普攻流程”，而 `90006` 只是把 Hero 扔进这个流程，不负责当场把整套追击/出手都做完。**

---

## 12. 2026-11-03 补充：自动普攻 / 站立普攻的归属回迁（change `align-cpp-hero-intent-state-ownership`）

> 本节只增不改。上文 §8「`HeroAutoAttackRuntime`」、§9 的 runtime 托管口径，以及「Java 迁移提示」第 2 条里
> 「Java 可以继续把 auto attack runtime 托管在 `BattlePlayerRuntimeService`」这一判断，**已被本轮推翻**；
> 新的权威落点是 `ai/HeroAiController.java`。完整论证见同目录
> `06-AI-CSSAI_Hero与CSSAI_HeroRobot的Java落点.md`。

### 12.1 C++ 真身与死代码判定（本轮的关键裁决）

- **自动普攻真身在 `CSSAI_Hero`，不在 `CSSHero`。**
  `CSSAI_Hero::m_ifAutoAttack`（`SSAI_Hero.h:32`）实测有 14 处使用（`SSAI_Hero.cpp:78/117/162/198/268/290/306/371/700/732/741/849` 等）；
  配套 `m_eAttackState`（基类 `SSAI.h:41`）、`m_tLastCheckMoveTarTime`（`SSAI.h:45`）。
- **`CSSHero::m_bAutoAttack` 是死代码，不得作为「挂在 Hero 上」的依据。**
  全库（排除 `CommonCPlus/` 与 `ThirdFunc/`）`grep -rn -E "GetAutoAttack|SetAutoAttack|m_bAutoAttack"` 共 6 处命中：
  `SSHero.cpp:33`（构造初始化）、`SSHero.h:245`（声明）、`SSHero.h:460/462`（`GetAutoAttack`）、`SSHero.h:496/498`（`SetAutoAttack`），
  **零读写调用点**。按 A6 不得照抄。
- **站立普攻真身同为 `CSSAI_Hero::m_ifStandAttack`**（`SSAI_Hero.h:43`，`SSAI_Hero.cpp` 内 16 处使用，
  尾窗清理条件为 `tUTCMilsec + 100 > m_pAttackSkill->tCooldownMilsec`，见 `SSAI_Hero.cpp:822` / `:831`）。

### 12.2 新的落点（本轮之后）

| 状态 | C++ 归属（实测行号） | Java 新落点 |
|---|---|---|
| 自动普攻 | `CSSAI_Hero::m_ifAutoAttack`（`SSAI_Hero.h:32`）+ `m_eAttackState`（`SSAI.h:41`）+ `m_tLastCheckMoveTarTime`（`SSAI.h:45`） | `ai/HeroAiController.java` 扁平字段：`autoAttacking` / `attackState`（`PURSUE|USE_SKILL`）/ `autoAttackTargetObjGuid` / `autoAttackStartedAtMillis` / `autoAttackTargetX|Z` / `autoAttackMoveIssueMillis`；方法 `startAutoAttack` / `retargetAutoAttack` / `enterPursue` / `markAutoAttackMoveIssued` / `enterUseSkill` / `stopAutoAttack` |
| 站立普攻尾窗 | `CSSAI_Hero::m_ifStandAttack`（`SSAI_Hero.h:43`） | `ai/HeroAiController.java` 扁平字段：`standAttacking` / `standAttackStartedAtMillis`；方法 `enterStandAttack` / `stopStandAttack` |

`battle/world/HeroAutoAttackRuntime.java` 与 `battle/world/HeroStandAttackRuntime.java` 已删除，字段并入 `HeroAiController` 本体；
`BattlePlayerRuntimeService` 的 `heroAutoAttackRuntimes` / `heroStandAttackRuntimes` 两个 Map 一并删除，
该类现在只托管 `PlayerRegistry` 与 `heroRuntimes`（出生点 / 位置快照）。

新增 `HeroAiController` 而不是复用既有 `AIController` 的两条证据：
`AIController` 只在 `BattleWorldLifecycleService.java:90` 的 `if (unit.isNPC() && unit.getAiController() == null)` 分支创建（英雄拿不到），
且全库 `main` 下没有任何 `extends AIController`——即 Java 缺 `CSSAI_Hero` 这一层，补上它是补层级而非自造结构。

### 12.3 主链上的具体变化

- `HeroAutoAttackSupport#processAutoAttack(...)`：去掉多余的 `playerGuid` 参数，改为经 `unit.getHeroAi()` 读写自动普攻态。
- `BattleUnitTickSystem#processHeroAutoAttack(...)` / `processHeroStandNormalAttack(...)`：同样改经英雄 AI 组件，
  微节拍顺序保持 `want-use-skill -> auto-attack -> stand-fallback -> move-by-path -> skill` 不变。
- `BattleSession` 六个入口（`setAutoAttack` / `isAutoAttacking` / `clearAutoAttack` / `setStandAttack` / `isStandAttacking` / `clearStandAttack`）
  **保留门禁**，形态为「`gateHelper.guardVoid(...)` + `resolveHeroAi(playerId)` + 单行委托」——按 A1，门禁属 `BattleSession` 线程边界职责，不下沉。
- 机器人行为树节点（`RobotAutoAttackingCondition` / `RobotAutoAttackAction` 等）改为经单位 AI 组件读写。

### 12.4 保留下来的差异（不要误判为已对齐）

- **站立普攻尾窗的判定基准不同**：C++ 比普攻技能 CD（`SSAI_Hero.cpp:822/831`），Java 用 `standAttackStartedAtMillis` 记时间再比窗口长度。
  普攻技能被刷新或换普攻技能时二者可能不等价，无联调证据，属未收敛差异。
- **目标表达不同**：C++ 由技能对象与目标单位指针承载「打谁」，Java 用 `autoAttackTargetObjGuid` + 坐标字段，属必要工程化差异。
- **`BattleSession` 表面方法数未下降**：本轮只搬状态，入口签名未合并。
- tasks `2.3b`：`BattleMovementAppService` 的 clear 类调用点仍走 session。

---

