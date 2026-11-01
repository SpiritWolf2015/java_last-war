## 1. 收口路径 1：心跳阶段推进搬进 owner 线程

- [ ] 1.1 battle/service/BattleService.java：把 handleSelectHeroPhase / handleSelectRunePhase /
      handleLoadingPhase / handleInProgressPhase 的判定逻辑从「被心跳遍历调用」改为
      「可由 owner 线程在自己的 battle 上调用」（逻辑内容不变，只换调用入口）。
- [ ] 1.2 battle/manager/BattleLifecycleCoordinator.java 或新增 battle/system/*PhaseTickSystem：
      在 owner 线程 tick 中接入阶段推进（对齐 C++ OnHeartBeat 在 actor 线程内完成），
      注意 tick 当前只在 IN_PROGRESS 跑 updateBattleState，阶段推进需在 PREPARING/SELECTING 阶段也执行。
- [ ] 1.3 battle/heartbeat/BattleHeartbeatManager.java：去掉阶段判定职责（只保留巡检/统计），
      确认不再直改 BattleInfo；如组件变空壳，在 design 的 Open Questions 登记后续去留。
- [ ] 1.4 battle/service/BattleService.java：enterInProgress 与 bootstrapBattleWorldIfNeeded
      的调用点改到 owner 线程；battleFinishSink 注入（:865）随之变为 owner 线程写入。
- [ ] 1.5 定向回归：mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test

## 2. 收口路径 2：连接线程状态切换与生命周期终止

- [ ] 2.1 battle/service/BattleService.java：trySelectHero（:321-323）、selectRunePage（:429-431）、
      loadComplete（:1165-1167）对 BattleInfo 的写入改为 command 投递。
- [ ] 2.2 battle/manager/EnhancedBattleSessionManager.java：startBattle(battleId)（:415）、
      endBattle（:454 + stop()）、removePlayerFromBattle（:207）的 session 状态写入改走 command；
      sessionRegistry 的注册/注销仍保留在外部线程（本次不收口，见 design Open Questions）。
- [ ] 2.3 battle/manager/BattleSession.java：确认上述入口有统一的线程门禁封装，
      SHALL NOT 新增重复的门禁模板（按 .codebuddy/rules/BattleSession拆分开发规则.md 第 5 节）。
- [ ] 2.4 定向回归同 1.5，并补跑 EnhancedBattleSessionManagerDuplicateBattleTest。

## 3. 收口路径 3：processingThread 的 null 窗口

- [ ] 3.1 battle/manager/BattleActorRuntime.java：改为先持有 unstarted 句柄、赋值 processingThread
      后再 start()，使写点回到 owner 线程启动之前（对齐 Thread.start() 发布边）。
- [ ] 3.2 确认 isInBattleThread / shouldEnqueueToBattleThread 在新方案下语义不变，
      特别是「线程已启动但字段未赋值」的窗口已消除。

## 4. 按审计报告清单删除冗余 volatile（必须在 1~3 完成后执行）

- [ ] 4.1 BattleSession.java：删除 battleInfo(:119)、mapId(:122)、navMap(:131)、
      battleMessageProcessor(:173)、battleOutbound(:176)、battleUnicastOutbound(:179)、
      playerBattleStatsProvider(:182)、battleRushDelayMillis(:185)、
      battleInProgressStartTimeMillis(:188)、battleRushNpcUnlocked(:191)、battleRushNpcTimeMillis(:194)。
- [ ] 4.2 BattleSession.java：battleState(:197)、currentBattleTimeMillis(:326) 在 1~2 收口后删除；
      battleFinishSink(:152) 在 1.4 收口后删除。
- [ ] 4.3 BattleLifecycleCoordinator.java：删除 tickCount(:28)、lastDebugLogMillis(:30)、
      lastTickMillis(:32)；battleState(:26) 在 2 收口后删除。
- [ ] 4.4 GuideBattleSession.java：删除 lastGuideHeartbeatMillis(:13)、
      lastGuideTimeoutCheckMillis(:15)、guideFinishHookInvoked(:17)。
- [ ] 4.5 BattleRuntimeContext.java：删除 randomSeed(:27)。
- [ ] 4.6 BattleActorRuntime.java：processingThread(:33) 在 3 收口后删除 volatile。
- [ ] 4.7 定向回归同 1.5，并跑 scene-server 模块全量测试确认无回归。

## 5. 验证与文档回写

- [ ] 5.1 scene-server 模块全量测试通过（mvn -pl scene-server test）。
- [ ] 5.2 联调确认：选英雄 → 选符文 → 加载 → 开打的阶段推进时序与广播正常
      （重点看 GOAppear 与状态广播的首帧时序）。
- [ ] 5.3 更新 docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md：把已删除字段标注「已删」、
      三条缺口标注「已收口」，并记录本次收口 commit。
- [ ] 5.4 按 .codebuddy/rules/移植文档沉淀规则.md 回写 SceneServerAnalysis
      （details/01 越界写入表更新为已收口、08 对照表补落点、00 索引登记）。
- [ ] 5.5 openspec validate --changes 通过。
