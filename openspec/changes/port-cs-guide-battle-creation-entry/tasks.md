# Tasks：port-cs-guide-battle-creation-entry（实施阶段）

按评估 change `audit-guide-battle-cs-entry-id-ownership` 2.1~2.8 结论补齐引导战 CS 建战
链路，并兑现 `align-battle-id-generator-single-owner` tasks.md 6.1。每阶段独立验证、独立
本地 commit（不 push），change 保持 ACTIVE 待用户手动 push 后同步主 spec 并归档。
C++（`cpp_lastwar`）与 Unity（`unity_lastwar`）只读；四个 `.proto` 文件 SHALL 零改动（A8）。

## 0. 前置实证复核（已完成，只读）

- [x] 0.1 复核 C++ `CSUserMgr_GCGuideMsg.cpp:19-38 / :60-134` 的 handler 与
  `AskCreateGuideBattle` 校验链、Guide1/Guide2 两分支、AI 补位规则、`:131 AddBattleNum(1)`。
- [x] 0.2 复核 `CSBattleMgr.cpp:456-457` 注册、`:21-25` 初值、
  `CSBattleMgr.h:48-51` `GenerateBattleID()`，匹配 `:42` / 房间 `:348` / 引导 `:97/:119`
  四处共用；`FBAll_Const.h:3592-3597` 枚举 First=1/Second=2。
- [x] 0.3 复核 `CSBattle.cpp:123-224` `Start()` 的 `CreateBattle` / `BattleSeatPosInfo`
  下发形态；`CSGuideBattle.cpp:34-115` `CaculateResult`；`CSUserMgr.cpp:311-316` 的
  8231 / 8225 绑定（后者为空实现）。
- [x] 0.4 实证 Java 入口形态：8240 经 GS `ReportGCMsg`(8195) 转发，
  `CentralMessageForwarder.@GcForward` 白名单缺 8240、`GateServerDeserializerConfig`
  缺 8240 反序列化器、`ReportGCMsgHandler` 是 CS 唯一入口；**否决评估字面 2.1/2.2**
  （见 design.md D1）。
- [x] 0.5 实证 SS 侧 `BattleMessageService.mapBattleType` →
  `SceneBattleType.GUIDE1(3)/GUIDE2(4)` 可承接；2.6 的 16434/8231/GuideAward Java
  生产代码零消费。

## 1. GS 转发链路（gate-server，S1）

- [x] 1.1 `gate-server/src/main/java/.../gateserver/handler/CentralMessageForwarder.java`：
  `@GcForward.msgIds` 增 `8240`（`eMsgToGSToCSFromGC_AskGuideBattle`），补一行中文注释
  说明 GS→CS 语义；SHALL NOT 改 `getMessageId()` 默认值。A10：该文件仅一个顶层类型
  `CentralMessageForwarder`，本次只改注解数组常量，无新增主体/嵌套类型/lambda。
- [x] 1.2 `gate-server/src/main/java/.../gateserver/config/GateServerDeserializerConfig.java`：
  增一条 `@MessageDeserializer(messageId =
  GCToCS.MsgNum.eMsgToGSToCSFromGC_AskGuideBattle_VALUE,
  messageType = GCToCS.AskCSCreateGuideBattle.class, module = "gate-server",
  name = "AskCSCreateGuideBattleDeserializer")`，满足
  `MessageHandlerManager.checkMissingDeserializers()`。A10：该文件仅一个顶层类型，
  只增注解元素，无新增主体类型。
- [x] 1.3 新增 `gate-server/src/test/java/.../gateserver/GuideBattleForwardingContractTest.java`：
  单一顶层类型 `GuideBattleForwardingContractTest`；`s1_gsForwardingShallCover8240`
  读 `CentralMessageForwarder` 的 `@GcForward.msgIds` 与
  `GateServerDeserializerConfig` 的 `@MessageDeserializer` 注解，断言含 8240 与
  `AskCSCreateGuideBattle.class`。真红：把 1.1 的 `8240` 从白名单删掉（或删 1.2 注解），
  该用例 SHALL FAIL，字节级恢复后 GREEN。

## 2. CS 入口与具名命令（central-server，S1 / S2）

- [x] 2.1 `central-server/src/main/java/.../centralserver/handler/ReportGCMsgHandler.java`：
  增常量 `MSG_ID_ASK_GUIDE_BATTLE = 8240` 与 `handle(...)` 里的
  `otherMsgId == MSG_ID_ASK_GUIDE_BATTLE` 分支 →
  `handleAskGuideBattle(nsid, otherMsg, ctx)`。该方法 SHALL 只做
  `GCToCS.AskCSCreateGuideBattle.parseFrom(otherMsg)`、
  `userStatusService.resolveUserIdByNsid(nsid)`、构造 `GuideBattleCommand` 并
  `commandSink.accept(...)`；SHALL NOT 直接取号、SHALL NOT 写 `BattleManager`、
  SHALL NOT 做业务校验，SHALL NOT 用 lambda（显式 for/if）。A10：该文件仅一个顶层
  类型 `ReportGCMsgHandler`，只加常量、字段、`configureGuideBattle(...)` 与私有方法。
- [x] 2.2 新增 `central-server/src/main/java/.../centralserver/handler/GuideBattleCommand.java`：
  单一顶层类型 `GuideBattleCommand`，`implements Runnable`，字段为
  `GuideBattleCreationService` + userId / nsid / mapId / ntype / `ChannelHandlerContext`，
  `run()` 单行委托 `service.create(...)`；照 `SyncAllBattleInfoCommand`。A10：一文件一主体，
  无嵌套类型 / 匿名类 / lambda / 方法引用 / enum-switch。
- [x] 2.3 新增 `central-server/src/test/java/.../centralserver/GuideBattleEntryContractTest.java`：
  单一顶层类型 `GuideBattleEntryContractTest`，三个语义锁用例：
  - `s1_csEntryShallDispatch8240ViaReportGCMsg`：源码检查 `ReportGCMsgHandler` 含
    8240 分支与 `commandSink.accept(new GuideBattleCommand`，且全库 SHALL NOT 存在
    `@MessageHandler(...8240...)`（对照评估字面偏差）。真红：删掉 8240 分支 FAIL。
  - `s2_nextShallOnlyReachGlobalActorPaths`：全库扫描生产 `battleIdGenerator.next()`
    调用点，断言只出现在 `MatchmakingService` / `GuideBattleCreationService` 且后者由
    `GuideBattleCommand` 进入 actor；断言 `ReportGCMsgHandler` 与
    `CentralMessageForwarder` 源码不含 `next()` / `BattleIdGenerator`。真红：在
    `ReportGCMsgHandler.handleAskGuideBattle` 里插一行 `battleIdGenerator.next()` 的
    等价调用（或直接把 `GuideBattleCreationService` 的 `next()` 上移到 handler），该用例
    SHALL FAIL，字节级恢复后 GREEN。
  - `s6_protocolShallStayFrozenAndGapsShallRemainPending`：断言四个 `.proto` 文件本
    change 零改动（`git diff --name-only` 不含 `*.proto`）、生产源码不含
    16434 / 8231 / `GuideAward` 的发送调用、本 change `design.md` / `tasks.md` 含
    【待确认】段。真红：往任一 proto 追加一个字段或删掉【待确认】段 SHALL FAIL。

## 3. CS 建战服务（central-server，S3 / S4 / S5）

- [x] 3.1 新增 `central-server/src/main/java/.../centralserver/service/GuideBattleCreationService.java`：
  单一顶层类型 `GuideBattleCreationService implements ProcessService`（进程级 service 层，
  见 design.md D6）。`configure(...)` 显式注入 `BattleManager` / `BattleIdGenerator` /
  `UserStatusService` / `MapLogicCfgManager` / `SceneServerRegistry` /
  `CentralServerConnector` / `HeroOwnershipService` / `int defaultGateServerId`，
  SHALL NOT 用 `getInstance()` / 容器反查 / `@Inject` 字段（A2）。
  `create(userId, nsid, mapId, ntype, gateCtx)` 按 design.md D3 七步实现：
  校验链 5 项（失败 `sendAskRet` 且不发号）、First/Second 两分支与 `PlayerModel` AI 补位、
  唯一 `battleIdGenerator.next()`、`changeTypeWithState` + `markPlayersAsync`、
  `CSToSS.CreateBattle`（`battletype=Guide1|Guide2`、真人 seat=1 + 可选英雄、AI 座位 +
  `aiRobotList`）下发选中 SS、`registerSceneBattle` / `setBattleType` / `addBattleNum`、
  `BattleBaseInfo` / `BattleSeatPosInfo` 下发、失败 `rollbackPlayersToLobby`。
  A10：一文件一主体，`ntype` 用 `if-else` 等值比较 SHALL NOT `switch(enum)`，
  组包用显式 `for` SHALL NOT lambda / 方法引用 / 匿名类。
- [x] 3.2 新增 `central-server/src/test/java/.../centralserver/GuideBattleCreationServiceTest.java`：
  单一顶层类型 `GuideBattleCreationServiceTest`，三个行为用例：
  - `s3_validationChainShallRejectAndReplyAskRet`：覆盖非法 mapId / 已在战 /
    无可用 SS / 非 Free / 缺 `getMapLogicCfg` / `ntype=other`，断言均回 `AskRet`
    (askid=8240)、`next()` 零调用、`CreateBattle` 零下发。真红：删掉
    `ntype` 合法性校验 SHALL FAIL（此时 ntype=other 会误走进 Guide2 并消耗 battleId），
    恢复后 GREEN。
  - `s4_firstAndSecondShallBuildGuide1Guide2WithAiFill`：`PlayerModel=[1,2]` 下
    First 断言 `battletype=Guide1` 且无 AI；Second 断言 `battletype=Guide2` 且 AI 座位
    按 `i + totalAi * size` 规则补齐；`ntype=other` 拒绝。真红：把 Second 的
    `battletype` 写成 Guide1 或漏补 AI SHALL FAIL。
  - `s5_createBattleShallCarryGuideTypeAndNotifyClient`：断言 `CreateBattle` 字段、
    `BattleBaseInfo` / `BattleSeatPosInfo` 经 `CSToGS.OrderPostToGC` 下发、玩家置
    Async 且写入 battleId、`addBattleNum(1)`。真红：删掉 `BattleSeatPosInfo` 下发或
    `setBattleType` SHALL FAIL。
  - 三个用例的 `@DisplayName` / 注释 SHALL 带 S3 / S4 / S5 引用。

## 4. 装配接线（central-server，S1 / S2）

- [x] 4.1 `central-server/src/main/java/.../centralserver/bootstrap/CentralRuntimeBootstrap.java`：
  显式 `new GuideBattleCreationService()` 并 `configure(...)` 注入 8 个依赖（照
  `matchmakingService.configure(...)` 的形态，放在其相邻位置）；在
  `graphEntry.getActorCommandSink()` 取出后（现 `:297-300` 区块）新增
  `reportGcHandler.configureGuideBattle(guideBattleCreationService, commandSink)`；
  SHALL NOT 把 service 塞进 `handlers` 列表（它不是 handler）、SHALL NOT 改图入口构造签名。
  A10：该文件仅一个顶层类型 `CentralRuntimeBootstrap`，只加局部变量与方法调用。
- [x] 4.2 复核 `config/CentralHandlerConfiguration.java` 无需改动
  （`ReportGCMsgHandler` 已由 `reportGCMsgHandler()` 工厂构造）；
  复核 `CentralProcessGraphEntry.java` 无需改动（`handlers()` / `configs()` 已覆盖）。
  若实证需要改动 SHALL 在本 task 注明理由与文件。
- [x] 4.3 复核 `checkMissingDeserializers()` 启动自检：GS 侧 8240 有反序列化器、
  CS 侧不新增 8240 handler，SHALL NOT 出现 `[CONFIG ERROR]`。

### Scenario → 命名验收项 / 测试映射

| Scenario | 命名验收项 | 测试类 / 方法 |
|---|---|---|
| S1 转发链路齐备 | 1.1 / 1.2 / 2.1 / 4.1 / 4.3 | `GuideBattleForwardingContractTest#s1_gsForwardingShallCover8240`、`GuideBattleEntryContractTest#s1_csEntryShallDispatch8240ViaReportGCMsg` |
| S2 发号收口（兑现 6.1） | 2.1 / 2.2 / 3.1 / 4.1 | `GuideBattleEntryContractTest#s2_nextShallOnlyReachGlobalActorPaths` |
| S3 校验链 | 3.1 / 3.2 | `GuideBattleCreationServiceTest#s3_validationChainShallRejectAndReplyAskRet` |
| S4 两分支与 AI 补位 | 3.1 / 3.2 | `GuideBattleCreationServiceTest#s4_firstAndSecondShallBuildGuide1Guide2WithAiFill` |
| S5 下发与状态推进 | 3.1 / 3.2 | `GuideBattleCreationServiceTest#s5_createBattleShallCarryGuideTypeAndNotifyClient` |
| S6 协议冻结与待确认 | 2.3 / 0.4 / 0.5 | `GuideBattleEntryContractTest#s6_protocolShallStayFrozenAndGapsShallRemainPending` |

每个语义锁 / 行为用例 SHALL 在方法名或 `@DisplayName` 携带对应 S 编号；Scenario 与用例
一一对应，无孤立 Scenario、无孤立用例。

## 5. 全量验证、真红与门禁（A10 / 发布口径）

- [x] 5.1 定向回归（JDK 21）：
  `mvn -pl central-server,gate-server -am "-Dtest=GuideBattleForwardingContractTest,GuideBattleEntryContractTest,GuideBattleCreationServiceTest,MatchmakingServiceCreateBattleTest,MatchmakingServiceBattleSeatPosInfoTest" -Dsurefire.failIfNoSpecifiedTests=false test`；
  记录 exit code 与用例数。
- [x] 5.2 `mvn clean test`（全 8 模块）+ `python scripts/ci/check_all.py`（10 步）+
  `openspec validate --changes` / `--specs` + `git diff --check`；
  记录每步 exit code、`di-contract` / `hotswap-shape` / `docs` 三项计数。
- [x] 5.3 `python scripts/ci/check_hotswap_shape.py --all` 复核两个新 `.java` 与全部改动
  文件形态合规；`check_hotswap_structural_diff.py` report 模式确认 P1/P6 变更登记为
  停服更新、`HOTSWAP_PATCH_MODE` 未启用。
- [x] 5.4 真红（逐点破坏 + 字节级恢复）：S1 删 GS 白名单 8240 / 删反序列化器 /
  删 CS 8240 分支、S2 在源码多引入一处取号字面量、S3 删 `ntype` 校验、
  S4 改错 `battletype`、S5 删 `BattleSeatPosInfo` 下发、S6 顺手实现零消费项；
  每个破坏点 SHALL 令对应测试 FAIL（exit 1），恢复后 SHALL GREEN；另单独验证
  「往 proto 追加字段」令 `git diff --name-only -- '*.proto'` 非空（冻结门禁 FAIL）。
  最后 `git status --short` 为空。

## 6. 逐阶段本地 commit 与收尾

- [x] 6.1 逐阶段本地 commit（不 push）：阶段 0-1（GS + 转发测试）、阶段 2-3（CS 入口 /
  命令 / 服务 / 行为测试）、阶段 4-5（装配 + 全量回归 + 真红 + 验证证据）各自独立
  commit；tasks.md 勾选并写入验证证据与 commit hash。
- [x] 6.2 tasks 全部勾选后、归档前派 `doc-syncer`（`subagent_type: doc-syncer`），
  prompt SHALL 给出 server token=`cs`（引导战 CS 建战链 / 发号归属 / 8240 入口形态）
  与 `gs`（GS 转发链），对应 `docs/cppToJava/servers/central/` 与
  `docs/cppToJava/servers/gate/`、活动 change 目录、改动 Java 文件清单、C++ 原件
  绝对路径与行号。回写文档 SHALL 遵守 docs-information-architecture：归入
  `cppToJava/` 类、带 front matter（status: current / owner / token / updated）、
  登记到对应 `00-索引.md`、SHALL NOT 新建于 `legacy/`、SHALL NOT 放到五类之外，
  并跑 `python scripts/ci/check_docs.py` 验证。主 agent 复核后提交。
- [ ] 6.3 change 保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec 并归档；
  6.1【待确认】/ 2.6【待确认】/ 3.1 真机【待确认】保留未勾选，SHALL NOT 写成已闭环。

## 验证步骤

```bash
export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"

# 定向
mvn -pl central-server,gate-server -am "-Dtest=GuideBattleForwardingContractTest,GuideBattleEntryContractTest,GuideBattleCreationServiceTest,MatchmakingServiceCreateBattleTest,MatchmakingServiceBattleSeatPosInfoTest" -Dsurefire.failIfNoSpecifiedTests=false test

# 全量
mvn clean test
python scripts/ci/check_all.py
python scripts/ci/check_hotswap_shape.py --all
openspec validate --changes
openspec validate --specs
git diff --check
```

## 约束

- 新增 / 修改的 Java 文件 SHALL 一文件一主体，SHALL NOT 用 lambda / 方法引用 /
  匿名类 / 嵌套类型 / `switch(enum)`（A10）；`src/test/java` 热更形态按规范豁免。
- SHALL NOT 引入 `getInstance()` / 容器反查 / 反射字段注入（A2）；SHALL NOT 新建第二个
  battleId 发号器（A7）；SHALL NOT 改动 `.proto` 字段与 msgId（A8）。
- 全部生产取号 SHALL 收口全局 actor 可达路径；handler SHALL 只做反序列化与命令投递。
- 结构变更（新增类 / 方法 / `implements` / 注解值）SHALL 按停服更新发布，
  SHALL NOT 走热更 patch。
- C++ 与 Unity 目录只读，引用一律绝对路径；协议线格式冻结。
- 归档历史文字（含评估 change）SHALL NOT 修改，偏差只在本 change 以「只增不改」登记。

## 实施结果与验证证据（2026-11-28 实测）

代码实施、定向回归、全量回归、真红与门禁在 `4028b33d` 阶段完成；本节为文档收尾汇总，
Java 代码自 `4028b33d` 起未再变更（工作树仅 `docs/` / `openspec/` 文档改动）。

- **逐阶段本地 commit（不 push）**：
  - `898eaeec` 建 change 产物（阶段 0）；
  - `fe700df6` GS 转发白名单与反序列化器补 8240（阶段 1 / S1）；
  - `4028b33d` CS 入口 / 具名命令 / 建战服务 / 装配 / 语义锁与行为测试（阶段 2-4）；
  - 文档收尾与知识库回写由其后两个本地 commit 承载（hash 见 `git log`）。
- **定向回归（JDK 21，实证 11 例全绿）**：`GuideBattleForwardingContractTest` 2 +
  `GuideBattleEntryContractTest` 3 + `GuideBattleCreationServiceTest` 3 +
  `MatchmakingServiceCreateBattleTest` 1 + `MatchmakingServiceBattleSeatPosInfoTest` 2，
  `Tests run: 11, Failures: 0, Errors: 0`、BUILD SUCCESS。注：5.1 原命令里的
  `ReportGCMsgHandlerTest` 在本仓库不存在（`-Dsurefire.failIfNoSpecifiedTests=false`
  使其被忽略），已按实证从命令订正移除。
- **全量回归**：`mvn clean test` BUILD SUCCESS（全 8 模块）；`python scripts/ci/check_all.py`
  10 步 ALL CHECKS PASSED，其中 `di-contract: points=154 compliant=136 exempt=18
  allowlisted=0 changed=4 violations=0 stale=0`、`hotswap-shape: mode=all scanned=1246
  violations=0`、`docs: baseline=103 legacy_allowed=5 violations=0`。
- **OpenSpec / 空白 / 形态 / 协议冻结**：`openspec validate --changes` 3/0、
  `--specs` 135/0；`git diff --check` exit 0；`check_hotswap_shape.py --all` 1246/0；
  `git diff --name-only -- '*.proto'` 为空（A8）。
- **真红（逐点破坏 + 字节级恢复）**：8 个语义破坏点各自 `BREAK_EXIT=1` 且对应语义锁
  FAIL，proto 冻结门禁单独检出，恢复后定向 GREEN，`RED_SUMMARY cases=10 failed=0`；
  临时脚本 `.guide_red.py` / `.guide_wire.py` 已删除。
- **兑现 align 6.1**：`GuideBattleEntryContractTest#s2_nextShallOnlyReachGlobalActorPaths`
  把「所有发号入口仍收口全局 actor」转成全库源码扫描 + 可判定断言；
  `align-battle-id-generator-single-owner` 的 6.1【待确认】字面由该 change 自身决定销项，
  本 change SHALL NOT 代勾。
- **保留【待确认】**：D4 `AskRet.errorcode` 与 C++ `EFBAllErrorCode` 负值逐一对齐、
  2.6 零消费项（16434 / 8231 / `GuideAward`）、3.1 Unity 真机 GUIDE1/GUIDE2 全流程，
  均 SHALL NOT 写成已闭环。
- **doc-syncer 回写（6.2，2026-11-28）**：token=`cs` 新增
  `docs/cppToJava/servers/central/details/03-引导战-CS建战入口与发号归属.md` 并更新
  `central/00-索引.md`；token=`gs` 新增
  `docs/cppToJava/servers/gate/details/01-转发-引导战8240经GS8195转发.md` 并更新
  `gate/00-索引.md`（补齐 front matter —— 该文件在 `docs_baseline.txt` 内、改动后必受检）。
  两篇 details 均带 front matter（status/owner/token/updated）、`NN-*.md` 命名、按模块章节
  登记进各自 `00-索引.md`、C++ 引用绝对路径 + 实测行号、独立【待确认】段；
  `python scripts/ci/check_docs.py` 输出 `cases=10 failed=0` 与
  `docs: baseline=103 legacy_allowed=5 violations=0`。C++ / Unity 全程只读，无 Java /
  openspec 归档 / proto / `scripts/ci/` 清单改动。主 agent 复核：抽检
  `GSKernel_MainThread_GCMsgHandler.cpp:12/25/91/95`、`ClientSession.cpp:9-11`、
  `GSKernel_MainThread.cpp:123` 与 `CSUserMgr_GCGuideMsg.cpp:62/69/75/80/85/97/119/131`
  全部命中，front matter / 编码 / 行尾（UTF-8 无 BOM、纯 LF）合规。
- **越界发现（doc-syncer 报告，本 change 未改）**：
  `docs/cppToJava/battle/SceneServerAnalysis/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md:206`
  把引导战校验链记为 `CSUserMgr_GCGuideMsg.cpp:74-76` / `:73` / `:77`，与本轮实测
  `:69-73`（`GetBattleID>0`）、`:80-84`（`GetMiniBattleNumSS`）、`:85-88`（`GetBattleType!=Free`）
  不符，属 `ss` 知识库存量行号漂移。按 `.codebuddy/rules/移植文档沉淀规则.md` 与本 change
  token 边界 SHALL NOT 越界修改，建议另开 change 订正（不静默放过）。
