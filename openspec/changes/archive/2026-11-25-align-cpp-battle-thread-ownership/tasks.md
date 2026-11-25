> 2026-11-25 收尾说明：本文件 1-6 组任务在 2026-11-01~11-16 已全部落地；其中 1.1 / 1.2 描述的「processBattleHeartbeat 遍历投递 command」「BattleHeartbeatManager 保留巡检日志」是收口批次的中间形态，最终由归档 change `2026-11-16-scene-global-actor-and-di-migration` 演化为「owner 线程 100ms 心跳 tick + BattleHeartbeatTickSystem + 删除 Manager」。5.2 真机联调本轮未跑，按用户「完整收尾归档」裁定以定向测试 + 全量回归替代并如实标注留待人工复验。本轮为收尾（产物订正 / 回归 / 文档勘误 / 归档），验证证据见文末。

## 1. 收口路径 1：心跳阶段推进搬进 owner 线程

- [x] 1.1 battle/service/BattleService.java：processBattleHeartbeat 改为「遍历战斗 → 每场战斗
      submitCommand」，命令体在 owner 线程内执行原 handleSelectHeroPhase / handleSelectRunePhase /
      handleLoadingPhase / handleInProgressPhase 判定（判定逻辑不变，只换执行线程）。
      （2026-11-25 形态订正：此为 2026-11-01 收口批次中间形态；最终由归档 change
      `2026-11-16-scene-global-actor-and-di-migration` 改为 owner 线程 100ms 心跳 tick 直调
      `BattleService.advanceBattlePhase`，判定逻辑仍逐句保留。）
- [x] 1.2 battle/heartbeat/BattleHeartbeatManager.java：确认周期触发路径不再直改战斗状态
      （判定已随 1.1 进入 command），保留巡检与统计日志。
      （2026-11-25 形态订正：该组件及 `scene-battle-heartbeat` 调度器已由归档 change
      `2026-11-16-scene-global-actor-and-di-migration` tasks 3.3 删除，巡检/统计日志职责不再存在；
      当前无进程级心跳调度线程。）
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
- [x] 5.2 联调确认：选英雄 → 选符文 → 加载 → 开打的阶段推进时序与广播正常
      （重点看 GOAppear 与状态广播的首帧时序）。
      （2026-11-25 用户裁定「完整收尾归档」：本轮**未跑 robot-client 真机全流程联调**，
      以「定向测试 + scene-server 全量 + 全量回归 + 现有阶段推进单元测试（BattleHeartbeatTickSystemTest /
      BattleServiceSelectRunePhaseTest 等）」替代；scene-server 历史运行日志里阶段推进 / GOAppear /
      状态广播 marker 全部零命中，**无运行日志实证**。真机「选英雄 → 选符文 → 加载 → 开打」阶段推进
      时序与广播首帧复验【待确认】，留待人工联调，SHALL NOT 写成联调已通过。）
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

## 验证证据（2026-11-25，Java 21）

被验证树基线 HEAD=fd0051e2（归档 `port-cpp-battle-id-single-source` 后、用户已 push）；本批 commit hash 见最终提交报告。

### 开工前实证（不照抄 tasks.md 旧行号 / 旧形态）

- 代码 1-6 组实际已全部落地：1-5 组为本 change 2026-11-01 收口批次；阶段推进最终形态与 6 组的后续演化由归档 change `2026-11-16-scene-global-actor-and-di-migration` tasks 3.1-3.5 完成。
- 生产调用点实证：`BattleService.java:393` `advanceBattlePhase`、`BattleHeartbeatTickSystem.java:36-38`（单行委托）、`HeartbeatTickDelegate.java:17-19`、`BattleSessionRuntimeFactory.java:189-193`（装配 `HeartbeatTickDelegate`）、`BattleSession.java:2341`（`heartbeatTickDelegate.accept`）、`BattleActorRuntime.java:25/160/169`（`HEARTBEAT_INTERVAL_MS=100L` 累计触发）、`BattleActorRuntime.java:56`（`.unstarted(...)`）。
- 全库 `BattleHeartbeatManager` / `processBattleHeartbeat` / `onHeartbeat` 生产残留零命中；scene-server/src/main/java 全库 `volatile` 仅剩 `BattleThreadContext.java:28/30` 两处（战斗内零锁规则 §10.3 白名单内）。
- 文档实证：`docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 8 节（2026-11-01 收口结果）/ 第 9 节（其余类与域外模块）已完成；`08-Java迁移代码对照表.md` §16（1724 行）点名本 change 标注「✅ 已删」、`details/01` 三条缺口标【已收口/已删】、`details/00-索引与写作约定.md` 147 行有 2026-11-01 补充。
- 5.2 运行日志实证：scene-server 历史日志中 `GOAppear` / `broadcastBattleStateChange` / `advanceBattlePhase` / `SELECTING_HERO` / `SELECTING_RUNE` / `IN_PROGRESS` / `BattleHeartbeat` 等 marker 全部 0 命中，真机全链路复验仍缺。

### 回归与归档（2026-11-25 全部完成）

- 定向基线：10 个测试类（BattleHeartbeatTickSystemTest / BattleActorRuntimeTest / BattleLifecycleCoordinatorTest / BattlePlayerMembershipServiceTest / EnhancedBattleSessionManagerDuplicateBattleTest / BattleServiceSelectRunePhaseTest / BattleServiceFinishRulesTest / BattlePhaseDurationConfigTest / PhaseBridgeTest / BattleServiceEnterBattleMissingTest）全绿。
- 模块 / 全量回归：`mvn -pl scene-server test`、`mvn clean test` 依次 exit 0；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件）。
- `python scripts/ci/check_all.py`：8 步 ALL CHECKS PASSED（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 --all 0 / 结构 diff report / spotless / checkstyle / 契约测试全过）。
- `openspec validate --changes` 9 passed / 0 failed；`--specs` 118 passed / 0 failed；`git diff --check` CLEAN。
- 文档回写（doc-syncer token=ss）：`08` 追加 §31、`details/01` 追加 §12、`details/00` 追加 2026-11-25 补充；3 文件纯追加（+88 / +94 / +2，numstat del=0），行尾 / BOM / 末尾换行保持；主 agent 复核 §31/§12 口径、`BattleThreadContext.java:28/30`（processingThread / commandExecutor）与 `BattleActorRuntime.java:54-58` 行号均属实；越界发现「两个同名 HeartbeatTickDelegate（battle/di 与 battle/manager）」已在 §31.2 / §12.2 登记，不改码。
- 遗留风险（【待确认】，SHALL NOT 写成真机通过）：5.2 未跑 robot-client 真机全流程联调，「选英雄 → 选符文 → 加载 → 开打的阶段推进时序与广播 / GOAppear 首帧」留待人工复验；scene-server 历史运行日志相关 marker 全部 0 命中，无运行日志实证。
- 归档与提交：`openspec archive align-cpp-battle-thread-ownership -y --json`（主 agent 执行，delta spec 同步主 spec battle-thread-ownership）；本地 commit hash 见最终提交报告，**未 push、由用户手动 push**。
