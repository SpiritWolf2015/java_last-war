---
status: current
owner: lastwar-docs
token: cs
updated: 2026-12-10
---

# 07 匹配与建战 - NotifyBattleBaseInfo(8) 唯一来源与建战时序

## 背景与范围

本文沉淀活动 change `openspec/changes/align-battle-base-info-source/`（2026-12-10，**修复型**，
tasks 1.1~2.2 已勾选、2.3 文档回写 / 2.4 归档仍在进行，保持 ACTIVE 未归档）的实证结论。
server token = `cs`（C++ 搜索根 `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/`，
Java 模块 `central-server`）。

症状与用户裁定：进战竞态此前靠客户端 **254ms 后重试**覆盖，属"能进战但时序错了"，
要求从 CS→SS 建战与客户端进战通知的时序上彻底消除，另开 change 处理。
上一轮 change `fix-battle-client-downlink-errors` 只把 `ReportGCMsgHandler` 的竞态 WARN
降为 INFO（`[BATTLE_FLOW] EnterBattle deferred to client retry`），属噪音处理，未根治。

结论单一事实来源：该 change 的 `proposal.md`（`18:59:11.0 - 11.6` 全服务日志时序重建 /
只读取证）、`design.md`（D1 时序偏差与修法 / D2 与上一轮结论的关系 / D3 gate 路由为何不改 /
D4 测试判据）、`specs/battle-base-info-source/spec.md`（一条 ADDED Requirement、五个 Scenario）、
`tasks.md`，以及本轮对 C++ 原件、Unity 客户端、Java 生产与测试源码的逐项只读复核
（`search_cpp_server.py --server cs` 实测 `SCANNED FILES: 117`、`MATCHES: 0`；
`git status --short` 为空，Java 改动已落地）。

覆盖：`GSToGC.BattleBaseInfo`(8) 的下发唯一归属、C++ `CCSBattle::Start()` 与
`CSSBattleMgr::OnMsgFromCS_CreateBattle` 的时序分工、C++ GS 把"可以进战"与"路由已就绪"
绑在同一条 SS 消息上的设计、Java 两处自造下行的删除落点与不变项、254ms 竞态的完整日志时序、
A5 唯一归属复核、定向测试与真红回归、与历史 change 的关系。

不展开：CS→SS 实例选路与归属绑定（见本服
`details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`）、引导战建战入口与发号归属
（见本服 `details/03-引导战-CS建战入口与发号归属.md`，本文另在其末尾追加修正小节）、
SS 侧重连邀请与 `BattleSession` 内部（属 `ss` token，由对应知识库承载）、GS 转发主链
（属 `gs` token）、协议契约（属 `proto` token，归 `docs/cppToJava/servers/common/`）。
C++ / Unity 引用一律绝对路径、行号以本轮实测为准；`cpp_lastwar/` / `unity_lastwar/`
全程只读，SHALL NOT 写入。本文为「只增不改」新增的第 07 篇，与 `details/01`~`details/06`
不重叠、不覆盖。

## 结论摘要

1. **C++ CentralServer 从不构造 msg 8**。本轮
   `python .codebuddy/scripts/search_cpp_server.py BattleBaseInfo --server cs`
   实测 `SCANNED FILES: 117` / `MATCHES: 0`（不带 `--include-docs`）；带 `--include-docs`
   时 34 条命中全部落在 `java_last-war/docs/` 的文字里，无一条 C++ 源码。
   这是否定"CS 侧发 `NotifyBattleBaseInfo`"的直接证据。
2. **C++ CS 侧 `Start()` 只有两条下行**：
   `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:123-224`
   的 `CCSBattle::Start()` 在 `:169` 逐真人 `PostMsgToGC(BattleSeatPosInfo)`（msg 9），
   在 `:221-222` 把 `CSToSS.CreateBattle` `PostMsgToSS` 给选中的 SS；
   `:275-286` 的 `OnCreate()` 只把用户状态从 Async 改到 Play，不下发任何客户端消息。
   即"建战请求"与"座位表"由 CS 发，"可以进战"的通知不由 CS 发。
3. **msg 8 由 SS 在建战成功后发**：
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:262-280`
   先 `:263-266` 组 `SSToCS.CreateBattleResponse` 并 `PostMsgToCS`，再 `:268-276` 组
   `GSToGC.BattleBaseInfo`（`battleid` / `mapid` / `ifreconnect=false`）并逐真人
   `PostMsgToGCLIULU(...)` 下发。此时 SS 侧战斗已装配、netinfo 已登记。
4. **C++ GS 把"可进战"与"路由就绪"绑在同一条消息上**：
   `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:19-32`
   在来自 SS 的 `SSToGS.OrderPostToGC` 且 `:27` `n32MsgID == NotifyBattleBaseInfo` 时，
   `:29` 登记 `m_User2SSInfoMap[n32GcNetID] = piSSInfo`，随后 `:31` `PostToGameClient`；
   `GSKernel_MainThread_GCMsgHandler.cpp:118-129` 按该映射把客户端消息 `TransToSS`。
   客户端
   `C:/lastWar/Server_2015021/unity_lastwar/Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`
   收到 msg 8 且 `ifReconnect=false` 时（`:3456-3459`）立刻
   `EmsgToss_AskEnterBattle(pMsg.battleid)`。因此 C++ 的"通知"必然晚于"路由登记"。
5. **Java 根因是 CS 侧自造了 C++ 没有的下行**，共两处：`MatchmakingService.createBattle`
   （匹配战）与 `GuideBattleCreationService.create`（引导战），都在
   `CSToSS.CreateBattle` 发出后经 `CSToGS.OrderPostToGC`(24581) 提前下发 msg 8 + msg 9。
   客户端收到 msg 8 立刻发 `AskEnterBattle(16386)`，但此时 SS 尚未建战、netinfo 未登记，
   `ReportGCMsgHandler.resolveGuidByNetInfo` 解析不出 guid 而回 `AskRet(2)`；
   254ms 后客户端重试才成功。**竞态靠客户端重试覆盖，不是靠服务端时序保证。**
6. **修复**：两处 `sendBattleBaseInfo(...)` 调用及私有方法都删除，只留 msg 9；
   `NotifyBattleBaseInfo`(8) 唯一来源回归 SS 侧
   `scene-server/.../service/BattleMessageService.sendBattleBaseInfo`（唯一构造点
   `BattleMessageService.java:239`）。`BattleSeatPosInfo`(9) 逐玩家下发、
   `CSToSS.CreateBattle` 组包、实例选择、`registerBattleSnapshot` / `markPlayersAsync`
   全部不变。
7. **A5 唯一归属复核**：全库生产源码 `GSToGC.BattleBaseInfo.newBuilder()` 只剩
   `BattleMessageService.java:239` 一处；`MatchmakingService` 与
   `GuideBattleCreationService` 都不再保留 `sendBattleBaseInfo` 或 24581 的 msg 8 构造。
8. **与上一轮结论的关系**：`fix-battle-client-downlink-errors` 的"竞态正常、让客户端重试"
   描述不再成立，本轮从源头消除后把 `ReportGCMsgHandler` 兜底恢复为 WARN 并改为防御性语义
   （`ReportGCMsgHandler.java:176-181`），`AskRet(2)` 行为不变。

## 关键类与职责

| 侧 | 类 / 函数 | 职责（本主题范围内） |
|---|---|---|
| C++ CS | `CCSBattle::Start()`（`CSBattle.cpp:123-224`） | 组 `CSToSS.CreateBattle`、逐真人下发 `BattleSeatPosInfo`(9)、推进 Async；**不发** msg 8 |
| C++ CS | `CCSBattle::OnCreate()`（`CSBattle.cpp:275-286`） | 收到 SS 确认后 Async → Play；不下发客户端消息 |
| C++ CS | `CCSBattleMgr::OnMsgFromSS_CreateBattleResponse`（`CSBattleMgr_SSMsg.cpp:54-68`） | 解析 `SSToCS.CreateBattleResponse` 并按 `battleid` 找战斗 |
| C++ SS | `CSSBattleMgr::OnMsgFromCS_CreateBattle`（`SSBattleMgr_CSMsg.cpp:262-280` 收尾段） | 建战装配 → 回 CS `CreateBattleResponse` → 逐真人下发 `BattleBaseInfo`(8) |
| C++ SS | `CSSBattle::OnUserOnline`（`SSBattle.cpp:679-691`） | 重连邀请 `BattleBaseInfo(ifreconnect=true)`，与建战邀请同属 SS 侧 |
| C++ GS | `CGSKernel::OnMsgFromSS`（`GSKernel_MainThread_SSMsgHandler.cpp:12-45`） | 转发来自 SS 的 msg 8 时登记 `m_User2SSInfoMap` |
| Unity GC | `OnNetMsg_NotifyBattleBaseInfo`（`CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`） | 非重连时立刻发 `AskEnterBattle` |
| Java CS | `MatchmakingService`（`central-server/.../service/MatchmakingService.java`） | 匹配战建战入口：`createBattle` 只发 `CreateBattle` + msg 9（`:356`、`:368-383`） |
| Java CS | `GuideBattleCreationService`（`.../service/GuideBattleCreationService.java`） | 引导战建战入口：`create` 只发 `CreateBattle` + msg 9（`:177`、`:195-202`） |
| Java SS | `BattleMessageService`（`scene-server/.../service/BattleMessageService.java`） | 登记 netinfo → `addPlayerToBattle` → `startBattle` → 下发 msg 8 → 回 `CreateBattleResponse` |
| Java SS | `ReportGCMsgHandler`（`scene-server/.../handler/ReportGCMsgHandler.java`） | `AskEnterBattle` 解析 guid 失败时 WARN + `AskRet(2)` 防御性兜底 |
| Java GS | `SceneMessageForwarder`（`gate-server/.../handler/SceneMessageForwarder.java`） | 按 `ConnectionServerType.SCENE_SERVER` 转发，无 `m_User2SSInfoMap` 等价物 |

## 核心函数与调用链（主链）

### 1. C++ 正确时序（本轮据以对齐）

```
CS   CCSBattle::Start()                       CSBattle.cpp:123-224
     ├─ :169  PostMsgToGC(BattleSeatPosInfo)          msg 9（客户端建 LocalAccount）
     └─ :221  PostMsgToSS(CSToSS.CreateBattle)         → 选中 SS
SS   CSSBattleMgr::OnMsgFromCS_CreateBattle  SSBattleMgr_CSMsg.cpp（装配略，至 :261）
     ├─ :263-266  PostMsgToCS(CreateBattleResponse)
     └─ :268-276  PostMsgToGCLIULU(BattleBaseInfo, ifreconnect=false)   msg 8
GS   CGSKernel::OnMsgFromSS                  GSKernel_MainThread_SSMsgHandler.cpp:19-32
     ├─ :29   m_User2SSInfoMap[n32GcNetID] = piSSInfo（路由就绪）
     └─ :31   PostToGameClient(msg 8)
GC   OnNetMsg_NotifyBattleBaseInfo           CGLCtrl_GameLogic_MsgHandler.cs:3439-3461
     └─ :3458 EmsgToss_AskEnterBattle(battleid)
GS   OnMsgFromGC                            GSKernel_MainThread_GCMsgHandler.cpp:118-129
     └─ TransToSS(m_User2SSInfoMap[n32NSID], ...)
SS   (gsid,nsid) → guid 已可解析 → 进入 battle
```

### 2. Java 修复前的偏差时序（`18:59:11.0 - 11.6` 全服务日志实证）

| 时刻 | 事件 |
|---|---|
| `18:59:11.142` | CS `Sent CreateBattle to SceneServer` |
| `18:59:11.163` | **CS `Sent BattleBaseInfo to nsid 1023`**（`othermsgid=8`，`CSToGS.OrderPostToGC` 24581） |
| `18:59:11.164` | Gate `Forwarded message 8 / 9` 给客户端 |
| `18:59:11.207` | Gate `[BATTLE_FLOW] Gate->Scene forwarded ... otherMsgId=16386, payloadClass=AskEnterBattle` |
| `18:59:11.210` | SS `EnterBattle ignored: cannot resolve guid by netinfo: gsid=1, nsid=1023` → `AskRet(2)` |
| `18:59:11.413` / `.414` | SS `initSolderBorn` / `Created new battle session` |
| `18:59:11.439` | CS `Received CreateBattleResponse from Scene`；Gate `Forwarded message 8`（来自 SS 的那次） |
| `18:59:11.461` / `.464` | 客户端第二次 `AskEnterBattle`，成功 |

即 CS 在 SS 尚未建战、netinfo 尚未登记时先通知客户端"可以进战"，
客户端首次 `AskEnterBattle` 必被拒，**254ms 后重试才成功**。

### 3. Java 修复后的时序（本轮落地）

```
CS  MatchmakingService.createBattle / GuideBattleCreationService.create
    ├─ sendCreateBattleToScene(CSToSS.CreateBattle)             不变
    ├─ registerBattleSnapshot / setBattleType / markPlayersAsync 不变
    └─ sendBattleSeatPosInfo(msg 9) 逐玩家                      不变
SS  BattleMessageService（java_last-war/scene-server/.../service/BattleMessageService.java）
    ├─ :126-134 updateUserNetInfo(gsid, gcnid)   netinfo 登记
    ├─ :155     addPlayerToBattle
    ├─ :168     startBattle
    ├─ :169-171 循环 sendBattleBaseInfo → :220-267 构造 msg 8（:239 newBuilder）
    └─ :173     sendCreateBattleResponse
GC  首次 AskEnterBattle 即晚于 netinfo 登记，无需重试
```

## 技术细节

### 254ms 竞态的因果边界

- 拒收点是 `ReportGCMsgHandler.handleAskEnterBattle`（`:168-183`）：
  `resolveGuidByNetInfo(gsid, nsid)` 返回 null 时回 `AskRet(2)` 并 return，
  消息不进 battle。C++ 分发层同样要求先由 `(piGSInfo, n32GCNSID)` 解析出用户。
- 拒收原因**不是** GS 转发错实例：`18:59:11.207` 的 `[BATTLE_FLOW] Gate->Scene forwarded`
  证明首次 `AskEnterBattle` 已正确到 SS；`18:59:11.464` 第二次成功也证明路由本身可用。
  唯一缺口是 SS 侧 netinfo 尚未登记。
- 客户端不重试就不会进战：Unity `:3456-3459` 只在收到 msg 8 时发一次 `AskEnterBattle`，
  重试逻辑在客户端侧，服务端 SHALL NOT 依赖它作为时序保证。

### CS `Start()` 下发逐项（本轮实测行号）

- `:125-129` 声明 `GSToGC.BattleSeatPosInfo` / `CSToSS.CreateBattle` 并填
  `battleid / mapid / battletype`。
- `:131-157` 非房间类型逐真人（`:133-144`）与逐 AI（`:145-156`）填
  `pos / ifmaster=false / ifready=true / guid / nickname / headid / gold`（AI `gold=0`）。
- `:158-207` 逐真人 `gAllUserInSS` 登记 + `ChangeState(eBattleState_Async)`（`:165`）+
  `ChangeBattleID`（`:166`）+ `SynUser_IsOnSS()`；`:168-169` 非房间 `PostMsgToGC` msg 9；
  `:170-181` 填 `CSToSS.CreateBattle_CreateBattleUserInfo`，含
  `mutable_usernetinfo()->set_n32gsid / set_n32gcnsid`（`:180-181`）。
- `:208-220` 逐 AI `add_userinfo()`（`ifairobot=true`）+ `add_airobotlist()`。
- `:221-222` `PostMsgToSS(GetSSInfoBySSID(m_n32SSID), ...)`。
- 全程**没有** `GSToGC.BattleBaseInfo` 的声明或 `PostMsgToGC`。

### SS 侧 msg 8 构造与 GS 绑定

- `SSBattleMgr_CSMsg.cpp:268-271` 组包只填 `battleid / mapid / ifreconnect=false`；
  `:272-276` 逐 `userVec` 下发，`PostMsgToGCLIULU((*iter)->GetUserNetInfo(), ...)`。
  与 Java `BattleMessageService.java:239-257` 的 `setMsgid(...)` / `setOthermsgid(8)` /
  `SSToGS.OrderPostToGC` 线格式对应；本轮不改 SS 组包内容。
- C++ GS 的 `:27-30` 只在 `n32MsgID == eMsgToGCFromGS_NotifyBattleBaseInfo` 时登记映射，
  即"客户端→哪个 SS"的绑定点是 msg 8 本身，不是建战请求或 `CreateBattleResponse`。
- 另有 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:679-691`
  的 `CSSBattle::OnUserOnline` 下发 `BattleBaseInfo(ifreconnect=true)`（`:683-690`），
  同样属 SS 侧、且同样由 GS 的 msg 8 分支登记路由；C++ 侧 msg 8 的两个构造点都不在 CS。

### 修复落点与不变项

| 项 | 本轮处置 | 当前源码定位（实测） |
|---|---|---|
| `MatchmakingService.createBattle` 的 msg 8 调用 + 私有 `sendBattleBaseInfo` | 删除 | `MatchmakingService.java:368-383` 现只下发 msg 9，`:373-375` 注释写明 msg 8 只由 SS 下发 |
| `GuideBattleCreationService.create` 的 msg 8 调用 + 私有方法 | 删除、订正类 Javadoc | `GuideBattleCreationService.java:95-103`（Javadoc）、`:195-202`（只发 msg 9） |
| `ReportGCMsgHandler` 兜底分支 | INFO → WARN、注释改防御性语义 | `ReportGCMsgHandler.java:176-181`，`AskRet(2)` 不变 |
| `BattleSeatPosInfo`(9) 逐玩家下发 | 不变 | `MatchmakingService.java:381` / `:437`；`GuideBattleCreationService.java:200` / `:337` |
| `CSToSS.CreateBattle` 组包 / 实例选择 / 快照与状态推进 | 不变 | `MatchmakingService.java:356` / `:361-366` / `:466`；`GuideBattleCreationService.java:177` / `:188-193` / `:232` |
| `BattleMessageService` 的 msg 8 构造与下发时机 | 不变（本就正确） | `BattleMessageService.java:126-134` / `:155` / `:168-173` / `:220-267` |

### 定向测试与真红

- 新增
  `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingServiceBattleBaseInfoSourceTest.java`：
  沿用 `MockedStatic<NetUtils>` 手法（`:109-156`），反射调 `createBattle` 后捕获全部
  `NetUtils.sendMsg(channel, 24581, CSToGS.OrderPostToGC)`，断言
  `othermsgid != eMsgToGCFromGS_NotifyBattleBaseInfo_VALUE`(8)、
  `== eMsgToGCFromGS_NotifyBattleSeatPosInfo_VALUE`(9) 且 `othermsg` 可解析为
  `GSToGC.BattleSeatPosInfo`（含真人 + 5 AI 共 6 个 `posinfo`、定向 `gcnid=1023`），
  且 msg 9 恰好一次。
- `central-server/src/test/java/.../service/GuideBattleCreationServiceTest.java` 的 S5
  （`:219-270`）改为 `times(1)` 且断言 CS 不下发 msg 8、仍下发一份 msg 9；
  `CreateBattle` 组包、`battletype=Guide1`、`SUserNetInfo`、状态推进断言全部保留。
- 真红验证：在 `createBattle` 临时恢复 CS 提前下发 msg 8 后，新测试报
  `expected: <true> but was: <false>`，证明断言确实锁住了本轮语义，而非恒真。
- change `tasks.md` 登记 2.1 定向测试集全绿、2.2 `check_all.py` 12 步全绿与
  `openspec validate --changes --specs` 通过；本文不代勾 2.3 / 2.4。

## 为什么这样设计（设计原因）

- **"可以进战"必须由建战成功方发出**：C++ 把 msg 8 放在 SS 建战装配之后、
  且 GS 在同一条消息上登记 `m_User2SSInfoMap`，从而把"通知客户端"、"路由就绪"、
  "netinfo 已登记"三个条件绑成一个不变量。CS 提前发等于只满足第一个条件。
- **A5 消息 ID 唯一归属**：msg 8 的构造点收敛到 `BattleMessageService.sendBattleBaseInfo`
  一处，避免"两个认领者"导致客户端进战通知与服务端状态脱节；msg 9 仍由 CS 发，
  因其语义是"座位表 / 建 LocalAccount"，与战斗是否创建成功无关。
- **A6 完整复刻、删除 Java 自造下行**：以 `cpp_lastwar/CentralServer` 全库零命中与
  `CCSBattle::Start()` 逐行行为为据，删掉移植时自造的两条下行，不照抄无调用点的死代码，
  也不改协议、不改线程模型、不改 `BattleSession`、不改 DI 图。
- **A4 / D3 gate 路由不改**：Java `SceneMessageForwarder`（`:107-110`）按
  `ConnectionServerType.SCENE_SERVER` 转发是 Nacos-only、按服务类型连接的既有架构；
  日志实证首次 `AskEnterBattle` 已正确转发到 SS，故路由不是本竞态成因。
  补 `m_User2SSInfoMap` 等价物属多实例路由治理，另开 change，且 SHALL NOT 为本 change
  加静态 / 本地兜底。
- **D2 注释与日志级别是必要配套**：删掉根因后，"竞态正常、让客户端重试"的旧描述会误导
  后来人，按 `.codebuddy/rules/Java代码格式规范.md` 规则 29（改代码必须同步改注释）
  把 `ReportGCMsgHandler` 恢复为 WARN 防御性兜底；`AskRet(2)` 保留，对齐 C++ 分发层
  "未解析出用户则消息不入 battle"的语义。

## 优点 / 局限 / 坑点

- 优点：竞态从服务端时序上消除，不再依赖客户端 254ms 重试；CS 两个建战入口
  （匹配战 / 引导战）口径一致；msg 8 唯一构造点可用全库 grep 复核；
  不变项（组包 / 选实例 / 快照 / 状态推进）逐条有测试与源码锁保护。
- 局限 / 坑点：
  - 只删一处不够：匹配战与引导战两处 CS 下行都要删，否则 A5"唯一归属"不成立、
    引导战仍会重现竞态。
  - SHALL NOT 把 msg 9 一并删掉：Unity 客户端靠 `BattleSeatPosInfo` 建
    `PlayerManager.LocalAccount`，缺失会在选英雄时空引用。
  - SHALL NOT 把 `AskRet(2)` 当成竞态成因去改：它是 netinfo 未登记的防御性结果，
    C++ 分发层同样要求先解析出用户。
  - SHALL NOT 因"Java 没有 `m_User2SSInfoMap`"就给服务发现加静态 / 本地兜底；
    多实例路由治理是独立 change。
  - C++ SS 侧 msg 8 有两个构造点（建战邀请 `ifreconnect=false` 与重连邀请
    `ifreconnect=true`），SHALL NOT 写成"C++ 全库只有一处 msg 8"；准确口径是
    "CS 侧零命中、SS 侧两处、Java 生产侧一处"。
  - 结构变更（删除 `sendBattleBaseInfo` 私有方法属 A10 P1）按停服更新发布，
    SHALL NOT 走 JVM 热更 patch（change `design.md` §18 已核对）。
  - 同名类泛滥：本主题涉及 `MessageHandler` / `MessageDeserializer` /
    `SimpleMessageHandler` / `SerializerFactory` 各有 2~3 份，导包前 SHALL 先确认全限定名。

## Java 迁移提示

- 改动文件清单（本轮，供复查）：
  - `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java`
    （删 `sendBattleBaseInfo` 调用 + 私有方法，只留 `sendBattleSeatPosInfo`，订正段落注释）
  - `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/GuideBattleCreationService.java`
    （同项删除、订正类 Javadoc 与段落注释）
  - `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingServiceBattleBaseInfoSourceTest.java`
    （新增，真红回归）
  - `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/service/GuideBattleCreationServiceTest.java`
    （S5 断言改为「`times(1)` 且 CS 不下发 msg 8」）
  - `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/ReportGCMsgHandler.java`
    （竞态兜底 INFO → WARN，注释改防御性语义；属 `ss` token 的配套改动，本文只登记不回写 `ss` 知识库）
- 复用边界：SHALL NOT 改 `BattleMessageService` 的组包与 `SSToGS.OrderPostToGC` 线格式，
  SHALL NOT 改客户端 / C++ 只读源，SHALL NOT 改协议 / gate 路由。
- 验证证据（可复查）：`tasks.md` 2.1 / 2.2 已勾选（定向测试集全绿、
  `check_all.py` 12 步全绿、openspec validate 通过）；真红断言见上节。
  真机复测（用户重启 Java 服务后再测一局）不在本轮证据内。
- 归档与提交：openspec 归档（delta spec 同步 + `mv` 到 archive）与本地 commit 由主 agent
  单点执行；本文 SHALL NOT 代勾 tasks 2.4、SHALL NOT 写成「已归档 / 全链路已验证」，
  也 SHALL NOT 执行 `git push`。

## 【待确认】

以下 3 条**对抗验证未通过 / 未实证**，SHALL NOT 写成确定结论或「已闭环」：

1. **真机复测未跑**：需用户重启 Java 服务再测一局，确认客户端首次 `AskEnterBattle`
   一次成功、运行日志中 `[BATTLE_FLOW] EnterBattle ignored` 不再出现、
   不再有 254ms 重试。现有证据是删码前后对比 + 定向测试 + 真红 + 修复前日志时序，
   AI 无法代跑真机，`tasks.md` 2.3 / 2.4 仍为未勾选。
2. **多实例路由行为待确认**：C++ GS 的 `m_User2SSInfoMap`（客户端→SS 路由登记）在 Java
   侧无等价物，`SceneMessageForwarder` 按 `ConnectionServerType.SCENE_SERVER` 转发；
   `18:59:11.207` / `.464` 的日志只实证**单实例**下首次 `AskEnterBattle` 已被正确转发
   （只是 netinfo 未登记）、第二次成功，故该映射缺失**不属本轮竞态成因**。
   但多 SS 实例下是否需要等价映射、会不会误投，尚未实证；按 change `design.md` D3
   属多实例路由治理，另开 change，不写入本轮结论。
3. **归档与复核仍进行**：change 保持 ACTIVE 未归档，主 spec 同步、`mv` 到 archive 与
   本地 commit 由主 agent 单点执行；本轮文档收尾不代做归档、不代勾 tasks 2.4。

## 越界发现（本轮仅报告，未动手改）

1. **SS 侧回包顺序与 C++ 有细微差异（属 `ss` token）**：C++
   `SSBattleMgr_CSMsg.cpp:263-266` 先 `CreateBattleResponse` 再 `:268-276` msg 8；
   Java `BattleMessageService.java:169-173` 先循环 `sendBattleBaseInfo` 再
   `sendCreateBattleResponse`。两者都满足"netinfo 登记 + `startBattle` 在 msg 8 之前"
   这一关键不变量，故不影响本轮竞态结论；是否需逐字对齐回包先后属 `ss` 知识库后续轮次。
2. **C++ 重连邀请的第二处 msg 8（属 `ss` token）**：
   `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:679-691`
   `CSSBattle::OnUserOnline` 下发 `BattleBaseInfo(ifreconnect=true)`；场景服既有文档
   （`servers/scene/details/01.1.1-...`、`08-Java迁移代码对照表.md`）已登记「Java 缺显式
   reconnect invite 层」这一已知差异，本轮未改、不扩大结论。
3. **GS 转发差异（属 `gs` token）**：`GSKernel_MainThread_SSMsgHandler.cpp:19-32` /
   `GSKernel_MainThread_GCMsgHandler.cpp:118-129` 的 `m_User2SSInfoMap` 与 Java
   `SceneMessageForwarder.java:107-110` 的按服务类型转发不构成一致实现，见【待确认】2，
   不在 `cs` 知识库回写。
4. **既有文档的历史文字已被本轮推翻（本 token 内）**：
   `details/03-引导战-CS建战入口与发号归属.md` 的 `:114` 与
   `### CCSBattle::Start() 下发形态` 节 `:204` 写过
   「经 `CSToGS.OrderPostToGC` 下发 `GSToGC.BattleBaseInfo` 与 `BattleSeatPosInfo`」。
   按「只增不改、不覆盖」原则原文保留，仅在该文末尾追加「后续修正」小节交叉引用本文。
5. **Unity 客户端只读侧**：`unity_lastwar/` 下 `.cs` 为 UTF-16，
   本轮用 Python 按 `utf-16` 解码只读核对 `:3439-3461`，SHALL NOT 写入；
   bash `grep` 对该编码会漏命中。

## 源码定位

C++（只读，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）：

- `CentralServer/CSBattleMgr/CSBattle.cpp:123-224`（`CCSBattle::Start()`；`:169` msg 9、`:221-222` `PostMsgToSS`）、`:275-286`（`OnCreate()`）
- `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:54-68`（`OnMsgFromSS_CreateBattleResponse`）
- `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:262-280`（`:263-266` 回 CS、`:268-276` 下发 msg 8）
- `SceneServer/SSBattleMgr/SSBattle.cpp:679-691`（`OnUserOnline` 重连邀请）
- `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:12-45`（`:19-32` `OrderPostToGC`、`:27-30` `m_User2SSInfoMap`）
- `GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:118-129`（按映射 `TransToSS`）

Unity（只读；UTF-16，`C:/lastWar/Server_2015021/unity_lastwar/`）：

- `Assets/Scripts/GameLogic/CGLCtrl_GameLogic_MsgHandler.cs:3439-3461`
  （`OnNetMsg_NotifyBattleBaseInfo`，`:3456-3459` 非重连即 `EmsgToss_AskEnterBattle`）

Java（路径以 `java_last-war/` 为根，本轮实测行号）：

- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingService.java:329-385`（`createBattle`，签名 `:329`）、`:437`（`sendBattleSeatPosInfo`）、`:466`（`sendCreateBattleToScene`）
- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/GuideBattleCreationService.java:111`（`create`）、`:177`、`:195-202`、`:232`、`:337`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/service/BattleMessageService.java:126-134`、`:155`、`:168-173`、`:220-267`（`:239` 唯一 `newBuilder()`）
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/ReportGCMsgHandler.java:168-183`
- `gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/handler/SceneMessageForwarder.java:107-117`
- `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/service/MatchmakingServiceBattleBaseInfoSourceTest.java:109-156`
- `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/service/GuideBattleCreationServiceTest.java:219-270`

OpenSpec / 文档：

- `openspec/changes/align-battle-base-info-source/`（`proposal.md` / `design.md` / `tasks.md` / `specs/battle-base-info-source/spec.md`）
- `openspec/changes/fix-battle-client-downlink-errors/`（上一轮仅做噪音处理，归档文字按冻结原则不动）
- 交叉引用：`docs/cppToJava/servers/central/details/03-引导战-CS建战入口与发号归属.md`（末尾「后续修正」小节）、`docs/cppToJava/servers/central/details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`（末尾「后续结论」小节）、`docs/cppToJava/servers/scene/details/02.1.1-Battle主循环-CreateBattle到CSSBattle初始化主链.md`（SS 侧装配与 msg 8 构造，属 `ss`）
