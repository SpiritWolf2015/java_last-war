---
status: current
owner: lastwar-docs
token: cs
updated: 2026-12-22
---

# 10 引导结算 - 引导战专属结算奖励 302 与 CS_Award.xml

## 背景与范围

本文沉淀活动 change `openspec/changes/port-cpp-guide-battle-award/`（F3 段，**实施型**，
tasks 1.1~4.2 已勾选，4.3 文档沉淀 / 4.4 本地提交仍在进行，保持 ACTIVE 未归档）的实证结论。
前置事实来源：评估 change `openspec/changes/audit-newbie-guide-battle-flow/` 的 G4 缺口定义与
F 节拆分建议，F1 归档 change `openspec/changes/archive/2026-12-22-port-cpp-newbie-guide-progress/`
（结论见本服 `details/08-引导进度-新号教学进度链与顶号保护.md`）、F2 归档 change
`openspec/changes/archive/2026-12-22-port-cpp-guide-step-completion/`
（结论见本服 `details/09-引导进度-8242步骤完成与8231消费侧落库.md`）。
server token = `cs`（C++ 搜索根 `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/`，
核心在 `CSBattleMgr/`；Java 模块 `central-server`）。

评估结论：F1 让新号能收到 300 教学进度、F2 让进度能推进并落库，但引导战结束后的专属结算
仍缺失——`CCSGuideBattle::CaculateResult`（G4）在 Java 生产代码零消费，`GSToGC.GuideAward`(302)、
`CS_Award.xml` 奖励配置、结算后 `taskId` 推进与 300 重下发均未落地；此前所有战斗一律走
`BattleSettlementService.settleBattle` 的泛型结算（战绩 / 胜负 / 首胜 / 成就 / 任务），与 C++
「引导战不需要结算界面、直接给奖励并跳商城」的语义不符。按用户裁定「按 C++ 完整复刻」与
F3 分段，本 change 补齐这条流程终点。

结论单一事实来源：该 change 的 `proposal.md`（F3 边界与 SHALL NOT 清单）、`design.md`
（D1–D7 决策、C++ 与 Java 实证事实底座、`Open Questions /【待确认】`）、
`specs/newbie-guide-progress/spec.md`（5 条 ADDED Requirement、S21–S28 共 8 个 Scenario）、
`tasks.md`，评估 change 的 G4 / F 节，以及本轮对 C++ 原件、Java 生产与测试源码的逐项只读复核
（`python .codebuddy/scripts/search_cpp_server.py <关键字> --server cs --regex` 实测
`SCANNED FILES: 117`、`--server proto` 实测 `SCANNED FILES: 26`；`git status --short`
与全库 `grep` 确认 Java 改动文件清单与生产调用点已落地）。

覆盖：`CSBattle.cpp` 结算分流与 `CSGuideBattle.cpp` 奖励主链、`CS_Award.xml` 配置与
`CSGuideAward` 七字段映射、逐项发放与 302 下发、taskId 推进与 300 重下发、重复保护、
Java 侧落点与 `process` 级 / 全局 actor owner 线程 / 既有 `FinishBattleCommand` 命令链作用域、
D4 自行组包通道、D5 原件跨玩家累积行为、D7 三处既有语义锁精确化、S21–S28 场景与三处真红判据、
证据边界。

不展开：新号教学进度链与 300 登录下发（`details/08`，F1）、8242 / 8231 的「标脏 → 落库」
读写闭环（`details/09`，F2）、引导战建战入口与发号归属（`details/03`）、结束回大厅链与
`GuideKillsInfo`(301)（F4）、死协议销项（F5）、SS 侧教学战斗特化（属 `ss` token）、
GS 转发框架的通用机制（属 `gs` token）、协议契约本体（属 `proto` token，归
`docs/cppToJava/servers/common/`）。C++ / Unity 引用一律绝对路径、行号以本轮 `grep -n`
实测为准；`cpp_lastwar/` / `unity_lastwar/` 全程只读，SHALL NOT 写入。本文为「只增不改」
新增的第 10 篇，与 `details/01`~`details/09` 不重叠、不覆盖。

## 结论摘要

1. **结算分流是 C++ 虚调用，引导战不走泛型结算**。
   `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:289-316`
   的 `CCSBattle::OnFinish` 先回 `FinishBattleResponse`（`:291-295`），再在 `:296` 虚调用
   `CaculateResult(pFinishMsg)`，之后才清用户战斗态 / `ReCreateRoom` / `ReCreateMatch`。
   `CCSBattle::CaculateResult` 基类版本（同文件 `:318-` 起）做泛型战绩 / 胜负 / 首胜 /
   成就 / 任务分发，但 `CCSGuideBattle::CaculateResult` 覆写后**不调用基类版本**，
   注释（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSGuideBattle.cpp:32-33`）
   「战斗结束，给予奖励， 不需要结算界面。并且直接跳转到购买英雄商城」。Java 以
   `BattleType.Guide1 == battle.getBattleType()` 在泛型结算入口早返回等价该虚调用分流。
2. **奖励配置是独立 `CS_Award.xml` 与 `m_GuideEndAward` 表，七字段与 `CSGuideAward` 一一对应**。
   `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:824-865`
   的 `LoadGuideBattleEndAward()` 读 `./CSBattleMgr/CS_Award.xml` 的 `<info mapid=...>` 节点，
   按 `m_GuideEndAward[mapId]` 存表（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSCfgMgr.h:262`）；
   `:873-880` 的 `GetGuideAwardInfo(mapId, cfg)` 未命中时**保持全零**（out 参数语义，不抛异常）。
   七字段结构见 `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:3578-3590`
   （构造 `memset(this,0,...)` 全零初始化）。
3. **302 消息只在有可展示奖励时下发，且经既有 GS 转发帧**。
   `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:273-288` 的
   `GuideAward{msgid=302, dtype{type_gold=1,type_diamond=2,type_goodsid=3},
   repeated awardtype{dt,idxn}}`（枚举 `eMsgToGCFromGS_GuideAward = 302` 在同文件 `:167`）。
   `CSGuideBattle.cpp:109-112` 仅在 `bFlag` 为真时 `pUser->PostMsgToGC(aw, aw.msgid())`；
   `exp` 只加经验、不填 `awardlist`、也不置 `bFlag`。Java 经既有
   `CSToGS.OrderPostToGC`(24581) 把 `othermsgid=302` 交给 Gate 转发，SHALL NOT 新建第二个
   msgId 认领者（A5 / A8）。
4. **D4：302 / 300 由引导结算服务自行组包，经 `trySendMsg(GATE_SERVER, 24581)` 下发**。
   因 `FinishBattleCommand` 的 `ctx` 是 SS→CS 连接（`FinishBattleResponse` 用它回 SS），
   拿不到 GS `gateCtx`；F1 `GuideLoginService.postCurrentGuideSteps` 依赖 `gateCtx`，
   SHALL NOT 改其签名去适配。详见「技术细节」D4 专节。
5. **D5：`GuideAward` 消息与 `bFlag` 在循环外声明、跨玩家累积，属原件可观察行为 SHALL 照抄**。
   `CSGuideBattle.cpp:36-37` 循环外 `GSToGC::GuideAward aw; bool bFlag = false;`，
   每个玩家循环末尾按累积的 `bFlag` 给自己下发一次 302。详见「技术细节」D5 专节。
6. **Java 落点按四层契约 + 既有命令链落地，运行态为 `process` 级作用域、全局 actor owner 线程**。
   新增 `GuideAwardCfg`(`ProcessPojo`) / `GuideAwardCfgManager`(`ProcessDao`) /
   `GuideBattleSettlementService`(`ProcessService`)；复用既有 `FinishBattleCommand` →
   `BattleManager.completeBattleFromSceneResult` → `BattleSettlementService.settleBattle`
   命令链，**无新增命令类、无新增线程边界**，装配用显式 `new` + `configure(...)`，
   SHALL NOT `getInstance()` / 容器反查 / Spring 注解 / 裸虚拟线程。
7. **D7：三处既有零消费语义锁随 302 落地精确化，SHALL NOT 直接删断言、SHALL NOT 降低门禁强度**。
   `GuideAward` 由「全库零命中」改为「302 仅由引导结算服务组包（恰一处）+ SS 侧零发送」，
   16434 / `NotifySSGuideBattleEnd` 待确认断言与协议冻结断言、归档 change 历史文字全部不动。
8. **协议冻结与零死代码**：五个 `.proto` 零改动；SHALL NOT 新建第二个 8195 / 8240 认领者；
   SHALL NOT 补 `NotifySSGuideBattleEnd`(16434)、`GuideJumpToHall`(16407)、
   `AskUpdateGuideStep`(8225) 空实现、结束回大厅（F4）；SHALL NOT 照抄 `runeid` / `skinid`
   与 `SynCurGold` / `SynCurDiamond` / `SynUserLvInfo` 等 Java 侧无等价仓储 / 无消费点的分支
   （D1，统一留【待确认】）。

## 关键类与职责

| 侧 | 类 / 函数 | 职责（本主题范围内） |
|---|---|---|
| C++ CS | `CCSBattle::OnFinish`（`CSBattle.cpp:289-316`） | 回 `FinishBattleResponse` 后 `:296` 虚调用 `CaculateResult(pFinishMsg)`，再清用户战斗态 |
| C++ CS | `CCSGuideBattle::CaculateResult`（`CSGuideBattle.cpp:34-115`） | 引导战专属结算：循环外 `aw` / `bFlag`；逐真人取奖励、`CheckGuideTaskId` 跳过、gold/diamond/exp/heroid/runeid 逐项、taskId 推进、`DBPoster_UpdateUser`、`bFlag` 才下发 302 |
| C++ CS | `CCSCfgMgr::LoadGuideBattleEndAward` / `GetGuideAwardInfo`（`CSUserCfgMgr.cpp:824-865` / `:873-880`） | `CS_Award.xml` → `m_GuideEndAward[mapId]`；按 mapId 查表，未命中保持全零 |
| Java CS | `GuideAwardCfg`（`.../config/cs/GuideAwardCfg.java`） | `ProcessPojo`，Lombok `@Getter`/`@Setter` 纯数据，七字段 `taskId` / `gold` / `diamond` / `heroid` / `runeid` / `skinid` / `exp`，零手写方法 |
| Java CS | `GuideAwardCfgManager`（`.../config/cs/GuideAwardCfgManager.java`） | `ProcessDao`，`init()` 用 `CfgXml.loadRoot` + `children(root,"info")` + `attrIntOf(info,"mapid",0)` + `intOf(info, ...)` 载入普通 `LinkedHashMap`；`getGuideAwardInfo(mapId)` 未命中返回 `new GuideAwardCfg()` 全零配置 |
| Java CS | `GuideBattleSettlementService`（`.../battle/GuideBattleSettlementService.java`） | `ProcessService`；`settleGuideBattle(Battle, SSToCS.FinishBattle)` 返回结算人数；逐玩家重复保护、逐项发放、组 302 / 300 包、进度推进与落库；只传 id 键给 dao（J7） |
| Java CS | `BattleSettlementService`（`.../battle/BattleSettlementService.java`） | 泛型结算入口按 `BattleType.Guide1` 早返回委托引导专属结算；新增 `configureGuideSettlement(...)`，既有 `configure(...)` 签名与泛型主链不动 |
| Java CS | `CsConfigConsts`（`.../config/cs/CsConfigConsts.java`） | J1 常量集中：追加 `GUIDE_AWARD_CFG_PATH = "CSBattleMgr/CS_Award.xml"` |
| Java CS | `CentralRuntimeBootstrap`（`.../bootstrap/CentralRuntimeBootstrap.java`） | 显式 `new` + `configure(...)` 装配 `GuideAwardCfgManager` / `GuideBattleSettlementService`，并把后者注入 `BattleSettlementService.configureGuideSettlement(...)` |
| Java CS | `FinishBattleCommand`（`.../handler/FinishBattleCommand.java`，既有） | `implements Runnable` 具名命令；`run()` 内 `BattleManager.completeBattleFromSceneResult` → 结算 → `FinishBattleResponse` 回 SS；F3 SHALL NOT 改动、SHALL NOT 新增命令类 |

## 核心函数与调用链（主链）

### 1. C++ 结算分流与奖励链（本轮据以对齐）

```
[SSToCS.FinishBattle] -> CCSBattle::OnFinish                  CSBattle.cpp:289-316
   ├─ :291-295 回 CSToSS.FinishBattleResponse(battleid, rst=true) 给 SS
   ├─ :296 CaculateResult(pFinishMsg)  【虚调用：Guide1 走 CCSGuideBattle 覆写】
   └─ :297-315 清用户战斗态 / SynUser_IsOnSS / ReCreateRoom / ReCreateMatch / CheckIfCanRemoveUser

[CCSGuideBattle::CaculateResult]                            CSGuideBattle.cpp:34-115
   :36-37 循环外 GSToGC::GuideAward aw; bool bFlag = false;  【跨玩家累积，见 D5】
   :39 for (GetUserMap())  【std::map 有序】：
      :44-46 CSGuideAward award; GetGuideAwardInfo(GetBattleMapId(), award)
      :47-51 if (mGuideSteps.CheckGuideTaskId(award.taskId)) { ELOG; continue; }
      :52-61 gold>0  -> ChangeUserDbData(eUserDBType_Gold, gold) + SynCurGold()
                        aw.add_awardlist().set_dt(type_gold).set_idxn(gold); bFlag=true
      :62-72 diamond>0 -> ... type_diamond ...; bFlag=true
      :73-77 exp>0     -> CheckUpgrade(exp) + SynUserLvInfo()  【不填 awardlist、不置 bFlag】
      :78-87 heroid>0  -> AddHero(heroid, true) + type_goodsid(heroid); bFlag=true
      :88-97 runeid>0  -> AddRunes(runeid, true) + type_goodsid(heroid)【原件 idxn 误填 heroid】; bFlag=true
      :98-107 taskId>0 -> bool bFlag = mGuideSteps.UpdateGuideInfo(taskId, false)【内层遮蔽外层】
                          内层 true(已存在) -> ELOG + continue；否则 PosUserCSCurtGuideSteps()  【下发 300】
      :108 GetCSUserMgrInstance()->DBPoster_UpdateUser(pUser)  【存盘】
      :109-112 if (外层 bFlag) pUser->PostMsgToGC(aw, aw.msgid())  【下发 302，aw 累积至今】
```

配置链：`CCSCfgMgr::LoadGuideBattleEndAward()`（`CSUserCfgMgr.cpp:824-865`，启动由 `:327` 调用）
→ `<Award><info mapid>` → `m_GuideEndAward[mapId]`（`CSCfgMgr.h:262`）；
`GetGuideAwardInfo(mapId, cfg)`（`CSUserCfgMgr.cpp:873-880`）未命中保持全零。

### 2. Java 落地主链（`process` 级 / 全局 actor owner 线程 / 既有命令链）

```
[SS 连接虚拟线程] FinishBattleHandler -> commandSink.accept(new FinishBattleCommand(...))  【既有跨线程边界】
[全局 actor]  FinishBattleCommand.run()                   FinishBattleCommand.java:44-58
              └─ BattleManager.completeBattleFromSceneResult(finishBattle)  BattleManager.java:252-291
                 └─ BattleSettlementService.settleBattle(battle, finishBattle)
                       :57-59 if (BattleType.Guide1 == battle.getBattleType()
                                  && guideBattleSettlementService != null)
                              return guideBattleSettlementService.settleGuideBattle(...)
                       :61-98 否则继续泛型主链（applyOutcome / applyAggregates /
                              calculateBattleReward / applyReward / dispatchQuestProgress /
                              dispatchAchievements / updateUserInfo）

[全局 actor]  GuideBattleSettlementService.settleGuideBattle(...)  GuideBattleSettlementService.java:78-138
              :82 guideAwardCfgManager.getGuideAwardInfo(battle.getMapId())
              :83-85 循环外 GuideAward.Builder aw; boolean hasDisplayAward; int settledUsers
              :87 for (Long userId : battle.getPlayers())：
                 :91-96 getUserInfoObject(userId)；空用户告警 continue
                 :97-101 hasGuideTask(userId, taskId)（isGuideEnd / completedTaskIds 命中）-> continue  【S24】
                 :102 resolveNsidByUserId(userId)
                 :104-121 gold/diamond/exp/heroid 逐项 addGold/addGems/addExp/addPermanentHero
                          并 aw.addAwardlist(awardEntry(type_gold|type_diamond|type_goodsid, value))
                          gold/diamond/heroid 置 hasDisplayAward=true；exp 不填 awardlist
                 :123-128 taskId>0 -> guideStepDao.appendTask(userId, taskId, false)，
                          false(已存在) continue；成功 -> sendGuideStepInfo(userId, nsid)  【300】
                 :129-130 guideStepDao.flushChanged(userId) + userStatusService.updateUserInfo(user)
                 :133-135 if (hasDisplayAward) sendToGate(nsid, 302, aw.build())  【跨玩家累积，见 D5】

[下发]  sendToGate(...)                                    GuideBattleSettlementService.java:173-199
        CSToGS.OrderPostToGC.UserNetInfo(gcnid=nsid) + othermsgid=302|300 + othermsg=message.toByteString()
        -> centralServerConnector.getConnectionManager().trySendMsg(
               ConnectionServerType.GATE_SERVER, MSG_ID_ORDER_POST_TO_GC(24581), order)
```

整条结算状态读写都在**既有 `FinishBattleCommand` 命令体内**，与 C++ `CSUserMgr` 在 CS 主线程
串行同构；连接虚拟线程只做反序列化与命令投递（`.codebuddy/rules/线程归属与零额外加锁规则.md`
规则 1/2/4）。F3 SHALL NOT 新增线程边界或命令类。

## 技术细节

### C++ 结算分流与奖励链事实表（绝对路径 + 本轮实测行号）

| 事实 | 位置（绝对路径） |
|---|---|
| `OnFinish` 回 `FinishBattleResponse` 后虚调用 `CaculateResult(pFinishMsg)`，再清用户战斗态 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:289-316`（`:296` 虚调用、`:294-295` 回包、`:318-` 基类 `CaculateResult`） |
| `CCSGuideBattle::CaculateResult` 全文：循环外 `aw` / `bFlag`、逐真人取奖励、`CheckGuideTaskId` 跳过、gold/diamond/exp/heroid/runeid 逐项、taskId 推进、`DBPoster_UpdateUser`、`bFlag` 才下发 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSGuideBattle.cpp:32-115`（函数体 `:34-115`，`:36-37` 循环外声明、`:47` 跳过、`:52-97` 逐项、`:98-107` 进度、`:108` 存盘、`:109-112` 下发） |
| 注释「战斗结束，给予奖励， 不需要结算界面。并且直接跳转到购买英雄商城」 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSGuideBattle.cpp:32-33` |
| `LoadGuideBattleEndAward`：`CS_Award.xml` → `m_GuideEndAward[mapId]`，读 `id/cp/rmb/hero/Rune/skin/exp` | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:824-865`（`:827` 路径、`:838` mapid、`:840-859` 七节点、`:861` 入表）；启动调用点 `:327` |
| `GetGuideAwardInfo(mapId, cfg)` 按 mapId 查表，未命中保持全零 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:873-880`；`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSCfgMgr.h:187`（声明）/`:262`（`m_GuideEndAward` 表，`:261` 注释「新手引导结束奖励」） |
| `CSGuideAward` 七字段结构，构造 `memset(this,0,sizeof(*this))` | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:3578-3590` |
| `EGuideAward` 枚举（新手奖励类型 `eAward_None/Gold/Diamond/Other`） | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:3408-3414`（与 `GuideAward.dtype` 三值口径相近但不同源，仅登记） |
| `CS_Award.xml` 原件（`info mapid=1000`：id=1001, cp=2540, rmb=0, hero=0, Rune=0, skin=0, exp=150） | `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/CS_Award.xml:1-12`（`:3` info、`:4` id、`:5` cp、`:10` exp） |
| `GuideAward{msgid=302, dtype{type_gold=1,type_diamond=2,type_goodsid=3}, repeated awardtype{dt,idxn}}` | `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:273-288`（`:273` message、`:275` msgid default、`:276-281` dtype、`:282-286` awardtype、`:287` awardlist）；枚举 `eMsgToGCFromGS_GuideAward = 302` 在 `:167`（change `design.md` 事实底座记作 `:172/273-288`，`:172` 实测为 `eMsgToGCFromGS_UpdateOneTask = 403`，302 枚举实际在 `:167`） |
| `GuideCSStepInfo{msgid=300, allcomp, repeated taskid}` | `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:165/266-271`（`:165` `eMsgToGCFromGS_GuideResp = 300`、`:268` msgid default、`:269` allcomp、`:270` taskid） |

补充实测：`search_cpp_server.py --server cs --regex` 对
`CaculateResult|LoadGuideBattleEndAward|GetGuideAwardInfo|CSGuideAward` 命中 15 处
（`CSBattle.cpp:296/318`、`CSBattle.h:59` 虚声明、`CSGuideBattle.cpp:34/44/46`、
`CSGuideBattle.h:21`、`CSCfgMgr.h:187/233/262`、`CSUserCfgMgr.cpp:327/824/836/873`、
`CSUserCfgMgr.h:86`），即 `CaculateResult` 恰有基类与 `CCSGuideBattle` 两个定义、
配置链各一个定义与登记点；`--server proto` 对 `GuideAward|GuideResp|GuideKillsInfo`
命中 `GSToGC.proto:165/166/167/268/273/275/290/292`。C++ 侧确有调用点（`CSBattle.cpp:296`
虚调用、`CSUserCfgMgr.cpp:327` 启动加载、`CSGuideBattle.cpp:46` 查表），SHALL NOT 照抄死代码。

### Java 侧落点与契约 / 线程作用域

| 层次契约 | 类 | 关键形态 |
|---|---|---|
| `ProcessPojo` | `GuideAwardCfg` | Lombok `@Getter`/`@Setter` 纯数据，七字段 `taskId` / `gold` / `diamond` / `heroid` / `runeid` / `skinid` / `exp`，零手写方法；带逻辑的方法 SHALL 全落在 manager 与结算服务内 |
| `ProcessDao` | `GuideAwardCfgManager` | `init()` 启动期读一次 `CS_Award.xml` 入普通 `LinkedHashMap`；`getGuideAwardInfo(mapId)` 未命中 `return new GuideAwardCfg()` 全零配置；路径常量走 `CsConfigConsts.GUIDE_AWARD_CFG_PATH`（J1） |
| `ProcessService` | `GuideBattleSettlementService` | `configure(...)` 显式注入 `GuideAwardCfgManager` / `GuideStepDao` / `UserStatusService` / `UserHeroRepository` / `CentralServerConnector` / `DevUnlockCfgManager`；`settleGuideBattle(...)` 编排全流程，只传 id 键给 dao（J7） |
| 既有泛型服务（本轮改） | `BattleSettlementService` | `:57-59` `BattleType.Guide1 == battle.getBattleType()` 早返回；`:49-51` `configureGuideSettlement(...)`；既有 `configure(...)` 签名与 `:61-98` 泛型主链不动 |
| 既有命令（本轮不改） | `FinishBattleCommand` | `implements Runnable`；`run()` `:47` `completeBattleFromSceneResult`、`:57` `sendFinishBattleResponse`；F3 无新增命令类 |
| 常量类（既有，本轮追加） | `CsConfigConsts` | J1；追加 `GUIDE_AWARD_CFG_PATH = "CSBattleMgr/CS_Award.xml"`；`GuideProgressConsts` 既有 `MSG_ID_ORDER_POST_TO_GC=24581` / `MSG_ID_GUIDE_RESP=300` 复用不动 |

- **作用域**：新增引导结算链路运行态 = `process` 级，**owner 线程 = 全局 actor**；
  状态全在既有 `GuideStepDao` 普通 `HashMap` 与 `GuideAwardCfgManager` 普通 `LinkedHashMap` 内，
  SHALL NOT 加锁 / `volatile` / `Atomic*` / 并发容器；`thread_ownership_allowlist.txt`
  与 `cross_thread_dispatch_allowlist.txt` 只减不增（`check_all.py` step 3 / step 13 门禁沿用）。
- **既有命令链、无新增命令类**：结算由既有 `FinishBattleCommand.run()` 在全局 actor 内触发，
  经 `BattleManager.completeBattleFromSceneResult`（`battle/BattleManager.java:252-291`）
  到 `BattleSettlementService.settleBattle`（`:45-90`）；F3 SHALL NOT 改 `FinishBattleCommand`
  / `BattleManager` / `FinishBattleResponse` 响应时序，SHALL NOT 新增
  `implements Runnable` 命令类或新线程边界（design `Context` / D2）。
- **装配（A2）**：`CentralRuntimeBootstrap.java:319-325` 显式 `new GuideAwardCfgManager()`
  + `init()`、`new GuideBattleSettlementService()` +
  `configure(guideAwardCfgManager, guideStepDao, userStatusService, userHeroRepository,
  connector, devUnlockCfgManager)`、`battleSettlementService.configureGuideSettlement(...)`；
  `commandSink` 既有 `configure` 注入链（`:333-340`）不动。SHALL NOT `getInstance()` /
  容器反查 / Spring 注解 / 反射字段注入 / 起裸虚拟线程（A3）。
- **分流极性与 NPE 防护（D2）**：判据用 `BattleType.Guide1 == battle.getBattleType()`
  （常量在左），`battleType` 为 null 时走泛型主链；`guideBattleSettlementService` 未注入时
  亦走泛型主链。`finishBattle` 参数在引导专属结算里不消费（对齐 C++ `CaculateResult` 覆写
  未用 `pFinishMsg` 的可观察行为），但分流入口的空值门禁沿用既有 `:54-56`。
- **一处形态差异（越界登记，不改）**：C++ `GetUserMap()` 是 `std::map` 有序，Java
  `battle.getPlayers()` 是 `Set<Long>` 无序；奖励发放顺序不影响逐玩家语义，SHALL NOT 自造
  排序结构（design `Risks / Trade-offs`）。C++ `ChangeUserDbData` + `SynCurGold` /
  `SynCurDiamond` / `SynUserLvInfo` 与 Java `User.add*` + `updateUserInfo` 形态不同，
  详见【待确认】1 / 2。

### `CS_Award.xml` 配置与七字段映射

`C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/CS_Award.xml:1-12` 原件：
`<Award>` 下单个 `<info mapid="1000">`，七个子节点 `id=1001` / `cp=2540` / `rmb=0` /
`hero=0` / `Rune=0` / `skin=0` / `exp=150`。Java 资源
`central-server/src/main/resources/CSBattleMgr/CS_Award.xml` 逐字对齐（UTF-8 无 BOM、LF），
由 `GuideAwardCfgManager.init()` 用 `CfgXml` 读入；`getGuideAwardInfo(mapId)` 对齐
`CSUserCfgMgr.cpp:873-880` 的 out 参数语义，未命中返回全零配置而非抛异常（S23）。

| XML 节点 | C++ `CSGuideAward` 字段 | Java `GuideAwardCfg` 字段 | `CaculateResult` 用途 |
|---|---|---|---|
| `id`（1001） | `taskId` | `taskId` | `CheckGuideTaskId` 跳过判据；`UpdateGuideInfo(taskId, false)` 进度推进 |
| `cp`（2540） | `gold` | `gold` | `ChangeUserDbData(eUserDBType_Gold, gold)` + `type_gold` awardlist + `bFlag=true` |
| `rmb`（0） | `diamond` | `diamond` | `ChangeUserDbData(eUserDBType_Diamond, diamond)` + `type_diamond` awardlist + `bFlag=true` |
| `hero`（0） | `heroid` | `heroid` | `AddHero(heroid, true)` + `type_goodsid` awardlist + `bFlag=true` |
| `Rune`（0） | `runeid` | `runeid` | `AddRunes(runeid, true)` 分支（原件恒 0，Java 侧无符文仓储，留【待确认】1） |
| `skin`（0） | `skinid` | `skinid` | 原件 `CaculateResult` 无消费分支，仅由 `LoadGuideBattleEndAward` 读入（留【待确认】1） |
| `exp`（150） | `exp` | `exp` | `CheckUpgrade(exp)` + `SynUserLvInfo()`；不填 awardlist、不置 `bFlag` |

七字段在 Java 侧全部保留（配置模型纯数据对齐 `CSGuideAward`），但**只有 gold / diamond /
exp / heroid 有生产消费点**；`runeid` / `skinid` 只作为配置字段存在，SHALL NOT 自造
`GuideRuneRepository` 之类 Java 全局结构（D1 /「移植不得自造 C++ 没有的全局结构」）。

### D4 下发通道：经 `trySendMsg(GATE_SERVER, 24581)` 自行组 302 / 300 包

- **问题**：F1 `GuideLoginService.postCurrentGuideSteps`（`service/GuideLoginService.java:78-95`）
  与 F2 `GuideStepCompService` 的 `sendAskRet` 都用 `gateCtx.channel()` 发 24581；
  但 F3 结算发生在 `FinishBattleCommand` 的 `ctx` 上——该 `ctx` 是 **SS→CS 连接**
  （`FinishBattleCommand.java:27` 注释「下行响应所用的连接上下文」、`:60-82`
  `sendFinishBattleResponse` 用它回 `CSToSS.FinishBattleResponse`），拿不到 GS `gateCtx`。
  SHALL NOT 拿它当 GS 连接。
- **决定（design D4）**：`GuideBattleSettlementService.sendToGate(...)`
  （`:173-199`）用
  `centralServerConnector.getConnectionManager().trySendMsg(
  ConnectionServerType.GATE_SERVER, GuideProgressConsts.MSG_ID_ORDER_POST_TO_GC(24581), order)`
  下发；`nsid` 由 `UserStatusService.resolveNsidByUserId(userId)` 取得，
  `CSToGS.OrderPostToGC` 组 `UserNetInfo(gcnid=nsid)` + `othermsgid` + `othermsg`，
  302 / 300 同通道。这与 `service/GuideBattleCreationService.java:291-296` 的 legacy
  按服务类型下发通道同形态（A8 线格式冻结、A5 唯一归属），且 `CSToGS.OrderPostToGC`
  本就是 CS→GS 方向。
- **300 自行组包**：`sendGuideStepInfo(...)`（`:153-166`）照 F1
  `GuideLoginService.postCurrentGuideSteps` 的语义自行组 `GSToGC.GuideCSStepInfo`
  （`bSkipGuide` 或 `isGuideEnd` → `allcomp=true`，否则逐项 `addTaskid`），
  SHALL NOT 改 F1 已归档的 `postCurrentGuideSteps` 签名去适配 `gateCtx`；
  项目既有 `sendToClient` 多形态先例，SHALL NOT 为该重复逻辑重构 F1 代码。
- **SHALL NOT**：新建 `@MessageHandler(302)` / `@MessageHandler(300)` 或第二个 8195 / 8240
  认领者；给 `GuideLoginService` 加基于 connector 的重载；改 `.proto` 字段与 msgId。

### D5：`bFlag` / `aw` 跨玩家累积照抄原件行为

- **原件事实**：`CSGuideBattle.cpp:36-37` 在整个 `GetUserMap()` 循环**之外**声明
  `GSToGC::GuideAward aw; bool bFlag = false;`，循环内只 `add_awardlist()` 与把
  `bFlag` 置 true，**从不重置**；`:109-112` 每个玩家循环末尾按累积的 `bFlag` 下发
  `aw`（此时 `aw` 含此前所有玩家的奖励条目）。多真人场景下后续玩家会收到前面玩家的
  `awardlist` 条目，且 `bFlag` 一旦被任一玩家置 true 便对之后所有玩家恒为真。
  这看似原件缺陷，但属**可观察行为**（A6 完整复刻）。
- **决定（design D5）**：Java `GuideBattleSettlementService.java:83-85` 同样在循环外声明
  `GSToGC.GuideAward.Builder aw`、`boolean hasDisplayAward`、`int settledUsers`，
  循环内只累积 `aw.addAwardlist(...)` 与置 `hasDisplayAward=true`，`:133-135` 末尾按累积值
  给自己下发一次 302。SHALL 照抄并在设计 / 知识库登记，SHALL NOT 静默「修正」。
- **否决的备选**：把 `bFlag` 与 `aw` 移进循环内每玩家重置。会改变多真人场景的下发内容，
  与 C++ 不一致（design D5、`Risks / Trade-offs` 首条）。
- **一处原件遮蔽痕迹（仅登记，不改语义）**：`CSGuideBattle.cpp:100` 在 `taskId>0` 分支内
  又声明 `bool bFlag = mGuideSteps.UpdateGuideInfo(award.taskId, false)`，**遮蔽外层**
  302 门控的 `bFlag`；内层 true 表示「taskid 已存在」→ `ELOG` + `continue`。
  Java 用 `hasGuideTask(...)` 前置判据 + `appendTask(...)` 布尔直接判断，不复制遮蔽结构，
  但保留「已存在则跳过该玩家」的可观察语义（`:97-101` / `:124-126`）。
- **另一处原件痕迹（仅登记）**：`CSGuideBattle.cpp:88-97` 的 `runeid` 分支填
  `type_goodsid` 时 `set_idxn(award.heroid)`（误用 heroid 而非 runeid）；因原件值恒 0
  且 Java 侧无符文仓储，本 change 不移植该分支，详见【待确认】1。

### D7 三处既有语义锁精确化（不降低门禁强度、归档文字冻结不改）

- **背景**：F1 / F2 归档后，`GuideBattleEntryContractTest` 的 S6、
  `service/GuideLoginContractTest` 的 S12、`service/GuideStepCompletionContractTest` 的 S20
  的 forbidden / 零命中判据原本含 `GuideAward`（302 留【待确认】）。F3 补齐引导战专属结算后，
  302 在 CS 侧从「全库零命中」变为「仅由引导结算服务组包」，笼统零命中判据已不成立。
- **决定（design D7 / `tasks.md 3.3`【实现发现】）**：SHALL 精确化为
  「**302 仅由引导结算服务组包（恰一处）+ SS 侧零发送**」，SHALL NOT 直接删断言；
  按「不降低门禁强度」用更细的判据替代笼统零命中。16434 /
  `NotifySSGuideBattleEnd` 待确认断言、协议冻结断言、主 spec
  `cs-guide-battle-creation-entry` 的 S6【待确认】SHALL 保持不动。
- **实测落点**：三处均以
  `if (src.contains("GSToGC.GuideAward.newBuilder"))` 计数并 `assertEquals(1, awardBuilders)`
  （`GuideBattleEntryContractTest.java:108-112`、`GuideLoginContractTest.java:73-77`、
  `GuideStepCompletionContractTest.java:106-110`），再对 `scene-server` 生产源码
  `assertFalse(read(source).contains("GuideAward"))`（`:114` / `:79-80` / `:112-113`）；
  三处注释统一「由『全库零命中』精确化为『仅引导结算服务可组 302 消息 + SS 侧零发送』，
  SHALL NOT 直接删掉该判据」。`GuideLoginContractTest.java:57` 与
  `GuideStepCompletionContractTest.java:89` 的 forbidden 列表仍含
  `NotifySSGuideBattleEnd` / `16434`，原样保留。`tasks.md 3.3` 记录定向
  `GuideBattleEntryContractTest,GuideLoginContractTest,GuideStepCompletionContractTest,
  GuideBattleAwardContractTest` 通过（9/9）；归档 change 文字与主 spec 正文零改动。
- **冻结边界**：F1 / F2 归档 change 的 `design.md` / `tasks.md` 与主 spec
  `cs-guide-battle-creation-entry` 的 S6 正文按「只增不改」冻结不动；
  `GuideBattleAwardContractTest.java:38-39` 以
  `gitDiff("openspec/specs/cs-guide-battle-creation-entry/spec.md").isEmpty()` 复核 S6
  【待确认】未被代勾。

### S21–S28 场景与三处真红判据

`specs/newbie-guide-progress/spec.md` 本轮 ADDED 5 条 Requirement（按 battleType 分流且
不走泛型结算 / 按 mapId 取配置且已完成任务跳过 / 逐项发放且仅在有可展示奖励时下发 302 /
推进 taskId 与重下发 300 且触发落库 / 全局 actor 归属与协议冻结零死代码），
8 个 Scenario 各有具名测试或源码语义锁：

| 场景 | 契约要点 | 具名测试 / 语义锁（`@DisplayName` 带场景号） |
|---|---|---|
| S21 Guide1 SHALL 分流到专属结算 | Guide1 只调引导专属结算且泛型零调用；Match 继续泛型主链且引导专属结算零调用 | `GuideBattleSettlementServiceTest.s21`（`:104`） |
| S22 专属结算 SHALL 不需要结算界面 | 无泛型战绩广播 / 成就分发 / 任务进度更新 / 首胜奖励；战斗状态清理与 `FinishBattleResponse` 照既有主链 | `GuideBattleSettlementServiceTest`（`:124`） |
| S23 配置 SHALL 按 mapId 加载七字段 | mapId=1000 取到 taskId=1001 / gold=2540 / exp=150 且其余四字段为 0；未登记 mapId 取全零配置不抛异常 | `GuideAwardCfgManagerTest`（`:22` / `:36`） |
| S24 已完成任务 SHALL 跳过结算 | 进度串已含 taskId=1001 或已含 `ok` 时各自跳过，不改资源、不下发 302、不推进进度或重下发 300 | `GuideBattleSettlementServiceTest`（`:139`） |
| S25 资源与 awardlist SHALL 逐项对齐 | gold+2540 / exp+150 / 永久英雄 60001；`type_gold=1, idxn=2540` 与 `type_goodsid=3, idxn=60001`，无 diamond 条目 | `GuideBattleSettlementServiceTest`（`:153`） |
| S26 无可展示奖励 SHALL NOT 下发 302 | 仅 exp>0 时 exp 仍累加、零 `othermsgid=302` 下发；外层转发消息 id 保持 24581 | `GuideBattleSettlementServiceTest`（`:182`） |
| S27 结算后 SHALL 重下发 300 并写回 | 进度串追加 `,1001`、下发一条 `othermsgid=300` 且 `allcomp=false` / `taskid=[1001]`；标脏进度串写回一次、玩家资源走既有用户更新入口 | `GuideBattleSettlementServiceTest`（`:194`） |
| S28 协议冻结与线程归属 SHALL 保持 | 五个 `.proto` 零改动；结算状态读写落在既有全局 actor 命令链内；生产源码无 16434 / 8225 发送调用与 `AddRunes` / `SynCurGold` / `SynUserLvInfo` 自造实现；主 spec S6【待确认】未代勾 | `GuideBattleAwardContractTest.s28_protocolAndThreadOwnershipShallHold`（`:35-64`） |

**三处真红判据（`tasks.md 3.2`，由 `GuideBattleAwardContractTest` 类 Javadoc
`:17-22` 收口）**：

1. 把结算状态读写上移到连接线程路径（在 `FinishBattleCommand.java` 出现
   `settleGuideBattle(` / `settleBattle(`）→ S28 SHALL FAIL（`:49-50` 判据）；
2. 往生产源码加 16434 / `NotifySSGuideBattleEnd` 发送调用 → S28 SHALL FAIL
   （`:52-63` forbidden 列表扫 `central-server` 与 `scene-server`）；
3. 往任一 `.proto` 追加字段 → S28 SHALL FAIL（`hasProtoDiff()` `:86-93` 按
   `git diff --name-only` 扫 `.proto` 行）。

三处均要求**字节级恢复后 GREEN 并记录真红证据**；S28 与精确化后的 S6 / S12 / S20
断言都是源码文本扫描，故「语义锁存在且判据明确」是本轮可直接复查的事实。

**本轮证据边界**：`tasks.md` 1.1~4.2 已勾选，4.3 文档沉淀 / 4.4 本地提交仍为未勾选；
`git status --short` 实证 Java 新增 / 改动文件、3 个新增测试与 3 个精确化的语义锁测试
均已落地，全库 `grep` 实证生产调用点存在（`GuideBattleSettlementService.java:82/104/123/129/190`、
`BattleSettlementService.java:57-59`、`CentralRuntimeBootstrap.java:319-325`），
但本文**不代为记录真红运行结果、不代勾 tasks、不写成「定向回归全绿 / 全链路已验证」**。
真红复现、字节级恢复与全量门禁由主 agent 单点执行，归档与复核亦由主 agent 执行。

## 为什么这样设计（设计原因）

- **D1 F3 边界（只补 G4，无 Java 等价的分支留【待确认】）**：`runeid` / `skinid` 在
  C++ `CaculateResult` 有分支，但 `CS_Award.xml` 原件值恒 0 且 Java 侧无符文 / 皮肤仓储；
  `SynCurGold` / `SynCurDiamond` / `SynUserLvInfo` 在 Java 侧无对应消息与消费点。
  按 A6 完整复刻且无死代码、且「C++ 字段是否移植以 C++ 使用点为准」——配置恒 0 的
  分支不构成有效使用点；为凑齐七字段自造 `GuideRuneRepository` 属 Java 自造全局结构，否决。
- **D2 分流点选泛型结算入口早返回**：C++ `OnFinish` 的 `CaculateResult` 是虚调用，
  Guide1 由 `CCSGuideBattle` 覆写；Java 用 `battleType` 类型分流等价且改动面最小
  （不动 `FinishBattleCommand` / `BattleManager` / 响应时序）。否决「改 `FinishBattleCommand`
  传 battleType 并分流」——会扩大命令签名、把业务策略塞进命令通道。
- **D3 独立 `CS_Award.xml` + `GuideAwardCfgManager`**：C++ 有独立配置文件与
  `m_GuideEndAward` 表，塞进 `ServerConfig.xml` 或复用 `CsCfgManager` 既有表会破坏
  配置来源单一真值；`getGuideAwardInfo` 未命中全零对齐 out 参数语义。
- **D4 自行组包通道**：见「技术细节」D4 专节；否决给 F1 已归档 `GuideLoginService`
  加基于 connector 的重载（与本段不动既有行为边界冲突）。
- **D5 照抄累积行为**：A6 完整复刻；`bFlag` / `aw` 跨玩家累积虽像原件缺陷，但属
  可观察行为，SHALL 登记而非静默「修正」。
- **D6 进度推进复用 F2 具名入口**：`taskId>0` 先 `isGuideEnd` /
  `completedTaskIds(...).contains(taskId)` 等价 `CheckGuideTaskId` 判据（不改 F1 dao），
  通过则 `appendTask(userId, taskId, false)`，true 才组 300 快照下发；之后
  `flushChanged(userId)` 与 `userStatusService.updateUserInfo(user)` 对齐
  `DBPoster_UpdateUser(pUser)`。否决「8242 之外再造一条进度推进链路」——F2 已建立具名入口。
- **D7 语义锁精确化而非删断言**：与 F2 的 D7 同款，零消费项转为已实施，用更细判据
  替代笼统零命中而非删除断言；归档 change 文字按「只增不改」冻结不动。
- **A8 线格式冻结 / A6 无死代码 / A10 结构变更**：五个 `.proto` 零改动；
  3 个新 `.java` 各一个顶层类型，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / 任何 switch；
  新增类、改 `configure` / `implements` 属 A10 P1/P6，按**停服更新**发布，
  SHALL NOT 走 JVM 热更 patch（结构变更：新增方法 / 字段）。

## 优点 / 局限 / 坑点

- 优点：分流 / 配置 / 逐项发放 / 302 下发 / 进度推进与 300 重下发串成可验证的流程终点，
  与 F1 `GuideStepDao`、F2 转发链衔接；状态读写经 dao 具名入口与既有 `FinishBattleCommand`
  命令体，可用全库 grep 复核；`process` 级 + 全局 actor 单线程零额外加锁，
  无新增命令类、无第二个 msgId 认领者；S21–S28 各有具名测试或源码语义锁。
- 局限 / 坑点：
  - SHALL NOT 把 `aw` / `hasDisplayAward` 移进循环内每玩家重置：D5 原件跨玩家累积，
    照抄是可观察行为，SHALL NOT 静默修正。
  - SHALL NOT 让 `exp` 填 `awardlist` 或置 `hasDisplayAward`：C++ `exp` 只 `CheckUpgrade`
    + `SynUserLvInfo`，S26 锁「仅 exp>0 时零 302 下发」。
  - SHALL NOT 用 `FinishBattleCommand` 的 SS 连接 `ctx` 当 GS `gateCtx` 发 24581：
    D4 自行组包经 `GATE_SERVER` 通道。
  - SHALL NOT 自造 `runeid` / `skinid` 仓储或 `SynCurGold` / `SynCurDiamond` /
    `SynUserLvInfo` 资源同步下发（【待确认】1 / 2）。
  - SHALL NOT 因 D7 精确化就顺手删掉 16434 / `NotifySSGuideBattleEnd` 待确认断言或协议冻结断言。
  - SHALL NOT 把 `GuideBattleSettlementService` 的状态读写上移到连接线程路径，
    也 SHALL NOT 改 `FinishBattleCommand` / `BattleManager` / 泛型结算主链（S28）。
  - 同名类泛滥：本主题涉及 `MessageHandler` / `MessageDeserializer` /
    `SimpleMessageHandler` / `SerializerFactory` 各有 2~3 份，导包前 SHALL 先确认全限定名；
    `GuideAwardCfg` 与 `GuideAward`(proto 生成类) 名称相近、层次不同。
  - `battle.getPlayers()` 是 `Set<Long>` 无序而 C++ `GetUserMap()` 有序，属已知形态差异，
    SHALL NOT 自造排序结构。
  - 结构变更（新增类、改 `configure` / `implements`）按停服更新发布，SHALL NOT 走热更 patch。

## Java 迁移提示

- 改动文件清单（本轮，供复查；`git status --short` 实证已落地）：
  - 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/GuideAwardCfg.java`
  - 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/GuideAwardCfgManager.java`
  - 新增 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/GuideBattleSettlementService.java`
  - 新增资源 `central-server/src/main/resources/CSBattleMgr/CS_Award.xml`（对齐 C++ 原件，UTF-8 无 BOM、LF）
  - 改 `.../config/cs/CsConfigConsts.java`（`GUIDE_AWARD_CFG_PATH`）
  - 改 `.../battle/BattleSettlementService.java`（按 `BattleType.Guide1` 分流 + `configureGuideSettlement`）
  - 改 `.../bootstrap/CentralRuntimeBootstrap.java`（显式 `new` + `configure` 装配，`:319-325`）
  - 改三处既有语义锁 `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/GuideBattleEntryContractTest.java`
    的 S6、`service/GuideLoginContractTest.java` 的 S12、
    `service/GuideStepCompletionContractTest.java` 的 S20（D7 精确化，
    16434 / `NotifySSGuideBattleEnd` 待确认断言不动）
  - 新增测试 `config/cs/GuideAwardCfgManagerTest.java`（S23）、
    `battle/GuideBattleSettlementServiceTest.java`（S21/S22/S24/S25/S26/S27）、
    `battle/GuideBattleAwardContractTest.java`（S28）
- 复用边界：SHALL NOT 改 `.proto` 字段与 msgId、SHALL NOT 新建独立
  `@MessageHandler(302)` / `@MessageHandler(300)` 或第二个 8195 / 8240 认领者、
  SHALL NOT 动 F1 / F2 已归档主 spec 的既有 9 个 requirement、
  SHALL NOT 顺手重构 `GuideLoginService` 既有 300 组包形态或泛型结算主链、
  SHALL NOT 改 C++ / Unity 只读源。
- F4 / F5 SHALL 各开独立实施 change，SHALL NOT 与本段混批；
  归档前确认评估 change `audit-newbie-guide-battle-flow/tasks.md` 的知识库回写已完成。
- 归档与提交：openspec 归档（delta spec 同步 + `mv` 到 archive）与本地 commit 由主 agent
  单点执行；本文 SHALL NOT 代勾 tasks 4.3 / 4.4、SHALL NOT 写成「已归档 / 全链路已验证」，
  也 SHALL NOT 执行 `git push`。cs 目录无对照表，按约定不预造空文档。

## 【待确认】

以下 4 条**对抗验证未通过 / 未实证**，SHALL NOT 写成确定结论或「已闭环」：

1. **`runeid` / `skinid` 分支与 `SynCurGold` / `SynCurDiamond` / `SynUserLvInfo`
   资源同步下发无 Java 等价**：`CSGuideBattle.cpp:55/65/76/88-97` 的
   `SynCurGold` / `SynCurDiamond` / `SynUserLvInfo` / `AddRunes` 在 Java 侧无对应
   消息与消费点；`runeid` / `skinid` 在 `CS_Award.xml` 原件值恒 0 且 Java 侧无符文 /
   皮肤仓储（`CSGuideAward` 七字段里只有 `skinid` 连 C++ `CaculateResult` 都无消费分支）。
   本 change 只在 `GuideAwardCfg` 保留这两个配置字段，SHALL NOT 自造实现（D1 / A6）；
   `GuideBattleAwardContractTest.java:52-53` 的 forbidden 列表把 `AddRunes` /
   `SynCurGold` / `SynUserLvInfo` 锁为零消费项。真机 / 后续仓储补齐后再定。
2. **C++ `CheckUpgrade(exp)` 的升级逻辑在 Java `User.addExp` 中未实现**：
   `CSGuideBattle.cpp:75-76` 走 `CheckUpgrade(exp)` + `SynUserLvInfo()`，
   Java `user/model/User.java:171-188` 的 `addExp` 仅累加经验、无升级判定与
   `SynUserLvInfo` 等价下发（design `Context` 已登记）。S25 只锁「exp 增加 150」，
   SHALL NOT 自造升级服务或等级同步消息，SHALL NOT 写成「升级已对齐」。
3. **Unity 客户端对 `GuideAward`(302) 的解析与「直接跳购买英雄商城」表现未交叉验证**：
   `CSGuideBattle.cpp:32-33` 注释声明跳商城，但 `unity_lastwar/` 下 `.cs` 为 UTF-16 只读，
   bash `grep` 对该编码会漏命中；协议契约真相以
   `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto` 为准
   （A8 线格式冻结）。客户端如何按 `dtype` 三类解析 `awardlist`、拿到 302 后是否跳商城，
   本轮未做 Unity 侧只读核对，SHALL NOT 写成「客户端已对齐」。
4. **真机「引导战结束 → 302 奖励 → 300 重下发 → 重登进度」全流程与运行日志实证未跑**：
   这条链横跨 GC / GS / CS / SS 与 F1 300 登录下发、F2 的 8242 / 8231 闭环；
   C++ 侧 `DBPoster_UpdateUser(pUser)` 触发的是整用户数据落库，Java 侧等价落库实现为
   `guideStepDao.flushChanged(userId)` + `userStatusService.updateUserInfo(user)`
   （形态差异见「技术细节」末条）。`getPlayers()` 无序 vs `GetUserMap()` 有序、
   `bFlag` / `aw` 跨玩家累积在多真人真机场景的表现均未实证；Unity 真机全流程与运行日志
   实证 AI 无法代跑；`tasks.md` 4.3 / 4.4 未勾选，change 保持 ACTIVE 未归档。
   现有证据是 C++ 只读考古 + Java 源码 / 测试源码实证 + 语义锁判据，
   SHALL NOT 写成「真红已复现 / 全链路已验证 / 奖励已完整复刻」。

## 越界发现（本轮仅报告，未动手改）

1. **F4 / F5 属后续独立 change**：`eBattleEnd_Guide*` 结束链 /
   `OnMsgFromSS_AskUserGoHall` 双 `BattleStateChange` / `GuideKillsInfo`(301)（F4）、
   死协议销项与真机联调（F5）均不在本段范围，见评估 change `design.md` §实施拆分建议；
   `NotifySSGuideBattleEnd`(16434) / `GuideJumpToHall`(16407) / `AskUpdateGuideStep`(8225)
   空实现亦不补。
2. **C++ 整用户态落库与 Java 单表写回 + 用户资源更新的形态差异**：
   `CSGuideBattle.cpp:108` 走 `DBPoster_UpdateUser(pUser)`，C++ 侧由 `GetCurtGuideInfo`
   生成整用户数据 update 序列中的一条；Java 无等价的整用户态落库入口，本 change 以
   `GuideStepDao.flushChanged(userId)` 复刻可观察的「标脏进度串写回」并以
   `updateUserInfo(user)` 写回资源（与 F2 `details/09`【待确认】4 同源），
   处置属后续 change（与【待确认】4 联动），SHALL NOT 借机扩大到登录链重构。
3. **原件两处 copy-paste 痕迹（仅登记，不改语义）**：`CSGuideBattle.cpp:94` 的 `runeid`
   分支 `set_idxn(award.heroid)` 误填 heroid；`:100` 的内层 `bool bFlag` 遮蔽外层
   302 门控。两处均为 C++ 第一方源码形态，本 change 不复制遮蔽结构、不移植恒 0 分支。
4. **`EGuideAward` 枚举与 proto `GuideAward.dtype` 三值口径不同源**：
   `FBAll_Const.h:3408-3414` 的 `eAward_None/Gold/Diamond/Other` 与
   `GSToGC.proto:276-281` 的 `type_gold=1/type_diamond=2/type_goodsid=3` 语义相近但
   枚举值不同；`CaculateResult` 实际用的是 proto `dtype`，`EGuideAward` 本轮仅登记，
   SHALL NOT 据此改 Java `awardEntry(...)` 的类型实参。
5. **协议契约与 GS 转发框架属 `proto` / `gs` token**：`GSToGC.proto` 的 302 / 300
   字段与 msgId 真相在 `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/`
   （按 `.codebuddy/rules/移植文档沉淀规则.md` 第 0 节，协议契约归
   `docs/cppToJava/servers/common/`），`CSToGS.OrderPostToGC` 的 GS 转发通用机制归
   `docs/cppToJava/servers/gate/`；本文只引用不回写。本服目录无
   `08-Java迁移代码对照表.md`，按约定不预造空文档。
6. **Unity 客户端只读侧**：`unity_lastwar/` 下 `.cs` 为 UTF-16，本轮未做交叉验证，
   SHALL NOT 写入；详见【待确认】3。
7. **归档历史文字冻结**：F1 / F2 归档 change 与主 spec `cs-guide-battle-creation-entry`
   的 S6 正文按「只增不改」冻结，D7 只改现行语义锁测试，不动归档文字
   （design D7 / `tasks.md 3.3` 已核对）。

## 源码定位

C++（只读，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，本轮实测行号）：

- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:289-316`（`OnFinish`，`:296` 虚调用 `CaculateResult`）、`:318-`（基类 `CaculateResult` 泛型分发）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.h:59`（`virtual void CaculateResult`）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSGuideBattle.cpp:32-115`（`CCSGuideBattle::CaculateResult`，`:32-33` 注释、`:36-37` 循环外 `aw`/`bFlag`、`:108` 存盘、`:109-112` 下发 302）、`CSGuideBattle.h:21`（声明）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserCfgMgr.cpp:327`（启动加载调用点）、`:824-865`（`LoadGuideBattleEndAward`）、`:873-880`（`GetGuideAwardInfo`）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSCfgMgr.h:187`（`GetGuideAwardInfo` 声明）、`:233`（`LoadGuideBattleEndAward` 声明）、`:262`（`m_GuideEndAward` 表）
- `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:3578-3590`（`CSGuideAward` 七字段）、`:3408-3414`（`EGuideAward`）
- `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSBattleMgr/CS_Award.xml:1-12`（`info mapid=1000` 七节点）
- `C:/lastWar/Server_2015021/cpp_lastwar/ThirdFunc/ProtoFile/GSToGC.proto:165/167`（300 / 302 枚举）、`:266-271`（`GuideCSStepInfo`）、`:273-288`（`GuideAward`）

Java（路径以 `java_last-war/` 为根，`git status --short` 与全库 grep 复核）：

- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/GuideAwardCfg.java`、`config/cs/GuideAwardCfgManager.java`、`config/cs/CsConfigConsts.java`
- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/GuideBattleSettlementService.java:78-199`、`battle/BattleSettlementService.java:49-90`
- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/FinishBattleCommand.java:19-83`（既有，未改）、`battle/BattleManager.java:252-291`（既有，未改）
- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java:319-325`
- `central-server/src/main/resources/CSBattleMgr/CS_Award.xml`
- `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/config/cs/GuideAwardCfgManagerTest.java`、`battle/GuideBattleSettlementServiceTest.java`、`battle/GuideBattleAwardContractTest.java`、`GuideBattleEntryContractTest.java`、`service/GuideLoginContractTest.java`、`service/GuideStepCompletionContractTest.java`

OpenSpec / 文档：

- `openspec/changes/port-cpp-guide-battle-award/`（`proposal.md` / `design.md` / `tasks.md` / `specs/newbie-guide-progress/spec.md`）
- `openspec/changes/audit-newbie-guide-battle-flow/`（G4 缺口定义、F1–F5 拆分建议）
- `openspec/changes/archive/2026-12-22-port-cpp-newbie-guide-progress/`（F1 归档，历史文字冻结）
- `openspec/changes/archive/2026-12-22-port-cpp-guide-step-completion/`（F2 归档，历史文字冻结）
- 交叉引用：`docs/cppToJava/servers/central/details/08-引导进度-新号教学进度链与顶号保护.md`（F1 进度状态与 dao 具名入口）、`docs/cppToJava/servers/central/details/09-引导进度-8242步骤完成与8231消费侧落库.md`（F2 标脏→落库闭环与 D7 同款精确化）、`docs/cppToJava/servers/central/details/03-引导战-CS建战入口与发号归属.md`（8240 建战入口与 8195 转发形态）、`docs/cppToJava/servers/central/00-索引.md`（本条登记处）
