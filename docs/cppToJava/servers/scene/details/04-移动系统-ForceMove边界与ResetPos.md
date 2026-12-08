## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“技能位移为什么要区分瞬移/ForceMove、`ifImpact` 到底控制了什么、`ResetPos` 为什么既出现在 Begin 又出现在结束阶段、tri-block 与动态阻挡又是如何一起影响落点修正”** 这一条链路。

它重点覆盖：

- `CSSSkillEffect_Move` / Java MOVE effect 的 Begin / Update / End 主链
- `AskStartMoveForced`、`AskStopMoveObjectForceMove`、`ResetPos` 的职责边界
- `ifImpact`、起步遇阻、正常结束、被打断结束这几类边界
- tri-block、静态阻挡、动态阻挡对落点修正的影响
- Java 当前与 C++ 仍未完全对齐的 ResetPos 长尾差异

本文不展开：

- 普通 `MoveDir/MoveTar` 寻路主链（详见 `04-移动系统-AStar寻路与位移执行链.md`）
- 所有飞行类/抛射类位移表现
- 所有技能配置字段的逐字段说明

---

## 结论摘要

- **C++ `CSSSkillEffect_Move` 并不是简单“设置一个目标坐标”。** 它会根据配置决定是瞬移、HOME、朝向位移、相对位移还是 ForceMove，并在不同分支上选不同的 `ResetPos` / 通知 / 结束链策略。
- **`speed <= 0` 与 `speed > 0` 是 MOVE 语义的第一层分叉。** 前者更接近“立即落点修正后的瞬移”，后者才进入 `AskStartMoveForced(...)` 的持续 ForceMove 主链。
- **`ifImpact` 不是一个无关紧要的表现开关，而是“ForceMove 过程中是否按碰撞规则对动态对象/阻挡做收敛”的重要语义开关。** C++ 中典型由 `eMoveType == Opposite` 决定。
- **C++ 强制位移结束后会做一次更强的统一落点修正。** `CSSMoveMgr` 在 FORCE 停止后会走 `ResetPos(..., TRUE)`，这意味着结束态会按更严格的碰撞语义重新安放对象。
- **Java 当前主体语义已对齐：** 起步遇阻不发 Stop、成功起步才发 Start、正常结束才发 Stop、Teleport 先修正后落点、ForceMove 协议统一走 `BattleNotifyService` + AOI 路由。
- **Java 当前仍有一个重要长尾差异：** `GameUnit.stopMove(boolean finished)` 在 `forceMoveImpact=false` 的 FORCE 结束路径里，结束修正仍可能只做静态终点修正，动态修正强度弱于 C++ 的 `ResetPos(..., TRUE)`。
- **tri-block 不是 A* 独占逻辑，而是 `ResetPos/IfPosImpact` 同样依赖的静态阻挡底图一部分。** 如果 tri-block 推导不准，ForceMove/Teleport 的落点安全也会一起跑偏。

---

## 关键类与职责

### 1. C++ `CSSSkillEffect_Move`

- MOVE 效果的直接承载类。
- 负责在 `Begin()` 中解读配置、确定移动目标/方向/类型。
- 负责 `StartMove()` / `StopMove()` / `OnStopMove()` 的 ForceMove 生命周期。
- 负责 `ResetPos(...)` 与 `NotifyTeleportToGC(...)` / `NotifyStartMoveToGC(...)` / `NotifyStopMoveToGC(...)`。

### 2. C++ `CSSBattle`

- `AskStartMoveForced(...)`：battle 对移动系统的 facade。
- `AskStopMoveObjectForceMove(...)`：结束 FORCE 位移。
- `ResetPos(...)`：对 `CSSMoveMgr::ResetPos(...)` 的 battle 级封装，并在成功后 `SyncState(pGU)`。

### 3. C++ `CSSMoveMgr` / `ISSMoveObject` / `CSSMoveTool`

- `AskStartMoveForced(...)`：真正建立 ForceMove 运行态。
- `TryMove(...)`：在 heartbeat 内推进移动，并处理静态/动态阻挡。
- `IfPosImpact(...)` / `ResetPos(...)` / `GetAroundFreePos(...)`：结束时的安全安放与落点修正。
- `CSSMoveTool::IfImpact(...)`：更底层的碰撞判定工具。

### 4. C++ `CSSCfgMgr` / map 加载链

- `LoadMapStaticData()` 与 `CSSBattle::LoadMapData(...)`：把格子阻挡扩展成 tri-block 等静态碰撞近似。
- 这决定了 `ResetPos(...)` 能否在复杂边缘把对象推回合法区域。

### 5. Java `SkillEffectFactory`

- Java MOVE 语义的主要展开点。
- `speed<=0` 分支负责瞬移/HOME 一类的立即落点修正与协议下行。
- `speed>0` 分支负责启动 ForceMove，并在效果结束时协调 stop/teleport/end-chain。

### 6. Java `GameUnit`

- `tryStartForceMove(...)`：进入 FORCE 运行态。
- `updateMove(...)`：在 battle tick 中推进位移。
- `stopMove(boolean finished)`：统一收 ForceMove 结束态、落点修正与 Stop 协议。
- `teleportTo(...)`：瞬移后直接改坐标，但落点通常已由 session 先修正。

### 7. Java `BattleSpaceService`

- `ifPosImpact(...)`：落点是否碰撞。
- `resetPos(...)` / `resetPosByPath(...)`：安全安放主实现。
- `getAroundFreePos(...)`、`adjustMoveByStaticCollision(...)`、`adjustMoveByDynamicCollision(...)`：局部回退/找位算法。

### 8. Java `BattleNotifyService` / `GridNavMap`

- `BattleNotifyService`：ForceMove 三类协议 `Start/Stop/Teleport` 的构包与 AOI 路由。
- `GridNavMap` / `MapFileNavMapLoader` / `TriBlockDir`：静态阻挡与 tri-block 推导底图，服务于 `resetPos` 与碰撞判定。

---

## 核心函数与调用链

### 1. C++ MOVE 效果的第一层分叉：瞬移 vs ForceMove

`CSSSkillEffect_Move::Begin()` 会先根据配置决定移动类型与速度：

- 若 `speed <= 0`
  - 直接走 `ResetPos(...)`
  - 发送 `NotifyTeleportToGC(...)`
  - 设置 `m_bIfEnd = TRUE`
- 若 `speed > 0`
  - 进入 `StartMove()`
  - 走持续 ForceMove 生命周期

因此 C++ MOVE 并不是单语义，它本质上是：

- 立即落点修正型位移
- 持续推进型位移
- HOME / Opposite / 绝对目标 / 相对目标等多种策略的统一封装

### 2. C++ ForceMove 启动主链

`CSSSkillEffect_Move::StartMove()`
→ `m_pMoveTarget->SetMoveHolder(this)`
→ `GetBattle()->AskStartMoveForced(...)`
→ `CSSBattle::AskStartMoveForced(...)`
→ `CSSMoveMgr::AskStartMoveForced(...)`
→ 成功后 `NotifyStartMoveToGC(...)`

这里有两个关键点：

- `MoveHolder` 用于把当前 ForceMove 与效果 runtime 绑定起来，避免多个移动控制源互相踩踏。
- `NotifyStartMoveToGC(...)` 只有真正起步成功后才发，不会在起步即遇阻时误发一个会让客户端期待 Stop 的假开始。

### 3. C++ ForceMove 停止主链

`CSSSkillEffect_Move::StopMove()`
→ `ClearMoveHolder()`
→ `GetBattle()->AskStopMoveObjectForceMove(...)`
→ `CSSBattle::AskStopMoveObjectForceMove(...)`
→ `CSSMoveMgr::AskStopMoveObject(..., EnumAskStopMoveType_FORCEMOVE)`
→ 若 `m_bIfEnd` 为真，再 `NotifyStopMoveToGC(...)`

这条链表达的是：

- **停止移动** 与 **触发结束表现** 是两层语义。
- 只有效果自己确认“这是正常结束”时，才会再发 Stop 协议和后续效果链。

### 4. C++ `ResetPos(...)` 为什么在多个位置都出现

`CSSSkillEffect_Move::ResetPos(...)` 有几种典型用法：

1. **瞬移前修正**：确保目标点本身合法
2. **路径中段立即矫正**：例如 HOME/绝对位移等 Begin 内就结束的分支
3. **ForceMove 结束后收尾修正**：保证对象最终停在可接受位置

特别关键的是 `bIfEnd=true` 时：

- `CSSSkillEffect_Move::ResetPos(...)` 会直接调用 `GetBattle()->ResetPos(pTarget, pos, TRUE)`
- `CSSBattle::ResetPos(...)` 再调用 `CSSMoveMgr::ResetPos(...)`
- 成功后 `SyncState(pGU)`

这说明 C++ 在“结束态安放”上是明显更强约束的。

### 5. C++ `CSSMoveMgr` 的结束修正强度

从 `CSSMoveMgr` FORCE 分支可看到：

- `StopLastStep(pMObject, TRUE)`
- `ResetPos(pMObject, pMObject->GetColVector(), TRUE)`

也就是说，ForceMove 一旦停止，C++ 会再做一次带 `TRUE` 的统一安放修正。

这通常意味着：

- 不只是沿最后一帧轨迹停住
- 而是要把对象重新压回一个 battle 允许的落点

### 6. Java MOVE 效果的主分叉

Java `SkillEffectFactory` 里 MOVE 分支的核心逻辑已经比较清晰：

- `speed<=0`
  - `session.resetPos(desired, objGuid, true, true, 8)`
  - `notifySkillModelStartForceMoveTeleport(...)`
  - `movedUnit.teleportTo(finalPos)`
  - 若是 HOME/立即结束类型，会在 Begin 内就触发结束链并抑制二次 end
- `speed>0`
  - 计算 `ifImpact = (moveType == MOVE_TYPE_OPPOSITE)`
  - `movedUnit.tryStartForceMove(effectId, forceDir, forceSpeed, durationMs, ifImpact, this)`
  - 成功后才 `notifySkillModelStartForceMove(...)`
  - 若生命周期结束而对象仍在 FORCE 位移中，则 `stopMove(false)` 视为被打断

### 7. Java `GameUnit` 的 ForceMove 生命周期

Java `GameUnit` 当前主链可以概括为：

`tryStartForceMove(...)`
→ 进入 `MoveMode.FORCE`
→ `updateMove(...)` 在 tick 中推进位移
→ 100ms 预检 / 阻挡检查
→ 正常到达时 `stopMove(true)`
→ 异常中断时 `stopMove(false)`

而 `stopMove(boolean finished)` 内会：

- 若前一模式是 FORCE，则做 `session.resetPos(...)`
- 仅当 `finished=true` 且 `effectId>0` 时，发送 `notifySkillModelStartForceMoveStop(...)`

这与 C++ “正常结束才发 Stop” 的主干是一致的。

### 8. Java `BattleSpaceService.resetPos(...)` 的角色

Java `BattleSpaceService` 当前已经承担了 C++ `ResetPos/IfPosImpact/GetAroundFreePos` 的主语义：

- `isStaticBlockedAt(...)`：查静态阻挡 / tri-block
- `isDynamicBlockedAt(...)`：查动态阻挡
- `ifPosImpact(...)`：统一判断候选点是否碰撞
- `resetPos(...)`：若当前位置不合法，就在周围找可落点
- `resetPosByPath(...)`：按路径/轨迹回退求合法点

这说明 Java 已不是“简单把非法坐标 clamp 一下”，而是已经具备 battle 级安全安放能力。

---

## 算法语义 / 技术细节

### 1. `ifImpact` 真正控制的是“碰撞收敛强度”

在 C++ MOVE 里，`ifImpact` 典型由：

- `eMoveType == Opposite`

决定。

它不是一个单纯表现字段，而是会影响：

- ForceMove 推进时是否把碰撞当作停止条件
- 结束时 `ResetPos(...)` 的动态/静态收敛强度
- 对象是否允许“穿过”动态目标到达期望点

Java 当前也保留了这层语义：

- `forceMoveImpact` 进入 `GameUnit` 运行态
- `stopMove(...)` 会据此决定结束修正是否检查动态阻挡

### 2. 起步遇阻为什么不能发 Stop

如果起步失败仍然先发 Start，再补一个 Stop：

- 客户端会认为对象曾经进入过 ForceMove
- 容易出现位移抖动、动作闪烁、速度条误显示

因此 C++ / Java 都收敛到同一规则：

> **只有真正起步成功，才有资格发 Start；只有正常结束，才有资格发 Stop。**

### 3. `ResetPos` 不是“最后兜底小修一下”，而是位移语义的一部分

ForceMove 与 Teleport 都可能把对象放到：

- 静态阻挡格内
- tri-block 斜切边界上
- 动态阻挡体重叠区
- 看似可达但实际非法的边缘区域

所以 `ResetPos(...)` 的职责不是表现补丁，而是：

- **把位移效果的最终结果收口到战场碰撞模型允许的合法坐标。**

### 4. tri-block 对 ForceMove/Teleport 同样重要

tri-block 来自地图静态阻挡的近似扩展：

- 它不仅服务 A*
- 也服务 `ifPosImpact/resetPos`

如果 Java tri-block 推导不准：

- 寻路可能还能“大致走过去”
- 但 Teleport/ForceMove 的落点修正会更容易穿模或被错推

因此 tri-block 对 ResetPos 精度是基础设施，不是附属优化。

### 5. 当前 Java 与 C++ 的一个关键差异：`ifImpact=false` 结束修正偏弱

根据当前仓库实现，可以归纳出：

- C++ FORCE 停止后统一 `ResetPos(..., TRUE)`，结束态更强地压回合法落点
- Java `GameUnit.stopMove(boolean finished)` 在 `forceMoveImpact=false` 的结束路径里，动态修正通常不会像 C++ 那样强

这意味着某些非碰撞型位移在 Java 中可能出现：

- 终点静态合法
- 但与动态对象重叠仍未完全收敛

这就是为什么当前更适合把 Java 评估为“主体语义已对齐，但 ResetPos 边界仍需继续验收”。

### 6. Teleport 与 MOVE 的动态修正口径并不完全相同

当前 Java 中还能看到一个有意识的工程化差异：

- 通用 `TELEPORT` 效果为了避免“瞬移到敌人身边又被动态推开”，会选择只做静态修正
- 而 MOVE 分支中的立即落点/ForceMove 结束修正，通常会更积极地检查动态阻挡

这说明 Java 已经开始区分：

- **表现希望“落哪就落哪”的瞬移**
- **战斗控制型 ForceMove 必须安全收敛**

但这也要求迁移时持续验证是否仍符合 C++ 原始口径。

---

## 为什么这样设计

### 1. 把“位移效果”与“移动底盘”分层

C++ / Java 都没有把所有位移逻辑写死在技能里，而是拆成：

- 技能效果层：决定“我要怎么移动、何时开始/结束、发什么协议”
- 移动底盘层：决定“这个移动在碰撞模型里是否合法、怎么推进、怎么收尾”

这样做的好处是：

- 技能配置能复用统一位移底盘
- 落点安全逻辑不需要在每个技能里手写一遍

### 2. 用 Start/Stop/Teleport 三类协议区分生命周期

客户端对位移的表现往往需要知道：

- 是瞬移过去的
- 还是持续滑过去的
- 是正常结束还是起步失败/中断

因此协议被拆成三类：

- Start
- Stop
- Teleport

这比只发一个“新坐标”更稳定。

### 3. 结束态统一 `ResetPos(...)` 是为了把“移动轨迹正确”与“最终落点合法”拆开

移动过程中轨迹可能已经尽力规避阻挡，但：

- 最后一帧停止点未必合法
- 网络延迟/心跳跨度/动态对象位置变化都可能导致最终重叠

因此结束后再统一 `ResetPos(...)` 是合理的二段式收敛。

---

## 优点 / 局限 / 坑点

### 优点

- **技能层与碰撞底盘分层清晰**：MOVE 效果只负责编排与下行，安全安放统一交给空间服务。
- **生命周期表达明确**：Start/Stop/Teleport 三类协议能清晰表达客户端表现。
- **安全性强**：`ResetPos(...)`、`IfPosImpact(...)`、tri-block 共同保证对象尽量不落进非法区域。
- **便于测试**：可以分别验证起步遇阻、正常结束、被打断、静态/动态/tri-block 落点修正。

### 局限

- **语义藏得很深**：一个简单 MOVE 配置会跨效果层、battle facade、move manager、space service、notify 多层。
- **`ifImpact` 容易被误判成“小开关”**：实际上它会影响最终落点安全语义。
- **tri-block 与动态阻挡是叠加关系**：任何一边精度不够，结果都会表现成“偶发穿模/错推”。

### 迁移时最容易踩的坑

- 只实现 `tryStartForceMove(...)`，**漏掉结束态 `ResetPos(...)`**
- 起步失败仍发 `Stop`，**导致客户端出现虚假位移生命周期**
- 只校验静态阻挡，**漏掉动态阻挡与 `ifImpact` 的差异**
- 把 tri-block 当成“寻路优化”，**忽略它对瞬移/ForceMove 落点合法性的影响**
- 把 Java 当前主体对齐误判成“边界已完全一致”，**从而漏掉 `ifImpact=false` 结束修正这类长尾差异**

---

## Java 迁移提示

后续若继续补齐边界，建议重点盯住下面几条：

1. **继续把 Java 评估口径保持为“主体语义已对齐，结束态 ResetPos 细节继续验收”**
2. **重点复核 `forceMoveImpact=false` 的 FORCE 结束路径**，确认是否需要向 C++ 的统一 `ResetPos(..., TRUE)` 靠拢
3. **不要破坏“起步失败不发 Stop、正常结束才发 Stop”的生命周期规则**
4. **继续以 tri-block 地图做定向回归**，普通矩形阻挡图不足以暴露细边界问题
5. **把 Teleport 与 MOVE 的动态修正口径分开验证**，不要因为一个场景通过就假定两者都对齐
6. **在 AOI 有/无两种模式下都测 ForceMove 协议广播**，确认 `sendToVisibleOrBroadcast(...)` fallback 不会漏消息

---

## 源码定位

### C++ MOVE 效果与 battle facade

- `SceneServer/SSBattleMgr/SSSkillEffect_Move.cpp`
  - `Begin()`
  - `Update(...)`
  - `End()`
  - `StartMove()`
  - `StopMove()`
  - `OnStopMove()`
  - `ResetPos(...)`
  - `NotifyTeleportToGC(...)`
  - `NotifyStartMoveToGC(...)`
  - `NotifyStopMoveToGC(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Move.h`
  - `ResetPos(...)` 等声明
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `AskStartMoveForced(...)`
  - `AskStopMoveObjectForceMove(...)`
  - `ResetPos(...)`

### C++ 移动底盘与地图阻挡

- `SceneServer/SSBattleMgr/SSMoveMgr.cpp`
  - `AskStartMoveForced(...)`
  - `TryMove(...)`
  - `IfPosImpact(...)`
  - `ResetPos(...)`
  - `GetAroundFreePos(...)`
- `SceneServer/SSBattleMgr/SSMoveTool.cpp`
  - `IfImpact(...)`
- `SceneServer/SSBattleMgr/SSCfgMgr.cpp`
  - `LoadMapStaticData()`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `LoadMapData(...)`

### Java MOVE / ForceMove / ResetPos 主干

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/skill/SkillEffectFactory.java`
  - MOVE 分支
  - `speed<=0` 瞬移/HOME 分支
  - `speed>0` ForceMove 分支
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/gameobject/unit/GameUnit.java`
  - `tryStartForceMove(...)`
  - `updateMove(...)`
  - `stopMove(boolean finished)`
  - `teleportTo(...)`
  - `predictStepBlocked(...)`
  - `isDynamicBlockedAt(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/space/BattleSpaceService.java`
  - `ifPosImpact(...)`
  - `resetPos(...)`
  - `resetPosByPath(...)`
  - `getAroundFreePos(...)`
  - `adjustMoveByStaticCollision(...)`
  - `adjustMoveByDynamicCollision(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleNotifyService.java`
  - `notifySkillModelStartForceMove(...)`
  - `notifySkillModelStartForceMoveStop(...)`
  - `notifySkillModelStartForceMoveTeleport(...)`
  - `sendToVisibleOrBroadcast(...)`

### Java tri-block / 地图底图

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/GridNavMap.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/MapFileNavMapLoader.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/TriBlockDir.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/NavMapManager.java`

### 相关回归测试

- `ForceMoveStopOnBlockedTest`
- `ForceMoveNotifyFallbackTest`
- `TeleportResetPosTest`
- `TriBlockResetPosPrecisionTest`
- `GameUnitMovementStabilityTest`

---

## 一句话记忆法

> **MOVE 效果决定“怎么位移、何时发 Start/Stop/Teleport”，而 `ResetPos/IfPosImpact` 决定“最终能不能安全站在那里”；真正难对齐的地方，往往不在起步，而在结束态收口。**
