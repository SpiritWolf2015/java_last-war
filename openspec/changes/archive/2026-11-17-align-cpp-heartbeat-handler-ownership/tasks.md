## 1. 第一批：心跳入站处理器归服

> 本批只做模块归属，不改心跳协议、消息 ID、`serverTypes` / `peer`、心跳周期，不引入新鲜判据。
> 落地规则见 `design.md` 决策 1-4、决策 7。

- [x] 1.1 把 `GsToCsHeartbeatHandler`、`SsToCsHeartbeatHandler` 从
      `common/src/main/java/com/gzc/just/play/last/war/common/heartbeat/` 移到
      `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/`，
      改 `package` 声明；`SsToCsHeartbeatHandler` 类注释里对 `GsToCsHeartbeatHandler` 的
      `{@link}` 改为同包引用即可。注解、`REQUEST_ID` / `RESPONSE_ID`、`handle` 逻辑全部不变。
- [x] 1.2 把 `GsToSsHeartbeatHandler` 移到
      `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/`，改 `package`；
      注解与逻辑不变（落地目录 `scene-server/handler/`，对应 `serverTypes=SCENE_SERVER`）。
- [x] 1.3 `central-server/src/main/java/.../config/CentralHandlerConfiguration.java` 补 2 个
      无参 `@Bean`（沿用该清单形态，不引入构造注入）；
      `scene-server/src/main/java/.../config/SceneHandlerConfiguration.java` 补 1 个无参 `@Bean`。
      两处均只加方法，不改既有 bean 名。
      同步 `central-server/src/test/.../config/CentralHandlerAnnotationMigrationTest.java`
      与 `scene-server/src/test/.../config/SceneHandlerAnnotationMigrationTest.java`：
      两处门禁按 `BUSINESS.length == @Bean 方法数` 断言，须把新 handler 加入 `BUSINESS`
      并把数量断言 10→12、33→34，SHALL NOT 漏改。
- [x] 1.4 `all-in-one/src/main/java/.../config/AllInOneImportConfiguration.java` 删去
      `:120-122` 三行按类 `@Import`（`GsToCs` / `GsToSs` / `SsToCs` 的 common FQN）；
      `all-in-one/src/test/java/.../config/AllInOneImportCoverageTest.java` 的
      `BATCH_1D1` 数组删去对应 3 个 common FQN 字符串，并核对项数断言一致。
      复核落点：`CentralHandlerConfiguration` / `SceneHandlerConfiguration` 已在本清单内。
- [x] 1.5 先用全库 grep 确认 `CommonHandlerModule` / `CommonHandlerComponent` 无生产调用点
      （预期仅 `CommonHandlerComponentTest` 引用），再删除
      `common/src/main/java/.../common/di/CommonHandlerModule.java`、
      `common/src/main/java/.../common/di/CommonHandlerComponent.java`、
      `common/src/test/java/.../common/di/CommonHandlerComponentTest.java`。
      理由见 `design.md` 决策 4；`ExplicitCollectionConfig` 与 7 个模块的
      `*ProcessGraphEntry` 装配链不动。
- [x] 1.6 拆 `common/src/test/java/.../common/heartbeat/ServerHeartbeatHandlersTest.java`：
      - 注解 / `getMessageId` / `peer` 与「8193 两来源共存」用例移到
        `central-server/src/test/java/.../centralserver/heartbeat/CentralHeartbeatHandlersTest.java`
        （`MessageHandlerManager` 共存用例只留 GS/SS 两个 central handler）；
      - GS→SS 的注解与 msgId 用例移到
        `scene-server/src/test/java/.../sceneserver/heartbeat/SceneHeartbeatHandlersTest.java`；
      - 反射断言 `ServerConnectionManager.GATE_HEARTBEAT_REQUEST_MSG_IDS` /
        `SCENE_HEARTBEAT_REQUEST_MSG_IDS` / `heartbeatResponseMsgId` / `heartbeatRequestMsgIds`
        与「数值重叠记录」共 5 个用例**留在 common**（被测类在 common），
        原文件保留并删去对三个已迁走 handler 的 import 与用例。
      - 三个测试类均需保持 `@DisplayName` 与断言不变，仅调整包与 import。
      - 新建的 Java 文件 SHALL 为 CRLF 行尾；提交前跑 `mvn -q spotless:apply` 修正，
        否则 Spotless ratchet 会把纯 LF 文件判为整文件违规。
- [x] 1.7 第一批定向回归（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）。
      实际命令：
      `mvn -pl common,central-server,scene-server,all-in-one -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=ServerHeartbeatHandlersTest,CentralHeartbeatHandlersTest,SceneHeartbeatHandlersTest,ExplicitCollectionConfigTest,AllInOneImportCoverageTest,CentralHandlerAnnotationMigrationTest,SceneHandlerAnnotationMigrationTest test`
      证据：退出码 0 / BUILD SUCCESS；common 10 例（ExplicitCollectionConfigTest 5 + ServerHeartbeatHandlersTest 5）、
      scene 3 例（SceneHandlerAnnotationMigrationTest 2 + SceneHeartbeatHandlersTest 1）、
      central 5 例（CentralHandlerAnnotationMigrationTest 2 + CentralHeartbeatHandlersTest 3）。
      `AllInOneImportCoverageTest` 因 all-in-one surefire 硬编码 `skipTests=true` 未执行（该测试类 Javadoc 已说明），
      其编译由 `mvn -pl ... -am test-compile -DskipTests` 通过（退出码 0）覆盖。
      被测试树：本批提交前的工作区；各批 commit hash 在 §4.1 汇总记录。
      **单独本地 commit（不 push）**，commit message 注明本 change 名与「第一批：handler 归服」。

## 2. 第二批：补齐 C++ ping 新鲜判据

> 对应 `specs/server-to-server-heartbeat/spec.md` 的 7 个 Scenario（1.1 / 1.2 / 1.3 / 2.1 / 2.2 / 2.3 / 2.4）。
> 落地规则见 `design.md` 决策 5-6；实现细节不得超出该决策。

- [x] 2.1 改 `central-server/src/main/java/.../connection/SceneServerRegistry.java`：
      - 新增 `private static final long SS_PING_STALE_THRESHOLD_MILLIS = 60_000L`，
        Javadoc 写明 C++ `c_tSSPingCSCDTick * 2`（10s×2=20s）与 Java 30s×2=60s 的推导
        （对应 **Scenario 2.3**）；
      - `Entry` 增加 `long lastPingTimeMillis`；`register()` 创建/替换 Entry 时初始化为
        `System.currentTimeMillis()`（对应 **Scenario 1.3**）；重注册保留 `battleNum` 的同时
        也刷新新鲜时间；
      - 新增 `public void touchPing(int ssid)`，仅在已登记实例上刷新新鲜时间；
      - `selectLeastLoadedSsid()` 遍历时增加新鲜过滤（对应 **Scenario 2.1 / 2.2**）；
      - `isUsable()` 与 `findChannel()` **不改**（对应 **Scenario 2.4**）。
- [x] 2.2 改搬移后的
      `central-server/src/main/java/.../handler/SsToCsHeartbeatHandler.java`：
      - 按 `SsAskRegisteHandler.java:26-27` 形态加
        `@Autowired(required = false) private SceneServerRegistry sceneServerRegistry`；
      - 用 `SceneServerIdentity.readSsid(ctx.channel())` 取 ssid，非空且 registry 非 null 时
        调 `touchPing`（对应 **Scenario 1.1**）；
      - 顺序对齐 C++ `CSKernel_MainThread.cpp:155-158`：按现有实现组 `CSToSS.PingRet`
        → 刷新新鲜时间 → `NetUtils.sendMsg`；回包消息类型与 msgId 不变，
        time 字段沿用现状（既有偏差，见 design.md 的 Non-Goals）；
      - **不改** `GsToCsHeartbeatHandler`：Gate 发来的 8193 不刷新任何 SS 新鲜时间
        （对应 **Scenario 1.2**）。
- [x] 2.3 扩 `central-server/src/test/java/.../connection/SceneServerRegistryTest.java`，
      新增用例并在方法名或紧邻注释中带对应 Scenario 编号：
      - `scenario1_3_registeredInstanceIsFreshBeforeFirstPing`（**1.3**）
      - `scenario2_1_staleInstanceIsSkipped`（**2.1**）
      - `scenario2_2_allStaleReturnsNoInstance`（**2.2**）
      - `scenario2_3_thresholdIsTwoHeartbeatPeriods`（**2.3**）
      - `scenario2_4_findChannelIgnoresFreshness`（**2.4**）
      测试需可注入可控时钟（给 `SceneServerRegistry` 加包级或构造注入的时钟参数，
      不得用 `Thread.sleep`）。既有 7 个用例断言保持全绿。
- [x] 2.4 在 `central-server/src/test/java/.../centralserver/heartbeat/CentralHeartbeatHandlersTest.java`
      补两个用例并带 Scenario 编号：
      - `scenario1_1_ssPingRefreshesFreshness`（**1.1**）：用 `EmbeddedChannel` +
        `SceneServerIdentity.writeSsid` + 反射注入 `SceneServerRegistry`，断言 ping 后新鲜时间被刷新；
      - `scenario1_2_gsPingDoesNotRefreshFreshness`（**1.2**）：GS→CS handler 不触碰 registry，
        并加 `assertThrows(NoSuchFieldException)` 结构断言，确保它不持有 `sceneServerRegistry` 字段。
- [x] 2.5 **语义锁定测试的真红验证**（按 config.yaml tasks 规则，逐条写明并在勾选时记录结果）：
      - 对 **Scenario 2.1 / 2.2 / 2.3**：临时删掉 `SceneServerRegistry.selectLeastLoadedSsid()`
        里的新鲜过滤判断（或把 `SS_PING_STALE_THRESHOLD_MILLIS` 改成 `Long.MAX_VALUE`），
        要求 `scenario2_1_staleInstanceIsSkipped` 与 `scenario2_2_allStaleReturnsNoInstance` **FAIL**；
        恢复后重新通过。
      - 对 **Scenario 1.1**：临时删掉 `SsToCsHeartbeatHandler.handle()` 里的 `touchPing` 调用，
        要求 `scenario1_1_ssPingRefreshesFreshness` **FAIL**；恢复后重新通过。
      - 对 **Scenario 1.3**：临时删掉 `register()` 里 `lastPingTimeMillis` 的初始化，
        要求 `scenario1_3_registeredInstanceIsFreshBeforeFirstPing` **FAIL**。
      - 对 **Scenario 1.2 / 2.4**：这两条是「不得发生」的约束，红验证方式为反向破坏——
        临时在 `GsToCsHeartbeatHandler` 里加一次 `touchPing` / 在 `findChannel` 里加新鲜过滤，
        要求对应用例 **FAIL**。
      记录：每次破坏后的实际 FAIL 用例名与退出码，恢复后复跑的通过数。
      实际执行记录（破坏脚本用 try/finally 自动恢复，`RESTORED=1` 已确认；恢复后 grep 复核
      `60_000L` / `touchPing(ssid)` / `new Entry(channel, now)` / `findChannel` 原样，
      `GsToCsHeartbeatHandler` 无 `sceneServerRegistry` 字段）：
      - **GROUP-A**（删 `selectLeastLoadedSsid()` 里的新鲜过滤块）：EXIT=1 / BUILD FAILURE，FAIL 5 例：
        `scenario2_1_staleInstanceIsSkipped`（expected <2> but was <1>）、
        `scenario2_2_allStaleReturnsNoInstance`（expected null but was <1>）、
        `scenario2_4_findChannelIgnoresFreshness`（expected null but was <1>）、
        `scenario1_1` / `scenario1_2` 的前置断言（expected null but was <7>）；
        既有 7 个用例全通过，无误伤。
      - **GROUP-B**（删 `touchPing` 调用 + `register` 初始化改 0 + `findChannel` 加过滤 +
        给 `GsToCsHeartbeatHandler` 加 `sceneServerRegistry` 字段）：EXIT=1 / BUILD FAILURE，FAIL 9 例，
        含 `scenario1_1`（expected <7> but was null）、`scenario1_2`（结构断言）、
        `scenario1_3`（expected <1> but was null）、`scenario2_3`（expected <1> but was null）、
        `scenario2_4`（expected channel but was null）；`register` 改 0 连带影响 4 个既有用例，
        属粗暴破坏的预期副作用。
      - 另一组破坏（阈值改 `Long.MAX_VALUE`）使 `scenario2_3` 的常量断言 FAIL
        （expected <60000> but was <9223372036854775807>），补上 2.3 数值锁定的红证据。
      - 恢复后复跑：17 例全绿（SceneServerRegistryTest 12 + CentralHeartbeatHandlersTest 5），
        EXIT=0 / BUILD SUCCESS；连同其余定向用例共 32 例全绿。
- [x] 2.6 第二批定向回归（实际合并为一条命令，带 `-Dsurefire.failIfNoSpecifiedTests=false`）：
      `mvn -pl common,central-server,scene-server,all-in-one -am -Dsurefire.failIfNoSpecifiedTests=false -Dtest=SceneServerRegistryTest,CentralHeartbeatHandlersTest,ServerHeartbeatHandlersTest,SceneHeartbeatHandlersTest,ExplicitCollectionConfigTest,AllInOneImportCoverageTest,CentralHandlerAnnotationMigrationTest,SceneHandlerAnnotationMigrationTest test`
      证据：EXIT=0 / BUILD SUCCESS；common 10 例、scene 3 例、central 19 例
      （SceneServerRegistryTest 12 + CentralHeartbeatHandlersTest 5 + CentralHandlerAnnotationMigrationTest 2），
      共 32 例全绿；`AllInOneImportCoverageTest` 因 all-in-one `skipTests=true` 未执行
      （编译由 `mvn -pl ... -am test-compile -DskipTests` 覆盖）。
      被测试树：本批提交前的工作区；各批 commit hash 在 §4.1 汇总记录。
      **单独本地 commit（不 push）**，commit message 注明「第二批：补齐 C++ ping 新鲜判据」。

## 3. 全量验证与文档同步

- [x] 3.1 全量回归（基于同一个 commit `ac97f54d`）：
      `mvn test` 与 `mvn clean install -DskipTests`，均 EXIT=0 / BUILD SUCCESS。
      证据：首次全量 `mvn test` 中
      `CentralPeriodicTaskTest.failingTaskShallNotBlockOthers` 因 2 秒 deadline 在全量负载下
      超时 FAIL 1 例（该测试用 2s 等待 50ms 周期任务触发，与本次改动无关）；
      单独重跑该测试 5/5 通过（BUILD SUCCESS）后，重跑全量 `mvn test` BUILD SUCCESS：
      common 92 / scene-server 1134 / gate-server 18 / login-server 14 / central-server 170 /
      balance-server 14 / robot-client 18，全模块 0 Failures / 0 Errors；
      `mvn clean install -DskipTests` BUILD SUCCESS。
      定向回归与全量均基于 `ac97f54d`（其间无代码提交），符合「同一 commit」要求。
- [x] 3.2 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
      （`subagent_type: doc-syncer`），prompt 给出：本 change 目录、两批改动的 Java 文件清单、
      C++ 原件绝对路径与行号（`CSKernel_MainThread.cpp:146-159`、`:243-257`、`:300-334`、
      `CSSSInfo.cpp:58-60`、`SceneSession.cpp:120`、`FBAll_Const.h:40`、
      `SSWorkThreadMgr.cpp:30-32`）、
      以及要同步的文档清单：
      - `docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md:264`
        —— **改写**「刻意差异 1」：不再是「因放 common 无法回调 central」，而是记录
        「handler 归服后已补齐 C++ ping 新鲜判据，阈值按 Java 30s 周期调足为 60s」；
        同一节的「Java 迁移提示」补一条选路新鲜过滤说明。
      - `details/00-索引与写作约定.md`：按模块章节登记本轮条目。
      - `08-Java迁移代码对照表.md`：补本轮涉及项的对齐状态与关键落点。
      - 若 `01`~`07` 主文档对应章节未覆盖，在其**末尾追加小节**（只增不改、不重编号）。
      - 回写前须先实测目标 md 的 CR/LF（纯 CRLF 用 `\r\n`、纯 LF 用 `\n`；
        混合行尾文件由主 agent 复核后再写），遵守「修改已有文件 SHALL 保持行尾不变」。
      doc-syncer 只写文档，不改 Java、不归档、不 commit。
- [x] 3.3 主 agent 复核 doc-syncer 产出（对照上述 C++ 行号与 Java 落点逐条核对），
      提交文档改动（可单独 commit，注明本 change 名）。
      复核结论：4 个文档均为纯追加（`git diff -- docs/` 无删除行）、行尾保持
      （02/08 纯 LF、00/01 纯 CRLF，python 实测）、UTF-8 无 BOM；
      Java 行号 31/39/104/129/138/40/50/55/57/697 与 C++ `:298-334`、`:146-159`、
      `:243-257`、`:177-178` 逐条 `grep -n` 实测一致；【待确认】两点、越界发现齐全。

## 4. 收尾

- [x] 4.1 勾选本文件全部条目并补齐各验证任务的证据（命令 / 退出码 / 用例数 / commit hash）；
      运行 `openspec validate --changes` 并记录结果。
      已产生的本地 commit：第一批 `77d2a923`（handler 归服 + 建 change）、
      第二批 `ac97f54d`（补齐 C++ ping 新鲜判据）、文档同步 `b18fdf6c`。
      `openspec validate --changes` 结果：12 passed, 0 failed（EXIT=0）。
- [x] 4.2 归档 change（`mv` 到
      `openspec/changes/archive/2026-11-17-align-cpp-heartbeat-handler-ownership/`）
      并同步主 spec `openspec/specs/server-to-server-heartbeat/spec.md`
      （把 delta 的 2 条 ADDED Requirements 追加进 `## Requirements` 末尾，保持 LF 行尾）；
      本地 commit（不 push），在回复中报告 commit hash 与「未推送，由你推送」。

## 验收追踪表

| Scenario | 验收任务 | 测试位置 |
|---|---|---|
| 1.1 | 2.2 / 2.4 / 2.5 | `CentralHeartbeatHandlersTest#scenario1_1_ssPingRefreshesFreshness` |
| 1.2 | 2.2 / 2.4 / 2.5 | `CentralHeartbeatHandlersTest#scenario1_2_gsPingDoesNotRefreshFreshness` |
| 1.3 | 2.1 / 2.3 / 2.5 | `SceneServerRegistryTest#scenario1_3_registeredInstanceIsFreshBeforeFirstPing` |
| 2.1 | 2.1 / 2.3 / 2.5 | `SceneServerRegistryTest#scenario2_1_staleInstanceIsSkipped` |
| 2.2 | 2.1 / 2.3 / 2.5 | `SceneServerRegistryTest#scenario2_2_allStaleReturnsNoInstance` |
| 2.3 | 2.1 / 2.3 / 2.5 | `SceneServerRegistryTest#scenario2_3_thresholdIsTwoHeartbeatPeriods` |
| 2.4 | 2.1 / 2.3 / 2.5 | `SceneServerRegistryTest#scenario2_4_findChannelIgnoresFreshness` |
