> 2026-11-25 收尾说明：本文件 Why / What Changes / Impact 是 2026-10-30~11-01 的考古与设计快照。其中描述的「1s 全局心跳调度线程遍历战斗直改状态」是收口前的形态；「心跳调度线程只负责投递 command」是 2026-11-01 收口批次的中间形态。当前（2026-11-25）最终形态为：阶段推进由 owner 线程 100ms 心跳 tick 驱动 `battle/system/BattleHeartbeatTickSystem.java` → `BattleService.advanceBattlePhase`（装配见 `BattleSessionRuntimeFactory.java:189-193`），进程级 `BattleHeartbeatManager` 与 `scene-battle-heartbeat` 调度器已由归档 change `2026-11-16-scene-global-actor-and-di-migration` 删除。本轮为收尾（产物订正 / 回归 / 文档勘误 / 归档），逐项实证见 tasks.md。

## Why

battle 域线程归属审计报告（docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md，基准 commit 1cca8d55）已经把
「为什么不删 volatile」这个问题回答清楚：稳态逻辑确实是 owner 线程独占、没有并发，
但三条越界写入路径还活着，此时删 volatile 会把「可能读到旧值」变成确定性数据竞争。

1. **心跳线程阶段推进（风险高）**：全局 1s 调度线程（BattleHeartbeatManager.java:46，
   scene-battle-heartbeat）遍历全部战斗，直接在 BattleService.java:438-440 / :454-456 /
   :823-824 改写 BattleInfo 的 status、stateStartTime、三个 deadline、startTime、
   inProgressInitialized，并在 :843 起于心跳线程 bootstrap 战斗世界（创建建筑与英雄）；
   allOffline 与超时清理（:509、:590）也在这条线程上写终态并 stop()。
2. **连接线程状态切换与生命周期终止（风险中高）**：EnhancedBattleSessionManager.java:415
   写 setBattleState(IN_PROGRESS)、:454 写 setBattleState(FINISHED) 并 stop()；
   BattleService.java:321-323 / :429-431 / :1165-1167 在连接线程写 BattleInfo 状态与 deadline。
3. **装配路径的 null 窗口（风险低）**：BattleActorRuntime.java:50 在 owner 线程启动之后
   才由装配线程给 processingThread 赋值，外部线程在赋值可见前读到 null 时，
   shouldEnqueueToBattleThread()（:104）返回 false，会走同步路径直写状态。

**被 volatile 掩盖的真问题**：BattleInfo（battle/model/BattleInfo.java:14-59）内部字段零可见性修饰，
却正是被心跳线程与连接线程写改的对象——外层 volatile 引用只保证引用发布，保护不到内部字段；
team1Players / team2Players 还是非线程安全 ArrayList（:57 / :59）。

**C++ 侧答案（已考古，见 SceneServerAnalysis/details/01）**：C++ 不需要任何可见性补丁，
靠的是结构性隔离——N+1 actor 线程，每场战斗固定归属一条 actor 线程；阶段推进是每 actor 100ms
定时器（BattleLogicThreadActor.cpp:13），OnHeartBeat 在 actor 线程内完成 SetBattleState 与
BroadMsgToGC；网络线程只持有 Buffer，拿不到 CSSBattle 指针；全库 volatile 1 处（还是冗余的）、
实际加锁 0。Java 现在的形态是「用可见性补丁替代结构隔离」，本次把结构补回来。

## What Changes

- 阶段推进（选英雄 / 选符文 / 加载的超时与推进、allOffline 判定、超时清理）SHALL 在 owner 线程执行：
  由 owner 线程 100ms 心跳 tick（`BattleActorRuntime.HEARTBEAT_INTERVAL_MS=100L`）驱动
  `BattleHeartbeatTickSystem` → `BattleService.advanceBattlePhase`（`BattleSessionRuntimeFactory.java:189-193` 装配）；
  进程级心跳调度线程与「遍历全部战斗代为判定」SHALL NOT 存在（最终形态见顶部 2026-11-25 收尾说明）。
- BattleService 的 trySelectHero / selectRunePage / loadComplete 中对 BattleInfo 的写入
  SHALL 走 command 通道（或由 owner 线程内既有逻辑承接），连接线程 SHALL NOT 就地改状态。
- EnhancedBattleSessionManager 的 startBattle(battleId) / endBattle / removePlayerFromBattle
  的状态写入 SHALL 走 command 通道；stop() 保留「外部线程发起 + join 等待」的强 A 形态。
- BattleActorRuntime.processingThread SHALL 消除 null 窗口（先持有 unstarted 句柄再 start，
  或由 owner 线程在 loop 首行自注册），使该字段不再需要依赖 volatile 兜底。
- 上述收口完成并验证通过后，按审计报告第 3 节清单删除 18 个冗余 volatile
  （保留 5 个中的 4 个随收口转为可删，仅 processingThread 视收口方案再定）。
- BattleInfo 的 team1Players / team2Players 收口后不再跨线程读写；playerInfos 的
  ConcurrentHashMap 是否降级为普通 Map，取决于收口后是否确认无跨线程写（见 Open Questions）。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- battle-thread-ownership：新增「阶段推进归属 owner 线程」「BattleInfo 内部字段同样受 owner 线程
  独占约束」「冗余 volatile 的删除准则与前置条件」三条需求；修改「越界写入登记」需求——
  三条缺口收口后 SHALL 在清单中标注已收口，且已收口路径不得回退为直写。

## Impact

- **架构原则 A1（线程边界与职责边界不得下沉）**：本次把「battle 写操作必须由线程门禁收口」
  从成文规范落到代码，越界写入路径归零。
- **架构原则 A3（异步与并发统一走 VirtualExecutors）**：battle actor 与每连接线程仍属已知例外，
  本次不改其创建方式，只改状态所有权边界。
- **架构原则 A6（完整复刻 C++ 语义）**：阶段推进归属 owner 线程是 C++ OnHeartBeat 的既有语义，
  本次属对齐而非自造。
- **受影响代码**：scene-server/.../battle/heartbeat/BattleHeartbeatManager.java、
  battle/service/BattleService.java、battle/manager/{EnhancedBattleSessionManager,BattleSession,
  BattleActorRuntime,BattleLifecycleCoordinator,GuideBattleSession,BattleRuntimeContext}.java、
  battle/model/BattleInfo.java、battle/phase/BattlePhaseAppService.java。
- **行为变更**：阶段推进的执行线程由 1s 全局调度改为 owner 线程定时器，推进时序与广播时序会变；
  战斗结束与 stop() 的时序也会变。需要定向回归 + scene-server 全量测试 + 联调确认。
- **本 change 含 C++ 语义对齐**，按 .codebuddy/rules/移植文档沉淀规则.md 需回写 SceneServerAnalysis。
- **无协议变更**：不改消息 ID、不改线格式。
