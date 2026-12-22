# Design：移植引导战结束回大厅与战斗内击杀表现（F4）

## Context

评估 change `audit-newbie-guide-battle-flow` 的 F4 段定义为 G5「结束回大厅与战斗内表现」，
建议落点「`scene-server`：`@BattleScope` `InBattleService` / `InBattleController` 承接
`AskQuickBattleEnd` 与 301 下发；`GuideSpecializedLifecycle` 保持薄钩子；`central-server`
补 `AskUserGoHall` 消费」。本轮全库实测修正了该建议：`AskQuickBattleEnd`(16412) 与
`Finish` → `FinishBattle`(8310) 上报链**已完整落地**，不需要 `InBattleService` 再承接；
真实缺口只剩「301 击杀表现」与「8226 消费侧双状态下发」，外加 C++/Java 协议数值错位
这一实测新发现。

按 `feedback_batch_refactor_pacing` 与评估 change 的 F1–F5 分段口径，本 change 独立闭环、
独立回归、独立本地 commit（不 push），归档前按 `移植文档沉淀规则.md` 分别回写 `cs` / `ss`。

## Goals / Non-Goals

**Goals**

- 完整复刻 `CSSGuideBattle::SetCaseDeadReasonInfo` 的 301 条件、组包与下发（有 C++ 生产调用点）。
- 完整复刻 `CCSUserMgr::OnMsgFromSS_AskUserGoHall` 的双 `BattleStateChange` 与
  `ResetPingTimer` 等价语义（消费侧有 C++ 注册与 handler）。
- 登记 `AskQuickBattleEnd` / `FinishBattle` 既有实现与 `eBattleEnd_Guide*` 结束类型差异。
- 在 A8 协议冻结下给出 C++/Unity/Java `BattleState` 数值错位的可判定口径。

**Non-Goals**

- SHALL NOT 改五个 `.proto`（A8 / D5）。
- SHALL NOT 补 8226 发送侧、16434、16407、8225 空实现、`CompSSGuideBattle`（G8）。
- SHALL NOT 改 `BattleService.finishBattle` / `reportFinishBattleToCentral` /
  `GuideSpecializedLifecycle` / `BattlePlayerStateMessageService.handleQuickBattleEnd`。
- SHALL NOT 改 Java 既有 `BattleStateChange` 广播口径（`BattleService` :1300、
  `BattleReconnectAssembler` :52）—— 数值差异属历史偏差，见【待确认】。
- SHALL NOT 处理 F5（死协议销项与真机联调）。

## Decisions

### D1 F4 边界：以 C++ 生产调用点为准，已实现的链 SHALL NOT 重复补

- **决定**：本轮只补 301 下发与 8226 消费侧；`AskQuickBattleEnd`(16412) →
  `Finish(eBattleEnd_Guide_AskGoHall, camp)` 与 `Finish` → `PostMsgToCS_BattleEnd` →
  `SSToCS.FinishBattle` 已由 Java 既有链落地，只在本文与知识库登记。
- **理由**：评估 change 的 F4 行是**实施前的建议**，实测后 `AskQuickBattleEndMessageHandler`
  / `BattlePlayerStateMessageService.handleQuickBattleEnd` / `BattleService.finishBattleById`
  / `reportFinishBattleToCentral` 全在生产路径上；按 A6「完整复刻而非二次实现」不再新建
  service 承接。C++ `eBattleEnd_Guide*` 是 `Finish` 的入参枚举，Java 侧只以
  `"quickBattleEnd:userId="` 字符串 reason 表达，属形态差异，不新增枚举。
- **备选（否决）**：照评估建议新建一个 `InBattleService` 包住 16412。会形成与
  `BattlePlayerStateMessageService` 并行的第二个入口，违反 A5 唯一归属。

### D2 301 落点：`@BattleScope` `InBattleService` + `UnitBroadcastListener` 单行委托

- **决定**：新增 `GuideKillNotifyService`（`battle/system/`，`@BattleScope`，
  `@Inject` 构造，声明恰好一个 `InBattleService` 契约，注入 `BattleNotifyGateway` 窄接口）。
  `BattleUnitEventBridgeService` 的 `@Inject` 构造器加该服务为参数，`UnitBroadcastListener.onDead`
  只加一行 `owner.guideKillNotify.onUnitDead(unit, killer)`。
- **理由**：C++ `SetCaseDeadReasonInfo` 是 `CSSBattle` 的虚函数，由
  `SSHero.cpp:2067` / `SSNPC.cpp:429` 死亡时调用，`CSSGuideBattle` 覆写；Java 侧等价
  事件入口是 `UnitBroadcastListener.onDead`（`GameUnitListener` 实现，由
  `BattleUnitEventBridgeService.createUnitBroadcastListener` 用 `new` 构造，属监听器的
  运行期创建，不在 `no-new-of-in-battle-layer` 门禁约束内）。业务规则与组包 SHALL 落
  service 而非 listener，符合 `BattleSession拆分开发规则.md` 4.1 与 J2/J3。
- **为什么不用 `new` / 不改 Dagger Module**：新类带 `@BattleScope` 与 `@Inject` 构造器，
  Dagger 编译期图经 `BattleUnitEventBridgeService` 构造参数自动解析，
  `check_di_contract_coverage.py` 的 `no-new-of-in-battle-layer` 判据按被构造类型的契约族
  判定，SHALL NOT 由 `new` 产生、SHALL NOT 加手写装配器。
- **备选（否决）**：直接在 `BattleNotifyService` 加方法。会把 guide-only 规则塞进通用通知服务，
  且 `UnitBroadcastListener` 里需自行写条件分支，违背「listener 只做转发」。

### D3 下发通道：301 用 `sendMsgToAllWatcher`，8226 用 `trySendMsg(GATE_SERVER, 24581)`

- **决定**：301 经 `BattleNotifyGateway`（继承 `BattleOutboundGateway`）的
  `sendMsgToAllWatcher(msg, msgId)` 下发给战斗内真人玩家；8226 消费侧经
  `CSToGS.OrderPostToGC`(24581) 自行组 `BattleStateChange` 包，复用 F3
  `GuideBattleSettlementService.sendToGate` 的形态（新类自带同名私有方法，SHALL NOT
  反向依赖 F3 服务、SHALL NOT 抽公共工具类）。
- **理由**：C++ 301 用 `PostMsgToGCLIULU(pInfo->piUser->GetUserNetInfo(), ...)` 给真人玩家
  下发，Java 侧 `sendMsgToAllWatcher` 是既有等价广播入口；8226 handler 的 ctx 是 SS 连接，
  没有 GS 的 `ChannelHandlerContext`，只能经连接器下发（同 F3 D4）。
- **备选（否决）**：301 注入 `BattleMessageOutbound`（`InBattleController`）。service 依赖
  controller 属反向依赖，会被四层契约门禁拦下。

### D4 8226 消费侧：反序列化器 + 唯一 `@MessageHandler` + 具名命令

- **决定**：`CentralServerDeserializerConfig` 加 `AskUserGoHallDeserializer`，新增
  `AskUserGoHallHandler`（`@MessageHandler(peer=SS)`，`getMessageId()` 返回 8226）与
  `AskUserGoHallCommand`，命令内调 `AskUserGoHallService`（`ProcessService`）依次组发两条状态。
  装配沿用 F2 的 `UpGuideBattleStepHandler` 形态（`configure(...)` 显式注入 + handlers 列表）。
- **理由**：与 F2 的 8231 消费侧同构，是 CS 侧 SS→CS 消息的最小合规形态；状态读写与下发
  SHALL 落在全局 actor owner 线程，SHALL NOT 在连接线程直接做（A1 + 线程归属门禁）。
- **备选（否决）**：在 `ReportGCMsgHandler.othermsgid` 加分支。8226 是 SS→CS 的独立
  `SSToCS` 消息，不经过 GS 的 8195 包装，不属于该入口（A5）。

### D5 协议数值错位：按 C++/Unity 线格式数值组包，SHALL NOT 改 proto

- **决定**：`GuideProgressConsts` 加 `BATTLE_STATE_FINISH_VALUE = 5` 与
  `BATTLE_STATE_WAITING_VALUE = 1`（J1，常量不进业务类），8226 消费侧用这两个数值组
  `BattleStateChange`；`.proto` 零改动，Java 既有广播口径不动。
- **理由（实测）**：C++ `ThirdFunc/ProtoFile/GSToGC.proto:882-890` 与 Unity
  `Assets/ProtobuMsg/GSToGC.cs:8128-8140` 一致为
  `free=0, waiting=1, selecthero=2, loading=3, playing=4, finish=5`；
  Java `common/src/main/proto/GSToGC.proto:887-893` 为
  `selecthero=0, selectrune=1, loading=2, playing=3, finish=4`。客户端按 C++/Unity 数值解析，
  若 8226 消费侧用 `GSToGC.BattleState.finish_VALUE`(=4) 会被客户端解成 `playing`(=4)。
  按 A8 线格式冻结不改 proto，用 C++ 数值常量是唯一既合规又对齐客户端的方案。
- **备选（否决）**：改 Java proto 补 `waiting` 并对齐数值。违反 A8 且会牵动全库既有
  `BattleStateChange` 广播；也否决「只发 finish 不发 waiting」，那不是完整复刻。

### D6 301 下发对象 SHALL NOT 照抄 C++ `pInfo` 未下标化笔误

- **决定**：C++ `SSGuideBattle.cpp:303-313` 循环里用 `pInfo`（而非 `pInfo[i]`）取
  `GetUserNetInfo()`，导致 N 个真人时给第一个 slot 的玩家重复发 N 次。Java 侧 SHALL 用
  `sendMsgToAllWatcher` 给战斗内真人玩家各发一次，并在知识库与【待确认】显式登记该笔误。
- **理由**：按 A6「SHALL NOT 照抄死代码/无调用点逻辑」，且该笔误无任何游戏语义；
  F3 的 D5 照抄 `bFlag`/`aw` 跨玩家累积是因为那是**有意的跨玩家状态累积**，与此处的
  明显下标笔误性质不同。真机表现差异留【待确认】。

### D7 既有零消费语义锁 SHALL 随 301 / 8226 落地按 D7 同款精确化

- **决定**：若 `GuideBattleEntryContractTest` S6、`GuideLoginContractTest` S12、
  `GuideStepCompletionContractTest` S20 中仍有「301 / 8226 / `GuideKillsInfo` /
  `AskUserGoHall` 全库零命中」形态的断言，SHALL 精确化为「恰一处组包 / 唯一认领者 /
  发送侧零命中」，SHALL NOT 直接删断言；16434 / `NotifySSGuideBattleEnd` 待确认断言
  与协议冻结断言 SHALL 保持不动（沿用 F2/F3 的 D7 口径）。
- **理由**：零消费项转为已实施时用更细判据替代笼统零命中，不降低门禁强度。

---

## C++ 与 Java 实证（本 design 的事实底座）

### C++（前缀 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 事实 | 位置 |
|---|---|
| `OnMsgFromGC_AskQuickBattleEnd` → `m_pMsgBattle->Finish(eBattleEnd_Guide_AskGoHall, pHero->GetCampID())`；注册 `eMsgToSSFromGS_AskQuickBattleEnd=16412` | `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp:375-391`、`SSBattleMgr.cpp:84-85`、`ThirdFunc/ProtoFile/GCToSS.proto:33/78-81` |
| `CSSBattle::Finish(ebe, camp)` → `PostMsgToCS_BattleEnd(camp)` → `SSToCS.FinishBattle`；`PostMsgToGC_BattleResult` | `SceneServer/SSBattleMgr/SSBattle.cpp:655-665`、`SSBattle_MsgPoster.cpp:112-148` |
| `CSSGuideBattle::SetCaseDeadReasonInfo`：条件 `deadObj->IfHero() && pcReasonGO->IfHero() \|\| deadObj->IfNPC_Building()`；`GSToGC.GuideKillsInfo{guid=pcReasonGO->GetObjGUID(), npctype=deadObj->GetObjType()}`；循环 `m_asBattleUserInfo` 给真人 `PostMsgToGCLIULU`；`bFlag` 空用户告警 | `SceneServer/SSBattleMgr/SSGuideBattle.cpp:287-329` |
| 虚函数入口：`SSHero.cpp:2067`、`SSNPC.cpp:429` 调 `pBattle->SetCaseDeadReasonInfo(this, pcReasonGO)`；基类空实现声明 | `SceneServer/SSBattleMgr/SSHero.cpp:2067`、`SSNPC.cpp:429`、`SSBattle.h:525`、`SSGuideBattle.h:46` |
| `OnMsgFromSS_AskUserGoHall`：按 `guid` 取用户 → `BattleStateChange{state=finish}` → `{state=waiting}` → `ResetPingTimer()`；解析失败 return 0，guid 无效 `return eEC_NullMsgHandler` | `CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:65-91` |
| 注册 `eMsgToCSFromSS_AskUserGoHall=8226`；`AskUserGoHall{mgsid,guid,type}` | `CentralServer/CSBattleMgr/CSUserMgr.cpp:313-314`、`ThirdFunc/ProtoFile/SSToCS.proto:37/245-249` |
| `AskUserGoHall` 在 `SceneServer/` 下第一方源码**零发送点**（全库仅注册 + handler + proto） | 全库 `grep -rn AskUserGoHall --include=*.cpp --include=*.h --include=*.proto`（排除 pb.h/pb.cc）实证 |
| `GSToGC.BattleState`：`free=0, waiting=1, selecthero=2, loading=3, playing=4, finish=5`；`BattleStateChange{msgid, state, statetimeleft}` | `ThirdFunc/ProtoFile/GSToGC.proto:882-890/892-897` |
| `GuideKillsInfo{msgid=301, guid, npctype}`；`GuideAward{msgid=302,...}` | `ThirdFunc/ProtoFile/GSToGC.proto:165-167/290-295/273-288` |
| G8 零消费：`NotifySSGuideBattleEnd`(16434) 零发送零消费、`GuideJumpToHall`(16407) 零命中、`AskUpdateGuideStep`(8225) 空实现、`CompSSGuideBattle` 零调用点 | 评估 change `audit-newbie-guide-battle-flow/design.md` G 节 / G8，本轮复核 |

### Java（路径以 `java_last-war/` 为根）

| 事实 | 位置 |
|---|---|
| `AskQuickBattleEnd`(16412) 已实现：GS 转发 → `ReportGCMsgHandler.handleQuickBattleEnd` → `BattleMessageRoutingModule` 绑定 `AskQuickBattleEndMessageHandler` → `BattlePlayerStateMessageService.handleQuickBattleEnd` → `BattleService.finishBattleById(winnerCamp)` | `scene-server/.../battle/processor/handler/AskQuickBattleEndMessageHandler.java`、`battle/service/BattlePlayerStateMessageService.java:226-266`、`battle/di/BattleMessageRoutingModule.java:164-165`、`handler/ReportGCMsgHandler.java:362-383` |
| `Finish` 上报已实现：`BattleService.finishBattle` → `reportFinishBattleToCentral` → `SSToCS.FinishBattle`(8310) | `scene-server/.../process/BattleService.java:590-639/748-775` |
| `UnitBroadcastListener.onDead` 是死亡事件落点；`BattleUnitEventBridgeService` 为 `@BattleScope` `@Inject` 构造并 `new UnitBroadcastListener(this, ...)` | `scene-server/.../battle/system/UnitBroadcastListener.java:62-79`、`BattleUnitEventBridgeService.java:31-108` |
| `BattleNotifyGateway extends BattleOutboundGateway`，有 `sendMsgToAllWatcher(Message, int)`；`BattleNotifyService` 已用该形态下发 `HeroKills` | `scene-server/.../battle/world/BattleNotifyGateway.java`、`BattleOutboundGateway.java:26-28`、`battle/system/BattleNotifyService.java:544-557` |
| `GameObjectType` 为 `InBattlePojo` 枚举、`@Getter` 生成 `getCode()`；`NPC` 建筑判定 `isBaseBuilding` / `isAltarBuildingForIcon` | `scene-server/.../gameobject/base/GameObjectType.java`、`process/NpcService.java:107-120` |
| `GuideSpecializedLifecycle` 是 `@BattleScope` `InBattleService` 薄钩子，仅三个状态字段，`onBattleFinished` 置 `guideFinishHookInvoked` | `scene-server/.../battle/manager/GuideSpecializedLifecycle.java` |
| Java proto `BattleState`：`selecthero=0, selectrune=1, loading=2, playing=3, finish=4`；生成类 `finish_VALUE=4`，**无 waiting** | `common/src/main/proto/GSToGC.proto:887-893`、`common/target/generated-sources/.../GSToGC.java:1888/1931` |
| Unity 生成类 `BattleState` 与 C++ 一致（`waiting=1 ... finish=5`）；`GuideKillsInfo` 有生成类但业务解析零命中 | `C:/lastWar/Server_2015021/unity_lastwar/Assets/ProtobuMsg/GSToGC.cs:8128-8140/494-501` |
| CS 侧 8226 反序列化器 / handler 全库零命中；`CentralServerDeserializerConfig` 已有 8231 / 8310 等 SS→CS 反序列化器 | `central-server/.../config/CentralServerDeserializerConfig.java`、`handler/UpGuideBattleStepHandler.java` |
| 24581 下发形态：`CSToGS.OrderPostToGC{usernetinfo{gcnid}, othermsgid, othermsg}` → `trySendMsg(GATE_SERVER, 24581, order)` | `central-server/.../battle/GuideBattleSettlementService.java:172-199` |
| 既有 `BattleStateChange` 广播用 Java proto 枚举值（`BattleState.FINISHED` 等） | `scene-server/.../process/BattleService.java:1300-1314`、`battle/entry/BattleReconnectAssembler.java:52-56`、`battle/processor/BattleMessageOutbound.java:85-89` |
| 命令通道与装配形态：具名 `*Command` + `Consumer<Runnable> commandSink`；`CentralRuntimeBootstrap` 显式 new + configure + handlers 列表 | `central-server/.../handler/UpGuideBattleStepHandler.java`、`UpGuideBattleStepCommand.java`、`bootstrap/CentralRuntimeBootstrap.java` |

## 新增 / 改动文件清单（每个 `.java` 恰好一个顶层类型，A10）

| 文件 | 契约 / 层次 | 职责 |
|---|---|---|
| `scene-server/.../battle/system/GuideKillNotifyService.java`（新增） | `InBattleService`，`@BattleScope` | 301 条件判定、`GuideKillsInfo` 组包、经 `BattleNotifyGateway` 下发；常量进 `GuideKillConsts`（J1） |
| `scene-server/.../battle/system/GuideKillConsts.java`（新增） | 顶层常量类（`*Consts` 豁免 J1） | 301 msgId 与 `BattleState` 数值以外的战斗内常量 |
| `scene-server/.../battle/system/BattleUnitEventBridgeService.java` | `InBattleService`，`@BattleScope` | `@Inject` 构造器加 `GuideKillNotifyService` 参数并暴露给 listener |
| `scene-server/.../battle/system/UnitBroadcastListener.java` | 无契约（`GameUnitListener` 实现） | `onDead` 加单行委托 |
| `central-server/.../handler/AskUserGoHallHandler.java`（新增） | `SimpleMessageHandler`，`@MessageHandler(peer=SS)` | 8226 唯一认领者，反序列化校验 + 命令投递 |
| `central-server/.../handler/AskUserGoHallCommand.java`（新增） | 具名 `Runnable` 命令 | 全局 actor 线程内调服务 |
| `central-server/.../service/AskUserGoHallService.java`（新增） | `ProcessService` | 按 guid 解析 nsid，依次组发 finish / waiting 两条 `BattleStateChange` |
| `central-server/.../config/CentralServerDeserializerConfig.java` | 反序列化配置 | 追加 `AskUserGoHallDeserializer` |
| `central-server/.../service/GuideProgressConsts.java` | 顶层常量类 | 追加 8226 msgId、`BATTLE_STATE_FINISH_VALUE=5`、`BATTLE_STATE_WAITING_VALUE=1`（D5） |
| `central-server/.../bootstrap/CentralRuntimeBootstrap.java` | 启动壳装配 | 显式 new + configure + handlers 列表登记 |
| `scene-server/src/test/.../GuideKillNotifyServiceTest.java`（新增） | 测试 | S29 / S30 行为 |
| `central-server/src/test/.../handler/AskUserGoHallHandlerTest.java`（新增） | 测试 | S31 / S32 行为 |
| `central-server/src/test/.../GuideGoHallContractTest.java`（新增） | 语义锁 | S33–S36 源码级判据（协议冻结、唯一认领者、无 new、线程归属、零死代码） |

## Risks / Trade-offs

- [C++/Java `BattleState` 数值错位] → D5 按 C++/Unity 数值组包、常量进 `GuideProgressConsts`；
  Java 既有广播口径不动，真机差异留【待确认】。
- [`@BattleScope` DI 图新增 service 触发 `check_di_contract_coverage.py`] →
  D2 用 `@Inject` 构造器 + 恰好一个 `InBattleService`，SHALL NOT 加 allowlist 放行；
  若门禁报 `no-new-of-in-battle-layer` 说明落点有误，须改代码而非扩基线。
- [301 下发对象与 C++ `pInfo` 笔误不一致] → D6 显式登记，不照抄笔误，留【待确认】。
- [8226 发送侧零命中被误当作缺口] → D1 / G8 复核，只补消费侧（同 F2 的 8231）。
- [真机未验证被写成闭环] → F5 的 3.1 保持未勾选，SHALL NOT 写成「全链路已验证」。

## Migration Plan

无数据迁移、无新表、无配置新增（8226 状态数值以常量表达）。新增类、改 `@Inject` 构造器
与 `implements` 属 A10 P1/P6 结构变更，SHALL 按**停服更新**发布，SHALL NOT 走热更 patch。
回滚即回退本 change 的本地 commit。

## Open Questions /【待确认】

1. Unity 客户端对 `GuideKillsInfo`(301) 的业务解析与表现（本轮只读检索仅命中
   `Assets/ProtobuMsg/GSToGC.cs` 生成类，业务侧零命中），以及 301 的 `npctype` 是否按
   C++ `EGameObjectType` 数值而非 Java `GameObjectType.getCode()` 解析。
2. C++ `SSGuideBattle.cpp:308` 循环里 `pInfo` 未下标化的笔误在真机上的实际表现；
   Java 侧按 D6 给每个真人玩家各发一次。
3. `ResetPingTimer()` 在 Java 侧的等价物（`UserStatusService` 无玩家 ping 计时器，
   `SceneServerRegistry.lastPingTimeMillis` 是 SS 连接心跳），本轮以「不下发额外心跳包」
   处理，真机心跳时序留待确认。
4. Java 既有 `BattleStateChange` 广播用 Java proto 数值（finish=4），与 C++/Unity
   （finish=5）不一致，属历史偏差；是否在 F5 或独立 change 统一，本轮不动。
5. 真机「引导战英雄击杀 → 301 → 结束 → 8226 → 双状态 → 回大厅」全流程联调，AI 无法代跑，
   永远留【待确认】。

## Architecture Principles Compliance

| # | 原则 | 触及 | 说明 |
|---|---|---|---|
| 1 | SRP | 是 | `GuideKillNotifyService` 只管 301；`AskUserGoHallService` 只管双状态下发 |
| 2 | OCP | 是 | 经既有 `@MessageHandler` 注册与 `@Inject` 构造器扩展，SHALL NOT 改框架分发函数 |
| 3 | LSP | 否 | `GuideSpecializedLifecycle` 不动 |
| 4 | DIP | 是 | 注入 `BattleNotifyGateway` / `Consumer<Runnable>` 窄接口，SHALL NOT new 低层实现 |
| 5 | ISP | 是 | 沿用 `BattleNotifyGateway` / `SimpleMessageHandler` / `Runnable` 窄接口 |
| 6 | LoD | 是 | 状态经具名服务访问，SHALL NOT 穿透内部 Map |
| 7 | CARP | 是 | 组合注入，SHALL NOT 继承既有服务 |
| 8 | A1 BattleSession 边界 | 是 | `BattleSession` 零改动 |
| 9 | A2 编译期 DI / 无 Spring | 是 | 战斗内 service 由 `@BattleScope` 图经 `@Inject` 构造；进程级由启动壳显式注入 |
| 10 | A3 | 否 | 不涉及 |
| 11 | A4 | 否 | 不涉及 |
| 12 | A5 路由唯一归属 | 是 | 8226 恰好一个 `@MessageHandler`；SHALL NOT 复用 8195 入口 |
| 13 | A6 完整复刻 / 无死代码 | 是 | 只复刻有 C++ 调用点的链；G8 死协议与 `pInfo` 笔误 SHALL NOT 照抄 |
| 14 | A7 实体 GUID | 否 | 沿用既有 objguid 口径 |
| 15 | A8 线格式冻结 | 是 | 五个 `.proto` 零改动；数值常量按 D5 |
| 16 | A9 外部源码只读 | 是 | C++ / Unity 仅 Read / Grep / Glob，绝对路径 + 实测行号 |
| 17 | A10 一文件一主体 | 是 | 新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch |
| 18 | A10 结构变更 / patch | 是 | 按停服更新发布 |
| 19 | A10 四层卫生 J1–J9 | 是 | 常量进 `XxxConsts`（J1）；恰好一个契约（J2/J3）；无 `transient`（J4）；pojo/dao 不持上层窄接口（J5）；实体只存主键（J6）；状态写走具名入口（J7）；`*Utils` 不新增（J8）；`InBattle*` 不持有 `BattleSession`（J9） |
| 20 | 源文件规模 | 是 | 单类 ≤2000 / 单方法 ≤200 有效行，SHALL NOT 加进 `java_size_allowlist.txt` |
