# Tasks：port-cpp-guide-step-completion（F2 实施）

本 change 按 `audit-newbie-guide-battle-flow` 的 F2 段实施 G3 / G6 消费侧，
SHALL 完整复刻 C++ `OnMsgFromGC_AskCompCSGuideStep` 与
`OnMsgFromSS_AskUpdateBattleTaskSetps`；SHALL NOT 补 8231 发送侧、结算奖励（F3）、
结束回大厅（F4）、死协议销项（F5）。
所有命令先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 8242 转发链与常量（D2 / D5 / J1 / S13）

- [x] 1.1 在 `central-server/src/main/java/.../service/GuideProgressConsts.java` 追加
  `MSG_ID_COMP_CS_GUIDE_STEP=8242`、`MSG_ID_UPDATE_GUIDE_BATTLE_STEP=8231`、
  `ASK_ID_GUIDE_BATTLE=8240`、`ERR_EXIST_GUIDE_TASK_ID=10`（J1 常量集中，负值对齐留【待确认】）。
  该文件仅声明 `GuideProgressConsts` 一个顶层类型（A10），单类有效行远低于 2000。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.2 在 `gate-server/src/main/java/.../handler/CentralMessageForwarder.java`
  的 `@GcForward.msgIds` 增 `8242`（附 GC 语义注释），SHALL NOT 改 `getMessageId()`；
  单一顶层类型 `CentralMessageForwarder` 不变。
  验证：`mvn -pl gate-server -Dtest=GuideBattleForwardingContractTest test` 与
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.3 在 `gate-server/src/main/java/.../config/GateServerDeserializerConfig.java`
  增 `@MessageDeserializer(messageId=GCToCS.MsgNum.eMsgToGSToCSFromGC_CompCSGuideStepId_VALUE,
  messageType=GCToCS.GuideCSStepComp.class, module="gate-server", name="GuideCSStepCompDeserializer")`；
  单一顶层类型不变，SHALL NOT 与既有 16540 的 `AskGuideStepCompDeserializer` 混淆。
  验证：`mvn -pl gate-server -Dtest=GuideBattleForwardingContractTest test`、
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.4 在 `central-server/src/test/java/.../service/GuideStepCompletionContractTest.java`
  补对应 **S13** 的源码语义锁（方法名或注释 SHALL 携带 `S13`）：GS 白名单、
  GS 反序列化器、CS 8242 分发三者齐备且全库 SHALL NOT 存在独立 `@MessageHandler(8242)`。
  **真红要求**：删掉 `@GcForward.msgIds` 里的 8242、删掉 GS 反序列化器或删掉 CS 分发分支，
  任一 SHALL 令 S13 FAIL；逐处字节级恢复后 GREEN 并记录真红证据。
  验证：定向 `mvn -pl central-server -Dtest=GuideStepCompletionContractTest test`，
  记录命令、退出码、用例数与 commit hash。

## 2. 步骤完成业务与命令（D3 / D5 / S14–S16）

- [x] 2.1 新增 `central-server/src/main/java/.../service/GuideStepCompService.java`，落
  `service` 目录、仅声明 `GuideStepCompService` 一个顶层类型且 `implements ProcessService`：
  在全局 actor 可达路径调 `guideStepDao.appendTask(userId, guidepart, bcomp)`；
  返回 false 时回 `GSToGC.AskRet(askid=ASK_ID_GUIDE_BATTLE=8240,
  errorcode=ERR_EXIST_GUIDE_TASK_ID)`（逐字照抄 C++ 原件）；成功 SHALL 只标脏、
  SHALL NOT 触发写回。下发形态照 F1 `GuideLoginService.sendToClient`（24581）。
  service SHALL 只传 id 键给 dao、SHALL NOT 调实体 setter（J7）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_layer_hygiene.py` 与
  `mvn -pl central-server -Dtest=GuideStepCompServiceTest test` 通过。
- [x] 2.2 新增 `central-server/src/main/java/.../handler/GuideStepCompCommand.java`，
  落 `handler` 目录、仅声明 `GuideStepCompCommand` 一个顶层类型且 `implements Runnable`；
  命令体只调 `GuideStepCompService`，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch（A10）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 2.3 改 `central-server/src/main/java/.../handler/ReportGCMsgHandler.java`
  （单一顶层类型不变）：新增 `MSG_ID_COMP_CS_GUIDE_STEP=8242` 分支，照
  `handleAskGuideBattle` 只做反序列化、`resolveUserIdByNsid` 身份解析与
  `commandSink.accept(new GuideStepCompCommand(...))` 投递；新增 `configureGuideStepComp(...)`
  注入 service 与 commandSink，SHALL NOT 改 `getMessageId()`(8195)。
  **dispatch 线程来源**：8195 由 GS 连接虚拟线程进入，属跨线程边界。
  验证：`python scripts/ci/check_cross_thread_dispatch.py`、`python scripts/ci/check_all.py` 第 13 步、
  `python scripts/ci/check_hotswap_shape.py` 与
  `mvn -pl central-server -Dtest=GuideBattleEntryContractTest,CentralHandlerTest test` 通过；
  SHALL NOT 向 `cross_thread_dispatch_allowlist.txt` 追加条目。
- [x] 2.4 在 `central-server/src/test/java/.../service/GuideStepCompServiceTest.java` 补
  对应 **S14 / S15 / S16** 的具名测试（方法名或注释 SHALL 携带对应场景号）：
  空串 `guidepart=1001,bcomp=false` → `,1001` 且标脏，`bcomp=true` → `,1001,1002,ok`；
  重复 1001 与含 `ok` 后各回 `askid=8240` 且 `errorcode=10`、进度串与脏标记不变；
  失败路径零写回、成功路径只标脏且写回交由 8231 触发。
  验证：定向 `mvn -pl central-server -Dtest=GuideStepCompServiceTest test` 通过，
  记录命令、退出码、用例数与 commit hash。

## 3. 8231 消费侧（D4 / S17 / S18）

- [x] 3.1 在 `central-server/src/main/java/.../config/CentralServerDeserializerConfig.java`
  增 `@MessageDeserializer(messageId=SSToCS.MsgID.eMsgToCSFromSS_UpdateGuideBattleStep_VALUE,
  messageType=SSToCS.UpGuideBattleStep.class, module="central-server",
  name="UpGuideBattleStepDeserializer")`；单一顶层类型不变。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 3.2 新增 `central-server/src/main/java/.../handler/UpGuideBattleStepHandler.java`，
  落 `handler` 目录、仅声明 `UpGuideBattleStepHandler` 一个顶层类型，
  `@MessageHandler(name="UpGuideBattleStepHandler", serverTypes=CENTRAL_SERVER, peer=SS)`
  且 `getMessageId()` 返回 8231；只解析 `guid` 并 `commandSink.accept(new
  UpGuideBattleStepCommand(...))`，SHALL NOT 消费 `taskid` / `num`（C++ 未读取）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 3.3 新增 `central-server/src/main/java/.../handler/UpGuideBattleStepCommand.java`，
  落 `handler` 目录、仅声明 `UpGuideBattleStepCommand` 一个顶层类型且 `implements Runnable`；
  命令体内调 `guideStepDao.flushChanged(guid)`，SHALL NOT 写其它状态。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test` 通过。
- [x] 3.4 在 `central-server/src/test/java/.../handler/UpGuideBattleStepHandlerTest.java` 补
  对应 **S17 / S18** 的具名测试（方法名或注释 SHALL 携带对应场景号）：
  8242 标脏后第一条 8231 产生一次写回并清脏标记、第二条零写回；
  反序列化器条目齐备且 `@MessageHandler(8231)` 认领者恰好一个（peer=SS）。
  验证：定向 `mvn -pl central-server -Dtest=UpGuideBattleStepHandlerTest test` 通过，
  记录命令、退出码、用例数与 commit hash。

## 4. 装配接线与语义锁（D6 / S19 / S20）

- [x] 4.1 改 `central-server/src/main/java/.../bootstrap/CentralRuntimeBootstrap.java`
  （单一顶层类型不变）：显式 `new` 出 `GuideStepCompService` 与 `UpGuideBattleStepHandler`
  并 `configure(...)` 注入；handlers 列表增 8231 handler；图初始化后把 `commandSink`
  与 service 注入 `ReportGCMsgHandler`。SHALL NOT `getInstance()` / 容器反查 /
  Spring 注解 / 裸虚拟线程（A2 / A3）。
  验证：`mvn -pl central-server -Dtest=CentralRuntimeWiringTest,CentralProcessGraphSmokeTest test`、
  `python scripts/ci/check_di_contract_coverage.py`、`python scripts/ci/check_hotswap_shape.py`、
  `python scripts/ci/check_java_size.py --all` 通过。
- [x] 4.2 在 `GuideStepCompletionContractTest` 补对应 **S19 / S20** 的语义锁
  （方法名或注释 SHALL 携带 `S19` / `S20`）：S19 扫描步骤完成与落库调用点只落在
  具名命令体内；S20 校验五个 `.proto` 零改动、生产源码无 16434 / `GuideAward` /
  8225 发送调用、SS 侧无 8231 发送调用、8231 认领者唯一、
  `cs-guide-battle-creation-entry` S6【待确认】未被代勾。
  **真红要求**：把 `appendTask` 或 `flushChanged` 上移到连接线程路径 S19 SHALL FAIL；
  往生产源码加 16434 发送调用、往 SS 侧加 8231 发送调用、或往任一 `.proto` 追加字段
  S20 SHALL FAIL；逐处字节级恢复后 GREEN 并记录真红证据。
  验证：定向 `mvn -pl central-server -Dtest=GuideStepCompletionContractTest test`，
  记录命令、退出码、用例数与 commit hash。

- [x] 4.3 【实现发现】精确化既有 `central-server/src/test/java/.../GuideBattleEntryContractTest.java`
  的 S6 语义锁与 `service/GuideLoginContractTest.java` 的 S12 语义锁：8231 由「全库零命中」改为「SS 侧零发送 + CS 侧恰好一个认领者 + CS 侧无发送调用」，
  16434 / `GuideAward` 待确认断言与协议冻结断言保持不动（D7，SHALL NOT 降低门禁强度）。
  验证：`mvn -pl central-server -Dtest=GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepCompletionContractTest test`
  通过（8/8），
  归档 change 的 design.md / tasks.md 与 `cs-guide-battle-creation-entry` 主 spec 正文零改动。

## 5. 集成验证、文档沉淀与本地提交

- [x] 5.1 定向回归：`mvn -pl central-server,gate-server
  -Dtest=GuideStepCompServiceTest,UpGuideBattleStepHandlerTest,GuideStepCompletionContractTest,GuideBattleForwardingContractTest,GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepDaoTest,GuideLoginServiceTest test`
  （先 export JDK 25）。验证：记录命令、退出码、用例数与被测树 commit hash；
  全量 `mvn test` SHALL 基于同一 commit。
- [x] 5.2 全量门禁与协议冻结复核：
  `python scripts/ci/check_all.py`（含 step 3 线程归属、step 4 DI 契约、step 5/6 热更、
  step 11 层次卫生、step 12 规模、step 13 dispatch）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_hotswap_shape.py --all`、
  `python scripts/ci/check_java_size.py --all`、
  `openspec validate --changes`、`git diff --check`、
  `git diff --name-only -- '*.proto'` 为空，并复核启动自检无 `[CONFIG ERROR]`。
  验证：逐条记录退出码；`thread_ownership_allowlist.txt` / `java_size_allowlist.txt` /
  `layer_hygiene_allowlist.txt` / `cross_thread_dispatch_allowlist.txt` SHALL 只减不增。
- [x] 5.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  （`subagent_type: doc-syncer`，prompt 明确 server token=`cs`、知识库目录
  `docs/cppToJava/servers/central/`、本 change 目录、改动过的 Java 文件清单、
  对应 C++ 原件绝对路径与行号），产出 `details/` 新篇并按模块章节登记
  `docs/cppToJava/servers/central/00-索引.md`。
  **文档信息架构契约**：目标类 `cppToJava/`，front matter
  （`status: current` / `owner` / `token: cs` / `updated`），登记到最近的 `00-索引.md`；
  SHALL NOT 建于 `legacy/` 或五类之外，归档历史文字冻结不改。
  验证：`python scripts/ci/check_docs.py` 通过，`git status --short` 与全库 grep 复核结论后由主 agent 提交。
- [x] 5.4 本段独立本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」；
  tasks 全部勾选、`openspec validate --changes` 通过、文档已提交后再归档 change
  （由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。

## Workflow follow-up

- F3（结算奖励）、F4（结束回大厅）、F5（死协议销项）SHALL 各开独立实施 change，
  SHALL NOT 与本段混批。
- 提交完成后只报告本地 commit hash 与「未推送」，由程序员自行 push。
