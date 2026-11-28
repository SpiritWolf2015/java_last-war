# Design：CS 引导战建战入口（GUIDE1 / GUIDE2）

## 定位

把 `audit-guide-battle-cs-entry-id-ownership` 的评估结论 2.1~2.8 落地为可运行链路，并把
`align-battle-id-generator-single-owner` tasks.md 6.1 的【待确认】转成可判定语义锁。
本 change 是实施型，SHALL 完整复刻 C++ `CCSBattleMgr::AskCreateGuideBattle`，SHALL NOT
做「最小可验证闭环」。

## 实证结论（2026-11-28，C++ 只读 + Java 全库复核）

C++ 引用一律绝对路径（根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

1. **消息注册**：`CentralServer/CSBattleMgr/CSBattleMgr.cpp:456-457`
   `m_GCMsgHandlerMap[GCToCS::eMsgToGSToCSFromGC_AskGuideBattle] =
   std::bind(&CCSBattleMgr::OnMsgFromGC_AskGuideBattle, PARAMS_4)`。
2. **单点发号**：`CSBattleMgr.cpp:21-25` 构造 `m_un64MaxBattleID = 0`；
   `CSBattleMgr.h:48-51` `GenerateBattleID() { return ++m_un64MaxBattleID; }`。
   四处共用：匹配 `CSBattleMgr_AskHandler.cpp:42`、房间 `:348`、引导
   `CSUserMgr_GCGuideMsg.cpp:97` / `:119`。C++ 消息都在 CS 主线程串行，无锁、无原子类。
3. **handler**：`CSUserMgr_GCGuideMsg.cpp:19-38` `OnMsgFromGC_AskGuideBattle`：
   `CheckGetUserByNetInfo` → 解析 `AskCSCreateGuideBattle` →
   `AskCreateGuideBattle(piUser, pMsg->mapid(), pMsg->ntype())` → 非 `eNormal` 回
   `piUser->PostMsgToGC_AskRetMsg(8240, n32AskRet)` → `AddGameLog(eLog_Guide, objIdx, mapid)`。
4. **建战实现**：`CSUserMgr_GCGuideMsg.cpp:60-134` `AskCreateGuideBattle`：
   - `:62-67` mapId 不在 `GetMapCfgMap()` → `eEC_InvalidMapID`
   - `:69-73` `GetBattleID() > 0` → `eEC_JustInBattle`
   - `:75-79` `GetMapLogicCfg(mapId) == NULL` → `eEC_InvalidMapID`
   - `:80-84` `GetMiniBattleNumSS() == NULL` → `eEC_NullSceneServer`
   - `:85-88` `GetBattleType() != eBattleType_Free` → `eEC_JustInBattle`
   - `:90-91` `pListMap[1].AddElement(piUser)`（真人 seat=1）
   - `:93-100` `eGuideMapType_First`：`ChangeTypeWithState(Guide1, Wait)`，
     `new CCSGuideBattle(eMatchType_None, Guide1, ssid, GenerateBattleID(), mapId, pListMap)`，
     插入 `m_cAllBattleMap`，`Start()`
   - `:101-123` `eGuideMapType_Second`：按 `pLogicCfg->PlayerModel` 补
     `map<UINT32,UINT32> aiRobots`（key=`i + totalAi * PlayerModel.size()`，value=阵营 `i`），
     `ChangeTypeWithState(Guide2, Wait)`，`new CCSBattle(..., &aiRobots)`，插入 map，`Start()`
   - `:124-129` 其它 ntype：错误日志 + `Assert(false)` + `eEC_InvalidMapID`
   - `:131` `piSSInfo->AddBattleNum(1)`；`:133` `return eNormal`
5. **枚举数值**：`CommonCPlus/Include/FBAll_Const.h:3592-3597`
   `eGuideMapType_None=0 / First=1 / Second=2`，与
   `common/src/main/proto/GCToCS.proto:185-196` 的
   `AskCSCreateGuideBattle.guidetype{first=1, second=2, other=3}` 数值一致；`other=3`
   走 C++ else 拒绝分支。
6. **下发形态**：`CentralServer/CSBattleMgr/CSBattle.cpp:123-224` `CCSBattle::Start()`：
   组 `CSToSS.CreateBattle`（`BattleID` / `MapID` / `battletype=(BattleType)m_Type` /
   逐真人 `userinfo` + 可选英雄 / 逐 AI `userinfo` + `aiRobotList`）、
   非房间类型补发 `GSToGC.BattleSeatPosInfo`（真人 + AI）、玩家置
   `eBattleState_Async` + `ChangeBattleID`、最后 `PostMsgToSS` 下发。
7. **引导战专属结算**：`CSGuideBattle.cpp:34-115` `CaculateResult` 发
   `GSToGC.GuideAward`（gold / diamond / exp / heroid / runeid / taskId），
   配置来自 `CCSCfgMgr::GetGuideAwardInfo(mapId, award)`。
8. **2.6 消费口径**：`CSUserMgr.cpp:311-316` 8231
   `eMsgToCSFromSS_UpdateGuideBattleStep` → `OnMsgFromSS_AskUpdateBattleTaskSetps`；
   8225 `AskUpdateGuideStep` → `OnMsgFromSS_AskUpdateGuideStep`
   （`CSUserMgr_GCGuideMsg.cpp:136-140` 是空实现，仅 `return eNormal`）。

### Java 侧实证（关键，决定实施形态）

1. **协议已定义且冻结（A8）**：
   - `common/src/main/proto/GCToCS.proto:42` `eMsgToGSToCSFromGC_AskGuideBattle = 8240`、
     `:185` `AskCSCreateGuideBattle{mapid:2, ntype:3}`
   - `common/src/main/proto/CSToSS.proto:441-493`
     `CreateBattle{battleid, mapid, battletype, userinfo, aiRobotList}`，
     `BattleType{Free=0, Room=1, Match=2, Guide1=3, Guide2=4}`
   - `common/src/main/proto/CSToSS.proto:54` `NotifySSGuideBattleEnd = 16434`、
     `common/src/main/proto/SSToCS.proto:47` `UpdateGuideBattleStep = 8231`、
     `common/src/main/proto/GSToGC.proto:172` `GuideAward = 302`
2. **8240 的真实入口形态（与评估字面 2.1/2.2 不同）**：
   - `gate-server/.../handler/CentralMessageForwarder.java:24-37`
     `@GcForward(target=CENTRAL_SERVER, msgIds={8195,8280,8281,8282,8283,8284,8285,8287})`
     —— **不含 8240**；`:74-84` 把 GC 消息体包装成 `GSToCS.ReportGCMsg`
     （`msgid=8195`, `nsid=sessionId`, `othermsgid=原始 msgId`, `othermsg=消息体`）。
   - `gate-server/.../GateNettyServer.java:152-179` `registerGcForwarders()` 按
     `@GcForward.msgIds` 逐个 `registerHandler(msgId, handler)`；启动自检
     `MessageHandlerManager.checkMissingDeserializers()`（`common/.../MessageHandlerManager.java:308-343`）
     要求每个注册的 msgId 都有反序列化器，否则 `[CONFIG ERROR]` 启动失败。
   - `gate-server/.../config/GateServerDeserializerConfig.java` 无 `AskCSCreateGuideBattle`
     反序列化器（全文件 Grep `8240|AskCSCreateGuideBattle` 零命中）。
   - `central-server/.../handler/ReportGCMsgHandler.java:19-20`
     `@MessageHandler(name="CentralReportGCMsgHandler", serverTypes=CENTRAL_SERVER, peer=GS)`，
     `getMessageId()=8195`；`:67-85` 按 `othermsgid` 分发，else 分支只打 debug 日志。
   - 结论：**CS 两个 Netty 端口（主端口接 SS、GS 端口接 GS）收到的外层 msgId 恒为
     8195，从不直接收 8240**。按评估字面新建 `@MessageHandler(8240)` 会永不触发＝死代码，
     且 `checkMissingDeserializers()` 会强推一个无意义的 CS 侧 8240 反序列化器。
     故：反序列化器落在 **gate-server**，CS 入口落在 `ReportGCMsgHandler` 的
     `othermsgid` 分支。评估归档文字按「只增不改」不动，偏差只在本 change 登记。
3. **command 通道范例**：`central-server/.../handler/SyncAllBattleInfoHandler.java:44-70`
   只做反序列化 + 身份解析，`commandSink.accept(new SyncAllBattleInfoCommand(...))`；
   `SyncAllBattleInfoCommand.java:13-42` `implements Runnable`；
   `bootstrap/ActorCommandSink.java:17-20` → `globalActor.submit(new RunnableCommand(command))`；
   `bootstrap/CentralRuntimeBootstrap.java:297-300` 图初始化后取出
   `commandSink` 显式注入三个 battle handler。
4. **装配**：`CentralRuntimeBootstrap.java:279-282` 显式 `List.of(handlers)` →
   `:291-293` `graphEntryFactory.centralProcessGraphEntry(..., handlers)`；
   `bootstrap/CentralProcessGraphEntry.java:172-181` `handlers()` / `configs()` 贡献给
   `MessageHandlerRegistry` 与 `MessageDeserializerScanner`。
   `ReportGCMsgHandler` 由 `config/CentralHandlerConfiguration.java:40-43` 工厂构造，
   在 `CentralRuntimeBootstrap.java:265-266` `configure(userStatusService, matchmakingService)`。
5. **建战参照**：`service/MatchmakingService.java:490-612`
   `sendCreateBattleToScene`（private，写死 `battletype=eBattleType_Match`）、
   `:421-456` `buildBattleSeatPosInfo`、`:275-300` `sendBattleBaseInfo`、
   `:642-662` `registerBattleSnapshot`、`:628-640` `selectedSceneSsId`、
   `:247-270` `sendAskRet`；`battle/BattleManager.java:138-173` `registerSceneBattle`、
   `:353-359` `setBattleType`、`:367-402` `markPlayersAsync`；
   `connection/SceneServerRegistry.java:128-197` `selectLeastLoadedSsid` / `findChannel` /
   `addBattleNum` / `hasInstances`。
6. **配置与用户态**：`config/MapLogicCfgManager.java:117-119` `getMapLogicCfg`、
   `config/SMapLogicCfg.java:70-72` `getPlayerModel()`（对齐 C++ `PlayerModel`）；
   `service/UserStatusService.java:587` `resolveUserIdByNsid`、`:407` `getUserInfoObject`；
   `user/UserBattleInfo.java:28-42` `getBattleId` / `getBattleType`、
   `:64-71` `changeTypeWithState`；`user/BattleType.java:8-20` `Guide1/Guide2`。
7. **SS 侧接得住**：`scene-server/.../service/BattleMessageService.java:78` 用
   `BattleTypeUtils.fromProto(createBattle.getBattletype().getNumber())` 映射为
   `SceneBattleType.GUIDE1(3)/GUIDE2(4)`（`battle/model/SceneBattleType.java:24-25`）；
   `battle/di/BattleSessionModule.java:53` 对 GUIDE1 选 `GuideBattleSession`。
8. **2.6 零消费**：全库 Grep（`NotifySSGuideBattleEnd` / `16434` /
   `UpdateGuideBattleStep` / `8231` / `GuideAward` / `AskUpdateBattleTaskSetps`）
   除 proto 定义、`docs/topics/network/03-网络-协议分析.md` 表格与本评估 change 文字外，
   Java 生产代码零命中 ⇒ 留【待确认】。

## 设计决策

### D1 消息路由：GS 补白名单 + 反序列化器，CS 用 8195 分发

- `CentralMessageForwarder.@GcForward.msgIds` 增 `8240`（SHALL NOT 改 `getMessageId()`
  默认值 8280，那是「第一个消息」约定）。
- `GateServerDeserializerConfig` 增
  `@MessageDeserializer(messageId=GCToCS.MsgNum.eMsgToGSToCSFromGC_AskGuideBattle_VALUE,
  messageType=GCToCS.AskCSCreateGuideBattle.class, module="gate-server",
  name="AskCSCreateGuideBattleDeserializer")`，满足 `checkMissingDeserializers()`。
- `ReportGCMsgHandler` 增 `MSG_ID_ASK_GUIDE_BATTLE = 8240` 常量与
  `handleAskGuideBattle(nsid, otherMsg, ctx)` 分支（照 `handleCreateMatchTeam`）。
- SHALL NOT 新建 `@MessageHandler(8240)`，SHALL NOT 改 `CentralServerDeserializerConfig`。
- 唯一归属（A5）：8240 只经 GS→CS 的 8195 一条入口，无第二个认领者。

### D2 线程归属：handler 只反序列化 + 投递，建战全在具名命令内

- `ReportGCMsgHandler.handleAskGuideBattle` 只做：`GCToCS.AskCSCreateGuideBattle.parseFrom`
  → `userStatusService.resolveUserIdByNsid(nsid)` → 构造
  `GuideBattleCommand(...)` → `commandSink.accept(...)`。
- `GuideBattleCommand implements Runnable`（独立 `.java`，一文件一主体，A10），
  `run()` 单行委托 `guideBattleCreationService.create(...)`，照 `SyncAllBattleInfoCommand`。
- `GuideBattleCreationService.create(...)` 承载全部校验、发号、`BattleManager` 写入、
  `CSToSS.CreateBattle` 下发、客户端下发、SS 计数、`AskRet` 回包——与 C++ 「CS 主线程
  串行执行 `AskCreateGuideBattle` + `Start()`」同构。
- SHALL NOT 在 handler / GS 转发器里 `next()` 或写 `BattleManager`（兑现 6.1）。

### D3 建战服务：完整复刻校验链与两分支

`GuideBattleCreationService.create(userId, nsid, mapId, ntype, gateCtx)` 流程：

1. 校验（失败即 `sendAskRet(gateCtx, nsid, 8240, code)`，SHALL NOT 发号）：
   `mapLogicCfgManager.getMapLogicCfg(mapId) == null` → InvalidMapID；
   `user.getBattleInfo().getBattleId() > 0` → JustInBattle；
   `sceneServerRegistry.selectLeastLoadedSsid() == null` → NullSceneServer；
   `user.getBattleInfo().getBattleType() != Free` → JustInBattle；
   `ntype` 非 first/second → InvalidMapID。
   注：C++ 的 `GetMapCfgMap()` 与 `GetMapLogicCfg()` 在 Java 侧都由
   `getMapLogicCfg(mapId)` 一个表覆盖，SHALL NOT 自造第二份全局配置表（A6 / 项目惯例）。
2. `ntype=first`：`battleType=Guide1`、无 AI；`ntype=second`：`battleType=Guide2`，
   按 `playerModel` 补 `aiRobots`（key=`i + totalAi * playerModel.size()`，value=阵营 `i`，
   `i==1` 从 `totalAi=1` 起，与 C++ `:105-116` 逐行一致）。
3. `long battleId = battleIdGenerator.next()`（唯一生产取号点，在命令体内）。
4. `changeTypeWithState(Guide1|Guide2, Wait)` → `markPlayersAsync(battleId, playerIds)`
   → 组 `CSToSS.CreateBattle`（`battletype=eBattleType_Guide1|eBattleType_Guide2`，
   真人 seat=1 带 `SUserNetInfo(gsid=defaultGateServerId, gcnid=nsid)` + 可选英雄，
   AI 座位 `ifAiRobot=true` + `aiRobotList`）→ `NetUtils.sendMsg` 下发选中 SS。
5. `battleManager.registerSceneBattle(...)` / `setBattleType(Guide1|Guide2)` /
   `markPlayersAsync(battleId)`；`sceneServerRegistry.addBattleNum(ssid, 1)`。
6. 下发 `GSToGC.BattleBaseInfo` 与 `GSToGC.BattleSeatPosInfo`（经
   `CSToGS.OrderPostToGC`，othermsgid 对应枚举 VALUE），照 `MatchmakingService` 形态。
7. 下发失败 → `battleManager.rollbackPlayersToLobby(battleId)`，不静默吞异常。

### D4 错误码口径（【待确认】）

C++ `EFBAllErrorCode`（`FBAll_Const.h:318` 起，`eEC_Begin = -131072` 递增）是负值；
Java 现有 `MatchmakingService.sendAskRet` 用一组小正整数（3/4/5/6/7/9）。本 change
SHALL 沿用 Java 既有 `AskRet` 小整数口径，按 InvalidMapID / JustInBattle /
NullSceneServer / InvalidGuideType 四类分别取值（常量集中在 `GuideBattleCreationService`），
SHALL NOT 直接把 C++ 负值塞给客户端。**与 C++ 数值逐一对齐留【待确认】**（须 Unity
客户端 `AskRet.errorcode` 解析口径实证，A9 只读）。

### D5 复用边界（不静默扩范围）

`MatchmakingService.sendCreateBattleToScene` 是 private 且写死 `battletype=Match`，
无法直接复用。`GuideBattleCreationService` SHALL 按 C++ `CCSBattle::Start()` 形态独立组包，
保持与 `MatchmakingService` 相同的线格式、座位号、可选英雄、`SUserNetInfo` 口径；
**抽取公共 `BattleDispatchService` 属独立后续 change**，本 change SHALL NOT 重构
`MatchmakingService`（避免牵动已稳定的匹配回归集）。该决策在 design 显式登记，不算
「为原则而原则」的重复放水。

### D6 新类落点（对照 `BattleSession拆分开发规则.md` 4.1/4.2）

| 新类 | 包 / 目录 | 层次契约 | 理由 |
|---|---|---|---|
| `GuideBattleCreationService` | `central-server/.../centralserver/service/` | `ProcessService` | 进程级非 tick 业务编排，照 `MatchmakingService` |
| `GuideBattleCommand` | `central-server/.../centralserver/handler/` | 无（具名 `Runnable` 命令） | controller→service 的命令载体，`*Command` 非 DI 构造点，照 `SyncAllBattleInfoCommand` |

改动文件（均非新建主体类型声明）：`ReportGCMsgHandler`（handler / controller 层，
`*Handler` 非 DI 构造点）、`CentralMessageForwarder`（GS handler）、
两个 `*DeserializerConfig`（配置贡献类）、`CentralRuntimeBootstrap`（装配入口，
`ProcessController`）、`CentralHandlerConfiguration`（工厂，非 DI 构造点）。
依赖沿 controller → service → dao → pojo 单向：handler 依赖 service，service 依赖
`BattleManager` / `MapLogicCfgManager` / `SceneServerRegistry`（dao / 进程级状态），
SHALL NOT 反向引用。

## Architecture Principles Compliance（检查表 1-18 逐条）

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP 只做一件事 | 触及。`GuideBattleCreationService` 只做引导战建战；`GuideBattleCommand` 只做投递；`ReportGCMsgHandler` 只加一个分发分支，不塞业务。 |
| 2 | OCP 扩展优先 | 触及。新入口经既有 `ReportGCMsgHandler.othermsgid` 分发与既有 `commandSink` 命令通道扩展，SHALL NOT 改框架；`@GcForward` 声明式补一个 msgId。 |
| 3 | LSP 子类可替换 | 不涉及。无继承、无子类重写；`GuideBattleCommand implements Runnable` 是全新实现。 |
| 4 | DIP 依赖抽象 | 触及。全部依赖经 `configure(...)` 显式注入；`commandSink` 是窄 `Consumer<Runnable>` 回调，SHALL NOT 传全局 actor 本体；SHALL NOT 在 service 内 `new` 低层实现。 |
| 5 | ISP 接口精简 | 触及。沿用 `Runnable`、`Consumer<Runnable>`、`SimpleMessageHandler` 三个既有窄接口，SHALL NOT 新增胖接口。 |
| 6 | LoD 最少知道 | 触及。service 通过 `BattleManager` / `SceneServerRegistry` 的公开方法取状态，SHALL NOT 穿透到 `HashMap` 内部结构；`getUserInfoObject(...).getBattleInfo()` 一层，与 `BattleManager.resolveBattleInfo` 既有形态一致。 |
| 7 | CARP 组合优先 | 触及。建战能力由 `GuideBattleCreationService` 组合注入的 8 个进程级对象完成，SHALL NOT 用继承复用 `MatchmakingService`（D5）。 |
| 8 | A1 BattleSession 边界 | 不涉及。本 change 不触碰 `BattleSession` / scene-server 战斗内代码。 |
| 9 | A2 编译期 DI 图 / 无 Spring | 触及。`GuideBattleCreationService` 由 `CentralRuntimeBootstrap` 显式 `new` 并 `configure` 注入（与 `MatchmakingService` 同一装配形态），SHALL NOT `getInstance()` / 容器反查 / Spring 注解。 |
| 10 | A3 VirtualExecutors | 不涉及。SHALL NOT 新建虚拟线程；复用既有全局 actor 命令队列（`ActorCommandSink` → `globalActor.submit`），属框架自身线程模型。 |
| 11 | A4 Nacos 无兜底 | 不涉及。SHALL NOT 改服务发现；`SceneServerRegistry` 无可用实例时按 C++ 回 `NullSceneServer` 错误码，SHALL NOT 加静态 host 兜底。 |
| 12 | A5 路由唯一归属 | 触及（重点）。8240 只经 GS `ReportGCMsg`(8195) → CS `ReportGCMsgHandler` 一条链，SHALL NOT 新建第二个 8240 认领者；GS 侧 msgId 注册与 CS 侧 `othermsgid` 分发各自唯一。 |
| 13 | A6 完整复刻 / 无死代码 | 触及（重点）。校验链 5 项、两分支、AI 补位规则、`GenerateBattleID()`、`Start()` 下发逐项对齐 C++ 行号；**按实证否决评估字面 2.1/2.2**，SHALL NOT 造永不触发的 `@MessageHandler(8240)`；2.6 零消费项 SHALL NOT 照抄。 |
| 14 | A7 实体 GUID | 不涉及。本 change 不产生 battle 内 objguid；AI 座位沿用 `MatchmakingService` 既有 `AI_ROBOT_GUID_BASE + seat` 口径（CreateBattle 的 userinfo guid），SHALL NOT 引入 battleId 高位前缀。 |
| 15 | A8 线格式冻结 | 触及（重点）。四个 `.proto` 文件零改动；服务器↔服务器走 `NetUtils.sendMsg` 的既有帧格式，客户端下发走 `CSToGS.OrderPostToGC` 既有形态，SHALL NOT 混用两种线格式。 |
| 16 | A9 外部源码只读 | 触及。C++ / Unity 仅 Read / Grep，引用一律绝对路径；SHALL NOT 写入。 |
| 17 | A10 一文件一主体 / 禁语法糖 | 触及（重点）。两个新 `.java` 各只声明一个顶层类型；`GuideBattleCommand` 用显式 `implements Runnable`，SHALL NOT lambda / 方法引用 / 匿名类 / 嵌套类型 / `switch(enum)`；`ntype` 分支用 `if-else` 等值比较而非 enum switch。 |
| 18 | A10 结构变更 / patch | 触及。新增 2 个类、改 `configure` / `@GcForward` / `implements` 属 P1/P6 结构变更，本 change SHALL 按**停服更新**发布，SHALL NOT 走热更 patch；`check_hotswap_shape.py` 全量硬门禁 + `check_hotswap_structural_diff.py` report 复核。 |

## 发布口径

停服更新（非热更 patch）。新增类与方法属结构变更；`check_all.py` 10 步全绿、
`openspec validate --changes/--specs`、`mvn clean test`、`git diff --check` 为放行条件。
change 实施完成后保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec 并归档。

## 【待确认】

- D4：`AskRet.errorcode` 与 C++ `EFBAllErrorCode` 负数值的逐一对齐（须 Unity 客户端解析口径实证）。
- 2.6：`NotifySSGuideBattleEnd`(16434) 在 SS 侧消费点、`UpdateGuideBattleStep`(8231)
  与 `CSGuideBattle::CaculateResult` / `GuideAward` 奖励配置对齐——Java 生产代码零消费，
  SHALL NOT 写成已闭环。
- 3.1：Unity 真机引导战 GUIDE1 / GUIDE2 全流程（建战 → 选英雄 → 加载 → 移动/技能 →
  结算奖励）与运行日志实证，AI 无法代跑，SHALL NOT 写成「全链路已验证」。

## 文档沉淀声明

本 change 产生 C++ 语义结论（引导战 CS 建战链、两分支共用 `GenerateBattleID()`、
8240 经 GS 8195 转发的真实入口形态、消息 ID 与下发形态）。按
`.codebuddy/rules/移植文档沉淀规则.md`，tasks 全部勾选之后、归档之前 SHALL 派
`doc-syncer`，以 server token=`cs` 回写 `docs/cppToJava/servers/central/`
（含 `00-索引.md` 登记、details 新增/补充、对照表对齐状态）；GS 转发链结论按 token=`gs`
回写 `docs/cppToJava/servers/gate/`。主 agent 复核后提交。
