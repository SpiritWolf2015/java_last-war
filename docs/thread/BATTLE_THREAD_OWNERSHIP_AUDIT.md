# battle 域线程归属与 volatile 审计报告

> 归属 change：openspec/changes/audit-battle-thread-ownership
> 规范口径：openspec/changes/audit-battle-thread-ownership/specs/battle-thread-ownership/spec.md
> 审计基准 commit：1cca8d55（2026-11-01，main 与 origin/main 同点；工作区无未提交改动）

## 1. 审计范围与方法

- 范围：battle 域 5 个类的全部 volatile 字段，共 23 个（BattleSession 14、BattleLifecycleCoordinator 4、
  GuideBattleSession 3、BattleActorRuntime 1、BattleRuntimeContext 1）。
- 方法：对每个字段定位其写点（全量 grep，未切片）→ 判定写线程 → 定位读点 → 判定读线程 →
  判断两者之间是否存在发布边。所有行号均为基准 commit 上实测。
- 线程命名约定：
  - owner = 该战斗的 battle actor 虚拟线程（BattleSession-<battleId>，BattleActorRuntime.java:50）
  - 装配线程 = CS 连接虚拟线程（ss-Session-N），执行 CreateBattle 与 runtime 装配
  - 连接线程 = CS/GS 连接虚拟线程，执行玩家消息处理
  - 心跳线程 = scene-battle-heartbeat（BattleHeartbeatManager.java:46，1s 周期）

## 2. 判定口径（与 spec 一致）

只看两件事：① 写与读是否落在不同线程；② 两者之间是否已有发布边。

- 装配期（battleSession.start() 之前）由装配线程写入、owner 线程读取 → Thread.start() 已是发布边 → 冗余待删。
- 读写同在 owner 线程 → 冗余待删。
- 跨线程读写且无发布边 → 保留（须注明读写线程）或应改为 command 收口。
- volatile 引用不等于被引用对象线程安全，对象内部字段单独判定（见第 5 节）。

## 3. 逐字段分类清单（23 个）

### 3.1 BattleSession.java（14 个）

| # | 字段（行） | 写线程 / 写点 | 读线程 / 读点 | 发布边 | 判定 |
|---|---|---|---|---|---|
| 1 | battleInfo（119） | 装配线程：BattleSessionRuntimeFactory.java:116（createStartedRuntime 内，start() 之前） | owner + 连接线程（BattleSession.java:1840；BattleService 各处经 getBattleInfo()） | Thread.start()（factory:133） | 冗余待删 |
| 2 | mapId（122） | 装配线程：BattleSessionRuntimeFactory.java:176 | owner + 其它（BattleFinishRulesService.java:72、BattleSpawnSystem.java:311） | Thread.start() | 冗余待删 |
| 3 | navMap（131） | 装配线程：BattleSessionRuntimeFactory.java:184（BattleMapNpcManager.java:125 所在的 loadMapData 全库无生产调用点） | owner：BattleUnitTickSystem.java:113 | Thread.start() | 冗余待删 |
| 4 | battleFinishSink（152） | 心跳线程：BattleService.java:865（bootstrapBattleWorldIfNeeded 内运行期注入）；连接线程经 :1167 走同一方法 | owner：BattleSession.java:397 | 无 | 保留 → 改为 command 收口 |
| 5 | battleMessageProcessor（173） | 装配线程：BattleSessionRuntimeFactory.java:206；容器启动期 BattleProcessorInitializer.java:24（@PostConstruct，此时无战斗，EnhancedBattleSessionManager.java:545 空转） | owner | Thread.start() | 冗余待删 |
| 6 | battleOutbound（176） | 装配线程：factory:209 | owner（tick 内广播） | Thread.start() | 冗余待删 |
| 7 | battleUnicastOutbound（179） | 装配线程：factory:212 | owner（视野增量单播） | Thread.start() | 冗余待删 |
| 8 | playerBattleStatsProvider（182） | 装配线程：factory:214（捕获 BattleInfo::getUserBattleInfo） | owner | Thread.start() | 冗余待删 |
| 9 | battleRushDelayMillis（185） | 装配线程：CommonWildMonsterConfigManager.java:82（applyToSession ← factory:198） | owner：BattleSession.java:1300 / :1319 | Thread.start() | 冗余待删 |
| 10 | battleInProgressStartTimeMillis（188） | owner：BattleSession.java:650（startBattle() 有 gateHelper.runVoid 门禁） | owner：BattleSession.java:1303-1311 | 同线程 | 冗余待删 |
| 11 | battleRushNpcUnlocked（191） | owner：:651；refreshBattleRushTimingState :1303 / :1310 | owner：:1299、:1317 | 同线程 | 冗余待删 |
| 12 | battleRushNpcTimeMillis（194） | owner：:652、:1304、:1311 | owner（快照下发） | 同线程 | 冗余待删 |
| 13 | battleState（197） | owner：:649；外部线程：EnhancedBattleSessionManager.java:415（setBattleState(IN_PROGRESS)）、:454（setBattleState(FINISHED)） | owner（VirtualThreadBattleMessageHandler.java:272、BattlePhaseAppService.java:120，均在 command lambda 内） | 无（外部写） | 保留 → 改为 command 收口 |
| 14 | currentBattleTimeMillis（326） | owner：BattleLifecycleCoordinator.java:104；装配线程：:49（onSessionStarted，在 start() 之后） | owner 与其它（getCurrentBattleTimeMillis） | 部分无 | 保留（低风险）→ 随缺口 1 收口后转冗余待删 |

### 3.2 BattleLifecycleCoordinator.java（4 个）

| # | 字段（行） | 写线程 / 写点 | 读线程 / 读点 | 发布边 | 判定 |
|---|---|---|---|---|---|
| 15 | battleState（26） | 装配线程：:45（onSessionStarted，在 owner 线程启动之后）；owner：:63 / :70 / :77 / :90 | 连接线程：BattleSession.java:527 / :532（addPlayer 的同步路径）；owner：:648 | 无 | 保留 → 改为 command 收口 |
| 16 | tickCount（28） | 装配线程：:46；owner：:95 | 仅本类：:119（debug 日志） | 无外部读 | 冗余待删 |
| 17 | lastDebugLogMillis（30） | 装配线程：:47；owner：:117 | 仅本类：:116 | 无外部读 | 冗余待删 |
| 18 | lastTickMillis（32） | 装配线程：:48；owner：:100 | 仅本类：:98 | 无外部读 | 冗余待删 |

### 3.3 GuideBattleSession.java（3 个）

| # | 字段（行） | 写线程 / 写点 | 读线程 / 读点 | 发布边 | 判定 |
|---|---|---|---|---|---|
| 19 | lastGuideHeartbeatMillis（13） | owner：:35（processSpecializedHeartbeat，由 lifecycle tick 调用） | 本类 getter :48（仅测试可达） | 同线程 | 冗余待删 |
| 20 | lastGuideTimeoutCheckMillis（15） | owner：:40（processSpecializedTimeout） | 本类 getter :52 | 同线程 | 冗余待删 |
| 21 | guideFinishHookInvoked（17） | owner：:45（onBattleFinished ← stopInBattleThread） | 本类 getter :56 | 同线程 | 冗余待删 |

### 3.4 BattleActorRuntime.java（1 个）

| # | 字段（行） | 写线程 / 写点 | 读线程 / 读点 | 发布边 | 判定 |
|---|---|---|---|---|---|
| 22 | processingThread（33） | 装配线程：:50，赋值发生在 Thread.ofVirtual().start(...) 返回之后（晚于 owner 线程启动） | owner：:99（isInBattleThread）；任意外部线程：:104（shouldEnqueueToBattleThread）、:152（getProcessingThread） | 无 | 保留（23 个字段中唯一有真实跨线程发布需求者）→ 收口方向见第 6 节 |

### 3.5 BattleRuntimeContext.java（1 个）

| # | 字段（行） | 写线程 / 写点 | 读线程 / 读点 | 发布边 | 判定 |
|---|---|---|---|---|---|
| 23 | randomSeed（27） | 装配线程：:72（setRandomSeed ← BattleSession.java:2034 ← factory:181，在 start() 之前） | owner（战斗内序列生成） | Thread.start() | 冗余待删 |

### 3.6 分类汇总

| 分类 | 数量 | 字段编号 |
|---|---|---|
| 冗余待删 | 18 | 1、2、3、5、6、7、8、9、10、11、12、16、17、18、19、20、21、23 |
| 保留（须注明读写线程） | 5 | 4、13、14、15、22 |
| 其中判「应改为 command 收口」 | 4 | 4、13、14、15 |

## 4. 越界写入缺口清单

### 缺口 1：装配 / 启动期写入（风险：低，已部分收口）

- 入口：EnhancedBattleSessionManager.createBattleWithId（:66）→ BattleSessionRuntimeFactory.createStartedRuntime（:106）
  → BattleSession.start()（:498）
- 执行线程：装配线程（ss-Session-N）
- 被写状态：battleInfo / mapId / navMap / battleMessageProcessor / battleOutbound / battleUnicastOutbound /
  playerBattleStatsProvider / battleRushDelayMillis / randomSeed（均在 battleSession.start()（factory:133）之前）
- 已收口部分：原 refreshExistingRuntime（运行期重设 battleInfo / mapId / navMap）已从代码中删除——
  全库 grep refreshExistingRuntime 在当前代码零命中，仅存于 docs 与归档 change
  2026-10-31-align-cpp-reject-duplicate-create-battle；createBattleWithId :75-84 对已存在 battleId
  直接 warn 并返回既有 BattleInfo（对齐 C++ eEc_existBattle）。
  结论：battleInfo / mapId / navMap 三个 volatile 已退化为纯冗余（见清单 1 / 2 / 3）。
- 剩余风险（低）：BattleSession.start() 在启动 owner 线程之后仍由装配线程执行
  lifecycleCoordinator.onSessionStarted()（:503）与 processingThread 赋值（BattleActorRuntime.java:50），
  这两处无发布边。前者写的是初始化值（与字段初始值一致，语义无差异）；
  后者的 null 窗口是真实风险——外部线程在赋值可见前读到 null 时，
  shouldEnqueueToBattleThread()（:104）因 t != null 不成立而返回 false，会走同步路径直写状态。

### 缺口 2：心跳线程阶段推进（风险：高）

- 入口：BattleHeartbeatManager.processHeartbeat()（:72）→ BattleService.processBattleHeartbeat()（:372）
- 执行线程：scene-battle-heartbeat（BattleHeartbeatManager.java:46-48，1s）
- 被写状态（BattleInfo 内部字段 + 2 个 session 字段）：
  - BattleInfo.status / stateStartTime / selectRuneDeadline：BattleService.java:438-440（handleSelectHeroPhase）
  - BattleInfo.status / stateStartTime / loadingDeadline：:454-456（handleSelectRunePhase）
  - BattleInfo.status / startTime / inProgressInitialized：enterInProgress :823-824 + bootstrapBattleWorldIfNeeded（:843 起）
  - BattleInfo.winnerTeamId / endTime / duration：finishBattle :530 起（经 :509 allOffline → :586 endBattle）
  - BattleSession.battleFinishSink：BattleService.java:865（运行期注入，非装配期）
  - BattleSession.battleState：经 :586 → EnhancedBattleSessionManager.java:454（setBattleState(FINISHED)）+ session.stop()
  - 超时清理：EnhancedBattleSessionManager.onHeartbeat()（:558）→ :590 endBattle
- 风险等级：高。理由：① BattleInfo 内部字段零可见性修饰（见第 5 节）；
  ② bootstrapBattleWorldIfNeeded 在心跳线程直接创建建筑 / 英雄单位（仅 registerUnit 内部有部分门禁）；
  ③ 与 owner 线程 tick 并发读写同一批字段。
- 收口方向：对齐 C++ CSSBattle::OnHeartBeat——阶段推进改为 owner 线程自带定时器
  （C++ 每 actor 100ms，BattleLogicThreadActor.cpp:13），心跳线程只投递 command。

### 缺口 3：连接线程生命周期终止与状态切换（风险：中高）

- 入口与执行线程：
  - EnhancedBattleSessionManager.startBattle(battleId)（:394；:415 setBattleState(IN_PROGRESS)）——**全仓库零调用点，
    写入不可达（死代码）**；若保留则属连接线程越界
  - EnhancedBattleSessionManager.endBattle（:430；:454 setBattleState(FINISHED) + session.stop()）
    ——调用点 :207（removePlayerFromBattle，连接线程）、:590（心跳线程）、BattleService.java:586（心跳线程）
  - VirtualThreadBattleMessageHandler.java:482-500 handleQuickBattleEnd → BattleService.finishBattleById（:518）——连接线程直连，
    写 BattleInfo.winnerTeamId / 终态 / endTime / duration，并经 :586 endBattle 写 session.battleState
- **订正（2026-11-01 复核）**：以下三处**已 command 化，不属越界**——handler 的 selectCharacter（:148）、
  handleTrySelectHero（:159）、handleSelectHero（:222）、handleSelectRunePage（:236）、handleLoadBattleComplete（:259）
  全部走 session.submitCommand，BattlePhaseAppService 走 battleCommandExecutor.executeInBattle（:38/56/74/91/109）；
  因此 BattleService :321-323 / :429-431 / :1165-1167 对 BattleInfo 的写入实际发生在 **owner 线程**。
  另：finishBattleById 经 battleFinishSink（BattleService:866 ← BattleSession:397）由 owner 线程调用，也属安全路径。
- 风险等级：中高。终态写入与 owner 线程 tick 并发；session.stop()（joinProcessingThread）与 tick 并发。
- 收口方向：全部改为 command 通道投递。

### 4.1 check-then-act 竞态清单（跨线程，不得以加 volatile 修复）

| 位置 | 形态 | 执行线程 |
|---|---|---|
| BattleService.java:319-321 | getStatus() == SELECTING_HERO → setStatus(SELECTING_RUNE) | owner 线程（handler :159 / BattlePhaseAppService :59 已 command 化），安全 |
| BattleService.java:536 + 后续 :545 | getStatus() == FINISHED 早退 → 否则置 FINISHED（幂等保护非原子） | 心跳线程 / 连接线程（finishBattleById :527） |
| BattleService.java:813 + :823 | getStatus() == IN_PROGRESS → 否则 setStatus(IN_PROGRESS) | 心跳线程 / 连接线程 |
| BattleService.java:1165-1167 | allLoaded && getStatus() == LOADING → enterInProgress | owner 线程（handler :259 / BattlePhaseAppService :109 已 command 化），安全 |

（对照：BattleSession.startBattle 中 BattleSession.java:644 的 enteringInProgress 判断落在 owner 线程，安全。）

## 5. volatile 引用对象的内部字段核验

BattleInfo（battle/model/BattleInfo.java）由 BattleSession.battleInfo（清单 1，volatile）引用，
但其内部字段零 volatile（:14-59 全量核验）：

| 字段（行） | 类型 | 可见性 | 跨线程写入 |
|---|---|---|---|
| battleStatus（21） | BattleState | 普通 | 是（心跳线程 :438 / :454 / :823；:321 / :431 实为 owner 线程，见缺口 3 订正） |
| startTime（28）/ endTime（30）/ heartBeatTime（32） | long | 普通 | 是 |
| selectHeroDeadline（36）/ selectRuneDeadline（38）/ loadingDeadline（40） | long | 普通 | 是 |
| inProgressInitialized（44） | boolean | 普通 | 是（bootstrapBattleWorldIfNeeded 置位，心跳 / 连接线程） |
| winnerTeamId（46）/ cancelReason（52） | Integer / String | 普通 | 是 |
| playerInfos（26） | ConcurrentHashMap | 并发集合 | 是（唯一有并发保护的字段） |
| team1Players（57）/ team2Players（59） | ArrayList | 普通、非线程安全 | 是 |

结论：外层 volatile 只保证 BattleInfo 引用的发布可见性，其内部字段不因此获得任何可见性或原子性；
按 spec「volatile 引用不豁免对象内部字段」，上述写入全部判为越界写入（并入缺口 2 / 3）。
team1Players / team2Players 为非线程安全 ArrayList 且被多线程读写，风险等级不低于中。

## 6. 收口顺序建议（后续 change 输入）

1. 先收口缺口 2（心跳阶段推进）——风险最高，也是 battleFinishSink 与 BattleInfo 全部内部字段的根因。
   方向：阶段推进搬进 owner 线程（对齐 C++ 每 actor 定时器），心跳线程只发 command。
2. 再收口缺口 3（连接线程终态与状态切换）——setBattleState / endBattle / 三个 phase 判定全部走 command。
3. 收口缺口 1 的剩余部分——processingThread 改为 owner 线程自注册（loop 首行写自己的 Thread）
   或用 unstarted() 句柄先持有再 start()，消除 null 窗口；onSessionStarted 移入 owner 线程首帧。
4. 最后按第 3 节清单删除 18 个冗余 volatile——必须在 1~3 完成后执行，
   否则会把「可能读到旧值」变成确定性数据竞争。删除动作单独成 change 并跑定向回归：
   mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test

## 7. 待确认项

- BattleSession.java:527 / :532 的 addPlayer 同步路径是否真会在连接线程执行（取决于 gateHelper 判定结果），
  若是，则清单 15 的风险等级上调。
- bootstrapBattleWorldIfNeeded 中的 registerUnit 门禁是否覆盖了心跳线程的全部写入路径
  （本次只确认门禁存在，未逐条核对）。
- battle 域之外仍有 34 个文件含 volatile（GameUnit 30、Hero 8、NettyRobotClient 15、SightSystem 3 等），
  本次按 change 的 Non-Goals 未覆盖，需另开 change 按同一口径再走一轮。

## 8. 收口结果（2026-11-01，change align-cpp-battle-thread-ownership）

> 本节记录 battle 域 5 个类 23 个字段的收口；battle 包内其余类与 battle 域外模块见第 9 节。

- **第 3 节 23 个 volatile 已全部删除**：BattleSession 14、BattleLifecycleCoordinator 4、
  BattleActorRuntime 1、GuideBattleSession 3、BattleRuntimeContext 1；删除动作排在三条越界路径收口之后。
- **缺口 1（装配/启动期）**：BattleActorRuntime 改为先持有 unstarted 句柄、赋值 processingThread 后再 start()；
  BattleSession.start() 把 lifecycleCoordinator.onSessionStarted() 移到 owner 线程启动之前，
  装配期写入回到发布边之前。
- **缺口 2（心跳阶段推进）**：BattleService.processBattleHeartbeat 改为按战斗投递 command，
  阶段判定移入 processBattlePhaseTick 由 owner 线程执行；心跳线程不再直改战斗状态，
  battleFinishSink 注入与 bootstrapBattleWorldIfNeeded 随之落到 owner 线程。
- **缺口 3（连接线程）**：handleQuickBattleEnd 的 finishBattleById 改 command 投递；
  BattleSession.setBattleState 加线程门禁（gateHelper.runVoid）；
  删除零调用点的 EnhancedBattleSessionManager.startBattle(Long)（连带其越界写入）。
- **验证**：scene-server 全量测试 1033 通过；心跳相关用例补 BattleSession 桩
  （command 同步执行以模拟 owner 线程）。
- **仍未覆盖（下轮议题）**：battle 包内另有 6 个类共 13 处 volatile 未纳入本次审计——
  SightSystem 3、HeroRuntime 3、HeroSkillChaseRuntime 3、BattleHurtRuleService 2、
  BattlePlayer 1、PassiveSkillInstance 1；battle 域之外 34 个文件同样未覆盖。
  （**2026-11-01 后续**：上述 13 处已按同一口径判定为冗余并删除，见第 9 节。）

## 9. battle 包内其余类与 battle 域外模块的 volatile 审计（2026-11-01）

### 9.1 基线修正

第 7 节「battle 域之外 34 个文件」是早期统计口径，**实测修正为：全库 98 处 / 24 个文件**
（基准：battle 域 5 个类 23 处已删除之后的工作区）。本轮按同一口径（写线程 / 读线程 / 发布边）
逐字段复核，结论是**删除 64 处、保留 34 处**。

### 9.2 删除（64 处）

| 文件 | 处数 | 判定依据 |
|---|---|---|
| gameobject/unit/GameUnit.java | 30（含 5 处 transient volatile） | 移动目标、强制位移、护盾、当前攻击者、HP/MP 变化原因、技能同步态、路径与视野计数等；写入方法（startForceMove / setCurrentAttackerObjGuid / setSightInvisibleCounter 等）**无跨模块调用点**，读写均在 owner 线程 |
| gameobject/unit/Hero.java | 8 | 怒气运行时与吸附技能/怪物类型，读写均在 battle 线程 |
| handler/NotifySSGameSwitchHandler.java | 6 | 只由 CS 连接线程的 handle 写入，getter 全库零调用点，无跨线程读点 |
| ai/robot/RobotSkillMemory.java | 6 | 写点只在本类，由 RobotAiSystem tick（owner 线程）驱动 |
| battle/system/SightSystem.java | 3 | 只由 tick 与重连（command）写入 |
| battle/world/HeroRuntime.java | 3 | 读写都在 owner 线程；VirtualThreadBattleMessageProcessor 由 processBattleMessage 在 owner 线程调用 |
| battle/world/HeroSkillChaseRuntime.java | 3 | 技能吸附运行时，创建与更新均在 owner 线程 |
| battle/system/BattleHurtRuleService.java | 2 | 引导事件入口（handler:338）走 submitCommand，manager 侧引导方法无外部调用点 |
| battle/model/BattlePlayer.java | 1 | setReady 全库无调用点 |
| passive/PassiveSkillInstance.java | 1 | 被动 tick 内读写 |
| common/.../handler/VirtualThreadNettyServer.java | 1 | started 的读写**均在 startLock 同步块内**，锁已保证可见性 |

### 9.3 保留（34 处，均已在代码 Javadoc 中注明写/读线程）

| 模块 / 类 | 字段 | 写线程 → 读线程 | 保留理由 |
|---|---|---|---|
| common / SerializerFactory | protobufSerializer | 任意线程（双重检查锁定） | **DCL 正确性依赖 volatile**，删除会破坏安全发布 |
| common / AutoMessageDeserializerFactory | sharedScanner | 容器启动线程 → 业务线程 | 跨线程发布 |
| common / VirtualThreadMessageProcessor | running | 启停线程 → 处理线程 | 跨线程停止标志 |
| common / VirtualScheduledExecutor.ScheduledTask | deadlineNanos、cancelled | 调度线程 ↔ 取消线程 | 跨线程发布 |
| common / ServerConnectionManager | ConnectionFsm.config、ConnectionFsm.scheduled、heartbeatTask | 服务发现/调度线程 → 连接线程 | 跨线程发布 |
| login / AuthService | UserInfo.lastLoginTime、UserInfo.loginCount、LoginSession.lastActiveTime | 登录请求线程 → 会话校验/清理线程 | 跨线程发布 |
| balance / ServerManager.ServerInfo | currentLoad、status、lastHeartbeatTime | 心跳/HTTP 线程 → 查询线程 | 跨线程发布 |
| central / AsyncPersistenceManager | running | @PreDestroy 线程 → 10 个消费线程 | 跨线程停止标志 |
| central / MatchmakingService | lastSceneNotReadyLogMs | 匹配调度线程 ↔ 消息线程 | 跨线程节流时间戳 |
| robot-client / NettyRobotClient | 15 个（channel、connecting、running、sessionId、currentBattleId、userGuid 等） | Netty/连接线程 → 业务线程；业务线程 → 巡检/统计线程 | 机器人侧本就是多来源并发访问 |
| robot-client / RobotStateMachine | battleSubState | 机器人业务线程 → 巡检/统计线程 | 跨线程发布 |
| robot-client / RobotClientManager | startTime | 管理线程 → 统计线程 | 跨线程发布 |
| robot-client / NacosServiceWatcher | started | 启动线程 ↔ Nacos 订阅回调线程 | 跨线程发布 |

### 9.4 结论

- **battle 域（scene-server 战斗侧）已做到零 volatile**：战斗状态全部由 owner 线程独占，
  外部线程只投递 command；与 C++「结构性隔离、战斗逻辑层零同步原语」的结论一致。
- 保留的 34 处全部位于基础设施（Netty 启停、调度器、服务发现、连接管理）与客户端机器人侧，
  属于**真正的跨线程发布**，不是「不确定有没有并发就先加上」的防御性写法。
- 未再发现新的越界写入路径；如需进一步收口，方向是把这些跨线程状态改为
  AtomicReference / 显式锁 / 单线程所有权，属独立的后续议题。

## 10. battle 域并发集合审计与清理（2026-11-02）

> 归属 change：openspec/changes/remove-redundant-concurrent-collections
> 规范口径：本审计与第 2 节一致——只看两件事：① 容器实例是 per-battle 还是进程级全局；
> ② 是否存在多个 battle actor 线程 / 连接线程并发访问。

### 10.1 基线

`scene-server/src/main` 共 **47 个文件、193 处**并发结构使用
（`ConcurrentHashMap` / `ConcurrentHashMap.newKeySet()` / `CopyOnWriteArrayList` / `ConcurrentLinkedQueue` /
`AtomicLong` / `AtomicBoolean`）。按实例作用域逐类判定后：**22 个文件冗余待删**，其余为全局共享结构。

判定依据与 C++ 原件一致：C++ 是 N+1 线程模型（每场战斗固定归属一个 actor 线程），
battle 逻辑层零锁、零并发容器；挂在 `BattleSession` / `GameUnit` 上的容器与 C++ 的
`CSSBattle` / `CSSGameUnit` 成员是同一批东西，本就不应有并发保护。

### 10.2 删除（22 个文件，per-battle / per-unit 运行态容器）

| 分组 | 文件 | 实例归属 | 内容 |
|---|---|---|---|
| world | `UnitRegistry` | `BattleSession:140` | units / unitSkillManagers / unitStatusEffectManagers；getter 返回类型收敛为 `Map` |
| world | `PlayerRegistry` | `BattlePlayerRuntimeService:14` | playerToHeroObjGuid / heroObjGuidToPlayerGuid / playerLockedTargetObjGuid / playerIsObserver |
| world | `BattlePlayerRuntimeService` | `BattleSession:137` | 5 个英雄运行时映射 |
| world | `BattlePlayerMembershipService` | `BattleSession` | players |
| system | `SightSystem` | `BattleSession:200` | 36 处：可见集合、视野覆盖、range/link/virtual/buff/passive 子对象索引、`newKeySet`；形参收敛为 `Map` |
| system | `BattleSpawnSystem` | `BattleSession` | 8 处刷兵状态与刷怪点 |
| system | `MovementSyncSystem` / `SkillStateSyncSystem` / `ActionStateSyncSystem` / `RobotAiSystem` / `GuideBattleEventRule` | `BattleSession` | 同步快照、AI 行为树、引导事件集合 |
| manager / model | `BattleMapNpcManager` / `BattleInfo` | `BattleSession:354` | 静态 NPC 索引、基地阵营表、玩家信息表 |
| 单位与效果 | `BuffManager` / `SkillManager` / `StatusEffectManager` / `GameUnit` / `HeroAttribute` / `GoodsUseSystem` / `MoveManager` / `NPCBehavior` | `GameUnit` 或 per-unit | buff/debuff 表、监听器表（`CopyOnWriteArrayList` → `ArrayList`） |
| 视野注册表 | `sight/registry/DefaultSightRegistryCenter` | `SightSystem:176` | objects / lights |

同步改动 31 个测试文件（构造实参、反射强转由 `ConcurrentHashMap` 改为 `Map`）。

### 10.3 保留（全局跨 battle 线程共享，26 个文件）

| 保留对象 | 共享范围 | 理由 |
|---|---|---|
| `BattleSessionRegistry` / `UserNetRegistry` / `GateServerManager` | 进程级注册表 | 多个 battle actor 线程 + 连接线程并发读写 |
| `BattleInbox`（ConcurrentLinkedQueue） / `BattleActorRuntime`（AtomicBoolean） | 框架层 | command 通道与生命周期标志，本就是跨线程发布点 |
| `BattleFinishRulesService` / `BattleMovementAppService` / `MoveRejectStateSyncService` / `BattlePathCacheService` | Spring 单例，按 battleId / 玩家 guid 索引 | 多场战斗并发访问同一实例 |
| `config/*ConfigManager`（9 个）/ `NavMapManager` / `PassiveSkillConfigManager` / `RobotAiConfigManager` / `SceneCfgSyncService` | 进程级配置表 | 多 battle 线程读，且存在运行期刷新 |
| `RobotSkillMemory` static map / `DamageCalculator` static AtomicBoolean | static 全局 | 跨 battle 共享 |
| `BattleRuntimeContext` 与 `SightSystem` 的 `AtomicLong` ID 序列 | per-battle，但缺口 2 未收口 | 见下 |

**ID 序列单列说明**：`objectIdSeq` / `uniqueEffectIdSeq` / `rangeObjGuidSeq` 等是战斗内唯一 ID 生成器。
在缺口 2（心跳线程 `bootstrapBattleWorldIfNeeded` 直接创建单位）收口为 command 通道之前，
去掉原子性会直接产生**重复 objGuid**（已有 change `2026-10-30-port-cpp-object-guid-conflict-fail-fast` 会对撞号 fail-fast）。
因此本轮保留原子实现，并登记为后续收口项：**缺口 2 收口后**再评估降级为普通 `long` 字段。

### 10.4 结论

- battle 域 per-battle / per-unit 运行态容器**已全部改为普通集合**，与 C++「battle 逻辑层零锁」一致；
  与第 9 节「battle 域零 volatile」共同闭合了同一条口径：不靠内存可见性修饰或并发容器兜底，靠 owner 线程唯一性。
- 并发保护只保留在真正的跨线程边界（进程级注册表、单例服务、配置表、command 队列、ID 序列）。
- 越界写入缺口 2 / 3 的收口方向不变——走 command 通道，**不得**用恢复并发容器的方式替代收口。

