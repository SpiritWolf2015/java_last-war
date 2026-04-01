## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“单位为什么能走、怎样从当前位置走到目标点、技能位移为什么不会轻易穿模”** 这条完整移动主链。

它重点覆盖：

- `CSSMoveMgr` 作为移动系统总调度器的职责
- `ISSMoveObject` 如何把移动系统与具体单位解耦
- `CSSAStar::FindPath(...)` 的 A* 实现与路径压缩语义
- 静态阻挡、tri-block、动态阻挡圆转格子的处理方式
- `CSSSkillEffect_Move` 如何复用移动系统承载强制位移与瞬移

本文不展开：

- 客户端表现层的插值与动画细节
- 每个 AI 如何决定“何时发起移动”
- Java 现有导航系统的所有工程化实现（这里只给迁移提示）

---

## 结论摘要

- **C++ 移动系统的核心不是“对象自己改坐标”，而是统一通过 `CSSMoveMgr` 调度 `ISSMoveObject`。**
- **移动模式明确分成三类：方向移动 `Dir`、目标点移动 `Tar`、强制位移 `ForceMove`。** 三类模式共享碰撞系统，但状态机与收尾逻辑不同。
- **`AskStartMoveToTar(...)` 不是简单“跑一次 A*”，而是“动态阻挡收集 + 可选路径缓存 + A* 求路 + 100ms 起步预检 + 运行中重寻路”的完整执行链。**
- **`CSSAStar` 使用 8 邻接、直走 10 / 斜走 14、二叉堆 open 表、对角距离启发式，并在回溯后压缩路径，只保留关键拐点。**
- **动态阻挡不是连续几何世界直接参与寻路，而是把“站立对象的圆形碰撞体”离散成阻挡格子，再交给 A* 使用。**
- **移动系统大量使用保护性阈值：100ms 预测步进、500ms 时间 clamp、150ms 失败节流、远距动态阻挡忽略。** 这些都是为了稳定性而不是算法纯度。
- **技能位移没有绕开移动系统单独传送，大部分情况下仍要走 `AskStartMoveForced(...)`、`ResetPos(...)`、`GetLastFreePosByPath(...)` 等底层路径。**
- **迁移时真正要对齐的是“执行语义和边界处理”，而不是死抄某个容器或数据结构。**

---

## 关键类与职责

### 1. `ISSMoveObject`

这是移动系统与具体战斗对象解耦的核心接口。

它要求对象提供：

- 几何与碰撞：
  - `GetColSphere()`
  - `GetColVector()`
  - `GetColRadius()`
  - `IfCanImpact()`
  - `GetImpactType()`
- 运动学：
  - `GetSpeed()`
- 回调：
  - `OnStartMove(dir)`
  - `OnMoved(pos)`
  - `OnMoveBlock()`
  - `OnChangeDir(dir)`

因此移动系统只理解：

- **圆形碰撞体 + 速度 + 方向 + 状态回调**

而不关心对象是 Hero、NPC 还是技能效果持有者。

### 2. `CSSMoveMgr`

这是移动系统的真正总调度器。

它负责：

- 注册全部移动对象
- 响应移动请求：
  - `AskStartMoveDir(...)`
  - `AskStartMoveToTar(...)`
  - `AskStartMoveForced(...)`
  - `AskStopMove(...)`
- 在 heartbeat 中推进移动
- 做静态/动态碰撞检测
- 做转向、重寻路与路径缓存
- 提供落点修正与周围空位搜索等辅助能力

它本质上是：

- **battle 内统一移动仲裁器**

### 3. `CSSAStar`

这是目标点寻路的算法层。

它负责：

- 基于静态阻挡与动态阻挡格求一条路径
- 按 8 邻接搜索最短近似路径
- 返回路径节点并做方向压缩

它不负责：

- 实时逐帧移动对象
- 广播移动协议
- 处理强制位移动作态

因此 `CSSAStar` 更像：

- **离线路径规划器**

### 4. `CSSGameUnit`

`CSSGameUnit` 是最典型的 `ISSMoveObject` 实现者。

它承担：

- 把自己的位置、碰撞半径、速度暴露给 MoveMgr
- 在 `OnMoved(...)` 里写回单位坐标与动作状态
- 在 `OnMoveBlock()` / `OnChangeDir()` 里同步移动受阻或转向表现

### 5. `CSSSkillEffect_Move`

这是技能位移的上层桥接点。

它负责：

- 解释位移类型：`HOME / Absolute / Opposite`
- 进入受控动作态
- 设置 MoveHolder
- 调用 `AskStartMoveForced(...)` 或直接 `ResetPos(...)`
- 在结束时做落点修正与广播

所以它更像：

- **技能系统对移动系统的调用适配层**

### 6. `CSSBattle`

Battle 本身虽然不是移动算法类，但承担了多个关键门面：

- `AskStartMoveToTar(...)`
- `AskStartMoveDir(...)`
- `GetFirstFreePosByPath(...)`
- `GetLastFreePosByPath(...)`
- `ResetPos(...)`

说明移动系统虽然有独立 manager，但仍被 battle 聚合根统一协调。

---

## 核心函数与调用链

### 1. 玩家 / AI 发起目标点移动主链

`CSSAI_Hero::AskMoveTar(...)` 或 `CSSAI::MoveToTar(...)`
→ `CSSBattle::AskStartMoveToTar(pMObject, pos, ifMoveToBlackPos, ifFilter)`
→ `CSSMoveMgr::AskStartMoveToTar(...)`
→ `FindDynamicBlock()` 收集动态阻挡格
→ 若无动态阻挡尝试 `GetPathByCache()`
→ 否则或缓存 miss 时进入 `CSSAStar::FindPath(...)`
→ 写入路径节点 `GetPathCell()[1..]`
→ `SetMoveStep(1)` 与 `SetNextMovePoint()`
→ `TestNextStepMove(FALSE, TRUE)` 做 `now+100ms` 起步预检
→ 通过后进入移动态

这说明目标点移动不是“一次函数调用就走完”，而是：

- **求路径 + 进入移动状态 + 后续 heartbeat 按路径逐段推进**

### 2. 方向移动主链

`AskMoveDir(...)`
→ `CSSBattle::AskStartMoveDir(...)`
→ `CSSMoveMgr::AskStartMoveDir(...)`
→ `AskStartCheck()` 校验对象已在移动系统中
→ 若当前是 `Stand` 切到 `Move`
→ 先计算 `now+100ms` 的 stepTarget
→ `TestNextStepMove()` 做静态/动态碰撞预检
→ 若失败尝试 `TryTurnDir()`
→ 再失败则 `Stop(now, FALSE)`

方向移动的特点是：

- 不走 A*
- 直接按照当前方向推进
- 更依赖即时碰撞检测与转向兜底

### 3. 强制位移主链

`CSSSkillEffect_Move::Begin()`
→ 计算位移方向、速度与目标点
→ `BeginAction_Controled(...)`
→ `SetMoveHolder(this)`
→ `GetBattle()->AskStartMoveForced(target, dir, speed, ifImpact)`
→ `CSSMoveMgr::AskStartMoveForced(...)`
→ heartbeat 中按 `ForceMove` 模式推进
→ 结束时 `StopMove / ResetPos / NotifyStopMoveToGC`

说明强制位移本质上仍然是：

- **复用底层移动系统推进，只是进入方式与动作态不同**

### 4. 移动 heartbeat 主链

`CSSBattle::DoPlayHeartBeat(...)`
→ `m_pMoveMgr->OnHeartBeat(tUTCMilsec, tTickSpan)`
→ 遍历活跃移动对象
→ `CalculateStepMoveTarget(now)`
→ 做静态 / tri-block / 动态碰撞检测
→ 若可移动则 `Move(now)`
→ 否则按模式决定：
  - Dir：`TryTurnDir()` 或 Stop
  - Tar：重寻路 / 推进 path node / Stop
  - ForceMove：按 `ifImpact` 决定是否阻挡并在必要时 `ResetPos()`

### 5. 动态阻挡收集主链

`CSSMoveMgr::AskStartMoveToTar(...)`
→ `FindDynamicBlock(pMObject, dynamicArray)`
→ 遍历可能碰撞对象
→ 只取 `Stand` 对象作为阻挡
→ 把目标圆半径与移动者半径相加
→ 用网格扫描 + `IfImpact(sphere, aabb)`
→ 写入 `dynamicArray`

这一步非常关键，因为它把：

- **连续几何碰撞问题**

转换成了：

- **A* 可消费的离散阻挡格问题**

### 6. A* 求路主链

`CSSAStar::FindPath(SFindPathInfoNew &rsFindPathInfo)`
→ 初始化 open/close 结构
→ 起点入 open 表
→ 循环 `PopMiniFValue()` 取最小 F 节点
→ 扫描 8 邻接
→ `IfAStarImpact(x, y, dynamicBlockArray)` 过滤静态/动态阻挡
→ 计算 G/H/F
→ 达成目标格或 near-target 条件后回溯父链
→ 压缩同方向连续节点
→ 输出 path

### 7. 落点修正主链

`CSSSkillEffect_Move::ResetPos(...)` 或 `CSSBattle::ResetPos(...)`
→ 若需要防碰撞修正
→ `GetLastFreePosByPath(...)` 或 `GetFirstFreePosByPath(...)`
→ 沿路径采样寻找最后一个合法落点
→ `ResetPos(target, freePos, TRUE)`

这一链条在以下场景特别重要：

- 冲锋撞墙
- 击退穿建筑
- 位移终点在黑点或阻挡区

---

## 算法语义 / 技术细节

### 1. `ISSMoveObject` 内部已经内建步进语义

移动对象不是每帧简单“当前位置 += dir * speed”。

它内部维护：

- `m_startMoveTime`
- `CalculateStepMoveTarget(now)`
- `Move(now)`

这意味着：

- MoveMgr 负责仲裁能不能走
- MoveObject 负责基于时间与速度推导下一步目标点

### 2. 100ms 预测步进是稳定性核心

无论 Dir 还是 Tar 起步，源码都会先看：

- **如果按 `now+100ms` 迈出第一步，会不会立刻撞上静态或动态阻挡**

这样做的目的不是更精确，而是：

- 避免“刚起步就卡住”导致频繁抖动
- 提前发现路径第一段不可走

### 3. 150ms 失败节流是目标点移动的重要保护阈值

`AskStartMoveToTar(...)` 在最近一次失败后 150ms 内会直接拒绝重试。

这很像 AI 层 300ms 移动失败节流的低层版本，目的是：

- 防止短时间内重复请求同一路径
- 防止阻挡或黑点附近不断刷 A*

### 4. 动态阻挡只把 `Stand` 对象当障碍

这条语义很关键。

意味着：

- 移动中的对象通常不作为动态阻挡格参与寻路
- 系统优先避免“两个移动者互相把彼此当路障”造成路径死锁

所以动态阻挡更偏向：

- **静止占位物**

### 5. 动态阻挡通过“圆转格子”接入 A*

源码没有让 A* 直接处理圆与圆的碰撞，而是：

- 取 `阻挡者半径 + 移动者半径`
- 扫描其覆盖区域的格子
- 命中则把格子记为 blocked

这是一种典型的工程折衷：

- 牺牲部分几何精确性
- 换取寻路统一性与性能可控

### 6. 静态阻挡分为格子阻挡与 tri-block

从 MoveMgr 看，静态阻挡不只是 `m_staticBlockArray`。

还包含：

- `m_staticTriBlockMap`

这说明地图并不全是整格阻挡，还支持：

- 半格 / 斜角 / 三角型黑区

对迁移来说，tri-block 最容易在“寻路看起来能走、真实移动却应被挡住”的场景里暴露问题。

### 7. `CSSAStar` 的核心是工程化整数 A*

它的几个关键实现细节：

- 8 邻接
- 直走 10，斜走 14
- H 用对角距离近似
- open 表是二叉堆
- 成功后回溯父链
- 输出时压缩同方向节点

这套设计说明源码更关注：

- **整数运算与稳定路径质量的平衡**

而不是追求理论最优或完全平滑路径。

### 8. `ifToTarget=false` 表示“到附近就算成功”

在 `SFindPathInfoNew` 中：

- 若不是必须精确走到目标格
- 距离目标足够近即可判成功

这种语义很适合：

- 走到攻击距离附近
- 找一个可站位点
- 技能追击的近似落点

### 9. 路径压缩的目标是减少后续执行成本

A* 找出来的原始父链可能很长。

源码会在输出阶段合并连续同方向节点，只保留：

- 拐点
- 终点

这样做的价值是：

- 传输点位更少
- 后续 path step 推进更轻
- 客户端和服务端都更容易处理

### 10. `TryTurnDir()` 是 Dir 模式的低成本兜底

当纯方向移动撞上障碍时，源码不会立即判死。

它会先试少量候选转向，再决定停下。

这体现的设计思路是：

- 用户持续推摇杆时，系统应尽量“贴边滑开”而不是瞬间僵死

### 11. `ResetPos(...)` 和 `GetLastFreePosByPath(...)` 是防穿模收口层

强制位移、瞬移、重生、召唤等都会遇到：

- 目标点不可落
- 路径中段穿模

因此 battle 层提供了统一的“沿路径找最后合法点”语义。

迁移时如果只做简单 `teleport(targetPos)`，很容易和 C++ 表现不一致。

---

## 为什么这样设计

### 1. 设计目标一：把移动执行与对象逻辑解耦

`ISSMoveObject` 让移动系统只面对几何与回调接口，而不用知道对象完整类型。

这样做的好处是：

- `CSSGameUnit`、技能位移持有者等都能复用同一套移动基础设施
- 移动算法和对象业务逻辑可以相对独立演进

### 2. 设计目标二：把“求路”和“逐帧执行”分层

A* 负责离线路径规划，MoveMgr 负责运行中逐帧推进。

这使得系统既能：

- 用 A* 找整体方向

又能：

- 在运行时根据动态阻挡、碰撞、位移中断做实时调整

### 3. 设计目标三：用保护性阈值换稳定性

100ms 预检、150ms 失败节流、500ms clamp、远距动态阻挡忽略，这些都不是纯算法需求，而是工程稳态策略。

说明源码核心关切是：

- **在实际战斗 tick 和网络环境下，移动要稳，不要抖。**

### 4. 设计目标四：让技能位移复用同一底层碰撞与落点规则

冲锋、击退、传送如果完全绕开 MoveMgr，会很容易出现：

- 普通走路不会穿墙，技能位移却穿墙
- 终点合法性规则两套口径

所以 C++ 选择让 `CSSSkillEffect_Move` 尽量复用：

- ForceMove
- ResetPos
- GetLastFreePosByPath / GetFirstFreePosByPath

### 5. 可推断的核心设计原则

可以把这套移动系统概括成：

> **A* 负责决定“往哪走”，MoveMgr 负责决定“这一步能不能走、撞了怎么办”，而技能位移只是复用同一套底层移动与落点修正规则。**

---

## 优点 / 局限 / 坑点

### 优点

- **分层明确**：对象接口、移动调度、A* 算法、技能位移桥接分工清楚。
- **稳定性强**：多个节流与预检阈值让战斗中移动更抗抖动。
- **可复用性高**：普通移动与技能位移共享碰撞、落点修正和对象回调语义。
- **性能可控**：动态阻挡离散化、路径缓存、路径压缩都服务于运行时效率。

### 局限

- **源码实现较重**：MoveMgr 既做调度也做大量碰撞和边界处理，函数体长。
- **tri-block 语义不直观**：如果只看 A* 很容易忽略真实移动时还有三角阻挡。
- **路径缓存依赖业务假设**：没有动态阻挡时才缓存，属于经验型优化。
- **算法与工程阈值交织**：不结合实际战斗语义，很难一眼分清哪些是算法、哪些是稳态补丁。

### 迁移时最容易踩的坑

- 只迁移 A*，不迁移 MoveMgr 的 100ms 预检和运行中重寻路
- 把所有动态对象都当阻挡，导致互卡与死锁概率上升
- 漏掉 150ms 失败节流，导致高频重复求路
- 只做格子阻挡，不处理 tri-block，斜角地图会出错
- 技能位移直接改坐标，漏掉 `ResetPos(...)` 和落点修正
- 把路径压缩省略，导致 path 执行和同步点数显著增多

---

## Java 迁移提示

如果 Java 侧要继续对齐这套 C++ 移动与寻路语义，建议优先保住下面几层：

1. **保住“求路”和“逐帧执行”的分层**
   - A* 只负责产出路径
   - movement runtime 负责 heartbeat 推进、碰撞和重寻路

2. **保住三个模式的差异化语义**
   - Dir：即时方向推进 + `TryTurnDir`
   - Tar：A* + 路径 step + 重寻路
   - ForceMove：受控位移 + 可选碰撞 + 结束修正

3. **保住 100ms 起步预检与运行时防穿模修正**
   - 这是移动稳定性的关键，不只是优化项

4. **动态阻挡建议继续沿用“站立对象 -> 阻挡格”思路**
   - 数据结构可工程化调整
   - 但语义要保住

5. **tri-block 至少在真实移动与 ResetPos 阶段要保住精确性**
   - 否则斜角、半格地形很容易出现“看起来能走但实际 C++ 不会走”的差异

6. **技能位移要继续复用同一套 movement / resetPos 规则**
   - 不要单独造一套瞬移/冲锋逻辑口径

7. **优先用定向回归锁边界**
   - 窄通道
   - 动态阻挡
   - 起步即阻挡
   - Tar 遇阻重寻路
   - ForceMove 撞墙
   - ResetPos 落点修正

---

## 源码定位

### 移动系统主干

- `SceneServer/SSBattleMgr/SSMoveMgr.h`
- `SceneServer/SSBattleMgr/SSMoveMgr.cpp`
  - `AskStartMoveDir(...)`
  - `AskStartMoveToTar(...)`
  - `AskStartMoveForced(...)`
  - `OnHeartBeat(...)`
  - `TryMove(...)`
  - `IfStaticImpact(...)`
  - `IfDynamicImpact(...)`
  - `TryTurnDir(...)`
  - `ResetPos(...)`

### 移动对象接口

- `SceneServer/SSBattleMgr/SSMoveObject.h`
  - `ISSMoveObject`
  - `CalculateStepMoveTarget(...)`
  - `Move(...)`

### A* 主干

- `SceneServer/SSBattleMgr/SSAStar.h`
- `SceneServer/SSBattleMgr/SSAStar.cpp`
  - `FindPath(...)`
  - `IfAStarImpact(...)`
  - `SAStarRegionBuffBinaryTree`

### 技能位移桥接

- `SceneServer/SSBattleMgr/SSSkillEffect_Move.cpp`
  - `Begin()`
  - `Update(...)`
  - `StartMove(...)`
  - `StopMove()`
  - `ResetPos(...)`

### Battle 门面与辅助落点修正

- `SceneServer/SSBattleMgr/SSBattle.h`
  - `AskStartMoveToTar(...)`
  - `AskStartMoveDir(...)`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `GetFirstFreePosByPath(...)`
  - `GetLastFreePosByPath(...)`
- `SceneServer/SSBattleMgr/SSAI.cpp`
  - `MoveToTar(...)`
- `SceneServer/SSBattleMgr/SSAI_Hero.cpp`
  - `AskMoveDir(...)`
  - `AskMoveTar(...)`

---

## 一句话记忆法

> **这套移动系统的本质是：`CSSAStar` 决定“路怎么拐”，`CSSMoveMgr` 决定“这一小步能不能迈出去”，而 `CSSSkillEffect_Move` 则把冲锋、击退和传送都收口到同一套碰撞与落点修正规则里。**