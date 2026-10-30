## 1. 发号器落地（CS 侧单点分配）

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
> （默认 JDK 11 无法编译本工程）。

- [ ] 1.1 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/BattleIdGenerator.java`：
      `@Component` 进程级单例，内部 `AtomicLong` 初值 0，对外只暴露 `long next()`（前自增，首个返回 1）
      与 `void raiseTo(long)`（只升不降，对齐 `CSBattleMgr.h:41` / `CSBattleMgr.cpp:21`）；
      SHALL NOT 提供 `getInstance()`，SHALL NOT 新增 `application.yml` 配置项。
- [ ] 1.2 改 `central-server/.../centralserver/battle/BattleManager.java`：删除 `:52` 的
      `battleIdGenerator` 字段与 `:92` 的 `incrementAndGet()`，改为构造器注入 `BattleIdGenerator`
      并调用 `next()`。
- [ ] 1.3 改 `central-server/.../centralserver/service/MatchmakingService.java`：删除 `:69` 的
      `battleIdGenerator` 字段与 `:542` 的 `incrementAndGet()`，改为注入 `BattleIdGenerator`
      并调用 `next()`（`:653 setBattleid` 保持原样）。
- [ ] 1.4 新增 `central-server/src/test/java/.../centralserver/battle/BattleIdGeneratorTest.java`：
      覆盖「连续取值严格递增」「`raiseTo` 只升不降（上报值更小不回退）」「并发取值不重复」。
- [ ] 1.5 验证：`mvn -pl central-server -Dtest=BattleIdGeneratorTest test`。

## 2. 对账协议接入（CS 侧消费 8229）

- [ ] 2.1 校验 `SSToCS.MsgID.eMsgToCSFromSS_AllBattleInfo`（8229）在 `central-server` **没有**既有
      handler / 反序列化器注册；若已存在 SHALL 视为错误并停下来报给评审，不得静默覆盖（A5）。
- [ ] 2.2 在 `central-server/.../centralserver/config/CentralServerDeserializerConfig.java`
      注册 8229 → `SSToCS.SyncAllBattleInfo`（复用 `common/src/main/proto/SSToCS.proto:257` 既有消息，
      **不改 proto**）。
- [ ] 2.3 新增 `central-server/src/main/java/.../centralserver/handler/SyncAllBattleInfoHandler.java`：
      `@MessageHandler(name=..., serverTypes={CENTRAL_SERVER}, peer=SS)`，只做反序列化 +
      单行委托给对账服务，不承载业务逻辑。
- [ ] 2.4 新增 `central-server/src/main/java/.../centralserver/battle/BattleReconciliationService.java`：
      实现 `reconcile(playbattle, maxbattleid)` —— 先 `raiseTo(maxbattleid)`，再把「CS 持有且不在
      `playbattle` 中」的战斗判为孤儿并结束移除（对齐 `CSBattleMgr_SSMsg.cpp:31-45`）。
- [ ] 2.5 复核 `openspec/specs/battle-finish-rules/spec.md`：确认孤儿清理**不**触发奖励/成就/战绩结算
      （C++ `OnFinish(NULL)` 无结算语义）；若与既有 spec 冲突，以既有 spec 为准并回写本 change 的
      `design.md` D5 与 `proposal.md`。
- [ ] 2.6 新增 `central-server/src/test/java/.../centralserver/battle/BattleReconciliationServiceTest.java`：
      覆盖「差集战斗被清除」「playbattle 中的战斗保留」「计数被 maxbattleid 拉高」「更小的上报值不回退」。
- [ ] 2.7 验证：`mvn -pl central-server "-Dtest=BattleIdGeneratorTest,BattleReconciliationServiceTest" test`。

## 3. SS 侧对账上报

- [ ] 3.1 新增 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleSyncAllBattleInfoService.java`
      （非 tick 业务服务，落点 `battle/service`，与既有 `BattleService` 同层）：遍历本进程战斗表，
      `playbattle` 只放**进行中**的 battleId，`maxbattleid` 取**全部**战斗的最大 battleId
      （对齐 `SSBattleMgr_MsgPoster.cpp:20-34`）。
- [ ] 3.2 把该服务的上报动作挂到 `scene-server` 注册 CS 连接时的 `onConnected` 回调
      （`ServerConnectionManager.registerServerConfig(ServerType.CENTRAL_SERVER, config, onConnected)`，
      `common/.../connection/ServerConnectionManager.java:364`），等价 C++
      `EVT_SS2CS_SyncAllGameInfo`（`SSBattleMgr.cpp:121-122`）；SHALL NOT 新增周期定时任务。
- [ ] 3.3 发送走服务器间线格式 `sendServerMessage(msgId=8229, payload)`，不碰客户端线格式（A8）。
- [ ] 3.4 新增 `scene-server/src/test/java/.../sceneserver/battle/service/BattleSyncAllBattleInfoServiceTest.java`：
      覆盖「已结束战斗不进 playbattle」「maxbattleid 取全部战斗最大值」。
- [ ] 3.5 验证：`mvn -pl scene-server -Dtest=BattleSyncAllBattleInfoServiceTest test`。

## 4. 联调前置验证

- [ ] 4.1 在阶段 1~3 全部提交后，用 `robot-client` 跑完整链路（登录 → 匹配 → 进战斗 → 选英雄 →
      加载完成 → 移动/技能），确认建战与进入战斗流程正常、日志中无 `TrySelectHero` 超时。
- [ ] 4.2 若 4.1 未通过，SHALL NOT 进入第 5 组；保留兜底建战并另开 change 处理建战时序。

## 5. 删除 SS 侧自造逻辑

- [ ] 5.1 改 `scene-server/.../battle/manager/EnhancedBattleSessionManager.java`：删除 `:41` 的
      `battleIdGenerator` 字段与 `:69` 的 `updateAndGet(...)`（它只做 `max` 拉高，不是发号来源）。
- [ ] 5.2 同文件删除 `:517-520` 的占位 session 创建：EnterBattle 到达而 battle 不存在时改为
      **拒绝 + 一条含 battleId 的 warn 日志**，SHALL NOT 新建战斗（对齐
      `BattleLogicThreadActor.cpp:84` 对未知 battleId 直接丢弃的语义）。
- [ ] 5.3 改 `scene-server/.../battle/service/BattleService.java`：删除 `:168-175` 的
      `ensureBattleForEnter` 占位建战及其调用点，改为拒绝 + warn。
- [ ] 5.4 补/改测试：`scene-server` 侧新增或扩展用例，断言「未知 battleId 的进入战斗请求不会
      创建战斗」与「`EnhancedBattleSessionManager` 不再持有任何发号字段」。
- [ ] 5.5 验证：`mvn -pl scene-server "-Dtest=BattleSessionRuntimeFactoryTest,BattleActorRuntimeTest,BattleLifecycleCoordinatorTest" test`。

## 6. 回归与收尾

- [ ] 6.1 `mvn -pl central-server test`（JDK 21 前置）。
- [ ] 6.2 `mvn -pl scene-server test`（JDK 21 前置；注意不要覆盖 scene-server 的 surefire argLine）。
- [ ] 6.3 `mvn test`（全量，JDK 21 前置）确认无回归。
- [ ] 6.4 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer` 回写
      `docs/cppToJava/battle/SceneServerAnalysis/`：
      `details/02-Battle主循环-battleId来源与CS-SS对账.md` 追加「已对齐」小节、
      `details/00-索引与写作约定.md` 更新索引条目、`08-Java迁移代码对照表.md` §2.1 更新对齐状态。
- [ ] 6.5 `openspec validate --changes port-cpp-battle-id-single-source` 通过后归档
      （归档与 `git commit` 由主 agent 执行；**禁止 git push**）。
