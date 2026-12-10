# Proposal（BattleBaseInfo 回归 SS 建战后下发，彻底消除进战竞态）

## Why

用户指出：**进战竞态目前靠客户端重试（254ms 后成功）覆盖，彻底消除要改 CS→SS 建战与客户端进战通知时序**，并另开 change 处理。上一轮 change `fix-battle-client-downlink-errors` 只把 `ReportGCMsgHandler` 的竞态 WARN 降级为 INFO（`[BATTLE_FLOW] EnterBattle deferred to client retry`），属噪音处理，未根治。

重建 `18:59:11.0 - 11.6` 全服务日志时序（`gate-server.log` / `scene-server.log` / `central-server.log`）：

| 时刻 | 事件 |
|---|---|
| `18:59:11.142` | CS `Sent CreateBattle to SceneServer` |
| `18:59:11.163` | **CS `Sent BattleBaseInfo to nsid 1023`**（`othermsgid=8`，`CSToGS.OrderPostToGC` 24581） |
| `18:59:11.164` | Gate `Forwarded message 8 / 9` 给客户端 |
| `18:59:11.207` | Gate `[BATTLE_FLOW] Gate->Scene forwarded ... otherMsgId=16386, payloadClass=AskEnterBattle` |
| `18:59:11.210` | SS `EnterBattle ignored: cannot resolve guid by netinfo: gsid=1, nsid=1023` → `AskRet(2)` |
| `18:59:11.413` / `.414` | SS `initSolderBorn` / `Created new battle session` |
| `18:59:11.439` | CS `Received CreateBattleResponse from Scene`；Gate `Forwarded message 8`（**来自 SS 的那次**） |
| `18:59:11.461` / `.464` | 客户端第二次 `AskEnterBattle`，成功 |

即：CS 在 SS 尚未建战、netinfo 尚未登记时就通知客户端"可以进战"，客户端立刻发 `AskEnterBattle(16386)`，SS 因 `(gsid,nsid)` 解析不到 guid 而回 `AskRet(2)`；254ms 后客户端重试才成功。

只读取证（`cpp_lastwar` / `unity_lastwar` 均未写入）：

- C++ `SSBattleMgr_CSMsg.cpp:262-280`：`SSBattleMgr` 建战成功后**先** `PostMsgToCS(SSToCS.CreateBattleResponse)`，**再由 SS** 组 `GSToGC.BattleBaseInfo` 并 `PostMsgToGCLIULU(...)` 下发给参战玩家；`ifreconnect=false`。
- C++ `CSBattle.cpp:123-180`（`CCSBattle::Start()`）：CS 侧只发 `GSToGC.BattleSeatPosInfo`（MsgId 9）与 `CSToSS.CreateBattle`，**不发** `BattleBaseInfo`(8)；`CSBattle.cpp:275-286` 的 `OnCreate()` 只把用户状态改到 Play。全库只读检索 `cpp_lastwar/CentralServer` 的 `BattleBaseInfo` **零命中**，确认 CS 侧从不构造 msg 8。
- C++ `GSKernel_MainThread_SSMsgHandler.cpp:19-32`：GS 收到来自 SS 的 `SSToGS.OrderPostToGC` 且 `n32MsgID == NotifyBattleBaseInfo` 时登记 `m_User2SSInfoMap[n32GcNetID] = piSSInfo`，随后 `PostToGameClient`；`GSKernel_MainThread_GCMsgHandler.cpp:118-119` 用该映射把客户端消息路由到对应 SS。C++ 把"可以进战"的通知与"路由已就绪"绑定在同一条来自 SS 的消息上。
- 客户端 `CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`：收到 `NotifyBattleBaseInfo` 且非重连时立刻 `EmsgToss_AskEnterBattle(pMsg.battleid)`。
- Java SS 侧 `BattleMessageService` 已具备正确路径：`:126-134` 登记 netinfo → `:155` `addPlayerToBattle` → `:168` `startBattle` → `:169-171` 循环 `sendBattleBaseInfo` → `:173` `sendCreateBattleResponse`。故 msg 8 从 SS 发出时，`(gsid,nsid)` 一定已可解析。

结论：Java 的偏差是 CS 侧自造了 `NotifyBattleBaseInfo`(8) 下行，共两处：`MatchmakingService.createBattle`（匹配战）与 `GuideBattleCreationService.create`（引导战）。这是"移植时自造 C++ 没有的下行"，也是竞态的唯一来源；两处都删才谈得上彻底消除。

## What Changes

- 删除 `MatchmakingService.createBattle` 中的 `sendBattleBaseInfo(...)` 调用及私有方法 `sendBattleBaseInfo`，保留 `BattleSeatPosInfo`(9) 的逐玩家下发（对齐 C++ `CCSBattle::Start()`）。
- 同理删除 `GuideBattleCreationService.create` 中的 `sendBattleBaseInfo(...)` 调用及私有方法，更新类 Javadoc 与段落注释。
- `NotifyBattleBaseInfo`(8) SHALL 只由 SS 侧 `BattleMessageService.sendBattleBaseInfo` 在建战装配 + netinfo 登记 + `startBattle` 之后下发；不改 SS 组包内容与 `SSToGS.OrderPostToGC` 线格式。
- `ReportGCMsgHandler` 的 `cannot resolve guid by netinfo` 兜底分支恢复为 WARN 并更新注释：正常时序下不再发生，出现即代表时序被破坏，需可观测；`AskRet(2)` 行为不变（C++ 分发层同样要求先解析出用户）。
- 新增 `MatchmakingServiceBattleBaseInfoSourceTest` 断言 `createBattle` SHALL NOT 下发 msg 8、SHALL 仍下发 msg 9；更新 `GuideBattleCreationServiceTest` 的 S5 断言为「CS 不下发 msg 8、仍下发一份 msg 9」。
- 不改客户端 / C++ 只读源，不改协议、不改 gate 路由（Java 按 `ConnectionServerType` 转发是既有架构，日志实证第二次重试成功即证明路由可用）。

## Capabilities

### New Capabilities
- `battle-base-info-source`：`NotifyBattleBaseInfo`(8) 的唯一来源与建战时序契约。

### Modified Capabilities
（无）

## Impact

- `central-server`（`MatchmakingService` / `GuideBattleCreationService` + 定向测试）、`scene-server`（`ReportGCMsgHandler` 日志与注释）。不改线程模型、不改 `BattleSession`、不改 DI 图。
- 触及 A1（线程边界不变）、A5（消息 ID 归属：msg 8 由 SS 唯一持有）、A6（完整复刻 C++ 语义、删除 Java 自造下行）、A10（结构变更识别）；逐条核对见 design.md。
- 按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `cs`（建战时序）与 `ss`（进战通知）知识库。
- 用户需重启 Java 服务再测一局验证 `AskEnterBattle` 一次成功；`git push` 仍由用户手动执行。
