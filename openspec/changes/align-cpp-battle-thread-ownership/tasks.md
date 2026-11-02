## 1. 收口路径 1：心跳阶段推进搬进 owner 线程

- [x] 1.1 battle/service/BattleService.java：processBattleHeartbeat 改为「遍历战斗 → 每场战斗
      submitCommand」，命令体在 owner 线程内执行原 handleSelectHeroPhase / handleSelectRunePhase /
      handleLoadingPhase / handleInProgressPhase 判定（判定逻辑不变，只换执行线程）。
- [x] 1.2 battle/heartbeat/BattleHeartbeatManager.java：确认周期触发路径不再直改战斗状态
      （判定已随 1.1 进入 command），保留巡检与统计日志。
- [x] 1.3 复核 enterInProgress / bootstrapBattleWorldIfNeeded / battleFinishSink 注入（:865）
      在 1.1 后是否全部落到 owner 线程；若仍有外部直连调用点，逐个 command 化。
- [x] 1.4 manager.onHeartbeat（:558）的超时清理 endBattle（:590）随 2.2 的门禁方案一并收口。
- [x] 1.5 定向回归：mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test

## 2. 收口路径 2：连接线程状态切换与生命周期终止

- [x] 2.1 battle/handler/VirtualThreadBattleMessageHandler.java：handleQuickBattleEnd（:482-500）
      直连 battleService.finishBattleById 改为 command 投递，对齐同文件其它 phase 入口的 submitCommand 形态。
      （复核结论：trySelectHero / selectHero / selectRunePage / selectCharacter / loadBattleComplete
      已全部 command 化，BattleService :321-323 / :429-431 / :1165-1167 实为 owner 线程写入，无需改动。）
- [x] 2.2 battle/manager/EnhancedBattleSessionManager.java：endBattle（:454 setBattleState(FINISHED) + stop()）
      与 removePlayerFromBattle（:207 触发 endBattle）的 session 状态写入改走 command；
      sessionRegistry 的注册/注销仍保留在外部线程（本次不收口，见 design Open Questions）。
- [x] 2.2b 删除零调用点的 EnhancedBattleSessionManager.startBattle(Long)（:394）：
      全仓库（含测试）无任何调用点，删除后 :415 的越界写入随之消失。
- [x] 2.3 battle/manager/BattleSession.java：确认上述入口有统一的线程门禁封装，
      SHALL NOT 新增重复的门禁模板（按 .codebuddy/rules/BattleSession拆分开发规则.md 第 5 节）。
- [x] 2.4 定向回归同 1.5，并补跑 EnhancedBattleSessionManagerDuplicateBattleTest。

## 3. 收口路径 3：processingThread 的 null 窗口

- [x] 3.1 battle/manager/BattleActorRuntime.java：改为先持有 unstarted 句柄、赋值 processingThread
      后再 start()，使写点回到 owner 线程启动之前（对齐 Thread.start() 发布边）。
- [x] 3.2 确认 isInBattleThread / shouldEnqueueToBattleThread 在新方案下语义不变，
      特别是「线程已启动但字段未赋值」的窗口已消除。

## 4. 按审计报告清单删除冗余 volatile（必须在 1~3 完成后执行）

- [x] 4.1 BattleSession.java：删除 battleInfo(:119)、mapId(:122)、navMap(:131)、
      battleMessageProcessor(:173)、battleOutbound(:176)、battleUnicastOutbound(:179)、
      playerBattleStatsProvider(:182)、battleRushDelayMillis(:185)、
      battleInProgressStartTimeMillis(:188)、battleRushNpcUnlocked(:191)、battleRushNpcTimeMillis(:194)。
- [x] 4.2 BattleSession.java：battleState(:197)、currentBattleTimeMillis(:326) 在 1~2 收口后删除；
      battleFinishSink(:152) 在 1.4 收口后删除。
- [x] 4.3 BattleLifecycleCoordinator.java：删除 tickCount(:28)、lastDebugLogMillis(:30)、
      lastTickMillis(:32)；battleState(:26) 在 2 收口后删除。
- [x] 4.4 GuideBattleSession.java：删除 lastGuideHeartbeatMillis(:13)、
      lastGuideTimeoutCheckMillis(:15)、guideFinishHookInvoked(:17)。
- [x] 4.5 BattleRuntimeContext.java：删除 randomSeed(:27)。
- [x] 4.6 BattleActorRuntime.java：processingThread(:33) 在 3 收口后删除 volatile。
- [x] 4.7 定向回归同 1.5，并跑 scene-server 模块全量测试确认无回归。

## 5. 验证与文档回写

- [x] 5.1 scene-server 模块全量测试通过（mvn -pl scene-server test）。
- [ ] 5.2 联调确认：选英雄 → 选符文 → 加载 → 开打的阶段推进时序与广播正常
      （重点看 GOAppear 与状态广播的首帧时序）。
- [x] 5.3 更新 docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md：把已删除字段标注「已删」、
      三条缺口标注「已收口」，并记录本次收口 commit。
- [x] 5.4 按 .codebuddy/rules/移植文档沉淀规则.md 回写 SceneServerAnalysis
      （details/01 越界写入表更新为已收口、08 对照表补落点、00 索引登记）。
- [x] 5.5 openspec validate --changes 通过。

## 6. battle 包内其余类与 battle 域外模块的 volatile 清理

- [x] 6.1 删除 battle 包内 13 处：SightSystem 3、HeroRuntime 3、HeroSkillChaseRuntime 3、
      BattleHurtRuleService 2、BattlePlayer 1、PassiveSkillInstance 1（读写均在 owner 线程）。
- [x] 6.2 删除 GameUnit 30（含 5 处 transient volatile）、Hero 8、RobotSkillMemory 6、
      NotifySSGameSwitchHandler 6（写方法无跨模块调用点 / getter 零调用点）。
- [x] 6.3 common：删除 VirtualThreadNettyServer.started（读写均在 startLock 同步块内）；
      保留 SerializerFactory（DCL 依赖）、反序列化扫描器、消息处理器运行标志、
      调度任务 deadlineNanos/cancelled、连接管理 config/scheduled/heartbeatTask 共 8 处并注明读写线程。
- [x] 6.4 login / balance / central / robot-client 共 26 处判定为真跨线程发布，保留并在 Javadoc 注明读写线程。
- [x] 6.5 审计报告新增第 9 节（基线修正为全库 98 处 / 24 文件：删除 64、保留 34）；
      全量 mvn test 通过。
