## 背景与范围

这篇文档专门解释 **C++ SceneServer 中一场 Battle 是怎样被线程驱动、怎样在各个生命周期阶段推进，以及为什么玩家重连后还能重新恢复到当前战斗现场**。

它重点覆盖：

- `BattleLogicThreadActor -> CSSBattleMgr -> CSSBattle` 的心跳驱动链
- `eSSBS_SelectHero / SelectRune / Loading / Playing / Finished` 这套 Battle 生命周期状态机
- `CSSBattle::OnHeartBeat(...)` 与 `DoPlayHeartBeat(...)` 的帧内执行顺序
- `EnterBattle / LeaveBattle / PostMsgToGC_EnterBattleState / UserReconnectToBattleSS` 这些“进场 / 补快照 / 重连恢复”关键入口
- 为什么 C++ 要把战斗主循环、阶段状态机和对象子系统调度统一收敛在 `CSSBattle` 里

本文不展开：

- 单位内部 AI 细节与行为树实现
- 技能效果链、伤害公式和移动 A* 的内部算法
- Java 当前所有 phase/service 的完整实现细节（这里只给迁移提示）

---

## 结论摘要

- **Battle 的真正运行骨架是“battle 线程 actor 定时器 -> `CSSBattleMgr::OnBattleHeartBeat(...)` -> `CSSBattle::OnHeartBeat(...)`”。** 外层负责串行调度，内层负责单场语义推进。
- **`CSSBattle` 不是单纯的数据容器，而是“状态机 + 子系统装配点 + 对外 Ask 门面 + 广播中心”的合体。**
- **生命周期推进分成两个层次：** 外层是 `SelectHero -> SelectRune -> Loading -> Playing -> Finished` 的阶段状态机，内层是 `Playing` 阶段每 tick 的战斗流水线。
- **`DoPlayHeartBeat(...)` 的帧内顺序非常关键：`move -> unit/AI -> effect -> passive -> sight`。** 这决定了本帧移动、AI 决策、技能生效和 AOI 广播的先后关系。
- **`Playing` 之前的阶段主要做“选人 / 选符文 / 加载完成”收敛，`Playing` 之后才真正开始对象心跳和系统流水线。**
- **重连恢复不是一个单独大系统，而是由 `PostMsgToGC_EnterBattleState(...)`、`NotifyReconnectInfo`、`UserReconnectToBattleSS(...)`、AOI 补发与私有状态补发共同拼出来的一套过程。**
- **`CSSBattleMgr` 的职责是“批量调度和回收 battle”，不是具体执行业务。** 真正的游戏语义仍集中在 `CSSBattle` 内部。
- **从迁移视角看，Battle 生命周期最需要保住的不是类名，而是时序：线程内串行、固定 tick、阶段状态收敛、Playing 阶段固定系统顺序、重连时分层补快照。**

---

## 关键类与职责

### 1. `BattleLogicThreadActor`

这是更外层的 battle 逻辑线程壳。

它的关键职责是：

- 为 battle 逻辑创建独立 actor 运行环境
- 在 actor 定时器里周期性驱动 `CSSBattleMgr::OnBattleHeartBeat(...)`
- 确保一个 actor 内的 battle 逻辑以串行方式推进

最重要的信息不是它做了多少业务，而是它定义了 **battle 逻辑一定跑在固定线程节拍里** 这个前提。

### 2. `CSSBattleMgr`

battle 管理器，主要保存：

- `m_cAllBattleMap`
- 各类来自 GC/CS 的消息 handler 映射
- battle 的创建、查找、结束回收逻辑

它的关键职责是：

- 把外部消息转发到具体 `CSSBattle::Ask*`
- 在每次 heartbeat 中遍历所有 battle
- 对结束态 battle 做移除与销毁

所以 `CSSBattleMgr` 更像：

- **battle 调度与路由中心**
- 而不是战斗业务实现体

### 3. `CSSBattle`

这是单场战斗的核心容器。

它内部同时承载：

- 生命周期状态：`m_eBattleState`
- 玩家与座位：`m_asBattleUserInfo`
- 战斗对象：`m_cGameObjectMap`
- 子系统：
  - `m_pMoveMgr`
  - `m_pEffectMgr`
  - `m_pPassiveSkillMgr`
  - `m_pSightMgr`
- Ask 门面：移动、攻击、选人、符文、复活等
- 广播与同步：战斗状态、快照、结算、重连补发

它本质上是：

- **单场 battle 的运行时聚合根**

### 4. `SBattleUserInfo`

这是 Battle 内玩家运行态的重要结构。

它负责承载：

- 玩家是否 AI
- 是否选完英雄/符文
- 是否加载完成
- 是否在线/断线/重连
- 座位、用户指针、英雄关联等

很多 phase 收敛逻辑本质上都围绕这份结构展开。

### 5. `CSSGameObject / CSSGameUnit / CSSHero / CSSNPC`

这是战斗对象层。

在 Battle 主循环里，它们通过：

- `iterObj->second->OnHeartBeat(...)`

参与每帧执行。

其中：

- `CSSGameUnit` 是通用单位心跳壳
- `CSSHero` / `CSSNPC` 分别承载玩家英雄、怪物/建筑/兵线等具体语义

### 6. `SSBattle_MsgPoster` 相关函数族

虽然不是单独类，但 `PostMsgToGC_* / BroadMsgToGC_* / SyncMsgToGC_*` 这组函数是 Battle 生命周期不可分的一部分。

因为在 C++ 里：

- 状态推进不是“只改内存状态”
- 而是 **状态切换 + 协议快照 + watcher/玩家同步** 一起发生

---

## 核心函数与调用链

### 1. battle 线程驱动主链

`BattleLogicThreadActor` 定时器
→ `CSSBattleMgr::OnBattleHeartBeat(tUTCMilsec, tTickSpan)`
→ 遍历 `m_cAllBattleMap`
→ `battle->OnHeartBeat(tUTCMilsec, tTickSpan)`
→ 若 battle 已结束则移除并销毁

这条链说明：

- battle 逻辑天然被放在串行 heartbeat 里执行
- 不是外部消息一来就并发打进具体对象
- 所有业务动作最终都在 battle tick 或 battle 线程消息上下文中收口

### 2. 单场生命周期推进主链

`CSSBattle::OnHeartBeat(tUTCMilsec, tTickSpan)`
→ `CheckPlayTimeout(...)`
→ `CheckSelectHeroTimeout(...)`
→ `CheckSelectRuneTimeout(...)`
→ `CheckLoadingTimeOut(...)`
→ `DoPlayHeartBeat(...)`

这里最重要的语义是：

- **phase timeout 检查始终先于 Playing 主流水线**
- 所以 battle 每帧先做“阶段是否需要推进/结束”的判断
- 只有条件满足后，才真正跑战斗内对象与子系统逻辑

### 3. `SetBattleState(...)` 状态切换主链

`CheckSelectHeroTimeout / CheckSelectRuneTimeout / CheckLoadingTimeOut / Finish`
→ `SetBattleState(newState, ifSendToClient)`
→ 更新 `m_eBattleState` 与 `m_tBattleStateTime`
→ 计算当前阶段剩余时间
→ 下发 `BattleStateChange`

这表明 C++ 的 battle state 不是“仅供内部条件判断”的标志位，而是：

- **服务器推进阶段的权威状态**
- 同时也是客户端 UI/表现切换的协议依据

### 4. `Playing` 阶段主循环

`CSSBattle::DoPlayHeartBeat(tUTCMilsec, tTickSpan)`
→ 若 `m_eBattleState != eSSBS_Playing` 直接返回
→ `m_pMoveMgr->OnHeartBeat(...)`
→ 遍历全部 `GameObject` 执行 `OnHeartBeat(...)`
→ `m_pEffectMgr->OnHeartBeat(...)`
→ `m_pPassiveSkillMgr->OnHeartBeat(...)`
→ `m_pSightMgr->OnHeartBeat(...)`
→ 处理过期对象、刷怪、脚本等后续逻辑

这条链是 Battle 主循环最核心的时序事实：

- **move 在最前面**：先更新本帧位置和碰撞结果
- **unit/AI 在其后**：单位基于最新位置做决策、施法与动作切换
- **effect 再往后**：本帧产生的技能效果链开始推进
- **passive 紧接 effect**：消费命中/受击等事件触发后续被动
- **sight 最后**：把这一帧已经稳定下来的对象状态做可见性 diff 和补发

### 5. 进入战场主链

`CSSBattle::EnterBattle(CSSGameUnit *pcGO, pos, dir)`
→ 找可落点 / 修正出生点
→ 加入 `m_cGameObjectMap`
→ 加入 sight object / sight light
→ 加入 move object
→ 若是 hero 再做额外初始化

这说明对象真正“进入战场”不是简单插进一个 map，而是同时挂进：

- battle 对象表
- AOI/视野系统
- 移动/碰撞系统
- hero/NPC 专属运行态

### 6. 离开战场主链

`CSSBattle::LeaveBattle(CSSGameUnit *pcGO)`
→ 移除 sight light
→ 移除 sight object
→ 移除 move/collision 对象
→ 从 battle 容器中擦除

这一顺序说明：

- battle 对象离场首先要从“被别人看到 / 影响可见性”的系统里摘掉
- 再去处理碰撞与对象生命周期

### 7. 玩家进入战斗快照主链

`AskEnterBattle` 相关入口
→ `PostMsgToGC_EnterBattleState(CSSUser* pcUser, clientTime)`
→ 发送 `HeroList`
→ 发送 `BattleStateChange`
→ 在 Select 阶段补发已选/尝试选英雄信息
→ 在 Playing 阶段根据在线状态、AI 替身、重连标记做后续处理

这条链解决的是：

- **玩家刚进战斗时怎样拿到当前 battle 的“阶段快照”**
- 它不是世界快照全量恢复，而是阶段级与 hero 列表级快照

### 8. 重连恢复主链

`ReportLoadBattleComplete` 或玩家重新进入 battle
→ `PostMsgToGC_EnterBattleState(...)`
→ `NotifyReconnectInfo` / `PostMsgToGC_NotifyReconnectInfo(...)`
→ `CSSBattle::UserReconnectToBattleSS(piUser)`
→ 重建 AOI watcher
→ 补发当前可见对象与私有英雄状态
→ 恢复离线时间、AI 托管切换等运行态

这说明重连不是单一函数干完全部事，而是：

- **阶段快照补发**
- **可见对象世界快照补发**
- **玩家私有状态补发**
- **battle user runtime 收口**

共同完成的。

### 9. 外部输入进入 Battle 的 Ask 门面主链

`CSSBattleMgr::OnMsgFromGC_*`
→ 找到对应 battle
→ `CSSBattle::AskMoveDir / AskMoveTar / AskUseSkill / AskAttack / AskSelectHero / AskSelectRunePage / AskRebornHero ...`
→ 再分发给 Hero / AI / Move / Skill / 生命周期逻辑

所以 Battle 还是：

- **玩家外部输入的 battle 线程边界门面**

---

## 算法语义 / 技术细节

### 1. 生命周期状态机与战斗主循环是两层语义

最容易混淆的一点是：

- `SelectHero / SelectRune / Loading / Playing / Finished`
- 和 `Playing` 内每帧 `move -> unit -> effect -> passive -> sight`

这两者不是同一层。

更准确地说：

- 前者决定 **battle 处于哪个大阶段**
- 后者决定 **Playing 阶段每一帧怎样推进内部系统**

### 2. `OnHeartBeat(...)` 先查超时再跑 battle 内流水线

这使得阶段切换是 battle 主循环的前置条件。

带来的结果是：

- 如果加载超时，本帧就可以切进 `Playing`
- 如果 battle 总时长超时，本帧可以直接结束
- 不需要等到下一帧再做状态推进

### 3. `DoPlayHeartBeat(...)` 的顺序是强语义，不是随意排列

这一顺序背后的含义分别是：

- `move`：先把物体位置、阻挡和位移结果稳定下来
- `unit/AI`：基于最新位置决定追击、施法、回血、状态切换
- `effect`：本帧技能效果链再推进，确保 effect 消费的是“这一帧最新决策”
- `passive`：让命中/受击/释放等触发在 effect 之后结算
- `sight`：最后统一把动作、血量、对象出现/消失等结果同步出去

如果顺序变了，就可能出现：

- 视野先广播了旧位置
- 被动先于 effect 触发
- 技能看到的是上帧状态而不是本帧移动后的状态

### 4. 选人、符文、加载阶段本质都是“收敛阶段”

这些阶段的共同点不是玩法，而是：

- 等待全员完成某件前置操作
- 或在超时后由服务端兜底推进

例如：

- 选人超时后随机补英雄
- 选符文超时后直接推进
- 加载超时或全员加载完成后进入 `Playing`

所以这些 phase 更像：

- **开战前收敛流程**
- 而不是真正的战斗行为本体

### 5. `SBattleUserInfo` 是 Battle 阶段收敛的真实数据基础

battle 的很多条件判断都不直接扫 hero 或客户端状态，而是看 `SBattleUserInfo`：

- 是否 AI
- 是否已选英雄
- 是否已加载
- 是否在线
- 是否要重连恢复

这说明在 Battle 设计里：

- **用户运行态是 phase 状态机的第一手事实来源**

### 6. 重连恢复采用“阶段快照 + 世界快照 + 私有快照”分层补发

从 C++ 源码行为看，重连并不是一次全量序列化整个 world。

它更像拆成三层：

1. **阶段快照**
   - 当前 battle 处于哪个 state
   - 剩余阶段时间是多少
   - 当前英雄列表和选择态如何
2. **世界快照**
   - 当前自己能看到哪些对象
   - 这些对象的 appear/state/heroinfo 是否需要补发
3. **私有快照**
   - 自己英雄的 Fury、技能、物品、吸附、重生时间等

这是一种很典型的工程化拆层：

- 阶段信息和世界信息解耦
- watcher AOI 复用现有视野链路
- 私有状态单独补，避免混进公共广播

### 7. Battle 线程模型的关键不是 tick 数值，而是串行语义

C++ 当前用 actor 定时器周期驱动 battle heartbeat，常见实现里是 100ms。

但真正不能丢的是：

- **同一场 battle 的逻辑必须串行推进**
- 消息与 tick 必须在 battle 线程边界内收口

迁移时 tick 间隔可以工程化调整，但串行语义不能丢。

### 8. `CSSBattleMgr` 负责的是“多 battle 调度”，不是内部时序细节

这点很重要，因为很容易把 battle 生命周期逻辑误以为在 manager 层。

其实：

- manager 负责遍历、转发、回收
- 单场语义、状态推进、系统顺序都在 `CSSBattle`

### 9. 进入战场 / 离开战场顺序体现了 Battle 对子系统耦合关系

一个单位要想真正“存在于 battle 世界里”，它必须同时加入：

- battle 对象表
- sight 系统
- move 系统

而离场时则需要按相反语义逐层摘除。

这说明 `CSSBattle` 本质上是：

- **多个系统共享同一对象生命周期的协调器**

---

## 为什么这样设计

### 1. 设计目标一：把单场 battle 的所有关键时序收拢到一个聚合根

Battle 生命周期、对象表、消息同步、移动/效果/被动/视野系统，本来都可能散落在不同管理器里。

但 C++ 选择让 `CSSBattle` 成为统一聚合点，好处是：

- 每帧时序一眼能看清
- 单场 battle 的上下文天然集中
- 外部消息有稳定入口

### 2. 设计目标二：把 phase 状态机与对象主循环统一到同一个 heartbeat

这样做的收益是：

- 阶段推进和对象运行不需要两个独立定时器
- timeout 和主战斗 tick 使用同一时间基准
- 更容易保证“本帧切状态、本帧开始生效”的一致性

### 3. 设计目标三：把公共子系统编排成固定战斗流水线

`move -> unit -> effect -> passive -> sight` 这种固定顺序，本质上是在避免跨系统互相抢时序。

也就是说，源码更关心：

- 本帧谁先决策
- 谁消费谁的结果
- 谁最后对外同步

### 4. 设计目标四：重连尽量复用现有系统，而不是单独再造一套恢复引擎

C++ 没有把重连做成一个“全量 world serialize/deserialize”系统，而是复用了：

- battle 阶段快照下发
- AOI appear 补发
- 英雄私有状态通知

这样做的优点是：

- 复用现有协议与同步链
- 改动点相对收敛
- 新增对象类型时更容易自动纳入恢复链

### 5. 可推断的核心设计原则

可以把 Battle 生命周期设计概括成：

> **外层用 battle actor 保证单线程串行，内层用 `CSSBattle` 统一 phase 状态机、对象生命周期和各子系统 heartbeat 顺序，再通过消息快照把阶段与世界状态同步给客户端。**

---

## 优点 / 局限 / 坑点

### 优点

- **时序集中**：单场 battle 的阶段推进和系统顺序都能在 `CSSBattle` 里找到。
- **线程语义清晰**：battle actor + manager + battle 的层次比较稳定。
- **重连可复用性高**：通过快照补发与 AOI 复用，恢复链路不需要完全独立实现。
- **phase 和 gameplay 一致性好**：同一个 heartbeat 即能做超时推进，也能做真正战斗逻辑。

### 局限

- **`CSSBattle` 体量大、职责重**：状态机、对象容器、系统编排、广播、Ask 门面都堆在一起。
- **源码入口分散在多个 cpp**：`SSBattle.cpp / Scene / AskHandler / MsgPoster` 需要一起看才能完整理解。
- **重连恢复比较隐式**：不是一个明确的“恢复总控”类，而是多段逻辑拼出来的。
- **阶段状态和对象运行态耦合深**：修改 phase 行为容易影响下游广播和对象初始化。

### 迁移时最容易踩的坑

- 只迁移 phase 枚举，不迁移 `OnHeartBeat(...)` 的先后顺序
- 把 `move -> unit -> effect -> passive -> sight` 的时序打乱
- 把重连理解成“只补阶段状态”，漏掉 AOI/world/private 三层快照
- 把 `CSSBattleMgr` 误当成主要业务层，忽略 `CSSBattle` 才是语义核心
- 进入战场时只加对象表，不同步接入 sight/move 等子系统
- 在 Java 或其他实现里把 battle 线程边界做散，导致命令和 tick 交错顺序失控

---

## Java 迁移提示

如果 Java 侧要继续对齐这套 C++ Battle 生命周期语义，建议优先保住下面几层：

1. **保住单 battle 串行执行模型**
   - 不一定非要 actor + 100ms
   - 但同一场 battle 的消息和 tick 必须在线程边界内串行收口

2. **保住 phase 状态机和 tick 主循环的两层结构**
   - `SelectHero / SelectRune / Loading / Playing / Finished`
   - `Playing` 内 `move -> unit -> effect -> passive -> sight`

3. **保住 `Playing` 阶段的系统顺序**
   - 这比某个 manager/类名是否一致更重要

4. **保住进入战场与离开战场的多系统挂接顺序**
   - 对象必须同时接进 world object、sight、movement 等运行态

5. **重连要拆成三层补发**
   - 阶段快照
   - 世界/AOI 快照
   - 玩家私有英雄快照

6. **把 `CSSBattle` 的大容器职责工程化拆分时，要保留统一编排点**
   - Java 可以拆成 coordinator/system/service
   - 但最后仍要有一个 battle 级总控把 phase、tick、广播时序统一起来

7. **不要为了工程解耦而丢失“本帧切状态、本帧生效”的语义**
   - 例如 loading 切 playing 后，应在同一主循环语义下进入 battle tick

---

## 源码定位

### battle 线程与调度入口

- `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp`
  - actor 定时器驱动 `CSSBattleMgr::OnBattleHeartBeat(...)`
- `SceneServer/SSBattleMgr/SSBattleMgr.cpp`
  - `OnBattleHeartBeat(...)`

### 单场 battle 生命周期主干

- `SceneServer/SSBattleMgr/SSBattle.h`
  - `ESSBattleState`
  - `OnHeartBeat(...)`
  - `DoPlayHeartBeat(...)`
  - `SetBattleState(...)`
  - `Finish(...)`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `OnHeartBeat(...)`
  - `CheckSelectHeroTimeout(...)`
  - `CheckSelectRuneTimeout(...)`
  - `CheckLoadingTimeOut(...)`
  - `DoPlayHeartBeat(...)`
  - `UserReconnectToBattleSS(...)`

### 对象进出战场

- `SceneServer/SSBattleMgr/SSBattle_Scene.cpp`
  - `EnterBattle(...)`
  - `LeaveBattle(...)`
  - `ResetPos(...)`

### 外部请求入口

- `SceneServer/SSBattleMgr/SSBattle_AskHandler.cpp`
  - `AskMoveDir(...)`
  - `AskMoveTar(...)`
  - `AskUseSkill(...)`
  - `AskAttack(...)`
  - `AskRebornHero(...)`
  - `AskSelectHero(...)`
  - `AskSelectRunePage(...)`

### 广播与重连补发

- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
  - `PostMsgToGC_EnterBattleState(...)`
  - `PostMsgToGC_NotifyReconnectInfo(...)`
  - `PostMsgToGC_BattleResult(...)`
  - `PostMsgToCS_BattleEnd(...)`

---

## 一句话记忆法

> **Battle 生命周期的本质是：外层 actor 定时驱动单线程 battle，内层 `CSSBattle` 先推进 phase 状态机，再在 `Playing` 阶段按 `move -> unit/AI -> effect -> passive -> sight` 的固定顺序跑完整场战斗，并在进入战场与重连时用分层快照把状态补给客户端。**