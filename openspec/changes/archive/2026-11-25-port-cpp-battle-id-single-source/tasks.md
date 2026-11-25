## 1. 发号器落地（CS 侧单点分配）

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
> （默认 JDK 11 无法编译本工程）。

- [x] 1.1 新增 `central-server/.../battle/BattleIdGenerator.java`：由 `CentralBattleConfiguration.battleIdGenerator()` 显式工厂构造的进程级单例（`new BattleIdGenerator()`），内部 `AtomicLong` 初值 0，对外只暴露 `long next()`（前自增，首个返回 1）、`void raiseTo(long)`（只升不降）与 `current()`（对齐 `CSBattleMgr.h:41` / `CSBattleMgr.cpp:21`）；SHALL NOT 提供 `getInstance()`，SHALL NOT 引入 Spring 容器注解或配置项（去 Spring Boot 目标态，2026-11-25 订正）。
- [x] 1.2 改 `central-server/.../battle/BattleManager.java`：删除原 `:52` 的 `AtomicLong(1000)` 与 `:92` 的 `incrementAndGet()`，改为持有 `BattleIdGenerator` 并在 `:84` 调 `next()`。
- [x] 1.3 改 `central-server/.../service/MatchmakingService.java`：删除原 `:69` 的 `AtomicLong(System.currentTimeMillis())` 与 `:542` 的 `incrementAndGet()`，改为持有同一发号器并在 `:500` 调 `next()`。
- [x] 1.4 新增 `BattleIdGeneratorTest.java`：覆盖连续递增、`raiseTo` 只升不降、并发不重复。
- [x] 1.5 验证：`mvn -pl central-server -Dtest=BattleIdGeneratorTest test`。

## 2. 对账协议接入（CS 侧消费 8229）

- [x] 2.1 校验 8229 在 `central-server` 无既有 handler / 反序列化器注册（A5）。
- [x] 2.2 在 `CentralServerDeserializerConfig` 注册 8229 → `SSToCS.SyncAllBattleInfo`（复用 `SSToCS.proto:257`，不改 proto）。
- [x] 2.3 新增 `SyncAllBattleInfoHandler`：由 `CentralRuntimeBootstrap:242` 的 `handlerFactory.syncAllBattleInfoHandler()` 显式构造，只做反序列化 + 单行委托。
- [x] 2.4 新增 `BattleReconciliationService.reconcile(...)`：先 `raiseTo(maxbattleid)`，再清理差集孤儿（后续归档 change `2026-10-31-align-cpp-reconcile-ss-ownership` 补上 C++ `GetSSID()` 归属过滤口径）。
- [x] 2.5 复核 `openspec/specs/battle-finish-rules/spec.md`：孤儿清理不触发奖励/成就/战绩结算（C++ `OnFinish(NULL)`）。
- [x] 2.6 新增 `BattleReconciliationServiceTest`：差集清除、playbattle 保留、计数拉高、更小值不回退（后续 change 补了归属过滤用例）。
- [x] 2.7 验证：`mvn -pl central-server "-Dtest=BattleIdGeneratorTest,BattleReconciliationServiceTest" test`。

## 3. SS 侧对账上报

- [x] 3.1 新增 `BattleSyncAllBattleInfoService`：`playbattle` 只放 IN_PROGRESS，`maxbattleid` 取全部战斗最大值（对齐 `SSBattleMgr_MsgPoster.cpp:20-34`）。
- [x] 3.2 上报挂到 `SceneServerConnector:61` 的建链/重连回调（等价 C++ `EVT_SS2CS_SyncAllGameInfo`），SHALL NOT 周期重发；2026-11-25 实证生产调用点存在。
- [x] 3.3 发送走服务器间 `ServerConnectionManager.trySendMsg(CENTRAL_SERVER, 8229, payload)`，不碰客户端线格式（A8）。
- [x] 3.4 新增 `BattleSyncAllBattleInfoServiceTest`：已结束战斗不进 playbattle、maxbattleid 取全部最大值。
- [x] 3.5 验证：`mvn -pl scene-server -Dtest=BattleSyncAllBattleInfoServiceTest test`。

## 4. 联调前置验证（2026-11-25 用户裁定：以静态/回归/日志实证替代真机联调）

- [x] 4.1 本轮**未跑 robot-client 真机全流程联调**；以「定向测试 14 个全绿 + 全量 mvn 回归 + 运行日志实证」替代：`logs/scene-server-2026-11-16-1.log` 8 次 `[BATTLE_SYNC] reported`、`logs/central-server-2026-11-16-1.log` 8 次 `SyncAllBattleInfoHandler - Received`，证明 8229 对账通道在生产链路触发。真机「登录→匹配→建战→选英雄→加载→移动/技能无 TrySelectHero 超时」复验留待人工联调（风险登记：归档 change `align-cpp-reject-duplicate-create-battle` 留的【待确认】「删除风险评估依赖联调复验」仍未由真机解除）。
- [x] 4.2 原约束「若 4.1 未通过 SHALL NOT 进入第 5 组、保留兜底建战」**在事实上已失效**：第 5 组代码已由归档 change `2026-10-31-remove-dead-battle-id-generator` 与 `2026-10-31-align-cpp-reject-duplicate-create-battle` 完成（兜底已删、且这两个 change 已归档），时序上先于本条判定。相关风险由 4.1 的「真机复验留待人工」标注承接，不另开 change 恢复兜底。

## 5. 删除 SS 侧自造逻辑（2026-11-25 实证：已由归档 change 完成）

- [x] 5.1 删除 `EnhancedBattleSessionManager.BATTLE_ID_GENERATOR` 字段与 `createBattleWithId` 的 `updateAndGet` —— 由归档 change `2026-10-31-remove-dead-battle-id-generator` 完成；当前 `:41` 已是 `globalActor`，构造器无发号字段。
- [x] 5.2 删除 `submitBattleMessage` 的占位 session 创建，改为「session 不存在 → warn + return false」—— 由归档 change `2026-10-31-align-cpp-reject-duplicate-create-battle` 完成；当前 `EnhancedBattleSessionManager.java:478-485`。
- [x] 5.3 删除 `BattleService.ensureBattleForEnter` 的占位建战，改为 `findBattleForEnter` 返回 null + warn —— 同上 change；当前 `BattleService.java:165-177`。
- [x] 5.4 补测试：`BattleServiceEnterBattleMissingTest`（2 用例，断言战斗缺失返回 null / 既有战斗直接返回）—— 同上 change 已落地。
- [x] 5.5 验证：`mvn -pl scene-server -Dtest=BattleServiceEnterBattleMissingTest,BattleSessionRuntimeFactoryTest,BattleActorRuntimeTest,BattleLifecycleCoordinatorTest test`（随 6.2 回归执行）。

## 6. 回归与收尾

- [x] 6.1 `mvn -pl central-server test`（JDK 21 前置）→ exit 0。
- [x] 6.2 `mvn -pl scene-server test`（JDK 21 前置；未覆盖 scene-server 的 surefire argLine）→ exit 0。
- [x] 6.3 `mvn clean test`（全量，JDK 21 前置）→ exit 0；surefire 汇总 **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件）。
- [x] 6.4 派 `doc-syncer`（token=`ss`）回写 `SceneServerAnalysis`：`details/02-...md` 追加 §14、`details/00-索引与写作约定.md` 追加 ⑩ 2026-11-25 补充、`08-Java迁移代码对照表.md` 追加 §30（含 §2.1 / §16 只增不改勘误）；主 agent 复核为纯追加（`del=0`）、行尾 / BOM / 末尾换行未变、【待确认】标注齐全。
- [x] 6.5 `openspec validate --changes` 10 passed / 0 failed 通过后，由主 agent 单点执行 `openspec archive`（归档 + delta spec 同步主 spec + 本地 git commit；**禁止 git push**）。

## 验证证据（2026-11-25，Java 21）

被验证树基线 HEAD=4d2af9bc（归档 `port-passive-skill-range-type-filter` 后、用户已 push）；本批 commit hash 见最终提交。

### 开工前实证（不照抄 tasks.md 旧行号）

- 代码工作 1-5 组实际已全部落地：阶段 1-3 为本 change 早期批次；5.1 → `2026-10-31-remove-dead-battle-id-generator`；5.2/5.3/5.4 → `2026-10-31-align-cpp-reject-duplicate-create-battle`；阶段 2 另经 `2026-10-31-align-cpp-reconcile-ss-ownership`（SS 归属过滤）与 `2026-10-31-fix-server-connection-manager-ambiguity`（连接管理器注入限定）增强。
- 生产调用点实证：`CentralBattleConfiguration.java:25-26`（显式工厂 `new BattleIdGenerator()`）、`BattleManager.java:84` / `MatchmakingService.java:500`（`next()`）、`CentralRuntimeBootstrap.java:242`（handler 装配）、`SceneServerConnector.java:61`（`reportToCentral()` 挂建链回调）、`BattleReconciliationService.java:44`（`raiseTo`）。
- 全库 `battleIdGenerator` / `updateAndGet` / `ensureBattleForEnter` 零命中；`BattleIdGenerator.java` 无 `@Component`（去 Spring Boot 目标态）。
- 文档 `02-Battle主循环-battleId来源与CS-SS对账.md` 已由其它 change 追加「2026-10-31 更正：已被代码推翻」与 §12/§13 实证；`08` §16 已登记两个归档 change。
- 4.1 运行日志实证见 4.1 条目：`BATTLE_SYNC` 上报 8 次 / CS 收到 8229 8 次；`EnterBattle rejected` 0 次，真机全链路复验仍缺。

### 定向基线（2026-11-25）

- `mvn -pl central-server,scene-server -am "-Dtest=BattleIdGeneratorTest,BattleReconciliationServiceTest,BattleSyncAllBattleInfoServiceTest,BattleServiceEnterBattleMissingTest" -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0，14 tests / 0 failures / 0 errors（3+7+2+2）。

### 回归与归档（2026-11-25 全部完成）

- 6.1 / 6.2 / 6.3：`mvn -pl central-server test`、`mvn -pl scene-server test`、`mvn clean test` 依次 exit 0；全量 surefire **1518 tests / 0 failures / 0 errors / 0 skipped**（300 报告文件）。
- `python scripts/ci/check_all.py`：8 步 `ALL CHECKS PASSED`（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 `--all` 0 / 结构 diff report / spotless / checkstyle / 契约测试全过）。
- `openspec validate --changes` 10 passed / 0 failed；`openspec validate --specs` 117 passed / 0 failed；`git diff --check` CLEAN。
- 6.4 doc-syncer 回写：3 个文档纯追加（+79 / +17 / +65，numstat `del=0`），行尾 / BOM / 末尾换行保持；`08` §2.1 / §16 与 `details/02` §11-§13 旧原文一律只增不改。主 agent 另复核 `findBattleForEnter` 生产调用点 `BattleEntryAppService.java:71` 与 §16.3 / §16.5 引用均属实。
- 遗留风险（【待确认】，SHALL NOT 写成真机通过）：4.1 未跑 robot-client 真机全流程联调，「登录 → 匹配 → 建战 → 选英雄 → 加载完成 → 移动 / 技能且无 `TrySelectHero` 超时」留待人工复验；归档 change `align-cpp-reject-duplicate-create-battle` 的【待确认】「删除兜底的风险评估依赖联调复验」仍未由真机解除。
- 归档与提交：`openspec archive port-cpp-battle-id-single-source -y --json`（主 agent 执行，delta spec 同步主 spec）；本地 commit hash 见最终提交报告，**未 push、由用户手动 push**。
