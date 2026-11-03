## 背景与范围

这篇文档专门解释 **`CSSAI_Hero` 的“锁定目标 + 持续追击施法”链**，也就是：

- 玩家或机器人发起 `AskUseSkill(...)` 后，若暂时不在施法距离内，C++ Hero AI 为什么不会直接失败
- `LockedTargetGUID`、`m_pWantUseSkill`、`m_pNowSkill`、`m_ifAutoAttack` 在心跳里是怎样协作的
- Java 这轮怎样把该语义补到 `BattleCombatAppService/BattleUnitTickSystem/BattleSession` 上，并尽量收窄 battle 内额外跨拍延迟

它重点覆盖：

- `CSSAI_Hero::AskUseSkill(...)`、`WantUseSkillHeartBeat(...)`、`UseSkillHeartBeat(...)` 的主链
- `CheckAttackTarget()` 与 `LockedTargetGUID` 对 Hero 自动攻击/技能追击的驱动关系
- Java 当前 `HeroSkillChaseRuntime`、battle 内 `submitMessage/submitCommand` 直执行、以及专项回归的承载点

本文不展开：

- 机器人行为树 `Selector/Sequence` 的组合节点语义（已在其他 `details` 文档单独沉淀）
- 技能状态机 `PREPARING/RELEASING/USING` 与效果系统细节（这里只关注 Hero 追击施法链与节拍）

---

## 结论摘要

- **C++ 的 `AskUseSkill(...)` 不是“一次判定立即成功/失败”，而是“若距离不足则进入 want-use-skill 追击态，并在后续心跳里持续重试”。**
- **Hero 自动攻击/主动施法都围绕 `LockedTargetGUID` 运转。** 对 Hero 来说，锁定目标不是普通参考信息，而是攻击链与追击链的核心锚点。
- **`WantUseSkillHeartBeat(...)` 的本质是一个轻量运行态。** 它持有待释放技能、目标对象与最近一次追击位置快照，并以 500ms 为节奏刷新追击目标点。
- **C++ 机器人并不是“异步投递一个技能消息后等下一帧 inbox 再消费”，而是在行为树选出动作后直接继续复用 `CSSAI_Hero` 的 Ask 链与 Hero 心跳。**
- **Java 这轮已经补上 Hero 级 `want-use-skill` 运行态，并把“超距追击 -> 进距自动起手”主链接到了 `BattleCombatAppService + BattleUnitTickSystem`。**
- **Java battle 内部的额外跨拍损耗也做了首轮收口：当代码已经在 battle 线程中时，`BattleSession.submitMessage(...)` / `submitCommand(...)` 会直接处理，而不是再入队到下一帧。**
- **截至 2026-04-02，本轮专项回归已通过：`BattleActorRuntimeTest`、`HeroWantUseSkillChaseTest`、`BattlePlayerRuntimeServiceTest`、`RobotSkillSelectionTest` 全绿。**
- **仍未完全等价的点主要是 battle phase 顺序本身仍与 C++ 不同。** Java 目前仍是 `unit -> passive -> effect -> spawn -> sight -> robot`，所以更细的节拍差异仍需继续验收，但 Hero want-use-skill 主链与 battle 内二次入队额外延迟这两个关键缺口已首轮补齐。

---

## 关键类与职责

### 1. `CSSAI_Hero`

Hero AI 的职责不是“自动寻敌”这么简单，而是 **玩家输入代理 + 自动攻击协调器 + 持续追击施法执行器**。

它负责：

- 响应 `AskUseSkill/AskAttack/AskLockTar/AskMoveDir/AskMoveTar/AskStopMove` 等 Hero 行为入口
- 维护 Hero 当前施法态：
  - `m_pWantUseSkill`
  - `m_pNowSkill`
  - `m_nextSkill`
- 在 `HeartBeat(...)` 中决定当前应该跑：
  - 吸附
  - 持续追击施法
  - 当前技能心跳
  - 自动攻击
  - 站立普攻

### 2. `CSSHero` / `CSSBattle`

`CSSHero` 持有 `LockedTargetGUID`，并把玩家输入进一步转交给 `CSSAI_Hero`。`CSSBattle` 则是 Hero 输入的统一入口与线程容器。

它们承担：

- `CSSBattleMgr_GCMsg.cpp` 把客户端 `AskUseSkill/AskLockTarget` 路由到 `CSSBattle::AskUseSkill/AskLockTar`
- `CSSBattle` 再把请求转给当前 Hero
- `CSSHero::LookForEnemy()` 与 `CSSAI_Hero::CheckAttackTarget()` 围绕 `LockedTargetGUID` 维持目标一致性

### 3. `HeroSkillChaseRuntime`

这是 Java 本轮新增的 Hero 级持续追击施法运行态，对应 C++ `m_pWantUseSkill` 的最小等价承载点。

它保存：

- `playerGuid`
- `skillId`
- `targetObjGuid`
- `targetX/targetZ`
- `lastMoveIssueTimeMillis`

它不直接执行技能，而是把 **“当前还想放哪个技能、正在追谁、上次朝哪里追、多久没刷新了”** 这几个关键状态显式托管出来，供 `BattleCombatAppService` 和 `BattleUnitTickSystem` 共用。

### 4. `BattlePlayerRuntimeService`

Java Hero/玩家运行态的统一托管点。

本轮新增职责：

- `heroSkillChaseRuntimes`
- `setWantUseSkill(...)`
- `getWantUseSkill(...)`
- `refreshWantUseSkillMoveTarget(...)`
- `clearWantUseSkill(...)`

它相当于把 C++ 原本散在 Hero AI 对象内部的 chase state，迁移成了 Java 可复用的运行态服务。

### 5. `BattleCombatAppService`

Java Hero 技能输入在 battle 内的主入口。

本轮它负责：

- 解析当前攻击目标
- 把 `LockedTargetGUID` 写回 session runtime
- 当技能当前可释放时直接 `startCastSkill(...)`
- 当技能当前因距离不足不可释放时，改成：
  - `setWantUseSkill(...)`
  - `moveToPosition(...)`

也就是说，它承担了 C++ `AskUseSkill(...)` 里“距离不足先进入 want-use-skill 追击态”的那一段前半链路。

### 6. `BattleUnitTickSystem`

Java 单位主流水线系统，本轮承担 `WantUseSkillHeartBeat(...)` 的最小等价心跳。

它负责：

- 每帧扫描 Hero 是否存在 `HeroSkillChaseRuntime`
- 检查目标是否仍有效
- 检查技能当前是否已经进入施法距离
- 若已进距：
  - 停止追击移动
  - `startCastSkill(...)`
  - `clearWantUseSkill(...)`
- 若仍超距：
  - 以 500ms 节奏刷新追击目标点

### 7. `BattleSession` / `BattleActorRuntime`

这两个类共同决定 Java battle 内的节拍和 inbox 处理方式。

- `BattleActorRuntime` 仍保持 battle actor 的基础模型：
  - 50ms fixed tick
  - `command -> message -> tick` drain
- `BattleSession` 这轮补了一个关键收口：
  - 若调用方已经在 battle 线程，`submitMessage(...)` 直接 `processBattleMessage(...)`
  - 若调用方已经在 battle 线程，`submitCommand(...)` 直接执行命令

这一步的意义不是改变 battle actor 模型，而是 **减少 battle 内部再次入队导致的额外跨拍延迟**。

---

## 核心函数与调用链

### 1. C++ Hero 主动施法主链

`CSSBattleMgr::OnMsgFromGC_AskUseSkill(...)`
→ `CSSBattle::AskUseSkill(...)`
→ `CSSHero::AskUseSkill(...)`
→ `CSSAI_Hero::AskUseSkill(skillId)`
→ `IfSkillUsableWithNowTarget()`
→ `TryUseSkillWithAnyType(...)` 或 `m_pWantUseSkill + MoveToTar(...)`

说明：

- `AskUseSkill(...)` 先做不可操作、沉默、吸附、技能存在性、技能 CD/消耗等基础校验。
- 若当前正在前摇/施法，会把新技能记入 `m_nextSkill`，等待当前技能结束后再尝试。
- 若距离不足，C++ 并不会把这次操作直接判死，而是：
  - 关闭自动攻击
  - 关闭手动移动
  - 清理站立攻击态
  - 记住 `m_pWantUseSkill`
  - 用目标当前位置初始化 `m_pcMoveTarPos`
  - 立即 `MoveToTar(...)`

所以用户/机器人“按下一次技能键”之后，服务端实际进入的是一个 **追到能放为止** 的持续过程。

### 2. C++ want-use-skill 心跳链

`CSSAI_Hero::HeartBeat(...)`
→ `m_pWantUseSkill != NULL`
→ `WantUseSkillHeartBeat(tUTCMilsec, tTickSpan)`
→ `IfSkillUsableWithNowTarget()`
→ `TryUseSkillWithAnyType(...)` 或 `MoveToTar(...)`

这条链的核心语义是：

- 如果被沉默：`StopWantUseSkill(TRUE)`
- 如果已经进入施法距离：
  - `AskStopMoveObjectTar(...)`
  - `TryUseSkillWithAnyType(...)`
  - `StopWantUseSkill()`
- 如果目标丢失或死亡：
  - `StopWantUseSkill(TRUE)`
- 如果目标还活着但位置变了，且距离上次追击刷新已超过 500ms：
  - 刷新 `m_pcMoveTarPos`
  - 再次 `MoveToTar(...)`

### 3. C++ Hero 心跳优先级链

`CSSAI_Hero::HeartBeat(...)`
→ `AbsorbHeartBeat(...)`
→ `WantUseSkillHeartBeat(...)`
→ `UseSkillHeartBeat(...)`
→ `AttackHeartBeat(...)`
→ `DoStandNormalAttack(...)`

这条优先级非常关键，因为它说明：

- want-use-skill 不是“附属逻辑”，而是比自动攻击更高优先级的独立运行态
- 自动攻击只有在当前没有吸附、没有 want-use-skill、没有 now-skill 时才会运行
- 因此如果 Java 只做离散动作 `锁敌 -> 追击 -> 施法`，而不做持久状态，就会天然比 C++ 更容易出现节拍断层

### 4. Java Hero 输入对齐链

`RobotUseSkillAction.execute(...)` / 玩家消息入口
→ `BattleSession.submitMessage(...)`
→ `processBattleMessage(...)`（battle 线程内直接执行）
→ `VirtualThreadBattleMessageProcessor/Handler`
→ `BattleCombatAppService.attack(...)`
→ `handleAttackInBattle(...)`
→ `tryStartCastSkillOrQueueChase(...)`

说明：

- Java 原始链路里，机器人动作通常会 `submitMessage(...)` 回到 battle inbox；如果 battle 线程内部还继续二次入队，就会额外损失一拍甚至两拍。
- 本轮补的 `BattleSession.submitMessage(...)` battle 线程内直执行，解决的是 battle 内部额外跨拍，不是要绕过 battle actor 模型本身。
- 在 `BattleCombatAppService` 里：
  - 若技能当前可释放：直接 `startCastSkill(...)`
  - 若技能当前超距：`setWantUseSkill(...) + moveToPosition(...)`

### 5. Java want-use-skill 心跳对齐链

`BattleLifecycleCoordinator.processActorTick(...)`
→ `BattleUnitTickSystem.tick(...)`
→ `processHeroWantUseSkill(unit, nowMillis)`
→ `HeroSkillChaseSupport.canStartSkillNow(...)`
→ `startCastSkill(...)` 或 `refreshWantUseSkillMoveTarget(...)`

这条链是 Java 对齐 C++ `WantUseSkillHeartBeat(...)` 的核心落点：

- 先取 Hero 对应玩家的 `HeroSkillChaseRuntime`
- 再确认：
  - player/hero 仍有效
  - skillManager 仍有效
  - 当前没有其他 running skill 冲突
  - target 仍存在、未死亡、未复活中
- 若已进入施法距离：
  - 视情况先停移动
  - 直接 `startCastSkill(...)`
  - 清掉 want-use-skill
- 若还未进入施法距离：
  - 以 500ms 为节奏更新移动目标点并继续追击

### 6. Java 打断与清理链

`BattleMovementAppService.moveTo/stopMove/handleDirectionalMove(...)`
→ `session.clearWantUseSkill(userId)`

`BattleCombatAppService.lockTarget(...)`
→ 若新锁定目标与当前 chase target 不一致
→ `session.clearWantUseSkill(userId)`

这部分对齐的是 C++ 里“主动移动/切目标会打断原先的持续追击施法链”这一点。否则 Java 会出现“玩家已经改了输入，但旧 chase state 还在下一拍继续驱动”的错误行为。

---

## 算法语义 / 技术细节

### 1. `LockedTargetGUID` 不是可有可无的 UI 状态，而是 Hero 战斗链锚点

从 `CheckAttackTarget()`、`CSSHero::LookForEnemy()`、`SSBTreeCon_HasEnemyHero`、`SSBTreeAct_UseSkill` 可以看出：

- Hero 自动攻击默认围绕 `LockedTargetGUID`
- 机器人行为树很多条件/动作节点也直接读写锁定目标
- want-use-skill 的追击对象默认也来自“当前 Hero 决定要打的那个锁定对象”

因此迁移时若把锁定目标仅当成“客户端选中效果”，很容易把 Hero 的自动追击、技能追击、机器人动作全都拆散。

### 2. want-use-skill 运行态的关键不是“记住 skillId”，而是“记住持续过程”

C++ 里 `m_pWantUseSkill` 并不是简单缓存一个技能 ID，它与下面几个数据共同形成最小运行态：

- 技能对象本身
- 当前目标对象 `pcTarGU`
- 最近一次追击目标点 `m_pcMoveTarPos`
- 最近一次刷新时间 `m_tLastCheckMoveTarTime`

Java 这轮把它拆成显式 runtime：

- `skillId`
- `targetObjGuid`
- `targetX/targetZ`
- `lastMoveIssueTimeMillis`

这种拆法虽然没有完全照搬 C++ 成员布局，但保住了 **持续重试 + 追击目标快照 + 500ms 刷新节奏** 这几个关键语义。

### 3. 500ms 不是随便选的“普通轮询”，而是追击刷新节流

C++ `WantUseSkillHeartBeat(...)` 与 `AttackHeartBeat(...)` 都有一个非常类似的 500ms 节奏：

- 不是每 50ms tick 都重新下发追击
- 而是在“当前未移动”或“目标位置确实变化，且距离上次刷新已过 500ms”时才重发

这样做的目的有两个：

- 避免目标高速移动时每拍都重发路径，导致服务端和客户端都抖动
- 仍然保证目标位置发生明显变化时，Hero 不会无限朝旧位置空追

Java 当前 `WANT_USE_SKILL_MOVE_REFRESH_MS = 500L` 就是在对齐这一层语义。

### 4. battle 内直执行优化解决的是“额外跨拍”，不是替代 actor inbox

Java battle actor 本身仍是：

- `command -> message -> tick`
- 50ms fixed tick

本轮补的 battle 内直执行是一个更窄的优化：

- 若代码 **已经** 在 battle 线程内
- 再次 `submitMessage(...)` / `submitCommand(...)`
- 就不应该再进 queue 等下一帧消费

否则机器人 action 或 battle handler 内部的一次自提交，会天然比 C++ 多一拍，形成“本帧选动作、下帧收消息、再下帧执行”的链式滞后。

这也是为什么 `BattleActorRuntimeTest` 新增的两条断言是本轮关键验收项。

### 5. Java 这轮补齐的是“Hero 主链最小闭环”，不是 battle phase 全面对齐

当前已经补齐的关键点：

- Hero 级 want-use-skill 运行态
- battle 线程内 `submitMessage/submitCommand` 直执行
- 玩家主动移动/换锁敌打断 chase state
- `HeroWantUseSkillChaseTest` / `BattleActorRuntimeTest` 定向回归

当前仍保留的差异：

- Java phase 顺序仍是 `unit -> passive -> effect -> spawn -> sight -> robot`
- C++ battle 主循环仍是 `move -> unit/AI -> effect -> passive -> sight`

因此更准确的结论不是“Java 已与 C++ 完全一致”，而是：

> **Hero 的“锁定目标 + 持续追击施法”主链和 battle 内二次入队额外延迟已首轮收口，但 battle 总 phase 顺序仍待继续验收。**

---

## 为什么这样设计

### 1. 设计目标一：把“玩家按一次技能键后的连续追击过程”交给服务端保持

C++ 明显不希望客户端频繁重复发“继续追、继续追、现在能放了”的细碎控制，而是：

- 客户端/机器人只表达一次施法意图
- 服务端 Hero AI 负责持续追击、重试、进距后自动起手

这样做的好处是：

- 行为稳定
- 权威状态都在服务端
- 无论玩家还是机器人都走同一条 Ask + HeartBeat 链

### 2. 设计目标二：让机器人与玩家共享同一套 Hero 执行链

`CSSAI_HeroRobot` 负责“选动作”，但执行仍然回到 `CSSAI_Hero::AskUseSkill(...)` / `AskLockTar(...)` / `AskMoveTar(...)`。

这样设计的工程好处是：

- 不需要维护两套技能释放系统
- 机器人、玩家、自动攻击共享同一组边界校验
- 只要 Hero AI 链正确，机器人技能节奏天然会更接近玩家链路

Java 这轮保留了这个方向：

- 行为树动作最终仍投递到 battle 消息/handler/应用服务
- `BattleCombatAppService` 与 `BattleUnitTickSystem` 共享 Hero chase state

### 3. 设计目标三：在不重写 battle actor 的前提下，先消掉最明显的额外跨拍

Java battle actor 已经广泛接入，不适合在这一轮为了 Hero 问题去重写整个线程模型。

所以本轮选择更小的收口方式：

- 不动 `BattleActorRuntime` 的基础 tick 模型
- 只在 `BattleSession` 层拦掉“battle 线程里又给 battle 自己发消息/命令”这类不必要再入队

这属于典型的 **高收益、低风险** 收口：

- 能直接消掉 battle 内额外跨拍
- 不会波及 battle 外部线程的并发边界

---

## 优点 / 局限 / 坑点

### 优点

- **C++ 语义非常稳定**：Hero 追击施法不是离散动作，而是完整运行态，客户端/机器人都更容易得到一致表现。
- **Java 这轮对齐点很集中**：`BattleCombatAppService + BattleUnitTickSystem + BattlePlayerRuntimeService + BattleSession` 就把主链收起来了，回归也容易锁定。
- **battle 内直执行优化收益明确**：能直接减少一类最明显的额外跨拍，而不用整体推翻 battle actor 结构。

### 局限

- **C++ want-use-skill 仍与 Hero AI 内部字段紧耦合**：阅读和迁移都不够直观。
- **Java 当前已把 robot 输入窗口前移到同帧 unit 之前，battle 级 `effect -> passive` 也已与 C++ 对齐**：因此当前真正的 phase 长尾，主要收敛为 unit 内 heartbeat、被动即时触发与 passive phase tick 的微相序验收。

- **机器人 action 的节点级 cooldown 仍可能叠加残余粒度差异**：battle 内消息直执行、100ms 总节拍与 battle 时间源已收口，但 350~850ms 的节点级门槛还没有全部按 C++ 逐项验收完。

### 迁移时最容易踩的坑

- 把 `AskUseSkill(...)` 简化成“当前可放就放，不可放就失败”，漏掉 `WantUseSkillHeartBeat(...)` 的持续追击语义。
- 只迁移机器人行为树节点，不迁移 Hero AI 的锁敌/追击/技能心跳主链，结果机器人看起来“会选动作”，但节拍不对。
- 在 Java 里继续让 battle 线程内部 `submitMessage/submitCommand` 二次入队，导致本来同拍能完成的链路多出一拍甚至两拍。
- 忘记在主动移动、停移动、切锁敌时清掉 chase state，结果旧施法意图在下一拍继续驱动。
- 因为 `HeroWantUseSkillChaseTest` 已通过，就误判为所有 AI 节拍都已完全对齐；实际上 battle phase 顺序与机器人节流仍需继续验收。

---

## Java 迁移提示

1. **保住哪层语义**
   - 先保住 `LockedTargetGUID -> want-use-skill runtime -> 500ms chase refresh -> 进距自动起手` 这条 Hero 主链。
   - 再保住 battle 线程内 message/command 的直执行，避免 battle 内额外跨拍。

2. **允许工程化调整的点**
   - Java 不必把 `m_pWantUseSkill` 原样塞回 `Hero` 或 `AIController`；像现在这样放进 `BattlePlayerRuntimeService` 也是可以接受的。
   - Java 可以继续保留 `BattleCombatAppService` 与 `BattleUnitTickSystem` 的分层，只要状态机语义和优先级不丢。

3. **优先补哪些回归**
   - `HeroWantUseSkillChaseTest`：锁定“超距追击 -> 进距施法”主链。
   - `BattleActorRuntimeTest`：锁定 battle 内 `submitMessage/submitCommand` 即时执行。
   - 与机器人耦合的旁路回归：`RobotSkillSelectionTest`，避免 Hero chase 语义改动把配置树主链带偏。

---

## 源码定位

### C++ 主干

- `SceneServer/SSBattleMgr/SSAI_Hero.cpp`
  - `AskUseSkill(...)`
  - `CheckAttackTarget()`
  - `WantUseSkillHeartBeat(...)`
  - `StopWantUseSkill(...)`
  - `UseSkillHeartBeat(...)`
  - `HeartBeat(...)`
- `SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp`
  - `CSSBattle::AskUseSkill(...)`
  - `CSSBattle::AskLockTar(...)`
- `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp`
  - `OnMsgFromGC_AskUseSkill(...)`
  - `OnMsgFromGC_AskLockTarget(...)`
- `SceneServer/SSBattleMgr/SSAI_HeroRobot.cpp`
  - `HeartBeat(...)`（证明机器人选动作后继续复用 Hero AI 执行链）
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - battle 主循环顺序 `move -> unit/AI -> effect -> passive -> sight`

### Java 对应面

- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/combat/BattleCombatAppService.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleUnitTickSystem.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/BattlePlayerRuntimeService.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/HeroSkillChaseRuntime.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleActorRuntime.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/manager/HeroWantUseSkillChaseTest.java`
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleActorRuntimeTest.java`

---

## 一句话记忆法

> **Hero 的“放技能”不是一次判定，而是“围绕锁定目标进入 want-use-skill 追击态、在后续心跳里持续重试、进入距离后自动起手”的连续过程；Java 这轮已经把这条主链和 battle 内额外再入队延迟一起补上了。**

---

## 2026-11-03 补充：锁定目标与追击施法的归属回迁（change `align-cpp-hero-intent-state-ownership`）

> 本节只增不改。上文 §3.3「`HeroSkillChaseRuntime`」、§3.4「`BattlePlayerRuntimeService` 托管 want-use-skill」、
> 以及「Java 迁移提示」第 2 条中「放进 `BattlePlayerRuntimeService` 也是可以接受的」这一判断，
> **已被本轮推翻**，失效原因见 §12.1；新的权威落点见 §12.2。
> 完整论证见同目录 `06-AI-CSSAI_Hero与CSSAI_HeroRobot的Java落点.md`。

### 12.1 为什么原判断失效

C++ 里 `LockedTargetGUID` 与 `m_pWantUseSkill` 分别挂在 `CSSGameUnit` 与 `CSSAI_Hero` 上，
**都不在 `CSSBattle` 里**（实测：`SSAI_Hero.cpp:326` 读 `m_pcHeroGU->GetLockedTargetGUID()`；
`m_pWantUseSkill` 声明在 `SSAI_Hero.h:35`，`SSAI_Hero.cpp:274` 赋值、`:275` 同时初始化 `m_pcMoveTarPos`、
`:587` 是 `WantUseSkillHeartBeat` 定义）。Java 把它们放进 battle 级 service 的 `Map<playerGuid, ...>`，
并让 `HeroSkillChaseRuntime` 自带一个 `playerGuid` 字段，是**用「Map + 自带 key 的运行态类」模拟对象字段**，
违反 A6（完整复刻 C++，且不照抄死代码 / 不自造结构）。

附带代价有三个，都是后续踩过的坑：

1. 状态生命周期不随单位，必须在单位离场 / 玩家离线 / 战斗结束分别手工 clear；
2. 单位移除时清理「他人锁定」只能做 O(n) 反查（`PlayerRegistry.clearLockedTargetsReferencing`）；
3. `BattleSession` 表面被迫增加约 100 处单行委托（`getLockedTarget` / `clearWantUseSkill` 等）。

### 12.2 新的落点（本轮之后）

| 状态 | C++ 归属（实测行号） | Java 新落点 |
|---|---|---|
| 锁定目标 | `CSSGameUnit::GetLockedTargetGUID` / `ClearLockedTargetGUID`（`SSAI_Hero.cpp:326`、`SSBattle_AskHandler.cpp:199`） | `gameobject/unit/GameUnit.java:45` `lockedTargetObjGuid` + `get/setLockedTargetObjGuid`（`>0` 才生效，否则归 0） |
| 追击施法 | `CSSAI_Hero::m_pWantUseSkill`（`SSAI_Hero.h:35`；`SSAI_Hero.cpp:15/:274/:587`）与 `m_pcMoveTarPos`（基类 `SSAI.h:44`，`:275` 初始化） | `ai/HeroAiController.java` 扁平字段：`chasingSkill` / `chaseSkillId` / `chaseTargetObjGuid` / `chaseTargetX|Z` / `chaseMoveIssueMillis`，方法 `startSkillChase` / `refreshSkillChaseMoveTarget` / `stopSkillChase` |

落点是 `GameUnit` 而不是 `Hero`，是因为 C++ 的 `GetLockedTargetGUID()` 声明在**单位基类**上，所有单位类型都能调用。
落点是新增的 `HeroAiController` 而不是既有 `AIController`，是因为 `AIController` 只给 NPC 创建
（`BattleWorldLifecycleService.java:90`），且全库 `main` 下**没有任何 `extends AIController`**——
Java 缺的正是 `CSSAI_Hero` 这一层。

### 12.3 主链上的具体变化

- **写入侧**：`BattleCombatAppService#lockTarget` 与攻击处理改为先 `resolveHero`（对齐 C++ `CSSUser::GetHero`），
  再经英雄单位 / 英雄 AI 组件读写；`BattleSession#setLockedTarget`（`:2308`）/ `getLockedTarget`（`:2332`）保留门禁，
  解析不到英雄即 no-op（对齐 C++ `AskLockTar` 的 `eEC_NullHero` 前置校验），对外仍以 `null` 表达「未锁定」以保持既有调用点判定。
- **心跳侧**：`BattleUnitTickSystem` 的 `processHeroWantUseSkill(...)` 改为经 `Hero.getHeroAi()` 读写，不再经 battle 级 Map。
- **行为树侧**：`ai/robot/` 下 24 个节点（`RobotAbsorbAction` / `RobotHasTargetCondition` / `RobotUseSkillAction` 等）
  改为直接读写当前 `unit` 的锁定目标；前提仍是 `RobotAiSystem.tick` 只在 battle 线程驱动。
- **清理侧**：`BattleWorldLifecycleService.java:119` 时机不变，实现改为遍历 `UnitRegistry` 存活单位
  （`:145-151`：`unit.getLockedTargetObjGuid() == objGuid` 时置 0），`PlayerRegistry` 的反查表已删除。

### 12.4 本轮未做的部分（不要误判为已完成）

- tasks `1.5b`：`BattleCombatAppService` 的攻击处理分支（`handleAttackInBattle` 等）仍走 session 委托——
  这些分支里英雄可能缺席或已死，需要 session 侧「解析不到即 no-op」的语义，待评估；
- tasks `2.3b`：`BattleMovementAppService` 的 clear 类调用点仍走 session。

### 12.5 对上文「源码定位 / Java 对应面」的增删

- 新增：`ai/HeroAiController.java`、`ai/robot/` 下 24 个行为树节点（直读单位锁定目标）；
- 失效（已删除）：`battle/world/HeroSkillChaseRuntime.java`；
- 变更：`battle/world/BattlePlayerRuntimeService.java` 不再持有 `heroSkillChaseRuntimes`，
  类注释已写明「只托管 `PlayerRegistry` 与 `heroRuntimes」，并列出已迁出状态的 C++ 归属。

---

