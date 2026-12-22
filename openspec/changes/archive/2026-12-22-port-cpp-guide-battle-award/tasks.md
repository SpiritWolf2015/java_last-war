# Tasks：port-cpp-guide-battle-award（F3 实施）

本 change 按 `audit-newbie-guide-battle-flow` 的 F3 段实施 G4（引导战专属结算奖励），
SHALL 完整复刻 C++ `CCSGuideBattle::CaculateResult` 与 `LoadGuideBattleEndAward`；
SHALL NOT 补结束回大厅（F4）、死协议销项（F5）或无 Java 等价仓储的分支。
所有命令先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 奖励资源与配置模型（D1 / D3 / J1 / S23）

- [x] 1.1 新增 `central-server/src/main/resources/CSBattleMgr/CS_Award.xml`
  （UTF-8 无 BOM、LF），逐字对齐 `cpp_lastwar/conf/CSBattleMgr/CS_Award.xml:1-12`
  的 `<Award><info mapid="1000">` 与 `id/cp/rmb/hero/Rune/skin/exp` 七个节点。
  验证：`python -c "import io;b=open('central-server/src/main/resources/CSBattleMgr/CS_Award.xml','rb').read();assert not b.startswith(bytes([0xEF,0xBB,0xBF]));b.decode('utf-8');print('ok')"` 通过。
- [x] 1.2 在 `central-server/src/main/java/.../config/cs/CsConfigConsts.java` 追加
  `GUIDE_AWARD_CFG_PATH = "CSBattleMgr/CS_Award.xml"`（J1 常量集中）。
  该文件仅声明 `CsConfigConsts` 一个顶层类型（A10）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.3 新增 `central-server/src/main/java/.../config/cs/GuideAwardCfg.java`，落
  `config/cs` 目录、仅声明 `GuideAwardCfg` 一个顶层类型且 `implements ProcessPojo`；
  用 Lombok `@Getter`/`@Setter`，字段仅 `taskId` / `gold` / `diamond` / `heroid` /
  `runeid` / `skinid` / `exp`，SHALL NOT 声明任何手写方法（4.1.1）。
  验证：`mvn -pl central-server -Dtest=CentralServerLayerContractTest test`、
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.4 新增 `central-server/src/main/java/.../config/cs/GuideAwardCfgManager.java`，
  落 `config/cs` 目录、仅声明 `GuideAwardCfgManager` 一个顶层类型且 `implements ProcessDao`；
  `init()` 用 `CfgXml.loadRoot` + `children(root,"info")` + `attrIntOf(info,"mapid",0)` +
  `intOf(info, ...)` 载入 `Map<Integer, GuideAwardCfg>`；`getGuideAwardInfo(mapId)` 未命中
  SHALL 返回全零配置而非抛异常（`CSUserCfgMgr.cpp:873-880`）。无 `static final` 业务常量（J1）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_layer_hygiene.py` 通过。
- [x] 1.5 在 `central-server/src/test/java/.../config/cs/GuideAwardCfgManagerTest.java` 补
  对应 **S23** 的具名测试（方法名或注释 SHALL 携带 `S23`）：mapId=1000 取到
  taskId=1001 / gold=2540 / exp=150 且其余四字段为 0；未登记 mapId 取到全零配置。
  验证：定向 `mvn -pl central-server -Dtest=GuideAwardCfgManagerTest test` 通过，
  记录命令、退出码、用例数与 commit hash。

## 2. 引导专属结算与分流（D2 / D4 / D5 / D6 / S21 / S22 / S24–S27）

- [x] 2.1 新增 `central-server/src/main/java/.../battle/GuideBattleSettlementService.java`，
  落 `battle` 目录、仅声明 `GuideBattleSettlementService` 一个顶层类型且
  `implements ProcessService`；`settleGuideBattle(Battle, SSToCS.FinishBattle)` 返回结算人数：
  (a) `GuideAward` 消息对象与 `bFlag` SHALL 在循环外声明、跨玩家累积（D5，照抄原件）；
  (b) `CheckGuideTaskId` 等价判据用 `guideStepDao.isGuideEnd` /
  `completedTaskIds(...).contains(taskId)`，命中 SHALL `continue`（S24）；
  (c) gold/diamond/exp/heroid 逐项用 `User.addGold`/`addGems`/`addExp` 与
  `UserHeroRepository.save(new UserHero(...))`，填 `GuideAward.awardlist`；
  (d) `taskId>0` 用 `guideStepDao.appendTask(userId, taskId, false)`，成功后组 300 快照
  （`bSkipGuide` 或 `isGuideEnd` → `allcomp=true`，否则逐项 `addTaskid`）；
  (e) `guideStepDao.flushChanged(userId)` 与 `userStatusService.updateUserInfo(user)`；
  (f) 每个玩家循环末尾按累积 `bFlag` 经
  `centralServerConnector.getConnectionManager().trySendMsg(GATE_SERVER, 24581, order)`
  下发 302，300 同通道；nsid 由 `resolveNsidByUserId` 取得。
  SHALL NOT 照抄 `runeid` / `skinid` 分支与资源同步下发（D1）。
  service SHALL 只传 id 键给 dao、SHALL NOT 调实体 setter（J7：User.add* 为既有值对象原语，
  SHALL NOT 新增 setter 调用）。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_layer_hygiene.py` 与
  `mvn -pl central-server -Dtest=GuideBattleSettlementServiceTest test` 通过。
- [x] 2.2 改 `central-server/src/main/java/.../battle/BattleSettlementService.java`
  （单一顶层类型不变）：`settleBattle` 开头按
  `BattleType.Guide1 == battle.getBattleType()` 且引导结算服务已注入时委托
  `GuideBattleSettlementService` 并返回；新增 `configureGuideSettlement(...)`，
  既有 `configure(...)` 签名与泛型主链 SHALL NOT 改动。
  验证：`mvn -pl central-server -Dtest=BattleSettlementServiceTest test`、
  `python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 2.3 在 `central-server/src/test/java/.../battle/GuideBattleSettlementServiceTest.java`
  补对应 **S21 / S22 / S24 / S25 / S26 / S27** 的具名测试（方法名或注释 SHALL 携带对应场景号）：
  Guide1 分流且泛型零调用、Match 继续泛型；无战绩/成就/任务/首胜分发；
  已含 taskId 或已含 `ok` 时跳过；gold+2540 / exp+150 / 永久英雄 60001 与 awardlist 两项；
  仅 exp>0 时零 302 下发；结算后 `,1001` 进度串 + 一条 300（allcomp=false, taskid=[1001]）
  + 一次写回 + 用户资源更新。
  验证：定向 `mvn -pl central-server -Dtest=GuideBattleSettlementServiceTest test` 通过，
  记录命令、退出码、用例数与 commit hash。

## 3. 装配接线与语义锁（A2 / S28）

- [x] 3.1 改 `central-server/src/main/java/.../bootstrap/CentralRuntimeBootstrap.java`
  （单一顶层类型不变）：显式 `new` 出 `GuideAwardCfgManager`（并 `init()`）与
  `GuideBattleSettlementService` 并 `configure(...)` 注入；把后者注入
  `BattleSettlementService.configureGuideSettlement(...)`。
  SHALL NOT `getInstance()` / 容器反查 / Spring 注解 / 裸虚拟线程（A2 / A3）。
  验证：`mvn -pl central-server -Dtest=CentralRuntimeWiringTest,CentralProcessGraphSmokeTest test`、
  `python scripts/ci/check_di_contract_coverage.py`、`python scripts/ci/check_hotswap_shape.py`、
  `python scripts/ci/check_java_size.py --all` 通过。
- [x] 3.2 在 `central-server/src/test/java/.../battle/GuideBattleAwardContractTest.java`
  补对应 **S28** 的源码语义锁（方法名或注释 SHALL 携带 `S28`）：
  五个 `.proto` 零改动、结算状态读写落在既有全局 actor 命令链内、
  生产源码 SHALL NOT 出现 16434 / `AskUpdateGuideStep`(8225) 发送调用、
  SHALL NOT 出现 `AddRunes` / `SynCurGold` 等无仓储分支的自造实现、
  `cs-guide-battle-creation-entry` S6【待确认】未被代勾。
  **真红要求**：把结算状态读写上移到连接线程路径、往生产源码加 16434 发送调用、
  或往任一 `.proto` 追加字段，任一 SHALL 令 S28 FAIL；逐处字节级恢复后 GREEN 并记录真红证据。
  验证：定向 `mvn -pl central-server -Dtest=GuideBattleAwardContractTest test`，
  记录命令、退出码、用例数与 commit hash。

- [x] 3.3 【实现发现】精确化 `GuideBattleEntryContractTest.java` S6、`service/GuideLoginContractTest.java` S12 与
  `service/GuideStepCompletionContractTest.java` S20 的 `GuideAward` 判据：由「全库零命中」
  改为「302 仅由引导结算服务组包（恰一处）+ SS 侧零发送」，16434 /
  `NotifySSGuideBattleEnd` 待确认断言与协议冻结断言保持不动（D7，SHALL NOT 降低门禁强度）。
  验证：`mvn -pl central-server -Dtest=GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepCompletionContractTest,GuideBattleAwardContractTest test`
  通过（9/9）；归档 change 文字与主 spec 正文零改动。

## 4. 集成验证、文档沉淀与本地提交

- [x] 4.1 定向回归：`mvn -pl central-server
  -Dtest=GuideAwardCfgManagerTest,GuideBattleSettlementServiceTest,GuideBattleAwardContractTest,BattleSettlementServiceTest,GuideStepCompServiceTest,UpGuideBattleStepHandlerTest,GuideStepCompletionContractTest,GuideLoginContractTest test`
  （先 export JDK 25；F3 定向集全在 central-server，SHALL NOT 带 gate-server 触发 surefire 无匹配测试失败）。验证：记录命令、退出码、用例数与被测树 commit hash；
  全量 `mvn test` SHALL 基于同一 commit。
- [x] 4.2 全量门禁与协议冻结复核：
  `python scripts/ci/check_all.py`（含 step 3 线程归属、step 4 DI 契约、step 5/6 热更、
  step 11 层次卫生、step 12 规模、step 13 dispatch）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_hotswap_shape.py --all`、
  `python scripts/ci/check_java_size.py --all`、
  `openspec validate --changes`、`git diff --check`、
  `git diff --name-only -- '*.proto'` 为空。验证：逐条记录退出码；
  `thread_ownership_allowlist.txt` / `java_size_allowlist.txt` /
  `layer_hygiene_allowlist.txt` / `cross_thread_dispatch_allowlist.txt` SHALL 只减不增。
- [x] 4.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  （`subagent_type: doc-syncer`，prompt 明确 server token=`cs`、知识库目录
  `docs/cppToJava/servers/central/`、本 change 目录、改动过的 Java 文件清单、
  对应 C++ 原件绝对路径与行号），产出 `details/` 新篇并按模块章节登记
  `docs/cppToJava/servers/central/00-索引.md`。
  **文档信息架构契约**：目标类 `cppToJava/`，front matter
  （`status: current` / `owner` / `token: cs` / `updated`），登记到最近的 `00-索引.md`；
  SHALL NOT 建于 `legacy/` 或五类之外，归档历史文字冻结不改。
  验证：`python scripts/ci/check_docs.py` 通过，`git status --short` 与全库 grep 复核结论后由主 agent 提交。
- [x] 4.4 本段独立本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」；
  tasks 全部勾选、`openspec validate --changes` 通过、文档已提交后再归档 change
  （由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。

## Workflow follow-up

- F4（结束回大厅）、F5（死协议销项）SHALL 各开独立实施 change，SHALL NOT 与本段混批。
- 提交完成后只报告本地 commit hash 与「未推送」，由程序员自行 push。
