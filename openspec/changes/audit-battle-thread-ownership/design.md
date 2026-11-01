## Context

当前 battle 域的并发模型是**事实上的**而非**成文的**：

- **稳态**：每场战斗一条 battle actor 虚拟线程，所有 GC 驱动业务经 `battleCommandExecutor.executeInBattle`
  落到该线程（`BattlePhaseAppService` / `BattleCombatAppService` / `BattleMovementAppService` /
  `BattleGoodsService` / `BattleSpecialActionAppService` / `BattleRecoveryAppService` 全部走这条通道）。
  这一段**确实没有并发**，用户的直觉是对的。
- **生命周期与阶段推进**：三条路径绕过了上面这条通道，直接在别的线程上写战斗状态：
  1. **装配/刷新路径**：CS 下发 `CreateBattle` 由 `ss-Session-N` 连接虚拟线程（`ServerSession.java:206`）执行，
     经 `BattleSessionRuntimeFactory` 写 `battleInfo` / `mapId` / `navMap`；其中 `refreshExistingRuntime`
     （`EnhancedBattleSessionManager.java:77`）会在**战斗已运行**后重设这三个字段。
  2. **心跳阶段推进路径**：`scene-battle-heartbeat` 1s 调度线程（`BattleHeartbeatManager.java:46`）执行
     `BattleService.processBattleHeartbeat`，直接改 `BattleInfo` 的阶段状态与截止时间
     （`BattleService.java:483/502/852`），并驱动 `bootstrapBattleWorldIfNeeded`。
  3. **生命周期终止路径**：`endBattle` / `removePlayerFromBattle`（`EnhancedBattleSessionManager.java:455/479`）
     在连接线程上写 `battleState` 并 `stop()`。

`volatile` 就是在这三条路径存在的前提下被逐步加上的（git 考古：`volatile GridNavMap` 随 `45d757e2` 地图注入引入、
`volatile Integer mapId` 随 `cb9d3c83` 机器人 AI 引入，都是顺手的防御性写法）。

**关键判断**：`volatile` 既没保护住真正被跨线程写的东西（`BattleInfo` 内部 20+ 字段零 `volatile`），
又让稳态路径背上了不必要的内存语义开销和认知负担。本 change 只做审计与立规范，不动行为。

## Goals / Non-Goals

**Goals:**

- 把“battle 状态由谁写”从口头约定变成可判定的成文规则（新 spec `battle-thread-ownership`）。
- 给出 battle 域 `volatile` 字段的**逐字段分类清单**（保留 / 冗余待删 / 改为 command 收口），带判定依据。
- 登记三条越界写入路径的**缺口清单**（入口、执行线程、被写状态、风险等级、收口方向）。
- 让后续“删 `volatile`”、“收口越界写入”两类 change 有据可依，不必重新考古。

**Non-Goals:**

- **不删除任何 `volatile` 字段**，不改任何控制流、协议与运行时行为。
- **不收口越界写入**（不改心跳线程、不改装配路径、不改 `endBattle`），只登记。
- **不改动 `BattleInfo` 的字段结构或可见性修饰**。
- **不覆盖 battle 域之外的 `volatile`**（`GameUnit` 30 处、`NettyRobotClient` 15 处、`Hero` 8 处等 34 个文件），
  本次按用户确认只锁 battle 域。
- **不涉及 C++ 语义移植**，不回写 `SceneServerAnalysis`。

## Decisions

**决策 1：先立规范 + 出清单，收口留后续 change。**
理由：三条越界路径都活着，其中 `refreshExistingRuntime` 是后加的——说明“不要越界写”没有执行点，
先改代码也挡不住下一条路径。而“删 `volatile`”是**收口之后**才安全的动作：
只要越界写入还在，删掉 `volatile` 就会把一个“可能读到旧值”的隐患变成确定的数据竞争。
因此顺序固定为：立规范 → 收口越界写入 → 按清单删冗余 `volatile`。

**决策 2：分类口径用“发布边”而不是“感觉有没有并发”。**
判定 `volatile` 是否必要，只看两件事：① 写与读是否落在不同线程；② 两者之间是否已有发布边。
装配期写入发生在 owner 线程启动之前，`Thread.start()` 已建立发布边 → 判“冗余待删”；
`refreshExistingRuntime` 的无同步运行期写入 → 判“应改为 command 收口”。
替代方案（全部保留 `volatile`）被否决：它会让稳态路径继续背上无意义的开销，
并掩盖 `BattleInfo` 内部字段完全没有保护这一真问题。

**C++ 侧证据（见下节「C++ 对照」）**：`refreshExistingRuntime` 这类运行期重装配在 C++ 没有对应物
（`SSBattleMgr_CSMsg.cpp:37-41` 对已存在 battleId 直接拒绝重建），所以这条路径属于 Java 自造——
删掉它，三个 `volatile` 就全部退化为纯冗余。

**决策 3：`volatile` 引用不等于对象线程安全，单列一条需求。**
`BattleInfo` 是被 `volatile` 字段引用的对象，其内部字段被心跳线程写却零可见性修饰——
这是本次审计最有价值的发现，必须写成显式需求，否则下次还会有人认为“外层加了 `volatile` 就安全了”。

**决策 4：规范落点是 openspec spec，不新写代码级执行点。**
理由：本次范围内没有可自动判定的代码钩子（线程归属无法靠静态检查枚举），
先由 spec 承载判定口径，评审时人工核对；后续若收口完成，再评估是否补检查脚本。

## C++ 对照：老服的线程设计（考古结论）

结论先行：C++ 的答案与 Java 相反——**生命周期与阶段推进全在 battle 所属线程内**，
且 C++ 全库不用 `volatile` 兜底。所有路径均取自 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/`。

### C++ 的线程模型是 N+1，不是“每战斗一线程”

- **主线程**：`CSSWorkThreadMgr::Update()`（`SSBattleMgr/SSWorkThreadMgr.cpp:241`）只做三件事——
  网络 IO、`CheckDelBattleCallbackQueue()`、主线程定时器（CS ping、profile 上报），然后 `Sleep(1)`。
- **N 个逻辑线程**：`Start()`（同文件 `:88`）按 CPU 核数建 N 个 `BattleLogicThreadActor`，
  每个 = `Active`（线程 + 队列 + **自己的 Timer**）+ 自己的 `CSSBattleMgr`（承载多场战斗）。
- **战斗固定归属**：`m_BattleID2ActorIDMap` 把 battleId 绑到 actor，创建时 `GetMiniLoadActor()` 选最闲的；
  之后该 battle 的所有消息都投给同一个 actor → **一场战斗永远落在同一条线程**
  （线程复用，但独占语义与 Java「每战斗一虚拟线程」等价）。

### 结构性隔离：网络线程物理上拿不到战斗对象

`BattleLogicThreadActor.cpp:155/165`：网络线程只按 battleId / `(gsid,gcnid)` 做路由，
把 `[msgid][len][payload]` 写进 `Buffer` 后 `m_pActive->Send()`；
逻辑线程 `Handler()` 解码后才调 `m_pBattleMgr->OnMsgFromCS` / `OnMsgFromGS_ReportGCMsg`。
**网络线程手上只有一个 Buffer，拿不到 `CSSBattle` 指针**——这就是 C++ 不需要可见性补丁的根因。

### 阶段推进与生命周期都在 actor 线程

- actor 构造时注册**自己的** 100ms 定时器（`BattleLogicThreadActor.cpp:13`），
  挂在该 actor 的 `m_ThreadTimer` 上，由 `Active::RunWithUpdate()` 内的 `m_ThreadTimer.Run()`
  （`ELogging/ELogging/SSActive.cpp:181`）驱动 → 心跳跑在 actor 线程，不是全局调度线程。
- `SSBattle.cpp:162 OnHeartBeat` → `CheckPlayTimeout` / `CheckSelectHeroTimeout` /
  `CheckSelectRuneTimeout` / `CheckLoadingTimeOut` / `DoPlayHeartBeat`；
  `SetBattleState()`（`:145`）内联 `BroadMsgToGC`，同一线程完成状态切换与下发。
- 业务定时器靠 `AddTimer/RemoveTimer` → `GetActorByThreaID()`（`SSWorkThreadMgr.cpp:301-306`）
  按当前线程取所属 actor → 定时器天然归属 actor 线程。
- 结束与销毁：`Finish()`（`:635`）置终态；析构里 `NotifyDelBattle(battleId)`（`:76`）
  **只 push 一个 int64 到 `concurrent_queue`**，真正的路由表清理由主线程 `CheckDelBattleCallbackQueue()`（`:325`）做；
  battle 对象的 `erase` + `delete` 也在心跳迭代内完成（`SSBattleMgr.cpp:105-106`）。

### 同步原语清点（261 个 SceneServer 源文件全量 grep）

| 原语 | 出现次数 | 说明 |
|---|---|---|
| `mutex` | 0（仅 `SSObjectPool.h:5` 一处 include，无实际使用） | 战斗逻辑层完全没有锁 |
| `atomic` | **1** | `SSBattle_Script.h:27` / `.cpp:18` 的 `boost::atomic<bool> m_IfInitAllCfg`（Lua 配置初始化 once-flag，非战斗状态）；战斗逻辑层仍为零 |
| `boost::thread` | 0 | 建线程只在 `ELogging/ELogging/SSActive.cpp` |
| `volatile` | **1** | `SSCfgMgr.h:160 m_IfInitAll`；其唯一调用点（`:264`）与设置点（`:268`）同属主线程，实际也冗余 |

真正需要跨线程的地方全在基础设施层：`Active` 用 `concurrent_queue` + mutex/condvar +
`boost::atomic<int> m_PendingWorkNum`；删战斗队列是 `concurrent_queue<INT64>`；
网络层 `Share/Net/INetSession.h:103 volatile bool mIsLogicClosed`。

### 对 Java 的三条直接结论

1. **`refreshExistingRuntime` 无 C++ 对应物**：`SSBattleMgr_CSMsg.cpp:37-41` 对已存在的 battleId
   **拒绝重建**（记 warning 并返回 `eEc_existBattle`）。Java 的运行期重装配是自造路径，
   也正是 `navMap` / `mapId` / `battleInfo` 三个 `volatile` 唯一站得住脚的理由。
   收口方向：按 C++ 拒绝重复 `CreateBattle`，而不是保留 `volatile`。
2. **心跳应改为 battle 线程自带定时器**（C++：每 actor 100ms），而不是用全局 1s 调度线程
   扫全部战斗并直接改写 `BattleInfo`。
3. **Java 的 `volatile` 是“用可见性补丁替代结构隔离”**，C++ 不存在这个中间态。

## Risks / Trade-offs

- **[风险] 清单与代码脱节**：分类清单是快照，代码改动后可能失效。
  → 缓解：spec 要求新增 `volatile` 必须同时登记分类；清单标注审计基准 commit。
- **[风险] 只登记不收口，越界写入继续存在**：本次不降低也不提高现有风险等级。
  → 缓解：缺口清单逐条标注风险等级与收口方向，并作为后续 change 的输入；
  spec 明确“已登记缺口在收口前不得新增同类路径”。
- **[风险] 分类误判**：某字段实际有跨线程读但被判为“冗余待删”，后续删除引入数据竞争。
  → 缓解：每条分类必须写出“写线程 / 读线程 / 发布边”三要素，删除动作单独成 change 并跑定向回归。
- **[权衡] 不删 `volatile` 意味着本次没有性能收益**：
  收益在可判定性与后续收口的前置条件，不在本次的运行时表现。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 本 change 只做“审计 + 立规范”一件事；收口与删字段被明确划出范围 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `battle-thread-ownership` spec，不修改既有 spec 的需求 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构变更 |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 无依赖方向变更 |
| 5 | 接口精简（ISP） | 不触及 | 无接口变更 |
| 6 | 跨层访问（LoD） | 触及 | 越界写入本质上是跨层直写状态；本 change 用 spec 明令禁止并登记现存越界 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承/组合变更 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 触及 | 与本 change 同源：`BattleSession` 的线程门禁需要可判定口径；本 change 为其提供事实基线，不向 `BattleSession` 塞业务逻辑 |
| 9 | 无 `static INSTANCE` / `getInstance()`（A2） | 不触及 | 不涉及单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 触及 | battle actor 线程与每连接线程属于该规则的已知例外；本 change 明确这两类例外的**状态所有权边界**，不改其创建方式 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | 与服务发现无关 |
| 12 | 路由唯一归属（A5） | 不触及 | 与消息路由无关 |
| 13 | 完整复刻 C++ 语义（A6） | 不触及 | 非移植类改动 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | 与 ID 分配无关 |
| 15 | 序列化/线格式一致（A8） | 不触及 | 无协议变更 |
| 16 | 只读外部源码（A9） | 不触及 | 本次引用 C++/Unity 仅限既有考古结论，不写入 |

## Migration Plan

1. 本 change 只新增 `openspec/specs/battle-thread-ownership/` 下的 spec 与一份审计报告文档，无代码迁移。
2. 无回滚需求：不产生运行时行为变更；若需撤回，删除 change 目录与 spec 目录即可。
3. 后续（不在本 change 范围）：按缺口清单逐条收口越界写入 → 按分类清单删除冗余 `volatile` → 跑定向回归。

## Open Questions

- **（原 Q1 已由 C++ 考古回答）**：`bootstrapBattleWorldIfNeeded` 在 C++ 对应
  `CSSBattle::OnHeartBeat` 内的 `CheckLoadingTimeOut` → 建建筑/英雄全在 actor 线程。**结论：整体搬进 owner 线程**，
  不再作为 open question。
- **（原 Q2 已由 C++ 考古回答）**：C++ 对重复 `CreateBattle` 是**拒绝**（`eEc_existBattle`），
  `refreshExistingRuntime` 无对应物。**结论：删除该路径**，不再作为 open question。
- **新**：C++ 的路由表（`m_BattleID2ActorIDMap` / `m_User2ActorMapByGuid` / `m_User2ActorMapByNetInfo`）
  由主线程独占、战斗线程只 push battleId 让它清理。Java 的 `sessionRegistry` 被多条线程直接读写，
  是否也要按同一口径单线程化？本 change 不覆盖，登记为后续议题。
- **新**：C++ 的心跳是 100ms/actor，Java battle tick 是 50ms（20Hz）。
  收口时 phase-check 用哪个周期（独立 100ms 定时器 vs 并入现有 tick）待定。
- battle 域之外的 34 个文件（`GameUnit` / `Hero` / `NettyRobotClient` 等）是否按同一口径再走一轮？
  本次按用户确认不覆盖。

## 审计基准订正（2026-11-01，基准 commit 1cca8d55）

实施 tasks 2.x / 3.x / 4.x 时复核发现，本 design 写作时的两条前提已随后续 change 变化，按事实订正：

1. **refreshExistingRuntime 已从代码中删除**（归档 change 2026-10-31-align-cpp-reject-duplicate-create-battle）。
   当前全库 grep 该符号在 Java 源码零命中；EnhancedBattleSessionManager.createBattleWithId（:75-84）
   对已存在 battleId 直接 warn 并返回既有 BattleInfo。
   → Context 第 1 条越界路径与决策 2 中「运行期重装配是 navMap / mapId / battleInfo 唯一站得住脚的理由」
   已失效；这三个 volatile 因此退化为纯冗余（审计报告清单 1 / 2 / 3）。
2. **缺口 3.1 的风险等级由「中」下调为「低」**：装配期写入仍存在，但运行期重装配已不存在；
   剩余风险集中在 processingThread 的 null 窗口（审计报告缺口 1）。

逐字段分类清单与缺口清单的完整结论见 docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md。

