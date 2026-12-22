# Design：新号新手教学战斗场景流程缺口评估

## Context

见 `proposal.md`「Why」。补充本设计所需的现状约束：

- 这是 C++ VS2010 老服 → Java 25 的移植工程；`C:/lastWar/Server_2015021/cpp_lastwar/` 与
  `C:/lastWar/Server_2015021/unity_lastwar/` 只读（A9），引用一律绝对路径 + 实测行号。
- 引导战已有 capability：`openspec/specs/cs-guide-battle-creation-entry/`（4 requirements，S6 明确
  把 16434 / 8231 / `GuideAward` 与 Unity 真机全流程留【待确认】）、
  `openspec/specs/guide-specialization-carrier/`（3 requirements）、
  `openspec/specs/guide-specialization-carrier/` 同族的 SS 特化实现。
- 归档评估 change `openspec/changes/archive/2026-11-28-audit-guide-battle-cs-entry-id-ownership/`
  是本 change 的先例：`skip_specs: true`，产出「C++ 考古 + Java 实证 + 后续实施清单」，不改代码；
  其 2.6（零消费项）与 3.1（真机）至今保留【待确认】，正是本 change 要接着盘清的对象。
- 用户裁定：**本轮只做只读考古 + 缺口登记**；后续实施方向为**按 C++ 完整复刻**（不采用
  「继续挂起零消费协议」），但仍须按 A6 排除 C++ 侧本身零调用点的死代码。

## Goals / Non-Goals

**Goals:**

1. 给出 C++「新号创角 → 登录下发引导进度 → 8240 建战 → 战斗内步骤事件 → 结算奖励 → 回大厅
   → 顶号保护」全流程的**可追溯事实**（绝对路径 + 行号 + 消息 ID），区分生产调用点与死代码。
2. 给出 Java 侧**已实现 / 零消费 / 形态偏差**三类实证，并把每个缺口映射到真实落点
   （模块、现有类、线程作用域、层次契约）。
3. 产出后续**分段实施 change 的拆分口径与硬约束**，使每段可独立实施、独立回归、独立本地 commit。
4. 按 `.codebuddy/rules/移植文档沉淀规则.md` 把结论按 token 回写知识库。

**Non-Goals:**

- SHALL NOT 补任何 Java 生产代码、SHALL NOT 改 `.proto` 字段与 msgId、SHALL NOT 动既有
  `GuideBattleCreationService` / `GuideBattleCommand` / `ReportGCMsgHandler` 的既有行为。
- SHALL NOT 生成 delta spec（`skip_specs: true`），SHALL NOT 代勾既有 spec 的【待确认】。
- SHALL NOT 跑 Unity 真机联调（AI 无法代跑），SHALL NOT 写成「全链路已验证」。
- SHALL NOT 在本 change 里顺手重构 `UserStatusService.handleUserLogin` 的既有自造登录形态；
  只在结论里登记偏差，由后续实施 change 处置。

## Decisions

### D1 评估口径：以 C++ 生产调用点为唯一判据，不照抄零消费协议

- **决定**：用户裁定「按 C++ 完整复刻」，但复刻的边界是 **C++ 有生产调用点的链路**。
  对每一条协议先做「全库第一方调用点」实证，再分三类：
  (a) CS 与 SS 双向均有调用点 → SHALL 完整复刻；
  (b) 只有单侧消费、另一侧无发送点 → 消费侧 SHALL 复刻，发送侧留【待确认】；
  (c) 只有 proto 生成类 / 空 handler / 定义了但零调用的函数 → **SHALL NOT 照抄**（A6 无死代码）。
- **理由**：`openspec/architecture-principles.md` A6 与 `.codebuddy/rules/禁止手写进程级单例.md`
  之外的移植惯例要求「移植前先查 C++ 调用点」；`port-cs-guide-battle-creation-entry` 的 design
  已用同样方法否决过「新建 `@MessageHandler(8240)`」字面方案（会成永不触发的死代码）。
- **备选（否决）**：把所有 proto 里出现的引导消息一律补齐。会让 16434 这类 C++ 侧零发送点的
  协议产生永不触发的 handler，违反 A5 / A6。

### D2 结论落点：按 server token 分别沉淀，不堆到 `ss`

- **决定**：CS 侧创角 / 引导进度 / 结算 / 登录保护结论落
  `docs/cppToJava/servers/central/`（token=`cs`）；SS 侧教学战斗特化 / 结束链落
  `docs/cppToJava/servers/scene/`（单一导航入口 `00-索引.md`）；转发链落
  `docs/cppToJava/servers/gate/`；proto 冻结口径落 `docs/cppToJava/servers/common/`。
- **理由**：`.codebuddy/rules/移植文档沉淀规则.md` 第 0 节 token→目录映射与规则 1；
  `docs/cppToJava/servers/central/00-索引.md` 已有「03 - 引导战建战入口与发号归属」章节，
  新结论按「只增不覆盖」追加新 detail 并登记索引。
- **备选（否决）**：全部写进 `servers/scene/details/`，会重演规则 Why 第 2 条的历史问题。

### D3 后续实施按「流程段」拆 change，每段独立闭环

- **决定**：见 §实施拆分建议 的 F1~F5；每段一个活动 change、独立定向回归、独立本地 commit，
  change 保持活动直到该段 tasks 全绿再归档（沿用项目分批节奏与 `feedback_batch_refactor_pacing`）。
- **理由**：全流程跨 `central-server` / `scene-server` / `gate-server` / `common` 四模块与
  进程级 / 战斗内两作用域，单 change 评审面过大；且 `cs-guide-battle-creation-entry` 已验证
  「一个入口一个 change」的粒度可行。
- **备选（否决）**：一个巨型 change 覆盖全流程。会把协议冻结 A8、线程归属、四层契约三类
  门禁同时拉进一次评审，回归失败时难定位。

### D4 线程与装配口径沿用既有形态，不自造第二套

- **决定**：后续新增的 CS 侧业务状态一律**进程级作用域、全局 actor owner 线程**，跨线程只经
  `commandSink` 投递具名 `Runnable` 命令（照 `GuideBattleCommand` / `FinishBattleCommand` 形态）；
  SS 侧战斗内状态一律 `@BattleScope` 图构造、battle actor owner 线程。进程级业务单例由
  手写启动壳显式 `configure(...)` 注入，SHALL NOT `getInstance()` / 容器反查 / Spring 注解。
- **理由**：`.codebuddy/rules/线程归属与零额外加锁规则.md`（step 3 门禁）、
  `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1/4.2/5、
  `openspec/architecture-principles.md` A1 / A2 / A3。
- **备选（否决）**：为引导进度单独起一个虚拟线程或用并发容器兜底，会把单 owner 线程模型
  改回加锁形态，违反 A1 与 zero-extra-lock 门禁。

### D5 协议冻结，新增消费只走既有路由注册形态

- **决定**：`.proto` 零改动；GC 消息经 GS `ReportGCMsg`(8195) 包装 → CS
  `ReportGCMsgHandler.othermsgid` 分发（照 8240 形态），SS 消息经既有
  `@MessageHandler` / `BattleMessageRouter` 表；按 `(namespace, msgId)` 判唯一归属（A5）。
- **理由**：A8 线格式冻结、A5 路由唯一归属；`cs-guide-battle-creation-entry` S1 / S6 语义锁。
- **备选（否决）**：为 8242 / 8231 各建独立 CS 端口 handler，会产生与 8195 外层 msgId 冲突的
  第二个认领者。

---

## C++ 全流程考古（只读，绝对路径 + 实测行号）

以下路径前缀均为 `C:/lastWar/Server_2015021/cpp_lastwar/`。

### A. 新号创角与引导进度落库

| 事实 | 位置 |
|---|---|
| `UserAskLogin`：老玩家走 `m_AllUserName2GUIDMap` → Redis/DB 加载；新玩家 `CombineGUID()`、`new CCSUser`、`LoadDBData`、`AddUser`、`OnOnline(netinfo, pLogin, true, true)`、`InsertNewUserToMysql` | `CentralServer/CSBattleMgr/CSUserMgr_AskHandler.cpp:17-138`（新号分支 `:92-126`） |
| 新号建号 SQL：`INSERT account_user` / `INSERT gameuser` / `INSERT gameuser_runne` / **`INSERT gameuser_guide(obj_id)`** | `CentralServer/CSBattleMgr/CSUserMgr.cpp:660-703`（`:696` 为 guide 行） |
| `SUserGuideSteps`：`szCSContinueGuide` 逗号分隔已完成 taskId、`"ok"` 表示引导结束；`ifGuideEnd()` / `CheckGuideTaskId()` / `UpdateGuideInfo(taskId, b)`（`b=true` 追加 `,ok`）/ `GetCurtGuideInfo()` 生成 `update gameuser_guide set obj_cs_guide_com_steps=... where obj_id=...`（`bIsChange` 门控） | `CentralServer/CSBattleMgr/CSUserDBDataStruct.h:333-399` |
| 落库调用点：`GetCurtGuideInfo(mystream, objIdx)` | `CentralServer/CSBattleMgr/CSUserDbDataMgr.cpp:172` |
| 老玩家加载：`guidestr` → `mGuideSteps.szCSContinueGuide`；Redis `HMGET ... guideStr ...` → 同字段 | `CentralServer/CSBattleMgr/CSUserMgr_SynUserAskDBCallBack.cpp:189`、`CSUserMgr_RedisSynCallback.cpp:69/205/226`；`CSUser.cpp:2260-2268` 为保存格式 |

### B. 登录时下发引导进度

| 事实 | 位置 |
|---|---|
| `OnOnline` 同步一长串用户数据后调用 `PosUserCSCurtGuideSteps()` | `CentralServer/CSBattleMgr/CSUser.cpp:1439` |
| `PosUserCSCurtGuideSteps()`：开发开关 `bSkipGuide` 直接下发 `allcomp=true` 且不落库；否则 `guideStr` 含 `"ok"` → `allcomp=true`，否则按 `GUIDE_SIGN=","` split 逐项 `add_taskid(atoi(...))`，`GSToGC.GuideCSStepInfo`(300) 下发 | `CentralServer/CSBattleMgr/CSUserGuideFunc.cpp:13-48` |
| `bSkipGuide` 来源：`SDevUnlockCfg` + `CSUserCfgMgr.cpp` 开关表 / XML | `CentralServer/CSBattleMgr/CSCfgMgr.h:33/42`、`CSUserCfgMgr.cpp:365/427/439` |
| `GuideCSStepInfo` 字段：`allcomp:2`、`repeated uint32 taskid:3`，msgid 默认 `eMsgToGCFromGS_GuideResp=300` | `ThirdFunc/ProtoFile/GSToGC.proto:165`（msgId）、`:266-271`（message 体） |

### C. CS 界面引导步骤完成（8242）

| 事实 | 位置 |
|---|---|
| 消息注册 `eMsgToGSToCSFromGC_CompCSGuideStepId` → `OnMsgFromGC_AskCompCSGuideStep` | `CentralServer/CSBattleMgr/CSUserMgr.cpp:268-270` |
| handler：`ParseProtoMsg<GCToCS.GuideCSStepComp>` → `mGuideSteps.UpdateGuideInfo(pMsg->guidepart(), pMsg->bcomp())`；返回 `true`（已存在 / 引导已结束）回 `PostMsgToGC_AskRetMsg(8240, eEc_ExistGuideTaskId)` 并 return 该码 | `CentralServer/CSBattleMgr/CSUserMgr_GCGuideMsg.cpp:40-58` |
| `GuideCSStepComp{msgnum:1=8242, guidepart:2, bcomp:3}` | `ThirdFunc/ProtoFile/GCToCS.proto:39`（8242）、`:383-391`（message 体） |

### D. 引导战建战（已由既有 change 完整复刻，仅登记为流程环节）

`OnMsgFromGC_AskGuideBattle`（`CSUserMgr_GCGuideMsg.cpp:19-38`）→ `AskCreateGuideBattle`
（同文件 `:60-134`，校验链 5 项、First→`CCSGuideBattle`/Guide1 单人、Second→`CCSBattle`/Guide2
按 `PlayerModel` 补 AI、`GenerateBattleID()`、`Start()`）→ `CCSBattle::Start()`
（`CSBattle.cpp:123-224` 下发 `CSToSS.CreateBattle` + `BattleSeatPosInfo`）。
Java 对应 `GuideBattleCreationService.create(...)`，spec `cs-guide-battle-creation-entry` 已锁定 S1–S6。

### E. SS 侧教学战斗场景（已部分复刻，登记差异）

| 事实 | 位置 |
|---|---|
| `CSSGuideBattle` 构造强制 `SetBattleState(eSSBS_Loading, FALSE)` —— 跳过选英雄 / 选符文 | `SceneServer/SSBattleMgr/SSGuideBattle.cpp:31-42`；`docs/cppToJava/servers/scene/details/02.1.1-...md:44/149` |
| `OnMsgFromGC_AskSSGuideStepComp`(16540)：取 `pcHero`、`dynamic_cast<CSSGuideBattle*>`、校验 `eBattleType_Guide1`、`CheckBornSolderOrHero(pHero, pMsg)`、非 AI 记 `eLog_BattleGuideCompStep` | `SceneServer/SSBattleMgr/SSBattleMgr_GCGuideMsg.cpp:18-72` |
| `CheckBornSolderOrHero` 按 `dtype` 五分支：`NextStep`→`CheckStopBornSolder`、`CompTask`→`AddCompGuide`（含 `CheckAndSetAltarBeHurt`）、`BuyGoods`→空、`BornSolder`→`GetGuideSolderCfg` + `AddGuideNpc`、`BornHero`→`GetGuideHeroCfg` + `AddGuideHero` + `ifRage` 曝气 1000 / 无敌标记 | `SceneServer/SSBattleMgr/SSGuideBattle.cpp:171-239`、`AddGuideHero:241-285`、`AddGuideNpc:360-373`、`CheckAndSetAltarBeHurt:149-169`、`CheckStopBornSolder:424-435` |
| `OnBornNPCFunc(tTickSpan)` 逐个 `m_CurtBornSolder` 按 `nextBornTime` / `bornSpaceTimeCfg` / `bornAheadTimeCfg` 刷兵并设寻路 | `SSGuideBattle.cpp:375-421` |
| `CheckObjCanBeHurt` 受击约束、`SetCaseDeadReasonInfo` 下发 `GSToGC.GuideKillsInfo`(301)、`DelHeroNoHurtStateAtDead`、`CheckPlayTimeout` 全离线即 `Finish(eBattleEnd_Guide, 0)` | `SSGuideBattle.cpp:70-124/287-329/495-506/508-530` |
| `OnBattleFinish()` → `Finish(eBattleEnd_Guide, 1)` | `SSGuideBattle.cpp:437-440` |

### F. 结算与奖励（流程终点）

| 事实 | 位置 |
|---|---|
| `CCSBattle::OnFinish` 先回 `CSToSS.FinishBattleResponse`，再 `CaculateResult(pFinishMsg)`，随后清用户战斗态、`ReCreateRoom/Match` | `CentralServer/CSBattleMgr/CSBattle.cpp:289-316`（`:296` 为虚调用） |
| `CCSGuideBattle::CaculateResult`（**注释：战斗结束给予奖励，不需要结算界面，直接跳购买英雄商城**）：逐真人取 `GetGuideAwardInfo(mapId, award)`；`CheckGuideTaskId(award.taskId)` 已存在则跳过；`gold` / `diamond` / `exp` / `heroid` / `runeid` 分别 `ChangeUserDbData` + `SynCurGold/SynCurDiamond`、`CheckUpgrade` + `SynUserLvInfo`、`AddHero(..., true)` / `AddRunes(..., true)`，并填 `GSToGC.GuideAward.awardlist`；`taskId>0` → `UpdateGuideInfo(taskId, false)` + `PosUserCSCurtGuideSteps()`；`DBPoster_UpdateUser(pUser)`；`bFlag` 才下发 `GuideAward` | `CentralServer/CSBattleMgr/CSGuideBattle.cpp:34-115` |
| 奖励配置：`CS_Award.xml`（`Award/info`，属性 `mapid`，子元素 `id/cp/rmb/hero/Rune/skin/exp`）→ `m_GuideEndAward[mapId]`；`GetGuideAwardInfo` 按 mapId 查表 | `CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:824-865/873-880`、`CSCfgMgr.h:187/262`；结构 `CommonCPlus/Include/FBAll_Const.h:3408/3578` |
| `GuideAward{msgid=302, repeated awardtype{dt,idxn}}`，`dtype: type_gold=1 / type_diamond=2 / type_goodsid=3`；`GuideKillsInfo{msgid=301,guid,npctype}` | `ThirdFunc/ProtoFile/GSToGC.proto:165-167`（msgId）、`:273-288`（`GuideAward`）、`:290-295`（`GuideKillsInfo`） |

### G. 结束 / 回大厅链路

| 事实 | 位置 |
|---|---|
| 客户端「结束回大厅」实际走 `GCToSS.AskQuickBattleEnd` → `Finish(eBattleEnd_Guide_AskGoHall, pHero->GetCampID())`（**不是** `GuideJumpToHall`） | `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp:375-391` |
| `OnMsgFromSS_AskUserGoHall`：按 guid 取用户，依次下发 `GSToGC.BattleStateChange{state=finish}` 与 `{state=waiting}`，`ResetPingTimer()` | `CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:65-91` |
| `UpGuideBattleStep`(8231) → `OnMsgFromSS_AskUpdateBattleTaskSetps`：按 guid 取用户，`DBPoster_UpdateUser(pcUser)` | `CSUserMgr.cpp:315-316`（注册）、`CSUserMgr_SSMsg.cpp:93-111` |
| `AskUpdateGuideStep`(8225) → `OnMsgFromSS_AskUpdateGuideStep` **空实现，仅 return eNormal** | `CSUserMgr.cpp:311-312`（注册）、`CSUserMgr_GCGuideMsg.cpp:136-140` |
| `CompSSGuideBattle()` → `ChangeUserDbData(eUserDBType_ClearSSGuideSteps, "")`，**全库零调用点** | `CSUser.h:245-248`、`CSUserDBDataStruct.h:38-39` |
| `NotifySSGuideBattleEnd`(16434) 在 C++ 第一方源码**零发送 / 零消费**（仅 proto 生成类 `ThirdFunc/MsgLists/CSToSS.pb.h`） | `ThirdFunc/ProtoFile/CSToSS.proto:49/76-79` |
| `GuideJumpToHall`(16407) 在 C++ 第一方源码**零命中** | `ThirdFunc/ProtoFile/GCToSS.proto:28`（msgId）、`:238-240`（message 体） |

### H. 新号登录保护

`UserAskLogin` 老玩家且已在内存时先 `CheckIfInGuideBattle(pUser)`：
`GetBattleID()>0 && GetBattleType()==eBattleType_Guide1` 为真则
`return eEC_GuideUserForbit`（日志 `newbie guide player is not allowed to be kicked by another login`），
`OnOnline` 不执行。位置 `CSUserMgr_AskHandler.cpp:41-46` 与 `:204-210`。

---

## Java 侧实证（关键，决定后续实施形态）

### 已实现（SHALL NOT 重复补）

| 项 | 落点 |
|---|---|
| GC 8240 → GS `ReportGCMsg`(8195) → CS `othermsgid` 分发 + GS 反序列化器 + 转发白名单 | `gate-server/.../handler/CentralMessageForwarder.java:39`、`config/GateServerDeserializerConfig.java:246`、`central-server/.../handler/ReportGCMsgHandler.java:42/117-118` |
| 建战服务（校验链、Guide1/Guide2、AI 补位、`CreateBattle` 下发、SS 计数、`BattleSeatPosInfo`） | `central-server/.../service/GuideBattleCreationService.java:111`（387 行）、`service/CentralMatchConsts.java:7`、`handler/GuideBattleCommand.java:14` |
| 全局 actor 单线程发号、语义锁测试与 doc-syncer 回写 | spec `cs-guide-battle-creation-entry` S1–S6；归档 change `2026-11-28-port-cs-guide-battle-creation-entry` |
| SS 引导战特化：跳过选英雄、`GuideBattleSession`、`GuideSpecializedLifecycle`、`BattleGuideAccessImpl` 装配期标志 | `scene-server/.../battle/manager/GuideBattleSession.java`、`manager/GuideSpecializedLifecycle.java`、`di/BattleSessionModule.java`、`battle/world/BattleGuideAccessImpl.java`；spec `guide-specialization-carrier` |
| 16540 步骤事件差异化 handler 表与规则：`ebornhero` / `ebornsolder` / `nextstep` / `ecomptask` → 无敌、按 step 出兵、停出兵、`GuideHurtBuildCfg` 建筑可受击 | `battle/processor/handler/GuideStepCompGuideMessageHandler.java:20`、`battle/processor/handler/AskGuideStepCompMessageHandler.java:13`、`battle/system/BattleGuideEventService.java:39`、`system/GuideBattleEventRule.java:23`、`di/GuideBattleMessageRoutingModule.java`、`di/GuideGcMessages.java` |
| 出兵/野怪/受击约束的既有承载者 | `battle/system/BattleSpawnSystem.java`、`system/BattleHurtRuleService.java`、`system/BuildingHurtConstraint.java`、`config/GuideHurtBuildCfg.java` |
| CS 结算主链（泛型，非引导专属） | `central-server/.../handler/FinishBattleHandler.java:23`、`handler/FinishBattleCommand.java`、`battle/BattleSettlementService.java:45`（283 行）、`battle/BattleManager.java` |
| 引导战下发协议冻结 | spec `cs-guide-battle-creation-entry` S6：四个 `.proto` 零改动，生产源码 SHALL NOT 出现 16434 / 8231 / `GuideAward` 的发送调用 |

### 零消费 / 形态偏差（缺口清单 G1–G8）

| 编号 | 缺口 | Java 实证 | C++ 判据 | 后续定调 |
|---|---|---|---|---|
| G1 | 新号 `gameuser_guide` 引导行与 `SUserGuideSteps` 状态模型 | `central-server/.../user/` 下无 guide 表 / 字段；`JdbcUserRepository.java` 无 `gameuser_guide` SQL；`common/src/main/proto/CSToDB.proto:87` 有 `stringmGuideSteps`、`common/src/main/proto/DBToCS.proto:157` 有 `guidestr` 但生产零消费 | A 节 | 完整复刻 |
| G2 | 登录下发 `GuideCSStepInfo`(300) 与 `bSkipGuide` 开关 | `UserStatusService.handleUserLogin`（`:96-154`）只有 `new User()` + `save` + `sendLoginSuccess`；全库 `GuideCSStepInfo` / `allcomp` / `guidestr` 生产零命中 | B 节 | 完整复刻 |
| G3 | `GuideCSStepComp`(8242) 完成 / 去重 / 回 `eEc_ExistGuideTaskId` | `ReportGCMsgHandler` 的 `othermsgid` 分支只到 8240；`CentralMessageForwarder.@GcForward` 无 8242；无 `UpdateGuideInfo` 等价物 | C 节 | 完整复刻 |
| G4 | 引导战专属 `CaculateResult` / `GuideAward`(302) / `CS_Award.xml` 奖励配置 | `BattleSettlementService.settleBattle` 是泛型结算（`BattleRewardProperties`），无按 mapId 的引导奖励表；全库 `GuideAward` 生产零命中；`CsCfgManager.java` 无 `GuideAward` 配置 | F 节 | 完整复刻 |
| G5 | `eBattleEnd_Guide*` 结束链、`AskUserGoHall` 双 `BattleStateChange`、`GuideKillsInfo`(301) | `scene-server/.../battle/manager/BattleLifecycleCoordinator.java` / `GuideSpecializedLifecycle.onBattleFinished()` 只置 `guideFinishHookInvoked=true`；无 `AskQuickBattleEnd` 分支、无 301 下发 | E/G 节 | 完整复刻 |
| G6 | `UpGuideBattleStep`(8231) 消费侧 → `DBPoster_UpdateUser` 等价落库 | `central-server` 无 8231 handler；SS 侧全库也无发送点 | G 节（b 类） | 消费侧复刻，发送侧留【待确认】 |
| G7 | `CheckIfInGuideBattle` 顶号保护 | `UserStatusService.handleUserLogin` 老用户分支无 `Guide1` 判定 | H 节 | 完整复刻 |
| G8 | 死协议 / 空实现 SHALL NOT 照抄 | — | `NotifySSGuideBattleEnd`(16434) C++ 零发送零消费；`AskUpdateGuideStep`(8225) 空实现；`CompSSGuideBattle` 零调用点；`GuideJumpToHall`(16407) 零命中，真实路径是 `AskQuickBattleEnd` | **SHALL NOT 照抄**；`cs-guide-battle-creation-entry` S6 的【待确认】由后续实施 change 自身决定销项 |

### 形态偏差（需在后续 change 里显式登记，不在评估里改）

`UserStatusService.handleUserLogin` 是早期 Java 自造的简化登录（`default_hash` / `default_salt`、
`LocalDateTime.now()`、同步 `save` 拿自增 id），与 C++ `CombineGUID()` + `InsertNewUserToMysql` +
`CSToDB` 异步落库形态不同。按 A6 完整复刻目标，后续 F1 段 SHALL 顺带把引导相关部分对齐 C++，
SHALL NOT 借机扩大到整条登录链重构；越界发现单独登记。

---

## 实施拆分建议（后续 change，非本轮范围）

| 段 | 主题 | 覆盖缺口 | 主要落点（层次 / 作用域） |
|---|---|---|---|
| F1 | 新号引导进度链 | G1 / G2 / G7（+ G3 可并入） | `central-server`：`ProcessDao` 状态仓储 + `ProcessService` 下发/登录保护服务 + `ProcessController` 消息分发扩展；全局 actor owner 线程，`commandSink` 具名命令 |
| F2 | 步骤完成与落库 | G3（若未并入 F1）/ G6 消费侧 | `central-server`：`ReportGCMsgHandler.othermsgid` 扩展 + GS `@GcForward` / 反序列化器；`ProcessDao` 具名更新入口 |
| F3 | 引导战专属结算与奖励 | G4 | `central-server`：`ProcessService` 引导结算（照 `BattleSettlementService` 形态按 battleType 分流）+ `CS_Award.xml` 等价配置表（`ProcessDao` 或 config 层），SHALL NOT 新建第二个发号器或第二个结算主链 |
| F4 | 结束回大厅与战斗内表现 | G5 | `scene-server`：`@BattleScope` `InBattleService` / `InBattleController` 承接 `AskQuickBattleEnd` 与 301 下发；`GuideSpecializedLifecycle` 保持薄钩子；`central-server` 补 `AskUserGoHall` 消费 |
| F5 | 死协议销项与真机联调 | G8 / 3.1 | 按实证在对应 change 的【待确认】段销项；Unity 真机全流程 AI 无法代跑，永远留【待确认】 |

每段 SHALL：先全库实测范围 → 建独立 change（proposal / design / delta spec / tasks）→
按 `BattleSession拆分开发规则.md` 4.1/4.2 落层并声明恰好一个层次契约 → 定向回归 +
`python scripts/ci/check_all.py` + `openspec validate` → 独立本地 commit（不 push）→
按 `移植文档沉淀规则.md` 派 `doc-syncer` 回写 → 归档。

**新增文件命名与落点约束**（供后续段遵守）：每个新 `.java` 恰好一个顶层类型，落在
`central-server/.../service|handler|user|config` 或 `scene-server/.../battle/processor/handler|system|service|world`
之一；常量集中到 `XxxConsts`（J1）；带 `Service` / `Dao` / `Controller` / `Registry` 后缀者声明
恰好一个对应契约（J2/J3）；`BattleSession` 只加参数校验、线程门禁与单行委托。

## Risks / Trade-offs

- [评估结论行号漂移] → C++ 只读且不受 Git 管理，行号按本轮实测记录；后续实施 change SHALL 用
  `python .codebuddy/scripts/search_cpp_server.py <关键字> --server cs|ss` 复核行号后再引用。
- [「完整复刻」被误解成「把 proto 里所有引导消息都补上」] → D1 已把判据固化为 C++ 生产调用点；
  G8 明确列出 SHALL NOT 照抄项，并在每段 design 里复核。
- [既有 `cs-guide-battle-creation-entry` S6 语义锁与后续实施冲突] → S6 禁止的是「本 change 生产
  源码出现 16434 / 8231 / `GuideAward` 发送调用」；后续段新增消费 SHALL 由该段自身决定 S6 销项方式，
  SHALL NOT 直接改冻结协议或绕过真红门禁。
- [`UserStatusService` 自造登录形态被顺手重构] → 见「形态偏差」：只对齐引导相关部分，越界单登记。
- [知识库回写遗漏] → 按 D2 与规则派 `doc-syncer` 给出 token，主 agent 复核 `git status --short`
  与全库 grep 后再提交（对应 `feedback_verify_claimed_implementation`）。
- [真机未验证被写成闭环] → 3.1 保留未勾选，SHALL NOT 写成「全链路已验证」。

## Migration Plan

本 change 无代码改动，无部署 / 回滚。后续实施段均为新增类与既有 handler 分支扩展，按
停服更新发布（A10 结构变更：新增方法 / 字段 / `implements` 属 P1/P6，SHALL NOT 走热更 patch）；
每段回滚 = 回退该段本地 commit（未 push，成本极低）。

## Open Questions /【待确认】

1. **【待确认】** G6 发送侧：`UpGuideBattleStep`(8231) 在 C++ SS 侧无发送点，CS 侧
   `OnMsgFromSS_AskUpdateBattleTaskSetps` 只做 `DBPoster_UpdateUser`。后续段 SHALL 只补消费侧，
   发送侧由真机联调或 Unity 客户端交叉验证后再定，SHALL NOT 写成已闭环。
2. **【待确认】** Unity 客户端（`unity_lastwar`，只读）对 `GuideCSStepInfo`(300) /
   `GuideAward`(302) / `GuideKillsInfo`(301) 的解析与表现未做交叉验证；按 A8 协议冻结，
   客户端契约真相以 `ThirdFunc/ProtoFile/*.proto` 为准。
3. **【待确认】** 错误码数值：C++ `eEc_ExistGuideTaskId` / `eEC_GuideUserForbit` 负值 vs Java
   小正整数口径沿用 `port-cs-guide-battle-creation-entry` D4 的【待确认】，需与 C++
   `EFBAllErrorCode` 逐一对齐，SHALL NOT 直接把负值塞给客户端。
4. **【待确认】** Unity 真机新号 → GUIDE1 → 步骤事件 → 结算 → 回大厅全流程与运行日志实证；
   AI 无法代跑，保留未勾选。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md`「代码评审检查清单」逐条（1–19，并附 20）：

| # | 原则 | 本 change | 后续实施段须满足 |
|---|---|---|---|
| 1 | SRP | 不涉及（评估型，无代码） | F1–F4 每类只做引导进度 / 步骤完成 / 结算 / 结束链之一 |
| 2 | OCP | 不涉及 | 经既有 `othermsgid` 分发与 DI 表扩展，SHALL NOT 改框架分发函数 |
| 3 | LSP | 不涉及 | `GuideBattleSession` 子类语义已由 `guide-specialization-carrier` 锁定，SHALL NOT 回添根对象覆写 |
| 4 | DIP | 不涉及 | 依赖经 `configure(...)` / `@Inject` 构造器注入具体服务，SHALL NOT new 低层实现 |
| 5 | ISP | 不涉及 | 沿用 `Runnable` / `Consumer<Runnable>` / `SimpleMessageHandler` 窄接口 |
| 6 | LoD | 不涉及 | 业务流程状态经具名服务访问，SHALL NOT 穿透到内部 Map |
| 7 | CARP | 不涉及 | 引导结算 SHALL 组合注入，SHALL NOT 继承 `BattleSettlementService` 复用 |
| 8 | A1 BattleSession 边界 | 不涉及 | `BattleSession` SHALL 只加参数门禁与单行委托；引导逻辑落 `InBattleService` / `InBattleController` |
| 9 | A2 编译期 DI / 无 Spring | **触及结论**：D4 登记形态 | 进程级业务单例由启动壳显式注入；战斗内 controller/service/dao 由 `@BattleScope` 图构造，SHALL NOT `getInstance()` / 容器反查 / Spring 注解 |
| 10 | A3 VirtualExecutors | 不涉及 | SHALL NOT 新建虚拟线程；复用全局 actor 命令队列（框架自身线程模型） |
| 11 | A4 Nacos 无兜底 | 不涉及 | 不改服务发现，不加静态 host 兜底 |
| 12 | A5 路由唯一归属 | **触及**：D5 | 每个 msgId 按 `(namespace, msgId)` 唯一归属，歧义报错；SHALL NOT 新建第二个认领者 |
| 13 | A6 完整复刻 / 无死代码 | **触及（重点）**：D1、G8、F1–F5 | 按 C++ 完整复刻有调用点的链路；16434 / 8225 空实现 / `CompSSGuideBattle` / `GuideJumpToHall` SHALL NOT 照抄 |
| 14 | A7 实体 GUID | 不涉及 | 沿用既有 objguid 口径，SHALL NOT 引入 battleId 高位前缀 |
| 15 | A8 线格式冻结 | **触及**：D5、Open Questions 2 | 四个 `.proto` 零改动；服务器↔服务器走 `NetUtils.sendMsg`，客户端下发走 `CSToGS.OrderPostToGC` 既有形态 |
| 16 | A9 外部源码只读 | **触及（重点）**：全文考古 | C++ / Unity 仅 Read / Grep / Glob，引用一律绝对路径；SHALL NOT 写入 |
| 17 | A10 一文件一主体 | 不涉及（无 .java） | 新 `.java` 各只声明一个顶层类型，SHALL NOT lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch；分支用 if-else 等值比较 |
| 18 | A10 结构变更 / patch | 不涉及 | 新增类、改 `configure` / `@GcForward` / `implements` 属 P1/P6，SHALL 按停服更新发布 |
| 19 | A10 四层卫生 J1–J9 | 不涉及（无 .java） | 常量进 `XxxConsts`（J1）；业务后缀类恰好一个契约（J2/J3）；无 `transient`（J4）；pojo/dao 不持上层窄接口字段（J5）；实体只存主键（J6）；状态写走 dao 具名入口、无 setter 调用（J7）；`*Utils` 只放通用工具（J8，纯全量硬门禁）；`InBattle*` 类不持有 `BattleSession`（J9，纯全量硬门禁）；落点按 `BattleSession拆分开发规则.md` 4.1/4.2 |
| 20 | 源文件规模 | 不涉及 | 单类 ≤2000 / 单方法 ≤200 有效行，SHALL NOT 加进 `java_size_allowlist.txt` |

补充门禁（规则级，后续段须一并跑）：`.codebuddy/rules/线程归属与零额外加锁规则.md`
（`scripts/ci/check_all.py` step 3）、`.codebuddy/rules/JVM热更友好编码规范.md`（step 5/6）、
`.codebuddy/rules/Java源文件规模规范.md`（step 12）、`移植文档沉淀规则.md`（归档前 doc-syncer）。
