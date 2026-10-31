# 02 - Battle 主循环：battleId 来源与 CS↔SS 建战 ID 对账

> 2026-10-30 沉淀。本轮为**纯考古结论**（无代码改动），用于回答「Java 为什么有两条 battleId 来源、
> 是不是因为没移植 C++ 逻辑」。

---

## 1. 背景与范围

- **要解释的问题**：一场战斗的 `battleId` 在 C++ 里由谁分配、怎么下发、怎么跨进程对账；
  Java 现状与之差在哪，这些差是「刻意工程化」还是「移植缺口」。
- **本文覆盖**：
  - C++ `CentralServer(CS)` 侧 `battleId` 的生成与下发主链（匹配 / 房间 / 引导三条入口）
  - C++ `SceneServer(SS)` 侧 `battleId` 的消费方式（是否本地生成）
  - C++ `SSToCS::SyncAllBattleInfo` 重连对账（续号 + 孤儿战斗清理）
  - Java 两侧现状与三处自造逻辑的定位
- **本文不覆盖**：
  - battle 内 `objguid` / 效果实例 ID 的分配（见 `02-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）
  - `FinishBattle` 结算链（见 `08-Java迁移代码对照表.md` §2.1 与
    `details/01-消息与线程模型-CS到SS到CS协议主链、支线与迁移收敛.md`）
  - `CSBattleMgr_GCMsg.cpp:106 AskAddRoom(pMsg->battleid())` 里「客户端房间号」的语义（未追）

---

## 2. 结论摘要

1. **C++ 的 battleId 只有一个生成器，且只在 CS**：`CCSBattleMgr::GenerateBattleID()` =
   `++m_un64MaxBattleID`（`CentralServer/CSBattleMgr/CSBattleMgr.h:41`），初值 **0**
   （`CSBattleMgr.cpp:21` 构造函数）⇒ 现网第一个 battleId = 1。
2. **三个调用点共用一个计数器**（全仓仅此三处）：匹配 `CSBattleMgr_AskHandler.cpp:33`、
   房间 `CSBattleMgr_AskHandler.cpp:280`、引导 `CSUserMgr_GCGuideMsg.cpp:87`。
   匹配/房间/引导只是 `EBattleType` 不同，**不各起一套号段**。
3. **C++ 的 SS 从不生成 battleId**：`OnMsgFromCS_CreateBattle`（`SSBattleMgr_CSMsg.cpp:26`）
   直接取 `pCreateBattle->battleid()`（`:38/:48/:52/:212`），重复则打 ELOG 告警并返回（`:38-40`）；
   引导战 `eBattleType_Guide1` 也走这条（`:46-48`），没有本地分支。
4. **C++ 有跨进程续号对账**：SS（重）连后推 `SSToCS::SyncAllBattleInfo{playbattle[], maxbattleid}`
   （`SSBattleMgr_MsgPoster.cpp:17-36`，由 `SSBattleMgr.cpp:121-122` 的 `EVT_SS2CS_SyncAllGameInfo` 触发），
   CS 侧 `OnMsgFromSS_AllBattleInfo`（`CSBattleMgr_SSMsg.cpp:14-50`）做两件事：
   `if (maxbattleid > m_un64MaxBattleID) m_un64MaxBattleID = maxbattleid`（`:42-45`）+ 孤儿战斗
   `OnFinish(NULL)` 清理（`:35-40`）。
5. **Java 的 battleId 其实是「两个生成器」，都在 CS，不在 SS**：
   `central-server` 的 `BattleManager.java:52`（`AtomicLong(1000)`，`:92 incrementAndGet()`，房战）与
   `MatchmakingService.java:69`（`AtomicLong(System.currentTimeMillis())`，`:542 incrementAndGet()`，匹配）。
   二者互不知晓，靠「1000 段 vs 时间戳段」的**取值巧合**避免撞号。
6. **`EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator` 不是来源**：
   它只有 `updateAndGet(cur -> Math.max(cur, battleId))`（`:69`），从不 `incrementAndGet()` 产号，
   只被 CS 下发值拉高（防止后续本地兜底号落到下发号段内）。
7. **Java 有两处 C++ 不存在的本地兜底建战**，是对账缺失的止血而非移植：
   `BattleService.java:168-175`（`ensureBattleForEnter`，默认 1002 图占位战斗）与
   `EnhancedBattleSessionManager.java:517-520`（EnterBattle 早于 CreateBattle 时占位 session）。
8. **`SSToCS::SyncAllBattleInfo` 在 Java 全库零命中**（grep `SyncAllBattleInfo|maxBattleId` 无结果），
   即「续号 + 孤儿清理」这条通道**完全没有移植**。

---

## 3. 关键类与职责

| 侧 | 类 | 职责 |
|---|---|---|
| CS | `CCSBattleMgr`（`CSBattleMgr.h/.cpp`） | 持有 `m_un64MaxBattleID` 与 `m_cAllBattleMap`；唯一 ID 生成器 `GenerateBattleID()`；处理 SS 上报的 `AllBattleInfo` 对账 |
| CS | `CCSBattle` / `CCSGuideBattle` | 一场战斗的 CS 侧镜像；构造时接收 `battleId`（`CSBattle.cpp:26`），`Start()` 里把 `battleid` 写进下发的 `CSToSS::CreateBattle`（`:93`，另见 `CSBattle_MsgPoster.cpp:32/40`） |
| SS | `CSSBattleMgr`（`SSBattleMgr.h/.cpp`） | 只消费 CS 下发的 battleId；`OnEvent` 里响应 `EVT_SS2CS_SyncAllGameInfo` 推对账消息 |
| SS | `CSSBattle` / `CSSGuideBattle` | 单场战斗；battleId 由构造参数传入（`SSBattleMgr_CSMsg.cpp:48/52`） |
| SS | `BattleLogicThreadActor`（`BattleLogicThreadActor.cpp`） | 按 `battleid` 做 actor 归属：`Assert(m_BattleID2ActorIDMap.find(battleid)==end())`（`:54`）+ `insert`（`:80`）——**battleId 是 SS 内部路由键**，不是 SS 自己造的 |
| Java CS | `BattleManager` / `MatchmakingService` | 各自持一个 `AtomicLong` 生成 battleId，再 `CSToSS.CreateBattle.setBattleid(...)` 下发 |
| Java SS | `BattleMessageService` / `EnhancedBattleSessionManager` | 收 CS 下发的 CreateBattle；`battleId<=0` 直接拒绝（`BattleMessageService.java:49-54`） |

---

## 4. 核心函数与调用链

### 4.1 C++ 建战主链（CS 分配 → SS 消费）

```
[CS] 匹配成功 OnBattleMached        CSBattleMgr_AskHandler.cpp:31-38
     房间开战                        CSBattleMgr_AskHandler.cpp:280-283
     引导进入                        CSUserMgr_GCGuideMsg.cpp:87-90
   → new CCSBattle/CCSGuideBattle(..., GenerateBattleID(), ...)   ← 唯一产号点
   → m_cAllBattleMap.insert(battleId, pBattle)  +  pBattle->Start()
   → piSSInfo->AddBattleNum(1)                  （匹配 :36 / 房间 :283；引导 :87-90 未见此调用）
   → CSBattle::Start() 内 set_battleid(m_BattleID) → CSToSS::CreateBattle    CSBattle.cpp:93
                                                                              ↓
[SS] BattleLogicThreadActor 按 battleid 选 actor           BattleLogicThreadActor.cpp:46-80
   → OnMsgFromCS_CreateBattle                              SSBattleMgr_CSMsg.cpp:26
      · GetBattle(battleid) != NULL → ELOG 告警 + return                :38-40
      · battletype==Guide1 → new CSSGuideBattle(battleid,...)           :46-48
      · 其它               → new CSSBattle(this, type, battleid)         :52
      · LoadMapData(mapid) 失败 → 清理                                   :59
      · 逐个 userinfo 建 SBattleUserInfo                                 :65-110
   → SSToCS::CreateBattleResponse{battleid}                             :211-212
   → 逐个邀请玩家（SSToCS 邀请消息带 battleid）                          :217-221
```

### 4.2 C++ 重连对账主链

```
[SS] OnEvent(EVT_SS2CS_SyncAllGameInfo)                    SSBattleMgr.cpp:121-122
   → PostMsgToCS_SyncAllBattleInfo()                       SSBattleMgr_MsgPoster.cpp:17-36
       遍历 m_cAllBattleMap：maxbattleId = max(全部 battleID)（不只是活着的）
                            playbattle 只加 GetBattleState()==eSSBS_Playing 的
   → SSToCS::SyncAllBattleInfo{playbattle[], maxbattleid}（proto: SSToCS.proto:252-257）
                                                                              ↓
[CS] OnMsgFromSS_AllBattleInfo                             CSBattleMgr_SSMsg.cpp:14-50
     1. 收集本 CS 上挂在该 SS 的全部 battle
     2. 去掉 SS 仍活着的（playbattle 命中的）                              :31-33
     3. 剩下的 → OnFinish(NULL) + erase + delete                           :35-40
     4. if (maxbattleid > m_un64MaxBattleID) m_un64MaxBattleID = maxbattleid :42-45
     5. piSSInfo->SetSSNetState(eSNS_Free)                                 :47
```

### 4.3 Java 现状主链

```
[CS] BattleManager.createBattle(...)        BattleManager.java:90-111
       battleId = battleIdGenerator.incrementAndGet()   // AtomicLong(1000)，:52/:92
     MatchmakingService 匹配成功            MatchmakingService.java:540-548
       battleId = battleIdGenerator.incrementAndGet()   // AtomicLong(currentTimeMillis)，:69/:542
   → notifySceneServerCreateBattle / sendCreateBattleToScene  (.setBattleid(battleId))
                                                                              ↓
[SS] BattleMessageService 收 CreateBattle    BattleMessageService.java:49-62
       battleId<=0 → logger.error + sendCreateBattleResponse(-1,false) + return
   → EnhancedBattleSessionManager.createBattleWithId(battleId, ...)          :63
       battleIdGenerator.updateAndGet(max)      // 只拉高，不产号           :69

[SS] 自造兜底（C++ 无）
   BattleService.ensureBattleForEnter            BattleService.java:168-175   // 占位战斗，默认 1002 图
   EnterBattle 早于 CreateBattle                 EnhancedBattleSessionManager.java:517-520
                                                 // 占位 session，MATCH/1002/10
```

---

## 5. 算法语义 / 技术细节

1. **`GenerateBattleID()` 是「前自增 + 进程内内存计数」**：`++m_un64MaxBattleID` 从 0 起，
   所以第一个 ID 是 1，且**没有原子性保护**（CS 逻辑跑在自身单线程模型上，C++ 侧无需原子）。
   Java 用 `AtomicLong` 是等价的工程化替换，不算偏差。
2. **对账里的 `maxbattleid` 取的是「SS 上见过的最大 battleId」，不是「CS 当前计数」**：
   目的是让 **CS 重启后计数归零**时能立刻被 SS 拉回高位，避免给新战斗发出已被占用的号。
   这是 C++ 对「CS 计数只存在内存里」这一弱点的补丁。
3. **`playbattle` 只报 `eSSBS_Playing`**：CS 用它区分「SS 上还活着的战斗」，差集即孤儿战斗。
   注意 CS 侧 delete 的是**自己 map 里、SS 上没有的**，方向是「CS 清自己的账」，不是让 SS 补建。
4. **battleId 在 SS 侧还是 actor 路由键**：`m_BattleID2ActorIDMap`（`BattleLogicThreadActor.cpp:54/80`），
   且建战处有 `Assert(尚未存在)` ⇒ **同一个 battleId 在 SS 上重复到达是硬错误**，
   这也解释了为什么 C++ 不允许 SS 自己猜一个号。
5. **Java 两处兜底的触发条件本质是「时序竞争」**：
   `EnhancedBattleSessionManager.java:509-512` 的注释已写明——若 EnterBattle 被
   `userToBattle` 预检拦截，会导致 `joinBattle` 永不执行、`TrySelectHero` 永远超时。
   兜底是「先让流程跑起来」，代价是**造出一个 CS 侧不存在的 battleId 战斗**。

---

## 6. 为什么这样设计

- **单点分配**：battleId 同时被 CS（`m_cAllBattleMap`）、SS（actor 路由 + `m_cAllBattleMap`）、
  GS/GC（进入战斗、选英雄、结算都带 battleId）三方当作主键。多进程各自产号必然撞号，
  所以 C++ 把它收敛到「建战发起人 CS」单点分配，SS 只做消费者。
  *可推断为*：这与项目里 `objguid` 由 per-battle 分配的思路一致——**谁建谁发号**。
- **对账消息**：CS 的计数器没有持久化（只有内存 `UINT64`），一旦 CS 重启，
  计数从 0 重新开始，而 SS 可能仍持有旧战斗。对账是最小成本的「续号 + 清孤儿」方案，
  不需要引入外部发号器 / DB 序列。
- **SS 侧 `m_un64MaxBattleID` 是死字段**：`SSBattleMgr.cpp:25` 初始化为 1，
  全仓除该行与 `.h:29` 声明外**无任何使用点**。可推断为历史上「SS 也曾想自己发号」的残留，
  最终设计选了 CS 单点。**移植时不要照抄这个字段。**

---

## 7. 优点 / 局限 / 坑点

**优点**
- 单一生成器 + 单一消费点，语义极简，SS 不需要任何发号状态。
- 对账消息同时解决续号与孤儿清理，一次上报两用。

**局限 / 坑点**
- CS 计数不持久化：若 SS 比 CS 先连、或 SS 上恰好没有战斗，`maxbattleid` 拿不到高位值，
  续号保护就失效（C++ 既有弱点，未见其它兜底）。
- 引导战 `CSUserMgr_GCGuideMsg.cpp:87-90` 建完后**没有** `AddBattleNum(1)`（匹配/房间都有），
  疑似 C++ 遗漏，会低估 SS 负载数——**与 battleId 无关，仅顺带记录**。

**Java 侧的坑**
- 两个生成器互不相干，值域分离靠 `1000` 与 `System.currentTimeMillis()` 的巧合；
  任一处改起点都可能撞号，且**两侧 map 若将来合并就会直接冲突**。
- 两处兜底建出的战斗在 CS 侧没有 `Battle` 记录 ⇒ 后续 `FinishBattle` / 结算 / 统计可能对不上账。
- 无对账通道 ⇒ SS 重启后 CS 侧孤儿战斗无人清理，CS 重启后 battleId 也不续号。

---

## 8. Java 迁移提示

> 本轮只做考古，未实施。以下为**建议对齐目标**，是否开工由后续 change 决定。

1. **CS 侧收敛为单一发号器**：把 `BattleManager`（房战）与 `MatchmakingService`（匹配）的两个
   `AtomicLong` 合并为一个进程级 bean（对齐 `GenerateBattleID()` 单计数器语义）；
   引导战若也要建战，同样走这一个发号器。
2. **SS 侧删除发号能力**：`EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator`
   连同 `:69` 的 `updateAndGet` 一起删除（它目前只服务两处兜底）。
3. **补 `SSToCS::SyncAllBattleInfo` 对账**：SS 侧上报 `{playbattle[], maxbattleid}`，
   CS 侧做「续号 + 孤儿 `OnFinish(NULL)`」两步，对齐 `CSBattleMgr_SSMsg.cpp:35-45`。
4. **兜底只能在第 3 步之后才删**：`BattleService.java:168-175` 与
   `EnhancedBattleSessionManager.java:517-520` 是对账缺失的止血，
   **先补对账与建战时序保证，再删兜底**，否则 EnterBattle 早于 CreateBattle 会直接 hung
   （现网表现就是 `TrySelectHero` 超时）。
5. **不要移植 `CSSBattleMgr::m_un64MaxBattleID`**（死字段，见 §6）。

---

## 9. 【待确认】

- **是否存在第四条建战入口**：本轮 grep `new CSSBattle|new CCSGuideBattle` 全仓只有
  `SSBattleMgr_CSMsg.cpp:48/52` 两处（SS 侧），CS 侧建战入口只找到匹配 / 房间 / 引导三处。
  可推断为「无其它入口」，但未穷尽 `GS` 直连 SS 建战的可能路径。
- **引导战少调 `AddBattleNum(1)`** 是否真为 C++ 遗漏，未验证其对负载统计的实际影响。
- **`CSBattleMgr_GCMsg.cpp:106 AskAddRoom(pMsg->battleid())`** 里的 `battleid` 来自客户端房间请求，
  与本文的「CS 生成 battleId」不是同一条链，语义未追。

---

## 10. 源码定位

### C++（只读原件）

| 事实 | 位置 |
|---|---|
| 唯一生成器 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.h:41` |
| 计数初值 0 | `.../CSBattleMgr.cpp:21` |
| 匹配建战产号 | `.../CSBattleMgr_AskHandler.cpp:33-36` |
| 房间建战产号 | `.../CSBattleMgr_AskHandler.cpp:280-283` |
| 引导建战产号 | `.../CSUserMgr_GCGuideMsg.cpp:87-90` |
| battleId 下发 | `.../CSBattle.cpp:26`（赋值）、`:93`（`set_battleid`）、`CSBattle_MsgPoster.cpp:32/40` |
| SS 消费建战 | `.../SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:26/38-40/46-52/59/211-221` |
| SS actor 路由键 | `.../SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:46/54/80` |
| SS 推对账 | `.../SceneServer/SSBattleMgr/SSBattleMgr.cpp:121-122` → `SSBattleMgr_MsgPoster.cpp:17-36` |
| CS 收对账 | `.../CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`（续号 `:42-45`，清孤儿 `:35-40`） |
| 死字段（勿移植） | `.../SceneServer/SSBattleMgr/SSBattleMgr.cpp:25` + `SSBattleMgr.h:29` |
| proto 定义 | `.../ThirdFunc/ProtoFile/SSToCS.proto:252-257`（`SyncAllBattleInfo`）、`:259-262`（`CreateBattleResponse`） |

### Java

| 事实 | 位置 |
|---|---|
| CS 房战发号 | `central-server/.../battle/BattleManager.java:52`、`:92`、`:111` → `:374` |
| CS 匹配发号 | `central-server/.../service/MatchmakingService.java:69`、`:542`、`:649-655` |
| SS 收建战 | `scene-server/.../service/BattleMessageService.java:49-62` |
| SS 建 session | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:63-69` |
| SS 非产号计数器 | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:41` |
| 自造兜底 1 | `scene-server/.../battle/service/BattleService.java:168-175` |
| 自造兜底 2 | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:509-520` |
| 对账缺失 | 全库 grep `SyncAllBattleInfo|maxBattleId` 零命中（**2026-10-31 已过期，见 §11.2**：对账通道已实现） |

## 11. 追加记录（2026-10-31）

> 本节为**追加**：上文 §2 / §6 / §8 / §9 / §10 的原文一律**保留未改**。上文写于 2026-10-30，
> 其中若干条已被后续 change 落地、或被代码演进推翻，阅读时须按本节折算。**不改代码**。

### 11.1 change `remove-dead-battle-id-generator`：SS 侧「非产号计数器」已删除

**C++ 侧复核**（本轮实测，行号均 `grep -n` 核对；检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`）

| 事实 | C++ 原件（绝对路径） | 结论 |
|---|---|---|
| SS 侧水位字段 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr.cpp:25` 构造初始化 `m_un64MaxBattleID(1)`；`SSBattleMgr.h:29` 声明 | 全 `SceneServer/` **仅此两处、无任何更新点** ⇒ C++ 死字段，与 §6 一致，**移植时不可照抄** |
| 上报 CS 的 `maxbattleid` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:25-34` | 每次遍历 `m_cAllBattleMap` **现算**（`:25` 比较 / `:27` 取值 / `:34` `set_maxbattleid`），**不读**水位字段 |
| 唯一发号器 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.h:41` | `GenerateBattleID() { return ++m_un64MaxBattleID; }`，与 §2 结论 1 一致 |
| CS 续号 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:42-44` | `if (pRecvMsg->maxbattleid()>m_un64MaxBattleID) m_un64MaxBattleID = pRecvMsg->maxbattleid();`，与 §2 结论 4 一致 |

**Java 改动**（change `remove-dead-battle-id-generator`，**已实施待归档**；**无 C++ 语义变更**，按规则第 4 节**不同步 details**，登记见 `08-Java迁移代码对照表.md` §16.1）：

- 删除 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/EnhancedBattleSessionManager.java` 原 `:48` 的 `private static final AtomicLong BATTLE_ID_GENERATOR = new AtomicLong(1000);`（含其上「战斗ID生成器」注释）；
- 删除原 `:71` `createBattleWithId` 开头的 `BATTLE_ID_GENERATOR.updateAndGet(cur -> Math.max(cur, battleId));`；
- 删除因此不再使用的 `import java.util.concurrent.atomic.AtomicLong;`。
- 删除前实测：该字段在全库 `src/main` 与 `src/test` **零读取点**（`git grep -n BATTLE_ID_GENERATOR HEAD -- '*/src/test/*'` 亦零命中；`git diff` 实测只含上述三处删除）。
- scene-server 模块 `mvn test` 通过（1014 用例）。

⇒ 本文 §8 迁移建议 2「SS 侧删除发号能力」**已落地**；§2 结论 6、§6 末段、§10「SS 非产号计数器」三处描述的对象已不存在。

### 11.2 【文档与代码不符，仅报告、未改代码】上文 §2 结论 5 / 结论 8 与 §8 建议 1、3 已被代码演进推翻

1. **§2 结论 5「两个互不相干的 `AtomicLong`」已不成立**：`BattleManager.java:52` 的 battleId 计数器已换成注入的
   `BattleIdGenerator` bean（`BattleManager.java:54` 字段 / `:93 battleIdGenerator.next()`），
   `MatchmakingService.java:64` 字段 / `:544 battleIdGenerator.next()` 用的是**同一个**
   `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/BattleIdGenerator.java`
   （`@Component("central-battleIdGenerator") :19`，内部唯一 `AtomicLong maxBattleId = new AtomicLong(0) :22`，与 C++ 初值 0 对齐）。
   ⇒ §8 建议 1「CS 收敛为单一发号器」**已落地**；`BattleManager.java:56` 余下的 `roomIdGenerator` 是**房间号**，与 battleId 无关。
2. **§2 结论 8「`SyncAllBattleInfo` 在 Java 全库零命中」已不成立**：对账通道已实现——
   SS 侧 `scene-server/.../battle/service/BattleSyncAllBattleInfoService.java`（`SceneServerConnector.java:34` 注入）；
   CS 侧 `central-server/.../handler/SyncAllBattleInfoHandler.java`（`:25` `@MessageHandler` 注册、`:32` 注入）
   → `central-server/.../battle/BattleReconciliationService.java`（`:43 reconcile(List<Long> playBattle, long maxBattleId)`、`:45 battleIdGenerator.raiseTo(maxBattleId)`）；
   反序列化注册见 `CentralServerDeserializerConfig.java:36-38`。⇒ §8 建议 3「补 `SSToCS::SyncAllBattleInfo` 对账」**已落地**。
3. **§10 Java 表行号已漂移**：`BattleManager.java:52/:92` → 现 `:54/:93`；`MatchmakingService.java:69/:542` → 现 `:64/:544`；
   `EnhancedBattleSessionManager.java:41/:69` → 该字段已删除（见 §11.1）；「对账缺失」一行应读作「已实现，见 §11.2」。

> 以上均为**文档滞后**，不是代码缺陷。按「不改代码、不改写既有结论」的边界，本节只做追加标注。

### 11.3 仍未处理 / 本 change 未覆盖

- §8 建议 4 的两处自造兜底建战，已由 change `align-cpp-reject-duplicate-create-battle` 删除
  （`BattleService.ensureBattleForEnter:161-162` 返回 null、`EnhancedBattleSessionManager.submitBattleMessage:499-501` 拒绝，见 `08-Java迁移代码对照表.md` §16.1）；
  其「先补对账再删兜底」的次序前提（对账通道存在）由 §11.2 满足。
- `BattleService.ensureBattleForEnter` 方法名与「不再兜底创建」的语义相反，**仍未改名**（`08` §16.4 越界发现①，未改）。
- §9 的三条【待确认】（第四条建战入口 / 引导战少调 `AddBattleNum` / `AskAddRoom` 的 battleid 语义）仍有效。

### 11.4 【待确认】（本轮新增）

1. **对账通道只验证到「已装配」，未验证端到端真跑过**：本轮只 grep 到 SS/CS 两侧的类、注入点、反序列化注册与单测，
   **没查触发时机**（对齐 C++ `SSBattleMgr.cpp:121-122` 的 `EVT_SS2CS_SyncAllGameInfo` 的 Java 触发点），
   也没有运行日志实证；是否真在现网跑通属未确认。
2. `BattleIdGenerator` 的 `raiseTo` 只升不降与 C++ `:42-44` 一致，但 **CS 重启后计数归零、SS 先连时能否拿到高位值**未实证。

### 11.5 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| SS 死水位字段（勿移植） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr.cpp:25`、`SSBattleMgr.h:29` |
| `maxbattleid` 现算 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:25-34` |
| 唯一发号器 / 续号 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.h:41`、`CSBattleMgr_SSMsg.cpp:42-44` |
| Java 已删的 SS 计数器 | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java`（原 `:48` / `:71`，工作区已删、未 commit） |
| Java 单一发号器 | `central-server/.../battle/BattleIdGenerator.java:19-22`；取号 `BattleManager.java:93`、`MatchmakingService.java:544` |
| Java 对账通道 | `scene-server/.../battle/service/BattleSyncAllBattleInfoService.java`；`central-server/.../handler/SyncAllBattleInfoHandler.java:25/32` → `BattleReconciliationService.java:43/45` |
