# Tasks：port-cpp-newbie-guide-progress（F1 实施）

本 change 按 `audit-newbie-guide-battle-flow` 的 F1 段实施 G1 / G2 / G7，SHALL 完整复刻 C++
`SUserGuideSteps` / `PosUserCSCurtGuideSteps` / `LoadDevUnlockCfg` / `CheckIfInGuideBattle`；
SHALL NOT 补 8242（F2）、结算奖励（F3）、结束回大厅（F4）、死协议销项（F5）。
所有命令先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 开发开关与常量（D5 / J1）

- [x] 1.1 新增 `central-server/src/main/resources/CSConfig/DevUnlockCfg.xml`
  （UTF-8 无 BOM、LF），对齐 `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSConfig/DevUnlockCfg.xml:1-25`
  的 `<DevUnlockCfg>` 节点与 5 个开关默认值。验证：`python -c "import io;b=open('central-server/src/main/resources/CSConfig/DevUnlockCfg.xml','rb').read();assert not b.startswith(bytes([0xEF,0xBB,0xBF]));b.decode('utf-8');print('ok')"` 通过。
- [x] 1.2 在 `central-server/src/main/java/.../config/cs/CsConfigConsts.java` 追加
  `DEV_UNLOCK_CFG_PATH = "CSConfig/DevUnlockCfg.xml"`（J1 常量集中）。该文件仅声明
  `CsConfigConsts` 一个顶层类型、无嵌套类型 / lambda / switch（A10），单类有效行远低于 2000。
  验证：`python scripts/ci/check_hotswap_shape.py` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.3 新增 `central-server/src/main/java/.../config/cs/DevUnlockCfgManager.java`，落
  `config/cs` 目录、仅声明 `DevUnlockCfgManager` 一个顶层类型且 `implements ProcessDao`（4.2，
  恰好一个契约）；用 `CfgXml.loadRoot` 读一次，`Debug=0` 强制 `SkipGuide=false`
  （`CSUserCfgMgr.cpp:424-433`），节点缺失 / 非法值记英文告警并保持 off（`:370-376`）。
  无 `static final` 业务常量（J1 已在 1.2）、无 `transient`（J4）、不带 `Utils` 后缀（J8）。
  验证：`mvn -pl central-server -Dtest=DevUnlockCfgManagerTest test` 与
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.4 在 `central-server/src/test/java/.../config/cs/DevUnlockCfgManagerTest.java` 补
  对应 **S7 / S8** 的具名测试（方法名或注释 SHALL 携带 `S7` / `S8`）：
  `Debug=0 && SkipGuide=1` 生效为关闭；配置文件缺失 / 节点缺失 / 非法字符串三种情况各记告警且保持关闭。
  验证：定向 `mvn -pl central-server -Dtest=DevUnlockCfgManagerTest test` 通过，记录命令、退出码、
  用例数与被测树的 commit hash。

## 2. 教学进度状态模型与 dao（D3 / G1 / S1–S3）

- [x] 2.1 新增 `central-server/src/main/java/.../user/guide/GuideStepState.java`，落
  `user/guide` 目录、仅声明 `GuideStepState` 一个顶层类型且 `implements ProcessPojo`；
  Lombok `@Getter` / `@Setter` 生成访问器，源码 SHALL 只保留字段
  `String csContinueGuide` 与 `boolean changed`、构造器与注解，SHALL NOT 声明任何手写方法
  （4.1.1 POJO 严格判据）。无 `transient`（J4）、无 `static final` 常量（J1）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 与
  `mvn -pl central-server -Dtest=CentralServerLayerContractTest test` 通过。
- [x] 2.2 新增 `central-server/src/main/java/.../user/guide/GuideStepDao.java`，落
  `user/guide` 目录、仅声明 `GuideStepDao` 一个顶层类型且 `implements ProcessDao`。
  **作用域 = process，owner 线程 = 全局 actor**；运行态用普通 `Map<Long, GuideStepState>`，
  SHALL NOT 加锁 / `volatile` / `Atomic*` / 并发容器（规则 1/2，`thread_ownership_allowlist.txt`
  SHALL 只减不增）。具名入口：`loadSteps(userId)`（无行时惰性补行，兼顾新号建行，避免重复入口无生产调用点） /
  `appendTask(userId, taskId, markEnd)` / `completedTaskIds(userId)` / `isGuideEnd(userId)` /
  `flushChanged(userId)`；`,` / `ok` 解析、去重、`CheckGuideTaskId` 语义、`bIsChange` 门控写回
  全在 dao 内（`CSUserDBDataStruct.h:333-399`），service SHALL NOT 调实体 setter（J7）。
  SQL 参数一律占位符绑定，写回仅 `update gameuser_guide set obj_cs_guide_com_steps=? where obj_id=?`
  （`CSUserDBDataStruct.h:389-398`）。单类 ≤2000 / 单方法 ≤200 有效行。
  验证：`python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_all.py` 第 3 步、`python scripts/ci/check_hotswap_shape.py`、
  `python scripts/ci/check_java_size.py --all` 与 `mvn -pl central-server -Dtest=GuideStepDaoTest test` 通过。
- [x] 2.3 在 `central-server/src/main/resources/schema.sql` 末尾追加 `gameuser_guide` 表
  （`obj_id` 主键、`obj_cs_guide_com_steps` / `obj_ss_battle_steps`，列名对齐
  `cpp_lastwar/conf/dbsql/fball_gamedb.sql:64-69`）；用两库都接受的朴素
  `CREATE TABLE IF NOT EXISTS`，SHALL NOT 带 `ENGINE=InnoDB` / `AUTO_INCREMENT`。
  同步在 `repository/JdbcStatusRepository.java` 的启动壳 DDL 清单追加
  `CREATE TABLE IF NOT EXISTS gameuser_guide`（`SqliteEntityTableBootstrapTest` S2 要求
  schema.sql 与启动壳表名集合严格相等）。验证：`git diff --check` 通过，
  `grep -n "gameuser_guide" central-server/src/main/resources/schema.sql` 命中，
  `mvn -pl central-server -Dtest=SqliteEntityTableBootstrapTest test` 通过；
  SQLite / MySQL 真机建表差异按 design【待确认】3 保留。
- [x] 2.4 在 `central-server/src/test/java/.../user/guide/GuideStepDaoTest.java` 补对应
  **S1 / S2 / S3** 的具名测试（方法名或注释 SHALL 携带 `S1` / `S2` / `S3`）：新号空进度行与老号加载、
  `,1001` → `,1001,1002` → 重复 1001 拒绝 → `,1001,1002,1003,ok` 且含 `ok` 后拒绝追加、
  只读路径零写回 / 追加路径写回一次并清脏标记。
  验证：定向 `mvn -pl central-server -Dtest=GuideStepDaoTest test` 通过，记录命令、退出码、用例数与 commit hash。

## 3. 登录下发与顶号保护（D2 / D4 / G2 / G7 / S4–S6 / S9–S10）

- [x] 3.1 新增 `central-server/src/main/java/.../service/GuideProgressConsts.java`（J1 常量集中），
  仅声明 `GuideProgressConsts` 一个顶层类型；放 `GUIDE_SIGN=","` / `GUIDE_END_MARK="ok"` /
  `ASK_ID_LOGIN=8193` / `MSG_ID_GUIDE_RESP=300` / `MSG_ID_ORDER_POST_TO_GC=24581` /
  `ERR_GUIDE_USER_FORBIT`（Java 小整数口径，负值对齐留【待确认】2）。
  验证：`python scripts/ci/check_hotswap_shape.py` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [x] 3.2 新增 `central-server/src/main/java/.../service/GuideLoginService.java`，落
  `service` 目录、仅声明 `GuideLoginService` 一个顶层类型且 `implements ProcessService`：
  (a) `bSkipGuide` 或含 `ok` → `allcomp=true`，否则按 `,` split 出正整数逐项 `addTaskid`；
  (b) 组 `GSToGC.GuideCSStepInfo` 经 `CSToGS.OrderPostToGC.UserNetInfo(gcnid=nsid)`、
  `othermsgid=300`、`NetUtils.sendMsg(channel, 24581, order)` 下发（照
  `GuideBattleCreationService.java:355-372`）；(c) 顶号判定读既有
  `UserStatusService.getUserInfoObject(userId).getBattleInfo()`，`battleId>0 && battleType==Guide1`
  时回 `GSToGC.AskRet(askid=8193, errorcode=ERR_GUIDE_USER_FORBIT)` 并拒绝；
  (d) 开发跳过分支 SHALL NOT 改内存状态或落库。service SHALL 只传 id 键给 dao、
  SHALL NOT 调实体 setter（J7）、SHALL NOT 持有 `BattleSession`（J9 不适用）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_layer_hygiene.py` 与
  `mvn -pl central-server -Dtest=GuideLoginServiceTest test` 通过。
- [x] 3.3 在 `central-server/src/test/java/.../service/GuideLoginServiceTest.java` 补对应
  **S4 / S5 / S6 / S9 / S10** 的具名测试（方法名或注释 SHALL 携带对应场景号）：
  含 `ok` 与跳过开关各下发 `allcomp=true` 且 `othermsgid=300` / 外层 24581；
  `,1001,1002` 下发 `taskid=[1001,1002]`、空段与非数字段跳过；
  跳过开关开启时状态与脏标记不变且零写回、关闭后按真实进度下发；
  Guide1 中回 `askid=8193` 且不执行上线绑定 / 在线写入 / 登录成功下发；
  `battleId=0` / `Guide2` / `Match` / 新号四种放行。
  验证：定向 `mvn -pl central-server -Dtest=GuideLoginServiceTest test` 通过，记录命令、退出码、
  用例数与 commit hash。

## 4. 命令通道与装配接线（D2 / D6 / S11–S12）

- [x] 4.1 新增 `central-server/src/main/java/.../handler/GuideLoginCommand.java`，落
  `handler` 目录、仅声明 `GuideLoginCommand` 一个顶层类型且 `implements Runnable`
  （照 `GuideBattleCommand.java:14`）；命令体内依次做引导行初始化 / 进度加载 /
  300 下发 / 标脏写回，SHALL NOT 写 `UserStatusService` 状态。无 lambda / 方法引用 /
  匿名类 / 嵌套类型 / switch（A10）。
  验证：`python scripts/ci/check_hotswap_shape.py` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [x] 4.2 改 `central-server/src/main/java/.../handler/ReportGCMsgHandler.java` 与 `service/UserStatusService.java`（新增 `resolveUserIdByName` 供登录期顶号判定，对齐 C++ `m_AllUserName2GUIDMap`）
  （`handler` 目录、单一顶层类型 `ReportGCMsgHandler` 不变）：在 `handleAskLogin` 的
  `handleUserLogin` **之前**经 `GuideLoginService` 做顶号判定，命中即 return（D2）；
  放行的登录分支末尾追加 `commandSink.accept(new GuideLoginCommand(...))`。
  **dispatch 调用点线程来源**：8195 由 GS 连接虚拟线程进入，属跨线程边界，
  SHALL 只投递具名命令、SHALL NOT 在连接线程读写引导进度状态；
  SHALL NOT 改 `getMessageId()`(8195)，SHALL NOT 新建第二个 8240 认领者（A5）。
  验证：`python scripts/ci/check_cross_thread_dispatch.py`、
  `python scripts/ci/check_all.py` 第 13 步、`python scripts/ci/check_hotswap_shape.py`、
  `python scripts/ci/check_java_size.py --all` 与
  `mvn -pl central-server -Dtest=GuideBattleEntryContractTest,CentralHandlerTest test` 通过；
  SHALL NOT 向 `cross_thread_dispatch_allowlist.txt` 追加同线程调用点条目。
- [x] 4.3 改 `central-server/src/main/java/.../bootstrap/CentralRuntimeBootstrap.java`
  （`bootstrap` 目录、单一顶层类型不变）：在既有
  `guideBattleCreationService.configure(...)`（`:298-300`）附近显式 `new` 出
  `DevUnlockCfgManager` / `GuideStepDao` / `GuideLoginService` 并 `configure(...)` 注入；
  图初始化后把 `commandSink` 与 `guideLoginService` 显式注入 `ReportGCMsgHandler`
  （`:308-312` 扩展）。SHALL NOT `getInstance()` / 容器反查 / Spring 注解 / 反射字段注入（A2），
  SHALL NOT 起裸虚拟线程（A3）。
  验证：`mvn -pl central-server -Dtest=CentralRuntimeWiringTest,CentralProcessGraphSmokeTest test`、
  `python scripts/ci/check_di_contract_coverage.py`、`python scripts/ci/check_hotswap_shape.py`、
  `python scripts/ci/check_java_size.py --all` 通过。
- [x] 4.4 在 `central-server/src/test/java/.../service/GuideLoginContractTest.java` 补对应
  **S11 / S12** 的源码语义锁（方法名或注释 SHALL 携带 `S11` / `S12`）：
  S11 扫描引导进度运行态读写调用点只落在全局 actor 可达路径；
  S12 校验五个 `.proto` 零改动、生产源码无 16434 / 8231 / `GuideAward` 发送调用、
  无第二个 8195 / 8240 认领者，且 `cs-guide-battle-creation-entry` S6【待确认】未被代勾。
  **真红要求**：把 `GuideStepDao` 的读写调用上移到 `ReportGCMsgHandler.handleAskLogin`
  连接线程路径 S11 SHALL FAIL；往任一生产源码加一行 16434 发送调用 S12 SHALL FAIL；
  往任一 `.proto` 追加一个字段 S12 SHALL FAIL。三处均须字节级恢复后 GREEN 并记录真红证据。
  验证：定向 `mvn -pl central-server -Dtest=GuideLoginContractTest test`，记录命令、退出码、
  用例数与 commit hash。

## 5. 集成验证、文档沉淀与本地提交

- [x] 5.1 定向回归：`mvn -pl central-server -Dtest=DevUnlockCfgManagerTest,GuideStepDaoTest,GuideLoginServiceTest,GuideLoginContractTest,GuideBattleCreationServiceTest,GuideBattleEntryContractTest,CentralServerLayerContractTest,ThreadOwnershipContractTest test`
  （先 export JDK 25）。验证：记录命令、退出码、用例数与被测树 commit hash；
  全量 `mvn clean test` SHALL 基于同一 commit。
- [x] 5.2 全量门禁与协议冻结复核：
  `python scripts/ci/check_all.py`（含 step 3 线程归属、step 4 DI 契约、step 5/6 热更、
  step 11 层次卫生、step 12 规模、step 13 dispatch）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_hotswap_shape.py --all`、
  `python scripts/ci/check_java_size.py --all`、
  `openspec validate --changes`、`git diff --check`、
  `git diff --name-only -- '*.proto'` 为空。验证：逐条记录退出码；
  `thread_ownership_allowlist.txt` / `java_size_allowlist.txt` / `layer_hygiene_allowlist.txt` /
  `cross_thread_dispatch_allowlist.txt` SHALL 只减不增。
- [x] 5.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  （`subagent_type: doc-syncer`，prompt 明确 server token=`cs`、知识库目录
  `docs/cppToJava/servers/central/`、本 change 目录、改动过的 Java 文件清单、
  对应 C++ 原件绝对路径与行号），产出 `details/` 新篇并按模块章节登记
  `docs/cppToJava/servers/central/00-索引.md`，必要时补对照表。
  **文档信息架构契约**：目标类 `cppToJava/`，front matter
  （`status: current` / `owner` / `token: cs` / `updated`），登记到最近的 `00-索引.md`；
  SHALL NOT 建于 `legacy/` 或五类之外，归档历史文字冻结不改。
  验证：`python scripts/ci/check_docs.py` 通过，`git status --short` 与全库 grep 复核结论后由主 agent 提交。
- [ ] 5.4 本段独立本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」；
  tasks 全部勾选、`openspec validate --changes` 通过、文档已提交后再归档 change
  （由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。

## Workflow follow-up

- F2（`GuideCSStepComp` 8242 与 8231 消费侧）、F3（奖励结算）、F4（结束回大厅）、
  F5（死协议销项）SHALL 各开独立实施 change，SHALL NOT 与本段混批。
- 归档前确认评估 change `audit-newbie-guide-battle-flow/tasks.md 1.5` 的知识库回写已完成。
- 提交完成后只报告本地 commit hash 与「未推送」，由程序员自行 push。
