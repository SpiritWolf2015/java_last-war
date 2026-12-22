# Tasks：port-cpp-guide-battle-go-hall（F4 实施）

本 change 按 `audit-newbie-guide-battle-flow` 的 F4 段实施 G5（结束回大厅与战斗内表现），
SHALL 完整复刻 C++ `CSSGuideBattle::SetCaseDeadReasonInfo`(301) 与
`CCSUserMgr::OnMsgFromSS_AskUserGoHall`(8226) **消费侧**；
SHALL NOT 重复补已落地的 `AskQuickBattleEnd`(16412) / `FinishBattle`(8310) 链，
SHALL NOT 补 8226 发送侧、16434、16407、8225 空实现与 `CompSSGuideBattle`（G8 / F5）。
所有命令先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 常量与 SS 战斗内 301 击杀表现（D1 / D2 / D3 / D6 / J1 / S29 / S30）

- [x] 1.1 新增 `scene-server/src/main/java/.../battle/system/GuideKillConsts.java`
  （`*Consts` 顶层常量类，J1 豁免常量位置）：`MSG_ID_GUIDE_KILLS_INFO = 301`
  及 301 组包相关常量。该文件仅声明一个顶层类型（A10）。
  验证：`python scripts/ci/check_hotswap_shape.py --all`、
  `python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_layer_hygiene.py` 通过。
- [x] 1.2 新增 `scene-server/src/main/java/.../battle/system/GuideKillNotifyService.java`：
  落 `battle/system` 目录、仅声明一个顶层类型且 `implements InBattleService`、
  `@BattleScope` + `@Inject` 构造器注入 `BattleNotifyGateway`（SHALL NOT 注入 `BattleSession`，J9）。
  `onUnitDead(GameUnit unit, GameUnit killer)` 的条件 SHALL 逐字对齐
  `SSGuideBattle.cpp:289`（`deadObj->IfHero() && pcReasonGO->IfHero() || deadObj->IfNPC_Building()`）：
  `(unit instanceof Hero && killer instanceof Hero) || (unit instanceof NPC && 建筑 NPC 判据)`；
  条件命中时组 `GSToGC.GuideKillsInfo{msgid=301, guid=killer.getObjectId(),
  npctype=unit.getObjectType().getCode()}` 并经 `sendMsgToAllWatcher(msg, msgId)` 下发（D3）。
  SHALL NOT 由 `new` 产生、SHALL NOT 加手写装配器（DI 单轨）；SHALL NOT 照抄 C++ `pInfo`
  未下标化笔误（D6）；service 内 SHALL NOT 出现业务 `static final` 常量（J1）、
  SHALL NOT 调实体 setter（J7）。
  验证：`python scripts/ci/check_di_contract_coverage.py`、
  `python scripts/ci/check_layer_hygiene.py`、`python scripts/ci/check_hotswap_shape.py --all` 通过。
- [x] 1.3 改 `scene-server/src/main/java/.../battle/system/BattleUnitEventBridgeService.java`
  （单一顶层类型不变）：`@Inject` 构造器加 `GuideKillNotifyService` 参数并赋给包级字段
  `guideKillNotify`（供同包 listener 访问）；既有构造参数、契约声明与
  `createUnitBroadcastListener` 的 `new UnitBroadcastListener(this, ...)` 形态 SHALL NOT 改动。
  验证：`mvn -pl scene-server -Dtest=BattleUnitEventBridgeServiceTest test`、
  `python scripts/ci/check_di_contract_coverage.py` 通过。
- [x] 1.4 改 `scene-server/src/main/java/.../battle/system/UnitBroadcastListener.java`
  （单一顶层类型不变）：`onDead` 内仅加一行 `owner.guideKillNotify.onUnitDead(unit, killer);`
  委托（D2），既有 `syncPlayerDeath` / `guideAccess.onGuideHeroDead` / `handleNpcDead` /
  `broadcastHpChange` 顺序与逻辑 SHALL NOT 改动、SHALL NOT 在 listener 内写 301 条件分支。
  验证：`mvn -pl scene-server -Dtest=BattleUnitEventBridgeServiceTest test（既有测试覆盖 listener.onDead）` 通过。
- [x] 1.5 在 `scene-server/src/test/java/.../battle/system/GuideKillNotifyServiceTest.java`
  补对应 **S29 / S30** 的具名测试（方法名或注释 SHALL 携带对应场景号）：
  英雄击杀英雄、建筑 NPC 击毁各下发一条 301 且 guid/npctype 正确；
  士兵/野怪死亡、非引导战、击杀者为 NPC 时零 301 下发。
  验证：定向 `mvn -pl scene-server -Dtest=GuideKillNotifyServiceTest test` 通过，
  记录命令、退出码、用例数与 commit hash。

## 2. CS 侧 8226 消费链与协议数值（D4 / D5 / S31 / S32 / S33 / S34）

- [x] 2.1 在 `central-server/src/main/java/.../service/GuideProgressConsts.java` 追加
  `MSG_ID_ASK_USER_GO_HALL = 8226`、`BATTLE_STATE_FINISH_VALUE = 5`、
  `BATTLE_STATE_WAITING_VALUE = 1`（D5，按 C++/Unity 线格式数值；J1 常量集中）。
  注释 SHALL 说明 Java proto 的 `BattleState.finish_VALUE=4` 不得用于 8226 消费侧。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [x] 2.2 在 `central-server/src/main/java/.../config/CentralServerDeserializerConfig.java`
  追加 `@MessageDeserializer(messageId = SSToCS.MsgID.eMsgToCSFromSS_AskUserGoHall_VALUE,
  messageType = SSToCS.AskUserGoHall.class, module = "central-server",
  name = "AskUserGoHallDeserializer")`，与既有 8231 / 8310 反序列化器同组。
  SHALL NOT 改 `.proto`、SHALL NOT 新建第二个 8226 认领者（A5）。
  验证：`mvn -pl central-server -Dtest=CentralHandlerTest,CentralProcessGraphSmokeTest test`、
  `checkMissingDeserializers()` 无 `[CONFIG ERROR]`。
- [x] 2.3 新增 `central-server/src/main/java/.../handler/AskUserGoHallHandler.java`：
  `implements SimpleMessageHandler`，`@MessageHandler(name="AskUserGoHallHandler",
  serverTypes=CENTRAL_SERVER, peer=SS)`，`getMessageId()` 返回 8226；
  `configure(AskUserGoHallService, Consumer<Runnable>)` 显式注入；
  `handle` 只做类型/guid 校验与 `commandSink.accept(new AskUserGoHallCommand(...))`，
  SHALL NOT 在连接线程组包或写状态（A1）。
- [x] 2.4 新增 `central-server/src/main/java/.../handler/AskUserGoHallCommand.java`
  （具名 `Runnable`）与 `.../service/AskUserGoHallService.java`（`implements ProcessService`）：
  命令内按 guid 取 nsid（`UserStatusService.resolveNsidByUserId`），nsid 为空 SHALL 静默跳过（S32）；
  有效时经 `trySendMsg(GATE_SERVER, 24581, order)` 依次组发两条
  `GSToGC.BattleStateChange`（`state=5` finish、`state=1` waiting），SHALL NOT 下发第三条（S31）。
  SHALL 复用 F3 `GuideBattleSettlementService.sendToGate` 的形态（新类自带同名私有方法），
  SHALL NOT 反向依赖 F3 服务、SHALL NOT 抽公共工具类（D3）。
  `ResetPingTimer` 无 Java 等价（见【待确认】3），SHALL NOT 自造心跳包。
  验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、
  `python scripts/ci/check_layer_hygiene.py`、`python scripts/ci/check_cross_thread_dispatch.py` 通过。
- [x] 2.5 在 `central-server/src/test/java/.../handler/AskUserGoHallHandlerTest.java`
  补对应 **S31 / S32** 的具名测试：有效 guid 依次下发 state=5 与 state=1 两条且无第三条；
  `guid` 缺失 / `<=0` / nsid 解析为空时零下发、零状态写入、零异常。
  验证：定向 `mvn -pl central-server -Dtest=AskUserGoHallHandlerTest test` 通过。

## 3. 装配接线与语义锁（A2 / S33 / S35 / S36）

- [x] 3.1 改 `central-server/src/main/java/.../bootstrap/CentralRuntimeBootstrap.java`
  （单一顶层类型不变）：显式 `new AskUserGoHallHandler` 并 `configure(...)` 注入服务与
  `commandSink`，登记进 `List<SimpleMessageHandler> handlers`；显式
  `new AskUserGoHallService` 并 `configure(...)` 注入 `UserStatusService` 与
  `CentralServerConnector`。SHALL NOT `getInstance()` / 容器反查 / Spring 注解 / 裸虚拟线程（A2）。
  验证：`mvn -pl central-server -Dtest=CentralRuntimeWiringTest,CentralProcessGraphSmokeTest,CentralHandlerTest test`、
  `python scripts/ci/check_di_contract_coverage.py` 通过。
- [x] 3.2 在 `central-server/src/test/java/.../GuideGoHallContractTest.java`
  补对应 **S33 / S34 / S35 / S36** 的源码语义锁：
  (a) 五个 `.proto` 零改动、finish/waiting 常量落在 `GuideProgressConsts` 且值为 5/1，
  Java 既有 `BattleService.broadcastBattleStateChange` 口径未变（S33/S34）；
  (b) `GuideKillNotifyService` 声明 `@BattleScope` 与恰好一个 `InBattleService`，
  全库 SHALL NOT 出现 `new GuideKillNotifyService`，`UnitBroadcastListener.onDead`
  为单行委托（S35）；
  (c) 8226 消费侧恰好一个 `@MessageHandler` 认领者，生产源码 SHALL NOT 出现
  `AskUserGoHall.newBuilder` / 16434 / `AskUpdateGuideStep`(8225) /
  `GuideJumpToHall`(16407) 发送调用（S36 / G8）。
  **真红要求**：往任一 `.proto` 追加字段、往 SS 侧加 8226 发送调用、
  把 301 判定写成 `new GuideKillNotifyService`、往生产源码加 16434 发送调用，
  任一 SHALL 令对应判据 FAIL；逐处字节级恢复后 GREEN 并记录真红证据。
  验证：定向 `mvn -pl central-server -Dtest=GuideGoHallContractTest test`。
- [x] 3.3 【按 D7】若既有 `GuideBattleEntryContractTest` S6、`GuideLoginContractTest` S12、
  `GuideStepCompletionContractTest` S20 中有 301 / 8226 相关「全库零命中」断言，
  SHALL 精确化为「恰一处组包 / 唯一认领者 / 发送侧零命中」，
  16434 / `NotifySSGuideBattleEnd` 待确认断言与协议冻结断言保持不动，
  SHALL NOT 直接删断言、SHALL NOT 降低门禁强度；归档 change 文字与主 spec 正文零改动。
  实测：三个既有语义锁（S6/S12/S20）无 301 / 8226 零命中判据，`mvn -pl central-server
  -Dtest=GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepCompletionContractTest,GuideGoHallContractTest test`
  通过（10/10），本轮无需改动既有语义锁。

## 4. 集成验证、文档沉淀与本地提交

- [x] 4.1 定向回归（两模块分别跑，SHALL NOT 带无匹配测试的模块触发 surefire 失败）：
  `mvn -pl scene-server -Dtest=GuideKillNotifyServiceTest,BattleUnitEventBridgeServiceTest test`
  与 `mvn -pl central-server -Dtest=AskUserGoHallHandlerTest,GuideGoHallContractTest,GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepCompletionContractTest,GuideBattleAwardContractTest,CentralRuntimeWiringTest test`。
  验证：记录命令、退出码、用例数与被测树 commit hash；全量 `mvn test` SHALL 基于同一 commit。
- [x] 4.2 全量门禁与协议冻结复核：
  `python scripts/ci/check_all.py`（含 step 3 线程归属、step 4 DI 契约、step 5/6 热更、
  step 11 层次卫生、step 12 规模、step 13 dispatch）、
  `python scripts/ci/check_thread_ownership_no_lock.py --self-test`、
  `python scripts/ci/check_hotswap_shape.py --all`、`python scripts/ci/check_java_size.py --all`、
  `openspec validate --changes`、`git diff --check`、
  `git diff --name-only -- '*.proto'` 为空。验证：逐条记录退出码；
  `thread_ownership_allowlist.txt` / `java_size_allowlist.txt` /
  `layer_hygiene_allowlist.txt` / `cross_thread_dispatch_allowlist.txt` /
  `di_contract_allowlist.txt` SHALL 只减不增。
- [x] 4.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer`
  （`subagent_type: doc-syncer`）。本 change **跨 `cs` 与 `ss` 两服**，prompt SHALL 分别给出
  两个 server token 与知识库目录（`docs/cppToJava/servers/central/` 与
  `docs/cppToJava/servers/scene/`，后者单一导航入口 `servers/scene/00-索引.md`），
  以及本 change 目录、改动过的 Java 文件清单、C++ 原件绝对路径与实测行号；
  `cs` 侧按 301 之外的 8226 消费链产出 `details/` 新篇并登记索引，
  `ss` 侧按 301 战斗内表现产出对应 detail 并登记其索引，SHALL NOT 全部堆到 `ss`。
  **文档信息架构契约**：目标类 `cppToJava/`，front matter
  （`status: current` / `owner` / `token` / `updated`），登记到最近的 `00-索引.md`；
  SHALL NOT 建于 `legacy/` 或五类之外，归档历史文字冻结不改、既有条目只增不覆盖。
  验证：`python scripts/ci/check_docs.py` 通过，`git status --short` 与全库 grep 复核结论后由主 agent 提交。
- [x] 4.4 本段独立本地 commit（不 push），报告 commit hash 与「已留在本地，未推送」；
  tasks 全部勾选、`openspec validate --changes` 通过、文档已提交后再归档 change
  （由主 agent 执行，doc-syncer 不归档、不 commit、不改 Java 代码）。

## Workflow follow-up

- F5（死协议销项与真机联调）SHALL 另开独立实施 change，SHALL NOT 与本段混批。
- 提交完成后只报告本地 commit hash 与「未推送」，由程序员自行 push。
