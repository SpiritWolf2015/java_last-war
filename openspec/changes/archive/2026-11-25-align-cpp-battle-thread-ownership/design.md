> 2026-11-25 收尾说明：本文件 Context / Decisions / Risks / Open Questions 是 2026-10-30~11-01 的设计快照。决策 1 / 2 描述的「心跳线程只投递 command」「BattleHeartbeatManager 保留周期触发」是 2026-11-01 收口批次的中间形态；最终形态由归档 change `2026-11-16-scene-global-actor-and-di-migration`（tasks 3.1-3.4）演进为「owner 线程 100ms 心跳 tick + `BattleHeartbeatTickSystem` + 删除 `BattleHeartbeatManager` / `processBattleHeartbeat` / `onHeartbeat` / `checkTimeoutBattles`」，判定逻辑逐句保留在 `BattleService.advanceBattlePhase`。本轮按 2026-11-25 代码实证订正生效口径，历史快照保留原文，逐项实证见 tasks.md。

## Context

审计报告（docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md，基准 commit 1cca8d55）给出的事实基线：

- battle 稳态逻辑确实是 owner 线程独占，23 个 volatile 中 18 个判冗余待删、5 个判保留。
- 保留的 5 个里有 4 个（battleFinishSink、BattleSession.battleState、currentBattleTimeMillis、
  BattleLifecycleCoordinator.battleState）只是因为三条越界写入路径还活着；
  第 5 个（BattleActorRuntime.processingThread）是因为赋值晚于 owner 线程启动。
- BattleInfo 内部字段零可见性修饰，却正是被心跳线程与连接线程写改的对象；
  team1Players / team2Players 是非线程安全 ArrayList。

当前三条越界路径（行号实测于基准 commit）：

1. **心跳线程（scene-battle-heartbeat，1s）**：BattleHeartbeatManager.processHeartbeat（:72）
   → BattleService.processBattleHeartbeat（:372）→ handleSelectHeroPhase（:438-440）、
   handleSelectRunePhase（:454-456）、handleLoadingPhase → enterInProgress（:489 → :823-824）、
   handleInProgressPhase（:509 → finishBattle）、onHeartbeat → :590 endBattle；
   并在 bootstrapBattleWorldIfNeeded（:843 起）于心跳线程创建建筑与英雄、注入 battleFinishSink（:865）。
2. **连接线程**：EnhancedBattleSessionManager.startBattle(battleId)（:415）、endBattle（:454 + stop()）、
   removePlayerFromBattle（:207 触发 endBattle）；BattleService.trySelectHero（:321-323）、
   selectRunePage（:429-431）、loadComplete（:1165-1167）。
3. **装配路径**：BattleActorRuntime.java:50 在 Thread.ofVirtual().start(...) 返回之后才赋值
   processingThread；BattleSession.start()（:498）在启动 owner 线程之后调用
   lifecycleCoordinator.onSessionStarted()（:503）。

## Goals / Non-Goals

**Goals:**

- 三条越界写入路径全部收口为 owner 线程写入（外部线程只投递 command）。
- BattleInfo 内部字段在收口后不再被非 owner 线程写入。
- processingThread 消除 null 窗口，不再依赖 volatile 兜底。
- 收口验证通过后，按审计报告清单删除 18 个冗余 volatile。
- 保持对外协议与消息时序语义不变（推进更快更准，但不改消息 ID 与内容）。

**Non-Goals:**

- **不改 battle actor 与每连接线程的创建方式**（A3 已知例外）。
- **不收口 sessionRegistry**（BattleSessionRegistry）的多线程读写——登记为后续议题。
- **不覆盖 battle 域之外的 34 个文件**（GameUnit 30 处 volatile、Hero 8 处、NettyRobotClient 15 处等）。
- **不改 BattleInfo 的字段结构**（只改写入路径），不改协议与线格式。
- 不调整阶段时长配置（battlePhaseDurations 的取值不变）。

## Decisions

**决策 1（修订）：阶段推进逻辑保留在 BattleService，但改由心跳线程「只投递 command」、
在 owner 线程执行；并入 battle 现有 tick 列为后续优化。**
理由：判定逻辑的输入（BattleInfo 状态与 deadline）与输出（状态写入、广播、bootstrap）
全部属于战斗状态，按 spec 必须落在 owner 线程；「改投递」是达成这一目标的最小改动——
判定规则一行不动，只把执行线程换掉，行为等价、回归面最小。
原计划「并入 50ms tick」需要把 BattleService 的阶段逻辑迁移到 session 可达的 system 层
（session 与 BattleService 之间存在依赖方向约束，需要新增注入通道），改动面与回归风险显著更大，
因此降级为后续优化，登记在 Open Questions。

> 2026-11-25 实证订正：最终实现**已**并入 owner 线程心跳节拍，本条「并入 tick 列为后续优化」已不再是开放项——
> `BattleActorRuntime.java:25` `HEARTBEAT_INTERVAL_MS=100L`（`:160`/`:169` 累计触发）→
> `BattleSession.java:2341` `heartbeatTickDelegate.accept(nowMillis)` → `HeartbeatTickDelegate` →
> `BattleHeartbeatTickSystem.tick` → `BattleService.advanceBattlePhase`（判定逻辑逐句保留）；
> 由归档 change `2026-11-16-scene-global-actor-and-di-migration` tasks 3.1-3.4 落地。当前不存在
> 「心跳调度线程遍历战斗投递 command」形态，阶段推进为 owner 线程直调 tick 委托。

**决策 2（修订）：BattleHeartbeatManager 保留周期触发，但不再直改战斗状态。**
心跳线程仍每 1s 遍历战斗，但对每场战斗只 submitCommand；判定与写入全部在 owner 线程完成。
组件不删除（保留巡检与统计日志，避免影响配置与监控入口）。

> 2026-11-25 实证订正：`BattleHeartbeatManager.java`、`BattleService.processBattleHeartbeat`、
> `EnhancedBattleSessionManager.onHeartbeat` / `checkTimeoutBattles` 与 `scene-battle-heartbeat` 调度器
> 已由归档 change `2026-11-16-scene-global-actor-and-di-migration` tasks 3.3 全部删除；
> 当前不存在「保留周期触发但只投递 command」的组件，本条描述仅为 2026-11-01 中间形态留档。

**决策 3：BattleService 的阶段判定逻辑拆为「纯逻辑 + 线程入口」两层。**
handleSelectHeroPhase / handleSelectRunePhase / handleLoadingPhase / handleInProgressPhase
本身只依赖 BattleInfo 与配置，可以原样保留为可由 owner 线程调用的方法；
需要变更的是「谁调用它们」：由心跳线程遍历改为 owner 线程在自己的 battle 上调用。
这样 diff 最小，也不改变判定规则本身。

**决策 4：endBattle / startBattle / removePlayerFromBattle 的状态写入走 command，stop() 保留强 A 形态。**
session.setBattleState 与状态相关的写入改为 submitCommand；
session.stop()（actorRuntime.stop + join）继续由外部线程发起，因为「发起停止并等待线程退出」
本身就是外部职责（BattleSession.stop 已在 :514 用 actorRuntime.stop 收口）。
sessionRegistry 的注册/注销仍在外部线程（登记为后续议题，本次不改）。

**决策 5：processingThread 改为「先持有句柄、再启动」。**
用 Thread.ofVirtual().name(...).unstarted(...) 先拿到 Thread 对象，赋值后再 start()；
这样写点回到 owner 线程启动之前，Thread.start() 自带发布边，字段不再需要 volatile。

**决策 6：删除冗余 volatile 放在本 change 的最后一组 task，且必须在收口验证之后。**
理由：spec 已明确「删 volatile 是收口之后才安全的动作」。同 change 内靠 task 顺序保证，
删除后单独跑定向回归（BattleActorRuntimeTest / BattleLifecycleCoordinatorTest /
BattlePlayerMembershipServiceTest）+ scene-server 全量。

## C++ 对照（考古结论，见 SceneServerAnalysis/details/01）

- 线程拓扑是 N+1：每场战斗经 m_BattleID2ActorIDMap 固定归属一条 actor 线程，独占语义与 Java
  「每战斗一虚拟线程」等价。
- 阶段推进与生命周期都在 actor 线程：OnHeartBeat（SSBattle.cpp:162）跑在 actor 自己的
  100ms 定时器上（BattleLogicThreadActor.cpp:13）；SetBattleState（:145）内联 BroadMsgToGC，
  状态切换与下发同线程完成。
- 结构性隔离：网络线程只按 battleId / (gsid,gcnid) 路由，把字节写进 Buffer 后 Send，
  拿不到 CSSBattle 指针（BattleLogicThreadActor.cpp:155/165）——这就是 C++ 不需要可见性补丁的根因。
- 同步原语实测：实际加锁 0、boost::atomic 1（Lua 配置 once-flag，非战斗状态）、volatile 1
  （SSCfgMgr.h:160 m_IfInitAll，读写同属主线程，实际也冗余）。

**对 Java 的直接结论**：Java 的 volatile 是「用可见性补丁替代结构隔离」的中间态，
C++ 不存在这个中间态；本次把结构补回来，再按清单删补丁。

## Risks / Trade-offs

- **[风险] 阶段推进时序变化**：由 1s 全局调度判定改为 owner 线程 100ms 心跳 tick 判定，推进更早发生
  （allChosen / allSelected / allLoaded / deadline 都是「到点即推进」，语义不变但时刻更贴近真实时刻）。
  → 缓解：判定规则与 broadcastBattleStateChange 的内容不变；用 scene-server 全量测试 +
  联调（选英雄 → 选符文 → 加载 → 开打）确认。
- **[风险] bootstrap 世界改在 owner 线程**：单位创建与 GOAppear 下发与 tick 串行，
  首帧压力集中；C++ 同样是 actor 线程内完成。
  → 缓解：观察联调首帧日志与 GOAppear 时序。
- **[风险] endBattle 走 command 后战斗已停止导致投递失败**：submitCommand 在 !running 时返回 false。
  → 缓解：registry 清理与 BattleInfo 终态写入仍在外部线程，不依赖 command 成功；
  command 只承载 owner 线程侧的 session 状态写入。
- **[风险] 删除 18 个 volatile 后残留未识别的跨线程读**：
  → 缓解：每条严格按审计报告的三要素核对；删除动作单独成 task 并跑定向回归 + 全量。
- **[权衡] 心跳线程退化后可能成为空壳**：保留组件但去掉阶段判定，会增加一层无用代码；
  删除它则可能丢失监控入口。→ 本次先退化保留，任务 1 实测后若确无职责再议删除（登记 Open Question）。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 本 change 只做「收口越界写入 + 按清单删 volatile」一件事，且后者是前者的结果 |
| 2 | 扩展而非修改（OCP） | 触及 | 阶段判定逻辑原样保留，只换调用线程；新增 owner 线程 phase tick 入口 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构变更（GuideBattleSession 的三字段只删 volatile，不改语义） |
| 4 | 依赖接口/抽象（DIP） | 触及 | BattleService 的阶段判定由「被心跳调用」改为「被 owner 线程调用」，依赖方向不变 |
| 5 | 接口精简（ISP） | 不触及 | 无接口变更 |
| 6 | 跨层访问（LoD） | 触及 | 本次正是消除「外部线程跨层直写战斗状态」 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承/组合变更 |
| 8 | BattleSession 只加门禁与单行委托（A1） | 触及 | BattleSession 只新增 phase tick 的单行委托，不承载判定逻辑 |
| 9 | 无 static INSTANCE / getInstance()（A2） | 不触及 | 不涉及单例 |
| 10 | 虚拟线程走 VirtualExecutors（A3） | 触及 | battle actor 与每连接线程属已知例外，不改创建方式；只改状态所有权 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | 与服务发现无关 |
| 12 | 路由唯一归属（A5） | 不触及 | 与消息路由无关 |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 阶段推进归属 owner 线程是 C++ OnHeartBeat 的既有语义 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | 与 ID 分配无关 |
| 15 | 序列化/线格式一致（A8） | 不触及 | 无协议变更 |
| 16 | 只读外部源码（A9） | 不触及 | 只引用既有考古结论 |

## Migration Plan

1. 先收口路径 1（心跳阶段推进）→ 跑定向回归 + 联调确认阶段推进正常。
2. 再收口路径 2（连接线程状态切换与生命周期终止）→ 跑定向回归。
3. 收口路径 3（processingThread null 窗口）。
4. 最后按审计报告清单删除 18 个冗余 volatile → 定向回归 + scene-server 全量测试。
5. 回写 SceneServerAnalysis（details/01 越界写入表更新为已收口、08 对照表补落点），
   并在审计报告中把已删除字段标注为「已删」。
6. 无数据迁移、无协议迁移；回滚方式为整 change revert。

## Open Questions

- 阶段推进并入现有 50ms tick 后，BattleHeartbeatManager 是否还有剩余职责？
  若没有，是保留空壳（监控/配置兼容）还是删除？倾向先保留，联调后另议。
  （2026-11-25 已解答：由归档 change `2026-11-16-scene-global-actor-and-di-migration` tasks 3.3
  直接删除该组件与 `scene-battle-heartbeat` 调度器，未保留空壳；阶段推进改由 owner 线程
  100ms 心跳 tick 驱动，非 50ms tick。本条按只增不改保留原文，以本节订正为准。）
- sessionRegistry（BattleSessionRegistry）被多条线程直接读写，是否按同一口径单线程化？
  本次不覆盖，登记为后续议题（审计报告第 7 节）。
- BattleInfo.playerInfos 的 ConcurrentHashMap 在收口后是否降级为普通 Map？
  取决于是否确认 playerInfos 仍有跨线程写入路径，任务 4 实测后定。
- battle 域之外 34 个文件（GameUnit / Hero / NettyRobotClient 等）按同一口径再走一轮？
  本次不覆盖。
