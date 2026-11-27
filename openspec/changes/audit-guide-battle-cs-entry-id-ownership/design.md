# Design：引导战 CS 建战入口的 battleId 发号归属评估

## 定位

把 `align-battle-id-generator-single-owner` 的 6.1【待确认】转成独立评估：
C++ 引导战由 CS 建战且与匹配/房间共用同一个发号器；Java 侧缺这条入口。
本 change 只做只读考古与约束登记，SHALL NOT 实施代码。

## 实证结论（2026-11-27，C++ 只读考古）

C++ 引用一律绝对路径（根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

1. **消息注册**：`CentralServer/CSBattleMgr/CSBattleMgr.cpp:456-457`
   `m_GCMsgHandlerMap[GCToCS::eMsgToGSToCSFromGC_AskGuideBattle] =
   std::bind(&CCSBattleMgr::OnMsgFromGC_AskGuideBattle, PARAMS_4)`。
2. **声明**：`CentralServer/CSBattleMgr/CSBattleMgr.h:62`
   `INT32 AskCreateGuideBattle(CCSUser *piUser, INT32 mapId, INT32 ntype)`；
   `:48` `UINT64 GenerateBattleID()`；`:98` `OnMsgFromGC_AskGuideBattle`。
3. **handler**：`CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:19`
   `OnMsgFromGC_AskGuideBattle` 实现，`:29` 调
   `AskCreateGuideBattle(piUser, pMsg->mapid(), pMsg->ntype())`。
4. **建战实现**：`CSUserMgr_GCGuideMsg.cpp:60-133` `AskCreateGuideBattle`：
   - 校验 mapId 在 `GetMapCfgMap()`、玩家 `GetBattleID() > 0` 拒绝、
     `GetMapLogicCfg(mapId)` 非空、`GetMiniBattleNumSS()` 选出 SS、
     玩家 `BattleType` 必须为 `eBattleType_Free`；
   - `:93-100` `eGuideMapType_First` 分支：状态改 `eBattleType_Guide1`，
     `new CCSGuideBattle(..., GenerateBattleID(), mapId, pListMap)`，
     插入 `m_cAllBattleMap`、`pBattle->Start()`；
   - `:101-123` `eGuideMapType_Second` 分支：按 `pLogicCfg->PlayerModel`
     补 AI 座位，状态改 `eBattleType_Guide2`，
     `new CCSBattle(..., GenerateBattleID(), mapId, pListMap, &aiRobots)`；
   - `:131` `piSSInfo->AddBattleNum(1)`。
5. **共用单点发号**：匹配建战
   `CentralServer/CSBattleMgr/CSBattleMgr_AskHandler.cpp:42`、房间建战 `:348`、
   引导战 `CSUserMgr_GCGuideMsg.cpp:97` / `:119` **四处都调
   `GenerateBattleID()`**；`CSBattleMgr.h:48` 声明，初值 0 见
   `CSBattleMgr.cpp:21`。C++ 消息都在 CS 主线程串行，无并发保护。
6. 引导战专属结算：`CentralServer/CSBattleMgr/CSGuideBattle.cpp`
   （`ReCreateRoom` / `ReCreateMatch` / `AddBattleHeroAndOtherList` /
   `CaculateResult` 与 `GSToGC::GuideAward` 奖励发放）。

## Java 侧实证（只读）

1. **协议已定义**（A8 线格式冻结，SHALL NOT 改动）：
   - `common/src/main/proto/GCToCS.proto:42`
     `eMsgToGSToCSFromGC_AskGuideBattle = 8240`；`:185` `message AskCSCreateGuideBattle`。
   - `common/src/main/proto/CSToSS.proto:54`
     `eMsgToSSFromCS_NotifySSGuideBattleEnd = 16434`、`:82` `NotifySSGuideBattleEnd`。
   - `common/src/main/proto/SSToCS.proto:47`
     `eMsgToCSFromSS_UpdateGuideBattleStep = 8231`、`:63` `UpGuideBattleStep`。
2. **入口零命中**：全库 Java 检索 `AskCSCreateGuideBattle` /
   `AskGuideBattle` / `8240` **零命中**；`central-server/src/main/java` 里
   只有 `user/BattleType.java:15,17` 的 `Guide1` / `Guide2` 枚举。
   即：无 `@MessageHandler`、无 `@MessageDeserializer`、无建战服务逻辑。
   `scene-server` 侧 `BattleSessionRuntimeFactory` 按 `GUIDE1` 选 runtime
   （历史结论，见 `docs/cppToJava/battle/SceneServerAnalysis/`）。
3. **现有建战链（单线程归属）**：`MatchmakingService.java:378`
   `battleIdGenerator.next()` ← `onBattleMatched:319` ← `UpdateMatchMgrTask`
   （`CentralProcessGraphEntry.java:131` 的 100ms `registerPeriodicTask`，
   跑在全局 actor）。`BattleIdGenerator` 已由
   `align-battle-id-generator-single-owner` 降级为普通 `long`，
   Javadoc 明确「SHALL 只由全局 actor 单线程调用」。
4. **command 通道是现成范例**：
   - `CentralRuntimeBootstrap.java:297-300` 从 `graphEntry` 取
     `Consumer<Runnable> commandSink`，注入
     `CreateBattleResponseHandler` / `FinishBattleHandler` /
     `SyncAllBattleInfoHandler`。
   - `SyncAllBattleInfoHandler` 只做反序列化与身份解析，构造
     `SyncAllBattleInfoCommand`（`implements Runnable`）后
     `commandSink.accept(...)`；`ActorCommandSink.java:19`
     → `globalActor.submit(...)`；`SyncAllBattleInfoCommand.java:8-11`
     注释明确「对账写入 SHALL 在全局 actor 线程内完成」。
   - `ProcessGlobalActorRuntime.java:99` 单条虚拟线程串行 loop。

## 评估结论：硬约束

**风险**：新引导战 handler 运行在每连接虚拟线程（`ServerSession` 的
processingThread）。若它直接 `battleIdGenerator.next()` 或直接写
`BattleManager` 状态，就与全局 actor 的 100ms 匹配判定并发；普通 `long`
前自增非原子 → 可能发出**重复 battleId**（CS/SS/GS/GC 四侧共用的跨进程主键），
且 `BattleManager` 的普通 `HashMap` 也会被跨线程写入。

因此实施时 SHALL 满足：

1. **复用同一发号器**：SHALL 复用 `CentralRuntimeBootstrap.java:219`
   构造、三处注入的那个 `BattleIdGenerator`；SHALL NOT 新建第二个发号器、
   SHALL NOT 引入静态单例或第二套常量（A2 / A7）。
2. **收口到全局 actor**：新 handler SHALL 只做反序列化 + 参数/身份校验，
   把建战封装成**具名顶层 `Runnable` 命令**（一文件一主体、禁 lambda，
   A10），经 `commandSink.accept(...)` 投递全局 actor；`next()`、
   `BattleManager` 写入、`CSToSS::CreateBattle` 下发 SHALL 全部在
   该命令的 `run()` 内完成。照 `SyncAllBattleInfoCommand` 模式。
3. **不改协议**：8240 / 16434 / 8231 及消息体字段冻结（A8），
   只补反序列化器注册与 handler。
4. **语义锁**：补源码契约测试，断言「生产代码里 `battleIdGenerator.next()`
   的调用点只出现在全局 actor 可达路径」以及「新 handler 不含直接 `next()`」，
   使 6.1 的前置条件可判定、可回归。

## 后续实施清单（待用户裁定，详见 tasks.md 第 2 章）

反序列化器注册（`CentralServerDeserializerConfig`）→ `AskGuideBattleHandler`
→ `GuideBattleCommand` → `GuideBattleCreationService`（对齐 C++
`AskCreateGuideBattle` 的校验、SS 选路、Guide1 / Guide2 两分支、AI 补位、
`CreateBattle` 下发）→ 引导战结算/奖励对齐 → 语义锁与真机联调。

## 【待确认】

- `NotifySSGuideBattleEnd`（16434）在 SS 侧是否有消费点，与既有
  `AskRegisteRet.basegsid` 零消费属同类问题，SHALL NOT 写成「已闭环」。
- `UpGuideBattleStep`（8231）的 CS 侧处理与 `CSGuideBattle::CaculateResult`
  的奖励配置对齐，须实证 C++ 配置表与 Java `MapLogicCfgManager`。
- Unity 真机引导战全流程（GUIDE1 / GUIDE2）AI 无法代跑，留 tasks 3.1
  未勾选；SHALL NOT 写成「全链路已验证」。

## 文档沉淀声明

本 change 产生 C++ 语义结论（引导战 CS 建战链、两分支共用 `GenerateBattleID()`、
消息 ID 与下发形态）。按 `.codebuddy/rules/移植文档沉淀规则.md`，
实施阶段 tasks 全部勾选之后、归档之前 SHALL 派 `doc-syncer`，
以 server token=`cs` 回写 `docs/cppToJava/servers/central/`
（含 `00-索引.md` 登记、details 新增/补充、对照表对齐状态）；
评估阶段结论先落在本 change 的 `design.md`，不提前回写。
