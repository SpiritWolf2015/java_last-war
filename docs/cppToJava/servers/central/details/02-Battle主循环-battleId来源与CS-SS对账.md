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
  - battle 内 `objguid` / 效果实例 ID 的分配（见 `02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`）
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
   （**2026-10-31 更正：已被代码推翻** —— CS 侧已收敛为单一发号器 bean
   `central-server/.../battle/BattleIdGenerator.java:19-20`（`@Component("central-battleIdGenerator")`），
   由 `BattleManager.java:93` 与 `MatchmakingService.java:544` 共用；scene 侧 `AtomicLong` 水位已于
   2026-10-31 删除（change `remove-dead-battle-id-generator`）。详见 §11.2 / §12，原文保留作历史记录。）
6. **`EnhancedBattleSessionManager.java:41` 的 `battleIdGenerator` 不是来源**：
   它只有 `updateAndGet(cur -> Math.max(cur, battleId))`（`:69`），从不 `incrementAndGet()` 产号，
   只被 CS 下发值拉高（防止后续本地兜底号落到下发号段内）。
7. **Java 有两处 C++ 不存在的本地兜底建战**，是对账缺失的止血而非移植：
   `BattleService.java:168-175`（`ensureBattleForEnter`，默认 1002 图占位战斗）与
   `EnhancedBattleSessionManager.java:517-520`（EnterBattle 早于 CreateBattle 时占位 session）。
8. **`SSToCS::SyncAllBattleInfo` 在 Java 全库零命中**（grep `SyncAllBattleInfo|maxBattleId` 无结果），
   即「续号 + 孤儿清理」这条通道**完全没有移植**。
   （**2026-10-31 更正：已被代码推翻** —— 链路已实现且有运行日志实证：scene 侧
   `BattleSyncAllBattleInfoService` + `SceneServerConnector.onConnected` 建链/重连时上报；CS 侧
   `central-server/.../handler/SyncAllBattleInfoHandler.java:25-32`（msgId=8229）→
   `BattleReconciliationService.java:43/45 raiseTo(...)`。**触发时机已对齐 C++**（见 §12）；
   但**内容口径对齐的是 C++ 的死实现**，属已登记偏差（见 §12.3）。原文保留作历史记录。）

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

> **2026-10-31 更正**：下面这条是 C++ 的**死实现**链路（触发者 `CSSBattleMgr::OnEvent` 全库零调用点），
> C++ **实际生效**的是 `SSWorkThreadMgr.cpp:274-277`（只发 `maxbattleid=0`、不填 `playbattle`）。
> Java 对齐的是下面这条死实现。**不要据此认为 C++ 现网按此工作**，详见 §12。原文保留未改。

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
| SS 推对账（**死实现**，见 §12） | `.../SceneServer/SSBattleMgr/SSBattleMgr.cpp:121-122` → `SSBattleMgr_MsgPoster.cpp:17-36`（**2026-10-31 更正：此路径零调用点**；实际生效的是 `SSWorkThreadMgr.cpp:274-277`，`set_maxbattleid(0)` @`:276` 且不填 `playbattle`） |
| CS 收对账 | `.../CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`（续号 `:42-45`，清孤儿 `:35-40`）（**2026-10-31 更正：此处理器是活的**，注册于 `CSBattleMgr.cpp:355`；因 SS 恒发空 `playbattle`，现网实际效果是「清该 SS 名下**全部**战斗」，见 §12.5） |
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
| 对账缺失 | 全库 grep `SyncAllBattleInfo|maxBattleId` 零命中（**2026-10-31 已过期，见 §11.2 与 §12**：对账通道已实现，且有运行日志实证；此处应读作「已实现」，触发时机与内容口径见 §12） |

> **§10 行号漂移更正（2026-10-31，原文行号保留、仅标注过期）**：
> `BattleManager.java:52/:92` → 现 `:54`（注入字段）/`:93`（`battleIdGenerator.next()`）；
> `MatchmakingService.java:69/:542` → 现 `:64`（注入字段）/`:544`；
> `EnhancedBattleSessionManager.java:41` → **该字段已删除**（change `remove-dead-battle-id-generator`，见 §11.1）；
> 对账链路新落点：`scene-server/.../connection/SceneServerConnector.java:50-64`（触发）、
> `scene-server/.../battle/service/BattleSyncAllBattleInfoService.java:47-85`（组装，遍历 `:57-69`）、
> `central-server/.../handler/SyncAllBattleInfoHandler.java:34-49`、
> `central-server/.../battle/BattleReconciliationService.java:44-60`。
> 两处自造兜底（`BattleService.java:168-175`、`EnhancedBattleSessionManager.java:509-520`）已由
> change `align-cpp-reject-duplicate-create-battle` 改为拒绝（见 §11.3）。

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

---

## 12. 对账通道触发时机核实（2026-10-31）

> 本节为**追加**：上文 §2 / §4.2 / §10 原文一律**保留未改**，只在行内标注了更正。
> 本节回答上文 §11.4 第 1 条遗留问题——「对账通道只验证到已装配，未验证触发时机、无运行日志实证」。
> 本轮所有 C++ 行号均 `grep -n` 实测；检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`。
> **纯文档核实，不改代码、不 commit、不动 openspec。**

### 12.1 触发点对照表（结论：已对齐）

| 侧 | C++ 触发点（只读原件，绝对路径） | Java 触发点 | 对齐判定 |
|---|---|---|---|
| SS→CS 建链/重连成功 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/Net/CentralSession.cpp:41-44`，`CCentralSession::OnRealEstablish()` 内连发两个事件：`:43 OnEvent(EVT_ON_CS_REGISTERED)`、`:44 OnEvent(EVT_SS2CS_SyncAllGameInfo)` | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/connection/SceneServerConnector.java:50-64`，覆写 `onConnected(...)`，`serverType == CENTRAL_SERVER` 时 `:60 battleSyncAllBattleInfoService.reportToCentral()` | ✅ **已对齐**：都是「（重）连成功时上报一次」 |
| 连接对象来源 | `CCentralSession` 是 SS→CS 的 TCP session；`OnRealEstablish` 为建链成功回调，**重连会再次进入** | 继承 `NacosAwareConnector`，`ServerConnectionManager` 的 `onConnectedCallbacks` 在每次连接建立时触发（`common/.../connection/ServerConnectionManager.java:380-381` 注册、`:510-518` 触发） | ✅ **已对齐**，Java 额外显式覆盖重连 |
| 是否周期重发 | 无（只在建链事件上发一次） | 无（`BattleSyncAllBattleInfoService` 无定时/周期入口） | ✅ 已对齐 |

**Java 重连语义的实证**：`NacosAwareConnector.java:222-236` 的 `firstHook` 只保证「hook **对象**只注册一次」
（`compareAndSet(false, true)`），避免重复注册导致**一次连接触发多次**；hook 本体挂到
`ServerConnectionManager` 的 `onConnectedCallbacks`，由连接状态机在**每次**连接建立时调用
（`:510-518`）⇒ **重连会再次触发上报**，与 C++ `OnRealEstablish` 的重入语义一致。
（`onConnectedHookInstalled.clear()` 见 `NacosAwareConnector.java:279`，在 `shutdownConnections()` 里。）

### 12.2 运行日志实证（本节新增，回答 §11.4 第 1 条）

同一时刻的一次端到端真实跑通（**空负载**场景）：

| 时间 | 日志文件:行 | 内容 |
|---|---|---|
| 2026-10-31 16:11:57.849 | `logs/scene-server.log:55` | `[BATTLE_SYNC] reported SyncAllBattleInfo to Central: playing=0, maxBattleId=0` |
| 2026-10-31 16:11:57.895 | `logs/central-server.log:47` | `Received SyncAllBattleInfo from Scene: playing=0, maxBattleId=0, remote=/192.168.56.1:59183` |
| 2026-10-31 16:11:57.896 | `logs/central-server.log:48` | `Battle reconciliation done: maxBattleId=0, playing=0, orphanRemoved=0` |

⇒ **「已装配但未跑过」的疑问已解除**：SS 上报 → CS 接收 → 对账执行，三步在现网日志里都有落点。
但本次样本是 `playing=0 / maxBattleId=0`（SS 上当时无战斗），**非空负载下的取值仍未被日志证实**。

### 12.3 内容口径偏差（本轮新发现，重要）

C++ 里存在**两条** `SyncAllBattleInfo` 构造路径，Java 对齐的是其中**不被调用的那一条**：

| 字段 / 行为 | C++ **实际生效**（`SSWorkThreadMgr.cpp:274-277`） | C++ **死实现**（`SSBattleMgr_MsgPoster.cpp:17-36`） | Java 现状 |
|---|---|---|---|
| `maxbattleid` | **硬编码 0**（`:276 msg.set_maxbattleid(0)`） | 遍历 `m_cAllBattleMap` 现算最大值（`:20` 初值 / `:25-27` 比较 / `:34` 赋值） | 遍历现算（`BattleSyncAllBattleInfoService.java:66-68` 比较 / `:70` `setMaxbattleid`）⇒ **对齐死实现** |
| `playbattle` | **完全不填**（`playbattle_size()` 恒为 0） | 只加 `GetBattleState()==eSSBS_Playing` 的战斗（`:29-31`） | 只加 `BattleState.IN_PROGRESS` 的战斗（`:62-65`）⇒ **对齐死实现** |
| 可达性 | 是：`CentralSession.cpp:44` → `CSSWorkThreadMgr::OnEvent` `:261` → `:274` 分支 | **否**：唯一调用点位于零调用的 `CSSBattleMgr::OnEvent` | 是（见 §12.2 日志实证） |

**判定**：这是 **C++ 侧未接线的缺陷**（对账函数没挂到事件上），**不是 Java 偏差**。
按「禁止照抄 C++ 死代码」与正确性优先两条规则：

- Java **保持现状**（发真实 `maxBattleId` + 真实 `playbattle`），**不按 C++ 改成发 0**；
- 该差异登记为**已登记偏差（刻意偏离 C++）**，理由：C++ 发 0 会让「续号」与「孤儿识别」两个语义**同时失效**
  （后果见 §12.5），照抄等于把 C++ 的缺陷搬进 Java；
- 反过来说，Java 侧的重连对账**只有在发真实值时才真正有效**，这也是不回退的直接理由。

### 12.4 C++ 死实现的证据：零调用点

```bash
cd C:/lastWar/Server_2015021/cpp_lastwar/SceneServer && grep -rnE "OnEvent\(" . --include=*.cpp --include=*.h
```

实测输出（共 6 条行，去重后）：

- `./SSBattleMgr/Net/CentralSession.cpp:43` / `:44` —— 均为 `CSSWorkThreadMgr::GetInstance().OnEvent(...)`
- `./SSBattleMgr/SSBattleMgr.cpp:117` —— `void CSSBattleMgr::OnEvent(UINT32 event_type,PVOID params)`（**定义**）
- `./SSBattleMgr/SSBattleMgr.h:49` —— `void OnEvent(UINT32 event_type,PVOID params);`（**声明**）
- `./SSBattleMgr/SSWorkThreadMgr.cpp:261` / `SSWorkThreadMgr.h:71` —— `CSSWorkThreadMgr::OnEvent`（定义/声明）

⇒ **没有任何一处调用 `CSSBattleMgr::OnEvent`**；两个 `OnEvent` 是**同名不同类**，极易被误读为「有调用」。
连带结论：`PostMsgToCS_SyncAllBattleInfo()` 的唯一调用点是 `SSBattleMgr.cpp:122`（就在该 `OnEvent` 的
`case EVT_SS2CS_SyncAllGameInfo:` `:121` 分支内），声明见 `SSBattleMgr.h:62` ⇒ **整段对账算法在 C++ 现网不可达**。

**`EVT_SS2CS_SyncAllGameInfo` 的三处出现**（`grep -rn "EVT_SS2CS_SyncAllGameInfo"`）：
`CentralSession.cpp:44`（唯一投递点）→ `SSWorkThreadMgr.cpp:274`（**实际处理**）与
`SSBattleMgr.cpp:121`（**死分支**）。同一个事件被两个不同类的 `OnEvent` 各接一次，只有 `SSWorkThreadMgr` 那份能被触发。

### 12.5 C++ 侧缺陷的实际后果（本轮新增，读 C++ 时极易看漏）

CS 侧处理器**是活的**：`CentralServer/CSBattleMgr/CSBattleMgr.cpp:355`
（`m_SSMsgHandlerMap[SSToCS::eMsgToCSFromSS_AllBattleInfo] = ...OnMsgFromSS_AllBattleInfo`）。
由于 SS 恒发「`playbattle` 为空 + `maxbattleid` 为 0」，`CSBattleMgr_SSMsg.cpp:14-50` 的实际执行效果是：

1. **续号完全失效**：`:42-45` 的 `if (maxbattleid > m_un64MaxBattleID)` 对 `0` 永不成立
   ⇒ CS 重启计数归零后**没有任何保护**，会重用已被占用的号（§6 设计的补丁等于没接上）。
2. **孤儿清理变成「全清」**：`:30-33` 的差集循环因 `playbattle_size()==0` **一个都不 erase**，
   于是 `:35-40` 把「CS 上属于该 SS 的全部战斗」一律判为孤儿 → `OnFinish(NULL)` + `erase` + `delete`
   ⇒ **SS 每次（重）连，CS 就清掉该 SS 名下的全部战斗**，而不是「只清真正已消失的」。
   仅当 SS 是**进程重启**时这个副作用恰好无害；若是**单纯 TCP 掉线重连**（SS 上战斗仍活着），
   CS 会误杀仍在进行的战斗。

⇒ 这条 consequence 是「C++ 未接线」从「少了个功能」升级为「**现网有行为偏差**」的关键，
也是 §12.3 判定「Java 不照抄」的最强依据。

### 12.6 与本文其它章节的关系

- §2 结论 4（「C++ 有跨进程续号对账」）：**语义仍成立**，但指的应是**设计意图**；
  C++ 现网**实现未生效**，见 §12.3 / §12.5。
- §4.2（C++ 重连对账主链）：画的是**死实现**链路，已就地加提示，勿据此推断现网行为。
- §8 迁移建议 3（补对账）：**已落地**，且落地结果比 C++ 生效路径**更正确**，无需回退。
- §11.4 【待确认】第 1 条（未验证触发时机 / 无日志实证）：**本轮已解除**，见 §12.1 / §12.2。
- §11.4 第 2 条（CS 重启后计数归零、SS 先连能否拿到高位值）：**仍为待确认**，见 §12.7。
- §12.7 的四条【待确认】：**2026-10-31 已全部核实完毕**，证据见 §13（§12.7 原文保留，逐条行内标注核实结论）。

### 12.7 【待确认】（本轮保留 / 新增）

1. **非空负载下的取值未实证**：§12.2 的唯一日志样本是 `playing=0 / maxBattleId=0`。
   「SS 上确有战斗时，`maxBattleId` 取到高位值且 `playbattle` 非空」**尚无日志证据**，
   需要一次「建战 → SS 重连 → 看日志」的实测才能坐实续号真的生效。
   （2026-10-31 核实结论：**已解除**，保留观察项 —— 已有**确定性单测**实证，强度高于日志：
   `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleSyncAllBattleInfoServiceTest.java:49-68`
   的 `playBattleOnlyPlayingMaxBattleIdFromAll` 构造 `7/IN_PROGRESS`、`42/FINISHED`、`9/SELECTING_HERO` 三场，
   断言 `getPlaybattleList()==[7]`（`:66`，只上报进行中）且 `getMaxbattleid()==42`（`:67`，取**全部**战斗最大值、含已结束）；
   同文件 `:72-88` 的 `emptyBattleTableStillReports` 断言空表时 `getPlaybattleCount()==0`（`:86`）、
   `getMaxbattleid()==0`（`:87`）且 `reportToCentral()` 仍返回 true（`:77`）。
   **保留观察项**：现网/联调日志里仍只见过一次**空负载**样本（2026-10-31 16:11:57，`logs/scene-server.log:55`），
   非空负载的**现网样本**仍缺。）
2. **`getAllBattleInfos()` 的口径未核实**：Java 的 `maxBattleId` 取「全部战斗的最大 battleId」，
   对齐 C++ 死实现 `SSBattleMgr_MsgPoster.cpp:25-27`（遍历 `m_cAllBattleMap` 时不判状态）。
   但该 C++ 路径不可达，**无从用现网行为反证**；Java 侧该方法的返回集合是否包含已完成/未开始的战斗，本轮未读源码确认。
   （2026-10-31 核实结论：**已解除** —— 源码实证：
   `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSessionRegistry.java:74-76`
   的 `getAllBattleInfos()` 直接 `new ArrayList<>(battleInfos.values())`，**不判任何状态**；
   写入点是 `registerBattle:30-33`（`battleInfos.put` `:31` / `battleSessions.put` `:32`），
   删除点是 `unregisterBattle:35-38`（`remove` `:36`/`:37`）。
   ⇒ 与 C++ 死实现 `SSBattleMgr_MsgPoster.cpp:25-27`（遍历 `m_cAllBattleMap` 不判状态）**口径完全一致**。）
3. **C++ 是否有别的路径补发真实对账**：本轮已穷举 `SyncAllBattleInfo`（5 处）与
   `EVT_SS2CS_SyncAllGameInfo`（3 处）在 `SceneServer/` 下的全部出现，可推断为「无其它路径」；
   但 `CentralServer` 侧是否曾反向拉取（而非 SS 上报）本轮未查。
   （2026-10-31 核实结论：**已解除**，结论为「无」 —— 源码实证：
   `grep -rnE "eMsgToCSFromSS_AllBattleInfo|SyncAllBattleInfo" CentralServer/ --include=*.cpp --include=*.h`
   全目录仅 2 条：注册 `CSBattleMgr.cpp:355`、解析 `CSBattleMgr_SSMsg.cpp:16`；
   `grep -rniE "AskAllBattleInfo|RequestAllBattleInfo|GetAllBattleInfo|PullAllBattleInfo"` 在 `CentralServer/` 下**零命中**。
   ⇒ 对账是 **SS→CS 单向、建链/重连时触发一次**，**不存在 CS 主动拉取**。）
4. **`OnFinish(NULL)` 在 C++ 的结算语义**：§12.5 的「全清」会不会连带触发奖励/战绩结算，本轮未追；
   Java 侧 `BattleReconciliationService` 的类注释已明确「孤儿清除不触发结算」，方向与 C++ 清理语义一致，但 C++ 侧未验证。
   （2026-10-31 核实结论：**已解除** —— 源码实证，C++ 传 NULL 时**完全不做结算**：
   `CentralServer/CSBattleMgr/CSBattle.cpp:236-259` 的 `CCSBattle::OnFinish(pFinishMsg)` 先给 SS 发
   `CSToSS::FinishBattleResponse`（`:237-240`，`:240` 为 `PostMsgToSS`），再调 `CaculateResult(pFinishMsg)`（`:241`）；
   而 `CaculateResult`（定义 `:261`）**首行即 `if (pFinishMsg==NULL) return;`**（`:263`）
   ⇒ 传 NULL 时不算时长（`:265`）、不遍历 `batteluserdatalist` 发个人战绩（`:274-275`）、不发金币。
   之后仅清理：`gAllUserInSS.erase`（`:247`）、`Clear(2)`（`:249`）、`SynUser_IsOnSS()`（`:250`）、
   `ReCreateRoom()`（`:252`）、`ReCreateMatch()`（`:253`）、`CheckIfCanRemoveUser`（`:256`）。
   ⇒ Java `BattleReconciliationService` 类注释「孤儿清除 SHALL NOT 触发结算」与 C++ **语义一致** ✅。）

### 12.8 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| C++ 对账事件投递点（唯一） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/Net/CentralSession.cpp:41-44`（`OnRealEstablish`，`:43`/`:44`） |
| C++ **实际生效**的对账发送 | `.../SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:274-277`（`set_maxbattleid(0)` @`:276`，不填 `playbattle`） |
| C++ **死实现** | `.../SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:17-36`（`maxbattleid` `:20/25-27/34`；`playbattle` `:29-31`） |
| 死实现的触发者（零调用点） | `.../SceneServer/SSBattleMgr/SSBattleMgr.cpp:117-124`（`case EVT_SS2CS_SyncAllGameInfo:` @`:121` → `:122`），声明 `SSBattleMgr.h:49`/`:62` |
| C++ 实际处理者 | `.../SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:261`（`CSSWorkThreadMgr::OnEvent`），声明 `SSWorkThreadMgr.h:71` |
| C++ CS 侧处理器（活的） | `.../CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`，注册 `.../CentralServer/CSBattleMgr/CSBattleMgr.cpp:355` |
| Java 触发点 | `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/connection/SceneServerConnector.java:50-64`（`:60`） |
| Java 装配点 | `common/src/main/java/com/gzc/just/play/last/war/common/connection/NacosAwareConnector.java:222-236`（hook 单次注册）、`ServerConnectionManager.java:380-381`/`:510-518`（每次建连触发） |
| Java 组装 | `scene-server/.../battle/service/BattleSyncAllBattleInfoService.java:47-85`（遍历 `:57-69`，`IN_PROGRESS` `:62-65`，`setMaxbattleid` `:70`） |
| Java CS 侧 | `central-server/.../handler/SyncAllBattleInfoHandler.java:34-49` → `central-server/.../battle/BattleReconciliationService.java:44-60`（`raiseTo` `:45`） |
| 运行日志实证 | `logs/scene-server.log:55`、`logs/central-server.log:47`/`:48`（2026-10-31 16:11:57） |

---

## 13. §12.7 四条待确认的核实结论（2026-10-31）

> 本节为**追加**：§12.7 的四条【待确认】原文**一律保留未删**，只在每条后行内追加了「（2026-10-31 核实结论：…）」，
> 本节给出**证据表 + 新发现的对齐缺口 + 仍保留的待确认**。
> 所有 C++ 行号均 `grep -n` 实测（目录真名 `cpp_lastwar`，检索排除 `CommonCPlus/` 与 `ThirdFunc/`）；
> Java 行号亦为 `grep -n` 实测，**与转述不一致时以实测为准**（例：`EnhancedBattleSessionManager` 的解绑行是 `:463`）。
> **纯文档核实：不改 Java 代码、不 commit、不动 openspec。**

### 13.1 四条待确认的证据表（结论：全部解除）

| # | 原【待确认】 | 核实方式 | 实证证据（行号均实测） | 结论 |
|---|---|---|---|---|
| ① | 非空负载下的取值未实证（§12.7-1） | **单测实证**（确定性，强度高于日志） | `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleSyncAllBattleInfoServiceTest.java:49-68`：构造 `7/IN_PROGRESS`、`42/FINISHED`、`9/SELECTING_HERO` 三场 → 断言 `getPlaybattleList()==[7]`（`:66`）且 `getMaxbattleid()==42`（`:67`）；`:72-88` 空表 → `playbattle` 空（`:86`）、`maxbattleid=0`（`:87`）、仍上报（`:77`） | ✅ **已解除**（保留观察项：非空负载的**现网样本**仍缺） |
| ② | `getAllBattleInfos()` 的口径未核实（§12.7-2） | **源码实证** | `scene-server/.../battle/manager/BattleSessionRegistry.java:74-76` → `new ArrayList<>(battleInfos.values())`，**不判状态**；写入 `registerBattle:30-33`、删除 `unregisterBattle:35-38` | ✅ **已解除**：与 C++ 死实现 `SSBattleMgr_MsgPoster.cpp:25-27`（遍历 `m_cAllBattleMap` 不判状态）口径**一致** |
| ③ | `CentralServer` 是否反向拉取（§12.7-3） | **源码实证** | `CentralServer/` 全目录 `grep -rnE "eMsgToCSFromSS_AllBattleInfo\|SyncAllBattleInfo"` 仅 2 条（注册 `CSBattleMgr.cpp:355`、解析 `CSBattleMgr_SSMsg.cpp:16`）；`grep -rniE "AskAllBattleInfo\|RequestAllBattleInfo\|GetAllBattleInfo\|PullAllBattleInfo"` **零命中** | ✅ **已解除**：对账为 **SS→CS 单向、建链/重连触发一次**，无 CS 主动拉取 |
| ④ | `OnFinish(NULL)` 的结算语义（§12.7-4） | **源码实证** | `CentralServer/CSBattleMgr/CSBattle.cpp:236-259`：先发 `CSToSS::FinishBattleResponse`（`:237-240`），再 `CaculateResult(pFinishMsg)`（`:241`）；`CaculateResult` 定义 `:261`，**首行即 `if (pFinishMsg==NULL) return;`（`:263`）** ⇒ 传 NULL 时**完全不结算**；之后仅清理 `:247`/`:249`/`:250`/`:252`/`:253`/`:256` | ✅ **已解除**：Java `BattleReconciliationService` 注释「孤儿清除 SHALL NOT 触发结算」与 C++ **一致** |

### 13.2 ② 的等价性说明（收口位置不同，但「已结束且清理后不再出现」语义相同）

| 侧 | 已结束战斗何时从表里消失 | 位置（实测） |
|---|---|---|
| C++ | 心跳 `OnBattleHeartBeat` 里遇到 `eSSBS_Finished` 即 `erase` + `delete` | `SceneServer/SSBattleMgr/SSBattleMgr.cpp:104-106`（`if` `:104`、`erase` `:105`、`delete` `:106`） |
| Java | `endBattle` 里 `sessionRegistry.unregisterBattle(battleId)` | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:463`（经 `grep -n` 复核，非转述中的 `:468`） |

⇒ 两侧都保证「**已结束且已清理的战斗不会出现在下一次对账的 `playbattle` 里**」，
`maxbattleid`「取全部战斗最大值、不判状态」在两侧也是对等的（C++ 遍历 `m_cAllBattleMap`、Java 遍历 `battleInfos.values()`）。

### 13.3 新发现的对齐缺口：孤儿对账**未按 SS 归属过滤**（⚠️ 未对齐 · 越界发现 · 本轮只登记，未动手改 —— **（2026-10-31 已修复：change `align-cpp-reconcile-ss-ownership`）**）

C++ `OnMsgFromSS_AllBattleInfo` 的**第 1 步只收集属于上报方 SS 的战斗**：

- `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:19-26` 遍历 `m_cAllBattleMap`，
  条件 `if (pBattle->GetSSID() == piSSInfo->GetSSID())`（`:22`）才 `theBattles.insert(...)`（`:24`）；
  后续差集（`:28-33`）与 `OnFinish(NULL)`（`:35-40`）都只作用于这份**已按 SS 过滤**的子集。

Java 侧没有这一步：

- `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/BattleReconciliationService.java:44-60`
  的 `reconcile(...)` 直接遍历 `battleManager.getBattleIds()`（`:52`，`BattleManager.java:287` 返回**全部** battleId），
  **不按上报方 SS 过滤**；
- 且 Java 模型里**根本没有 ssid 字段**：`grep -rnE "ssid|ssId|SSID|sceneServerId|sceneId" central-server/.../centralserver/battle/` **零命中**。

**影响判定**：

- 单 SS / all-in-one 部署（当前形态）：**无影响**，全部战斗本来就属于同一台 SS。
- **多 SS 部署：任一 SS 的（重）连对账会把其它 SS 名下的战斗全部判为孤儿清掉**（因为那些 battleId 不在本 SS 的 `playbattle` 里）。
  这与 §12.5 描述的 C++「全清」是**同一类误杀**，但成因不同：C++ 是「不填 `playbattle`」导致的，Java 是「不过滤 SS 归属」导致的。

**若后续要对齐**（此处只给方向，不实施）：需要在 `Battle` / `BattleManager` 上补 SS 归属信息
（C++ 是 `CCSBattle::m_n32SSID`，见 `CSBattle.cpp:240` 的 `GetSSInfoBySSID(m_n32SSID)`），
并在 `reconcile(...)` 入口按「上报连接对应的 SS」过滤；`SyncAllBattleInfoHandler` 需把上报方身份传下来。

> **2026-10-31 就地追加**：上述方向已由 change `align-cpp-reconcile-ss-ownership` **实施完成**（`Battle.ssId` 归属字段 +
> `SceneServerIdentity` 连接级身份 + `reconcile(...)` 新增 `reporterSsid` 入参并按下报方过滤，身份未知/归属未登记时跳过并 warn，
> `maxbattleid` 续号保持无条件）。本小节原文（缺口描述、影响判定、方向建议）**一律保留未删**，
> 实施落点、C++ 口径核对与残余前置依赖见本节新增的 §13.7；同步登记于 `08-Java迁移代码对照表.md` §17（该行状态已改为 ✅ 已对齐）。

### 13.4 另外两处 Java 未对齐的 C++ `OnFinish(NULL)` 副作用（一并登记，均为 ⚠️ 未对齐）

| C++ 副作用（`CSBattle.cpp`） | 行号（实测） | Java 现状 | 判定 |
|---|---|---|---|
| 仍向 SS 发 `CSToSS::FinishBattleResponse`（`set_rst(true)`） | `:237-240`（`set_battleid` `:238`、`set_rst` `:239`、`PostMsgToSS` `:240`） | `BattleManager.removeOrphanBattle` 只做 `battleMap.remove` + 解除玩家归属，注释明确 **SHALL NOT 通知 SceneServer** | ⚠️ 未对齐：SS 侧不会收到孤儿战斗的结束确认（单 SS 下影响有限，因为 SS 上本来就没有这场战斗） |
| `ReCreateRoom()` / `ReCreateMatch()` 重建房间与匹配 | `:252` / `:253` | Java 无对应动作 | ⚠️ 未对齐：孤儿战斗所在房间/匹配不会重建，玩家可能卡在已消失的房间里 |

> 说明：这三条（含 §13.3）都属于**越界发现**——本轮只登记到文档，不修改 Java 代码、不建 change。

> **（2026-10-31 追加指针，原文不动）** 上表两行的取舍评估已单独成节，见 **§13.8**：
> `FinishBattleResponse` → 暂不补；`ReCreateMatch()`（离线退队 + 在线回 Wait 重排队）→ 建议补（同一 change，P2）；
> `ReCreateRoom()` → 暂不补（Java 房间战上游链路缺失，登记为【待确认】）。

### 13.5 仍保留的【待确认】（不可外推）

1. **现网非空负载样本**：日志实证仍只有 2026-10-31 16:11:57 的 `playing=0 / maxBattleId=0`（`logs/scene-server.log:55` →
   `logs/central-server.log:47`/`:48`）。单测已锁定取值语义，但「**建战 → SS 重连 → 日志里出现非 0 的 `maxBattleId` 与非空 `playbattle`**」
   这一步端到端现网观测**仍缺**。
2. **多 SS 部署是否已上线 / 是否有计划**：决定 §13.3 的缺口是「潜在风险」还是「既有故障」，本轮未查部署形态。
3. §11.4 第 2 条（CS 重启后计数归零、SS 先连时能否拿到高位值）**仍未解除**，本轮未涉及。

### 13.6 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| ① 单测实证 | `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/service/BattleSyncAllBattleInfoServiceTest.java:49-68`（断言 `:66`/`:67`）、`:72-88`（断言 `:86`/`:87`） |
| ② `getAllBattleInfos()` 不判状态 | `scene-server/.../battle/manager/BattleSessionRegistry.java:74-76`；写入 `:30-33`、删除 `:35-38` |
| ② C++ 心跳收口 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr.cpp:104-106` |
| ② Java 收口（实测行） | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:463` |
| ③ 唯一注册点 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:355`；处理器 `CSBattleMgr_SSMsg.cpp:14-50`（解析 `:16`） |
| ④ `OnFinish` / `CaculateResult` | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:236-259` / `:261`，NULL 提前返回 `:263` |
| 13.3 C++ SS 归属过滤 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:19-26`（条件 `:22`、insert `:24`） |
| 13.3 Java 不过滤 | `central-server/.../battle/BattleReconciliationService.java:44-60`（遍历 `:52`）；`central-server/.../battle/BattleManager.java:287` `getBattleIds()` |
| 13.4 Java 孤儿清除体 | `central-server/.../battle/BattleManager.java:302-312`（`remove` `:303`、解绑 `:307-309`）；对照 `destroyBattle:314-323`（`:321` 才 `notifySceneServerDestroyBattle`） |

---

### 13.7 修复记录与残余前置依赖（2026-10-31，change `align-cpp-reconcile-ss-ownership`）

> 本节为**文档回写**：change 已由主 agent 实施并通过单测，本节只登记结论，**不改 Java 代码、不 commit、不动 openspec**。
> C++ 行号 `grep -n` 实测（目录真名 `cpp_lastwar`，检索排除 `CommonCPlus/` 与 `ThirdFunc/`）；
> Java 行号同样 `grep -n` 实测，与 §13.3 / §13.6 的历史行号不一致时**以本节实测值为准**（原文按只增不改保留）。

### 13.7.1 已实施内容（对应 §13.3 的缺口）

| 环节 | 落点（实测行号） | 语义 |
|---|---|---|
| 连接级 SS 身份 | `central-server/.../connection/SceneServerIdentity.java:19`（`AttributeKey<Integer> SS_ID`）、`readSsid` `:30`、`writeSsid` `:43` | 只做 channel 属性读写，对齐 C++ `ICSSSInfo::GetSSID()` 的身份来源；**不持有进程级状态** |
| 注册时绑定 | `central-server/.../handler/SsAskRegisteHandler.java:51`（`request.getSsid()`）→ `:56` `writeSsid` | 8194 注册成功后把 ssid 记到该 SS 的连接上 |
| 归属字段 | `central-server/.../battle/model/Battle.java:38`（`private Integer ssId`）、getter `:53`、setter `:61` | `null` = 未登记 |
| 归属写入 | `central-server/.../battle/BattleManager.java:124-129`（`registerSceneBattle(...)` 新增 `Integer ssId` 入参）、`setSsId` `:136`、日志 `:153` | 建战快照登记时带上目标 SS |
| 归属来源 | `central-server/.../service/MatchmakingService.java:739-745`（`currentSceneSsId()`）→ `:747` `registerBattleSnapshot(..., ssId)` → `:760` `registerSceneBattle`；调用点 `:556` | 读 `ServerConnectionManager.getConnection(SCENE_SERVER)` 所返回 channel 上的 ssid |
| 过滤逻辑 | `central-server/.../battle/BattleReconciliationService.java:49`（新签名）、`raiseTo` `:50`（**无条件**续号）、`reporterSsid == null` → warn 并 return `:56-58`、归属解析 `resolveOwnerSsid` `:96`、归属不等则跳过 `:73`、统计日志 `:81` | 只清上报方名下孤儿；身份未知或归属未登记 → **漏删**（漏删优于误删）。等价于 C++ `if (pBattle->GetSSID() == piSSInfo->GetSSID())` |
| 上报方身份传入 | `central-server/.../handler/SyncAllBattleInfoHandler.java:45`（`readSsid`）→ `:52` 传入 | 对应 C++ 的 `ICSSSInfo *piSSInfo` 入参 |
| 回归 | `central-server/src/test/.../battle/BattleReconciliationServiceTest.java`：原对账用例 `:47`/`:60`/`:71`/`:84` 适配新签名；新增 `:107`（只清上报方名下孤儿）、`:121`（上报方身份未知时不清理但仍续号）、`:130`（归属未登记的战斗被跳过） | `mvn test` 通过（scene-server 1014、central-server 109） |

### 13.7.2 与 C++ 的口径核对（行号实测）

| 语义 | C++（实测） | Java（实测） | 判定 |
|---|---|---|---|
| 只收集上报方名下战斗 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`：第 1 步 `:19-26`（条件 `:22`、insert `:24`） | `BattleReconciliationService.java:73` `!reporterSsid.equals(ownerSsid)` → 跳过 | ✅ 已对齐 |
| 差集 → 清孤儿 | 差集 `:28-33`；`OnFinish(NULL)` `:37`、erase `:38`、delete `:39`（`CSBattleMgr_SSMsg.cpp:35-40`） | 差集 `alive` 判定 `:66-68`；`removeOrphanBattle` `:75`（`BattleManager.java:305`） | ✅ 已对齐（清理体本身未变，只是多了前置过滤） |
| `maxbattleid` 续号 | `:42-45`（`if (pRecvMsg->maxbattleid()>m_un64MaxBattleID)` `:42`），**无归属条件** | `raiseTo` `:50`，位于 `reporterSsid == null` 判断**之前** | ✅ 已对齐（无条件） |
| `OnFinish(NULL)` 不结算 | `CSBattle.cpp:261` `CaculateResult`，首行 `:263` `if (pFinishMsg==NULL) return;` | Java「孤儿清除 SHALL NOT 触发结算」注释 | ✅ 与 §13.1-④ 一致 |

### 13.7.3 残余前置依赖：多 SS 建连与按实例下发建战仍未实现（⚠️ 未对齐 · 登记不改码）

> **（2026-10-31 已实现：change `align-cpp-ss-instance-routing`）** —— 本节登记的
> `① 建战按 SS 实例选路` 已由该 change 补齐：新增 `central-server/.../connection/SceneServerRegistry.java`
> （`LinkedHashMap<ssid, Entry>` 按注册顺序 + `channel.isActive()` + 严格小于才替换 ⇒ 复刻 C++
> `GetMiniBattleNumSS()` 的「取承载战斗数最小、平局取先」），`MatchmakingService.currentSceneSsId()`
> 改为 `selectedSceneSsId()`（`:743-756`，注册表不可用时退回当前连接上的 SS 身份），归属继续写入 `Battle.ssId`。
> **两处刻意差异**：不做 C++ 的 ping 新鲜判据（改 `channel.isActive()`）、承载计数双向（新增
> `BattleManager.releaseBattleSlot` 在 `destroyBattle`/`removeOrphanBattle` 时 -1，C++ 全库无 -1 调用点）。
> 完整考古、C++ 行号对照与【待确认】见 `details/02-Battle主循环-CS到SS建战实例选路与归属绑定.md`。
> **2026-10-31 复核（已落地）**：定向发送三项已补齐并复测通过——`sendCreateBattleToScene` 改为
> `selectedSceneSsId()` → `findChannel` → `NetUtils.sendServerMessage` 定向发送，成功后 `addBattleNum(+1)`；
> 注册表**已登记过实例**但选不出可用实例时显式失败（不退回队首），注册表**尚未登记任何实例**时
> 退回按服务类型发送，保证未走注册流程的部署与既有单测不受影响。本节 ⚠️ 判定**解除**。
> 新增 `SceneServerRegistryTest`（7 个用例）覆盖选路与计数；全模块 `mvn test` 通过。
> 剩余口径：`sceneServerRegistry.unregister` 在 `src/main` 无调用点，SS 断线后条目靠 `isActive()` 跳过。

- `MatchmakingService.currentSceneSsId()`（`MatchmakingService.java:739-745`）取的是
  `ServerConnectionManager.getConnection(ServerType.SCENE_SERVER)` 返回的**那一个** channel：
  `common/src/main/java/com/gzc/just/play/last/war/common/connection/ServerConnectionManager.java:570-582`
  → 内部 `ConnectionPool.getConnection()` `:306-318`，实现是 `ConcurrentLinkedQueue` 的 `peek()`（`connections` `:296`、`peek()` `:308`），
  即**恒取队首**；连接池结构上允许多 channel（`addConnection` `:320`、上限 `maxConnections` `:300`/`:321`），
  但**没有按 ssid 选路的 API**，也没有「按 SS 实例下发建战」的选路逻辑。
- ⇒ 真实运行时 `Battle.ssId` 只有**一个**取值来源（当前唯一 SS 连接的 ssid），
  本轮新增的归属过滤**没有真实多 SS 场景可验证，仅由单测覆盖**。
- §13.5 第 2 条【待确认】（多 SS 部署是否已上线 / 是否有计划）**仍未解除**。在该前置依赖落地前，
  该过滤属于「正确但不可观测」的防御性实现；**多 SS 真正上线时**还需同时解决两处：
  ① 建战按 SS 实例选路（否则所有战斗都被登记到同一个 ssid 下）；
  ② 对账时按上报连接取 ssid（② 本轮已解决，① 未解决）。
  若只有 ② 没有 ①，归属字段会全部相同，过滤将**退化成「全清」**——等价于修复前的 Java 行为，
  也等价于 C++「不填 `playbattle`」造成的同类误杀（见 §12.5）。

### 13.7.4 行号漂移与未涉及项（越界登记）

- §13.6 表中 Java 行号已漂移（本次实测：`getBattleIds` `:290`、`removeOrphanBattle` `:305`、`destroyBattle` `:317`；
  原文 `:287`/`:302-312`/`:314-323` 为当时实测）——**文档滞后，非代码缺陷**，按只增不改保留原文。
- §13.4 的两处 `OnFinish(NULL)` 副作用（`FinishBattleResponse` `CSBattle.cpp:237-240`、
  `ReCreateRoom()/ReCreateMatch()` `:252`/`:253`）本 change **未涉及**，仍为 ⚠️ 未对齐。

---

### 13.8 孤儿清除路径上「玩家状态回收」补不补的评估（2026-10-31，纯文档评估 · 只增不改）

> **本节性质**：回答 §13.4 / §13.7.4 留下的两处 ⚠️ 未对齐副作用（`FinishBattleResponse`、`ReCreateRoom()/ReCreateMatch()`）
> 到底要不要补进 Java。本节**只做评估与登记**，不改 Java 代码、不建 change、不 commit、不动 openspec。
> C++ 行号 `grep -n` 实测（目录真名 `cpp_lastwar`，检索排除 `CommonCPlus/` 与 `ThirdFunc/`）；
> Java 行号同样 `grep -n` 实测。**行号与既有章节（§13.4 写 451-471）不一致时以本节实测为准**——
> 实测 `ReCreateMatch()` 函数体为 `:451-469`（`:470` 空行、`:471` 为文件末命名空间收括号，文件共 471 行）。

### 13.8.1 C++ 事实（孤儿清除 = `OnFinish(NULL)`，行号实测）

调用点唯一：`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:37`
`it->second->OnFinish(NULL);`（同函数内 erase `:38` / delete `:39`），即 §13.3 那条「归属该 SS 又不在 `playbattle` 里」的差集。

| # | `CCSBattle::OnFinish` 内的动作 | 行号（实测） | 是否受 `pFinishMsg==NULL` 影响 |
|---|---|---|---|
| ① | 构造 `CSToSS::FinishBattleResponse`，`set_battleid(m_BattleID)` + `set_rst(true)`，`PostMsgToSS(GetCSKernelInstance()->GetSSInfoBySSID(m_n32SSID), ...)` 回该 SS | `:237-240`（声明 `:237`、`set_battleid` `:238`、`set_rst` `:239`、`PostMsgToSS` `:240`） | **否**，在 `CaculateResult` **之前**无条件执行 |
| ② | `CaculateResult(pFinishMsg)` | `:241`；函数 `:261`，首行 `:263` `if (pFinishMsg==NULL) return;` | **是**，传 NULL 时**完全不结算** |
| ③ | 遍历 `m_UserMap`：`gAllUserInSS.erase`、`Clear(2)`、`SynUser_IsOnSS()` | `:243-250` | 否 |
| ④ | `ReCreateRoom()` | `:252`（函数 `:436-449`） | 否 |
| ⑤ | `ReCreateMatch()` | `:253`（函数 `:451-469`） | 否 |
| ⑥ | `CheckIfCanRemoveUser` | `:255-257` | 否 |

两个重建函数的内部口径（实测）：

| 函数 | 门禁 | 分支 | 行号 |
|---|---|---|---|
| `ReCreateRoom()` | `if (m_Type==eBattleType_Room)` `:438` | 玩家 `eUserPlayingStatus_OffLine` → `continue` 跳过 `:443`；`roomid==0` 且 `AskCreateRoom(pUser,m_MapID,m_Password,true,it->first)` `:444`；成功后取 `pUser->GetRoomPlayer()->m_RoomID` `:445`；其余玩家 `AskAddRoom(pUser,roomid,...)` `:446` | `:436-449` |
| `ReCreateMatch()` | `if (m_Type==eBattleType_Match)` `:453` | **离线**：`TeamStopMatch` `:458` + `UserRemoveTeam` `:459`（退出匹配队列），随后两条 `Assert`（`BattleType==Free` `:460`、`BattleState==Free` `:461`）；**在线**：`UserStopTeam` `:464` + `ChangeTypeWithState(eBattleType_Match, eBattleState_Wait)` `:465`（回到等待态、重新排队） | `:451-469` |

### 13.8.2 语义定性（决定「要不要补」的关键）

**这三件（①④⑤）都不是结算，而是「玩家状态回收」**：把孤儿战斗里的玩家放回可再玩状态——
房间战玩家重新有房、匹配战玩家重新进匹配队列、在线玩家重新排队。
结算只由 `CaculateResult` 承担，且 `:263` 保证孤儿路径**一个字节都不结算**（与 §13.1-④ / §13.7.2 一致）。

推论：① 的对象是 **SS（进程间确认）**，④⑤ 的对象是 **玩家状态（CS 自身数据）**。
前者补不补取决于 SS 侧还需要不要这条确认，后者补不补取决于 Java 里玩家会不会卡死——两者不应一刀切。

### 13.8.3 Java 现状（实测行号）

- **孤儿清除体**：`central-server/.../battle/BattleManager.java:309` `removeOrphanBattle(long)`
  —— `battleMap.remove` `:310` → 逐个玩家解 `userToBattleId` `:315-317` → `releaseBattleSlot` `:318`（回收实例承载计数）→ warn 日志 `:319`。
  类注释 `:300` 明确「**SHALL NOT 触发结算、SHALL NOT 通知 SceneServer**」，`:295-298` 注释显式对齐
  C++ `CSBattleMgr_SSMsg.cpp:35-40`。⇒ **不碰玩家状态、不通知 SS**（与 `destroyBattle` `:321-` 的
  `notifySceneServerDestroyBattle` 形成对照）。
- **匹配态**：`MatchmakingService` 的 `waitingPlayers` 队列（`:57`、入队 `:326-331`、出队 `:340-341`）+ `matchPlayers` `:87`；
  玩家战斗态由 `UserBattleInfo`（`central-server/.../user/UserBattleInfo.java`，`type` `:19` / `state` `:20`、`changeTypeWithState` `:58`）持有，
  枚举 `BattleType` / `BattleState` 已移植（对齐 C++ `CSUser.h:16-21`）。
- **房间**：`BattleRoom` 由 `BattleManager.createRoom` `:346` / `createBattleRoom` `:362` 维护 `battleRoomMap` + `userToRoomId`。

### 13.8.4 评估结论表

| 项 | 是否补 | 理由 |
|---|---|---|
| ① `FinishBattleResponse` 回 SS（`CSBattle.cpp:237-240`） | **暂不补** | 孤儿是 SS 自己上报的差集，**SS 侧已无该战斗**；多发一条可能触发 SS 侧二次处理。收益低、风险非零 |
| ⑤ `ReCreateMatch()` 离线分支：`TeamStopMatch` + `UserRemoveTeam`（`CSBattle.cpp:458-459`） | **建议补**（原文保留）→ **已实施**（2026-10-31，change `align-cpp-recreate-match-on-orphan`；落点、类型来源决策、`clear(2)` 口径修正与【待确认】见 **§13.9**） | 成本低（Java `MatchMgr` 已有同名原语，见 §13.8.6）、收益明确：避免玩家卡在「已在对局中」而无法再匹配 |
| ⑤ `ReCreateMatch()` 在线分支：`UserStopTeam` + `ChangeTypeWithState(Match, Wait)`（`CSBattle.cpp:464-465`） | **建议补（与上一行同一 change）**（原文保留）→ **已实施**（同上，change `align-cpp-recreate-match-on-orphan`，见 **§13.9**） | 与离线分支同属一个函数、同一门禁 `:453`；拆开做会留下半套状态机（只退一部分人） |
| ④ `ReCreateRoom()`（`CSBattle.cpp:436-449`） | **暂不补** | Java 侧房间战「GC → CS → SS」链路本身未实现（`AskCreateRoom` / `AskAddRoom` 上游能力缺失，证据见 §13.8.6），补它需要先有房间战链路；登记为【待确认】 |
| ⑥ `CheckIfCanRemoveUser`（`CSBattle.cpp:255-257`） | 本次不评 | 属 CS 玩家对象回收，与 Java 的会话/连接生命周期不是同一套模型，需另立主题考古 |

> **（2026-10-31 就地标注，原文不动）** 上表 ⑤ 的两行（离线分支 / 在线分支）已由 change
> `align-cpp-recreate-match-on-orphan` 实施，实施落点、类型来源决策、`clear(2)` 口径修正、越界发现与
> 残余【待确认】见 **§13.9**。①（`FinishBattleResponse`）与 ④（`ReCreateRoom()`）维持「暂不补」，
> 理由与 §13.8.5 的 P2 定级均不变。

### 13.8.5 触发面评估（决定优先级：P2）

- 孤儿差集的触发面是「**SS 建连/重连上报 `SyncAllBattleInfo`，CS 侧存在归属该 SS 又不在 `playbattle` 里的战斗**」。
- **当前几乎恒为空**：单 SS 部署且 SS 如实上报 `playbattle` 时差集为空；§12.2 的日志实证样本也只有
  `playing=0 / maxBattleId=0`（`logs/scene-server.log:55` → `logs/central-server.log:47` / `:48`，2026-10-31 16:11:57），
  CS 侧通常没有「归属该 SS 又不在 `playbattle` 里」的战斗。
- ⇒ 上述缺口**当前不会真实发生**，属「**多 SS + SS 重连**」场景才暴露的隐患，**优先级 P2**，
  且依赖 §13.7.3 的残余前置依赖（多 SS 建连与按实例下发建战）真正落地后才可观测。

### 13.8.6 实施前置与越界发现（本轮新查证，仅报告、未动手改）

1. **⑤ 成本低的实测依据**：Java `MatchMgr` 已具备 C++ 三个原语的同名实现——
   `userRemoveTeam(MatchPlayer)` `central-server/.../match/mgr/MatchMgr.java:153`、
   `teamStopMatch(MatchPlayer)` `:204`、`userStopTeam(MatchPlayer)` `:217`；
   「回 Wait 重新排队」的 `changeTypeWithState(BattleType.Match, BattleState.Wait)` 也已有现成调用点
   （`central-server/.../match/team/MatchTeam.java:158`），玩家句柄经 `CsMatchPlayer.getBattleInfo()`
   （`central-server/.../match/player/CsMatchPlayer.java:101`）可取。⇒ 补 ⑤ 基本是「接线」，不是新机制。
2. **④ 上游缺失的实证**（越界发现）：`central-server` **没有任何 GC→CS 的建房/加房 handler**——
   `grep -rnE 'AskCreateRoom|AskAddRoom'` 在 `central-server/src` **零命中**，只有 proto 定义了
   `eMsgToGSToCSFromGC_AskCreateRoom = 8260` / `AskAddRoom = 8261`（`common/src/main/proto/GCToCS.proto:49` / `:50`，
   message `:209` / `:216`）。且 `BattleManager.createRoom` `:346` 与 `createBattleRoom` `:362` 在
   `central-server/src` **零调用点**（连单测都没有）⇒ 房间创建 API 目前是**没有上游的死代码**。
   这是「`ReCreateRoom()` 暂不补」的硬证据：补了也没有可复用的建房链路，且会先引入一套未有需求的实现。
3. **`Battle` 模型无战斗类型字段**（越界发现）：`central-server/.../battle/model/Battle.java` 字段实测只有
   `battleId` `:9`、`creatorId` `:11`、`mapId` `:15`、`status` `:19`、`players` `:21`、`ssId` `:38` 等，
   **没有 `eBattleType_Match` / `eBattleType_Room` 的等价字段**。C++ ④⑤ 都靠 `m_Type` 门禁，
   Java 若补 ⑤ 需先确定类型来源：要么给 `Battle` 增类型字段（建战入口写入，对齐 C++ `m_Type`），
   要么退回读玩家的 `UserBattleInfo.getBattleType()`。**这是补 ⑤ 的真正前置，成本高于「接线」本身**。
4. **① 的一个反直觉点**（越界发现）：Java **正常**结束路径其实**已经**在发 `FinishBattleResponse`——
   `central-server/.../handler/FinishBattleHandler.java:53` → `:56` `sendFinishBattleResponse`，
   `setBattleid` `:65`、`setRst(ok)` `:66`、`NetUtils.sendServerMessage` `:68-72`。
   两处差异值得另立主题：C++ `:239` **恒 `set_rst(true)`**，Java 用 `ok = completeBattleFromSceneResult(...)`（`FinishBattleHandler.java:50`，失败时回 `false`）；
   C++ 按 `m_n32SSID` 查 SS 后定向发（`GetSSInfoBySSID` `:240`），Java 用**入站 `ctx.channel()`** 回包 `:68`
   ——多 SS 下若 `FinishBattle` 与建战不在同一连接，回包对象可能与 C++ 语义不一致（本轮未验证，登记）。
   ⇒ ① 在**孤儿路径**上确实缺，但缺口面比 §13.4 原表写的更窄：只缺「孤儿清除时那一条」。

### 13.8.7 【待确认】（不可外推）

1. **房间战是否在移植范围内**：`GCToCS.proto` 已定义 8260/8261 但 `central-server` 无 handler、`createRoom` / `createBattleRoom`
   零调用点。若后续不做房间战，`ReCreateRoom()` 应永久不补；若要做，`ReCreateRoom()` 应与房间战主链同一 change 一并补，不要单独补。
   **本轮未查是否有房间战移植计划。**
2. **补 ⑤ 时类型从哪来**：`Battle` 无类型字段（§13.8.6 第 3 条）。是给 `Battle` 增字段，还是按玩家
   `UserBattleInfo` 判定，需要主 agent 定；**本轮不定**。
3. **「孤儿差集恒为空」只有日志旁证**：§12.2 样本为 `playing=0 / maxBattleId=0`，并非「非 0 `maxBattleId` + 非空 `playbattle` 且差集为空」的
   正面样本；§13.5 第 1 条（端到端现网观测）**仍未解除**，P2 的定级依赖该观测。
4. **`FinishBattleResponse` 在 SS 侧到底有没有消费方**：本轮未查 `SceneServer` 对该消息的处理（是否只记日志、是否触发二次清理）。
   若 SS 侧零消费，① 的「暂不补」可升级为「永不补」；若有消费方，需重新评估风险。

### 13.8.8 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| 孤儿清除唯一调用点 `OnFinish(NULL)` | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:37`（erase `:38`、delete `:39`） |
| `OnFinish` 主体 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:236-259` |
| ① `FinishBattleResponse` | 同文件 `:237-240`（`PostMsgToSS` `:240`） |
| ② 不结算依据 | 同文件 `:261` `CaculateResult`，首行 `:263` `if (pFinishMsg==NULL) return;` |
| ④ `ReCreateRoom()` / ⑤ `ReCreateMatch()` | 同文件 `:436-449` / `:451-469`（门禁 `:438` / `:453`；离线分支 `:457-462`、在线分支 `:463-466`） |
| C++ `AskCreateRoom` / `AskAddRoom` 定义与 GC 入口 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr_AskHandler.cpp:81` / `:114`；`CSBattleMgr_GCMsg.cpp:78-86` / `:100-108` |
| Java 孤儿清除体 | `central-server/.../battle/BattleManager.java:309-322`（注释 `:295-300`、remove `:310`、解绑 `:315-317`） |
| Java 正常路径已发 `FinishBattleResponse` | `central-server/.../handler/FinishBattleHandler.java:53`、`:56-75`（`setRst(ok)` `:66`） |
| Java 匹配原语（补 ⑤ 的落点） | `central-server/.../match/mgr/MatchMgr.java:153` / `:204` / `:217`；`MatchTeam.java:158`；`CsMatchPlayer.java:101` |
| Java 房间 API（零调用点） | `central-server/.../battle/BattleManager.java:346` `createRoom`、`:362` `createBattleRoom`；`model/BattleRoom.java:15` |
| 房间协议已定义无 handler | `common/src/main/proto/GCToCS.proto:49`（8260）、`:50`（8261）、message `:209` / `:216` |
| Java `Battle` 模型无类型字段 | `central-server/.../battle/model/Battle.java:9-38`（字段实测清单，无 battleType；**2026-10-31 已补齐类型字段，见 §13.9**） |
---

### 13.9 实施记录：孤儿清除的匹配玩家状态回收（2026-10-31，change `align-cpp-recreate-match-on-orphan`）

> **本节性质**：记录 §13.8.4 评估为「建议补」的 ⑤ `ReCreateMatch()` 两个分支**已落地**。
> 本节**只做文档回写**，不改 Java 代码、不 commit、不动 openspec。
> C++ 行号 `grep -n` 实测（目录真名 `cpp_lastwar`，检索排除 `CommonCPlus/` 与 `ThirdFunc/`；
> 唯一例外是 `EUserPlayingStatus` 枚举定义在 `CommonCPlus/Include/FBAll_Const.h:672`，本次**只作取值核对**，
> 不作为移植依据）。Java 行号为本轮工作区实测值（change 尚未提交，行号可能随后续提交漂移）。
> **注意**：bash 下 `grep "a\|b"` 的 BRE 交替在本环境静默返回 0 匹配，本节所有交替均用 `grep -E`。

#### 13.9.1 类型来源决策（本轮确定：战斗对象自带 `battleType`）

- **决策**：给 `Battle` 新增 `battleType` 字段，对齐 C++ `CSBattle.h:31` `BattleType m_Type;`；
  回收分支的判定以**战斗对象自带字段**为准，**不**用玩家的 `UserBattleInfo` 反推。
- **理由一（C++ 时序证据，最硬）**：`OnFinish` 的步骤顺序是 ③ 先把**所有**玩家的战斗信息清成空闲
  （`CSBattle.cpp:249` `pUser->GetUserBattleInfoEx().Clear(2);`，循环 `:243-250`），
  ⑤ `ReCreateMatch()` 才在 `:253` 执行 ⇒ **进入 ⑤ 时每个玩家的 `BattleType` 都已被清成 `eBattleType_Free`**，
  「按玩家状态反推战斗类型」在 C++ 侧**根本拿不到**「这是一场匹配战」的信息。
- **理由二（数据所有权）**：`UserBattleInfo` 是每用户状态，会在清理过程中被 `Clear()` 抹掉；
  战斗对象此时才是唯一活着的真相源。
- **理由三（门禁位置）**：C++ 的门禁本身长在战斗对象上（`:453` `if (m_Type==eBattleType_Match)`）。
  房间 / 引导战将来接入时只需在建战入口写一个值，不必修改回收逻辑。
- **枚举沿用既有移植**：`central-server/.../user/BattleType`（Free / Room / Match / Guide1 / Guide2），
  对齐 C++ `CentralServer/CSBattleMgr/CSUser.h:9-16`（`enum BattleType` `:9`、`eBattleType_Free` `:11`、
  `Room` `:12`、`Match` `:13`、`Guide1` `:14`、`Guide2` `:15`、枚举收括号 `:16`）。
  > 行号勘误：§13.8 系列此前记为 `CSUser.h:8-14`，本轮实测为 `:9-16`，且该文件位于
  > `CentralServer/CSBattleMgr/`（非 `CSUserMgr/`）⇒ **以本轮实测为准**。

#### 13.9.2 实施落点（Java 行号实测）

| 改动 | 落点 | 语义 |
|---|---|---|
| 类型字段 | `central-server/.../battle/model/Battle.java:47`（import `:8`、getter `:66`、setter `:75`、Javadoc `:42-46`） | `null` = 未登记，孤儿回收 SHALL 跳过 |
| 类型写入 API | `BattleManager.java:347-353` `setBattleType(long, BattleType)`（战斗不存在时静默返回 `:349-351`） | 供建战入口登记类型 |
| 孤儿取出 | `BattleManager.java:319-330` `takeOrphanBattle(long)`：`battleMap.remove` `:320` → 解 `userToBattleId` `:324-326` → `releaseBattleSlot` `:327` → `recycleMatchPlayers` `:328` | 返回被移除的战斗（新增 API，便于单测直接断言） |
| 孤儿清除 | `BattleManager.java:332-339` `removeOrphanBattle` 委托 `takeOrphanBattle`（`:333`），warn 日志 `:337` 保留 | 对外行为与返回值**不变** |
| 回收体 | `BattleManager.java:362-397` `recycleMatchPlayers(Battle)`：门禁 `:363`、`userService` 缺失 `:366-368` 直接返回、逐玩家 `:370-395`、在线 `:380-385`、离线 `:386-393`、info 日志 `:396` | 不结算、不通知 SS（Javadoc `:355-358`） |
| 玩家句柄 | `BattleManager.java:399-407` `resolveBattleInfo`（异常吞掉返回 null `:403-406`）；`409-424` `findMatchPlayer`（遍历 `matchMgr.getAllTeamMap()` 按 `getUserId()` 命中） | 取不到就跳过该玩家，不让清除失败 |
| 可选依赖 | `BattleManager.java:61-62` `@Autowired(required=false) MatchMgr matchMgr` | 缺失时只做状态重置 |
| 匹配原语（既有） | `MatchMgr.java`：`userRemoveTeam` `:153`、`teamStopMatch` `:204`、`userStopTeam` `:217`、`getAllTeamMap` `:87` | 与 §13.8.6 第 1 条一致，本次是「接线」不是新机制 |
| 在线判据 | `central-server/.../service/UserStatusService.java:746-748` `isUserOnline(Long)`（`onlineUsers.containsKey(userId)`） | 替代 C++ `GetUserPlayingStatus()==eUserPlayingStatus_OffLine`（`CSUser.h:98` / getter `:132`） |
| 建战入口登记 | **未落地** —— 见 §13.9.5 第 1 条（越界发现） | — |
| 测试 | 新增 `central-server/src/test/.../battle/BattleManagerMatchRecyclerTest.java`：5 用例 `:31`（在线回 Match/Wait）、`:48`（离线回 Free/Free）、`:65`（非 Match 不动）、`:81`（类型未登记跳过）、`:96`（玩家信息不可得仍清除成功）；辅助 `:107` `managerWith`、`:115` `putBattle`（反射写 `battleMap`、直接 `battle.setBattleType` `:118`） | 全模块 `mvn test` 通过（scene-server 1014、central-server 121） |

#### 13.9.3 实现中发现并修正的口径：回空闲必须走 `clear(2)`

- **现象**：`UserBattleInfo.changeTypeWithState(BattleType.Free, ...)` 会抛 `IllegalStateException`
  （`central-server/.../user/UserBattleInfo.java:64-68`；类注释 `:10-11` 说明这是把 C++ 的
  `Assert(type != eBattleType_Free)` 翻成异常）⇒ 「离线玩家回到空闲」**不能**走 `changeTypeWithState`。
- **修正**：离线分支改为 `info.clear(2)`（`BattleManager.java:392`），与 C++ `OnFinish` 步骤 ③ 的
  `pUser->GetUserBattleInfoEx().Clear(2)`（`CSBattle.cpp:249`）**同函数、同参数**。
- `clear(int)` 的语义（`UserBattleInfo.java:50-56`）：`type=Free`、`state=Free`、`battleId=0`、`battleGrpId=0`，并记录原因码。
- **与 C++ 的等价性（易看漏）**：C++ 是「③ 把所有玩家清成空闲（`:249`）→ ⑤ 在线玩家再改成 Match/Wait（`:465`）」；
  Java 是「在线分支直接置 Match/Wait（`:384-385`）、离线分支 `clear(2)`（`:392`）」——
  **两条路径终态一致**：在线 = `Match/Wait`、离线 = `Free/Free`（C++ 离线分支后的两条 `Assert`
  `:460`/`:461` 断言的就是这个终态）。
- **残差（越界发现，未处理）**：Java 在线分支不再执行 `clear`，故 `battleId` **不会**被置 0
  （`changeTypeWithState` 只写 `type` + `state`，`UserBattleInfo.java:69-70`）；
  C++ 在线玩家的 `battleId` 已在 `:249` 被清零 ⇒ 二者不一致，见 §13.9.6 第 4 条。

#### 13.9.4 C++ 口径核对（行号实测）

| `OnFinish` 步骤 | C++（实测） | Java 对应 | 结论 |
|---|---|---|---|
| ① `FinishBattleResponse` | `CSBattle.cpp:237-240` | 不补 | 维持「暂不补」（§13.8.4 理由不变） |
| ② `CaculateResult` | `:241` 调用 / 函数 `:261` / 首行 `:263` NULL 直接 return | 不结算（`BattleManager.java:303-304`、`:356-358` 的 SHALL NOT） | ✅ 一致 |
| ③ 遍历清空玩家战斗信息 | `:243-250`，`Clear(2)` `:249` | 折叠进 `recycleMatchPlayers`：离线 `clear(2)`、在线置 Match/Wait | ✅ 终态一致（§13.9.3） |
| ④ `ReCreateRoom()` | `:252`，函数 `:436-449`，门禁 `:438` | 不补 | 维持「暂不补」（房间战上游缺失，§13.8.6 第 2 条） |
| ⑤ `ReCreateMatch()` | `:253`，函数 `:451-469`，门禁 `:453`，离线 `:457-462`，在线 `:463-466` | `BattleManager.recycleMatchPlayers` `:362-397` | ✅ **已对齐** |
| ⑥ `CheckIfCanRemoveUser` | `:255-257` | 不涉及 | 模型不同，另立主题 |

#### 13.9.5 越界发现（本轮查证，**仅报告、未动手改**）

1. **类型登记缺生产调用点（最重要）**：`openspec/changes/align-cpp-recreate-match-on-orphan/tasks.md:9-10`
   的 2.1 已勾选，但 `MatchmakingService.java` **未改**——
   `git status --short` 只列出 `BattleManager.java`、`Battle.java` 两个 modified 与新增测试；
   全库 `grep -rn "setBattleType" --include=*.java` 在 `MatchmakingService.java` **零命中**
   （`createBattle` `:533` 之后是 `registerBattleSnapshot(...)` `:561`，其内部的
   `battleManager.registerSceneBattle(...)` `:805-811`；而 `BattleManager.registerSceneBattle`
   `:132-147` 只写 `battleId`/`battleName`/`mapId`/`maxPlayers`/`status`/`ssId`，**不写 `battleType`**）。
   ⇒ 运行时 `Battle.battleType` 恒为 `null`，`recycleMatchPlayers` 的门禁 `:363` 恒为假，
   回收在**生产路径上不会真正执行**；单测通过是因为它绕过生产入口直接改模型字段（测试 `:118`）。
   **需主 agent 决定是否补这一行（见 §13.9.6 第 1 条）。**
2. **`tasks.md:17` 措辞与代码不一致**：任务写「离线 → `changeTypeWithState(Free, Free)`」，实现是 `clear(2)`
   （§13.9.3）。delta spec `specs/orphan-battle-player-recycle/spec.md:12-16` 只要求「置为空闲/空闲 +
   不残留匹配队伍归属」，**未指定 API** ⇒ spec 文本仍成立；`tasks.md` 措辞需由主 agent 在归档同步时对齐
   （本轮不动 openspec）。
3. **注释块与方法错位（无行为影响）**：`BattleManager.java:302-312` 是原 `removeOrphanBattle` 的 Javadoc
   （`@return 是否真的清除了一场战斗` `:311`），其后紧跟的是 `takeOrphanBattle` 的独立 Javadoc `:313-318`，
   而 `removeOrphanBattle` 本体 `:332` **反而没有 Javadoc**。
4. **`clear(2)` 的原因码 2 无语义注释**：`UserBattleInfo.java:44-49` 的 Javadoc 只解释了 11/22/33，
   并把「1/2/3/5/6」笼统留给后续战斗生命周期，未写明 2 = C++ `OnFinish` 的孤儿/结束清理语义。

#### 13.9.6 【待确认】（不可外推）

1. **建战入口是否补写 `battleType`**：见 §13.9.5 第 1 条。不补则本次实施在**运行时等价于未生效**
   （单测仍绿，因为单测直连模型字段）。
2. **建战后 `MatchTeam` 是否仍在 `MatchMgr.getAllTeamMap()` 里** —— 决定 `userStopTeam`（在线）与
   `teamStopMatch` + `userRemoveTeam`（离线）是否真生效。`findMatchPlayer`（`BattleManager.java:409-424`）
   完全依赖遍历 team map 命中玩家；若匹配成局后队伍已从 map 移除，这三个调用**全部落空**，只剩状态重置。
   本轮未查证（`MatchMgr` 建战后对 team 的处置未追）。
   > **（2026-11-01 已验证并处置：change `fix-orphan-recycle-team-detach`）** 结论：**是，仍在** ——
   > `MatchMgr.java:61` 的 `allTeamMap` 全类只有三处写：`userCreateTeam` 的 `put`（`:109`）、
   > 其 `addOneUser` 失败回滚 `remove`（`:111`）、`userRemoveTeam` 队长解散后的 `remove`（`:167`），
   > **建战与对账路径都不触碰它**（`getAllTeamMap` `:87-88` 只做只读暴露）
   > ⇒ `findMatchPlayer`（本轮实测 `BattleManager.java:412-425`，原记 `:409-424` 因本节新增注释下移）
   > 能查到玩家所属队伍，「句柄解析」这一环成立。
   > 但**生效性仍不成立**：`userRemoveTeam` 在本路径上必然无效（`MatchMgr.java:155` 要求
   > `Match`+`Wait`，C++ `CMatchMgr.cpp:57-58` 同），且 `MatchTeam.removeOneUser`
   > （`MatchTeam.java:169`）首行还有 `if (inMatch) return false;`。
   > ⇒ 该调用已由 change `fix-orphan-recycle-team-detach` 从离线分支移除，完整验证见 **§13.10**。
3. **`UserStatusService.isUserOnline` 与 C++ `eUserPlayingStatus_OffLine` 的等价性**：
   Java 判据是 `onlineUsers.containsKey(userId)`（`UserStatusService.java:746-748`），
   C++ 判据是玩家对象字段 `m_eUserPlayingStatus`（`CSUser.h:98` / getter `:132`；取值 `OffLine=0`、`Playing=1`，
   枚举定义在排除范围内的 `CommonCPlus/Include/FBAll_Const.h:672-676`，仅作取值核对）；
   该字段由 `SetUserNetInfo` 置 `Playing`（`CSUser.cpp:88`）、`CSUser.cpp:95` 置 `OffLine`，
   **是否含「断线宽限 / 重连中」语义未追**。若二者不等价，在线/离线分支会走反。
4. **在线分支的 `battleId` 残留**（§13.9.3 末段）：Java 在线玩家回收后 `battleId` 仍是孤儿战斗号，
   与 C++（`:249` 已清零）不一致，是否需要对齐未定。

#### 13.9.7 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| C++ 战斗类型字段 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.h:31` `BattleType m_Type;` |
| C++ `BattleType` 枚举 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUser.h:9-16` |
| C++ `OnFinish` 步骤 ③ `Clear(2)` | `CSBattle.cpp:249`（循环 `:243-250`） |
| C++ ⑤ `ReCreateMatch()` | `CSBattle.cpp:451-469`（门禁 `:453`、离线 `:457-462`、在线 `:463-466`、终态 Assert `:460`/`:461`） |
| C++ 在线判据 | `CSUser.h:98` / getter `:132`；`CSUser.cpp:88`（置 Playing）、`:95`（置 OffLine） |
| Java 类型字段 | `central-server/.../battle/model/Battle.java:47`（getter `:66`、setter `:75`） |
| Java 类型写入 API | `central-server/.../battle/BattleManager.java:347-353` |
| Java 孤儿取出 / 清除 | `central-server/.../battle/BattleManager.java:319-330` / `:332-339` |
| Java 回收体 | `central-server/.../battle/BattleManager.java:362-397`（`:392` `clear(2)`、`:384-385` Match/Wait） |
| Java 玩家/队伍句柄解析 | `central-server/.../battle/BattleManager.java:399-407` / `:409-424` |
| Java 匹配原语（既有） | `central-server/.../match/mgr/MatchMgr.java:153` / `:204` / `:217` / `:87` |
| Java 在线判据 | `central-server/.../service/UserStatusService.java:746-748` |
| Java 状态重置原语 | `central-server/.../user/UserBattleInfo.java:50-56`（`clear`）、`:64-71`（`changeTypeWithState`，拒 Free `:66-67`） |
| Java 建战入口（**未写类型**） | `central-server/.../service/MatchmakingService.java:533` `createBattle` → `:561` `registerBattleSnapshot` → `:805-811` `registerSceneBattle`；`BattleManager.registerSceneBattle` `:132-147` |
| Java 测试 | `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/battle/BattleManagerMatchRecyclerTest.java:31/48/65/81/96` |

### 13.10 离线玩家队伍归属的可行性验证（2026-11-01，change `fix-orphan-recycle-team-detach`）

> **本节性质**：解除 §13.9.6 第 2 条【待确认】——「建战后 `MatchTeam` 是否仍在 `MatchMgr.getAllTeamMap()`」。
> 本节**只做文档回写**，不改 Java 代码、不 commit、不动 openspec（原文一律保留，结论以追加方式登记）。
> C++ / Java 行号均为本轮 `grep -n` 实测（目录真名 `cpp_lastwar`，检索排除 `CommonCPlus/` 与 `ThirdFunc/`；
> 交替一律用 `grep -E`，BRE 的 `\|` 在本环境会静默返回 0 匹配）。
> Java 行号为 change 未提交状态的工作区实测值，可能随后续提交漂移。

#### 13.10.1 三层验证结论表（结论：**队伍仍在 map，但三个摘队调用都不成立**）

| 层 | 待验证命题 | 结论 | 硬证据（本轮实测） |
|---|---|---|---|
| ① | 建战后 `MatchTeam` 是否仍在 `MatchMgr.getAllTeamMap()` | **是，仍在** | `MatchMgr.java:61` `allTeamMap` 声明；全类仅三处写：`put` `:109`、回滚 `remove` `:111`、队长解散 `remove` `:167`；只读暴露 `getAllTeamMap()` `:87-88`。**建战（`MatchmakingService.onBattleMatched` `:487-518`）与对账路径均不触碰** ⇒ `findMatchPlayer` 遍历（`BattleManager.java:412-425`）能命中 |
| ② | `userRemoveTeam` 在本路径上是否生效 | **否，必然无效** | Java 门禁 `MatchMgr.java:155`：要求 `BattleType==Match && BattleState==Wait`（Javadoc `:150` 已注明对应 C++ `CMatchMgr.cpp:57-58`，实测 C++ `:57` 判 type、`:58` 判 state）；不满足即 `return false` 并打 reject warn（`:156-158`）。**C++ 同样无效**：`OnFinish` 步骤 ③ 已先对所有玩家 `Clear(2)`（`CSBattle.cpp:249`，循环 `:243-250`）⇒ 进入 `ReCreateMatch` 时 type 已是 `Free`，`UserRemoveTeam`（`:459`）被 `:57` 拒掉；C++ 用 `:460`/`:461` 两条 `Assert(type==Free && state==Free)` 把「离线玩家终态就是 Free/Free、队伍没被摘」当作**既定事实**写死 |
| ③ | `MatchTeam.removeOneUser` 是否可靠 | **否，同样不可靠** | `MatchTeam.java:168-171`：首行 `if (inMatch) return false;`（字段 `:44`，构造置 false `:61`，`switchMatch` `:238-239` 是唯一写入点）；`dissolve` `:202-205` 有同一门禁。匹配中/成局前后 `inMatch` 常为 true ⇒ 非队长路径直接失败 |

- **合成结论**：孤儿清除的离线分支上，「把队伍从匹配域摘干净」在 C++ 与 Java **都做不到**——
  C++ 自己也只是「先 `TeamStopMatch` 再 `UserRemoveTeam`，两个都大概率空转，靠 `Clear(2)` 收口」。
  因此「玩家战斗状态清空」才是这一路径上**唯一确定生效**的语义，队伍归属只能按**尽力而为**处理。

#### 13.10.2 复核补充：Java 侧「恒被拒」的机制与 C++ **不同**（越界发现，仅报告未改码）

- **C++ 的拒绝发生在状态层**：`OnFinish` 先 `Clear(2)`（`CSBattle.cpp:249`）把 type 打成 `Free`，
  `UserRemoveTeam` 才被 `:57` 拦掉；且 C++ 战斗中玩家状态是 `Play`
  （`CCSBattle::OnCreate` `:223-234`，先 `Assert(state==Async)` `:230` 再 `ChangeState(Play)` `:231`），
  即便不先 `Clear` 也会被 `:58` 的 `Wait` 判定拦掉。
- **Java 生产代码没有任何 `Async`/`Play` 写入点**：全库
  `grep -rn "BattleState.Play|BattleState.Async"` 在主源码中**零命中**
  （仅测试 `BattleManagerMatchRecyclerTest.java:34/51/68/84`、`UserBattleInfoTest.java:49`、
  `MatchMgrBattleStateTest.java:89` 手工置过）。玩家状态在 `MatchTeam.addOneUser` 被置为
  `Match/Wait`（`MatchTeam.java:158`，对应 C++ `CMatchTeam.cpp:80`）后**就停在 Wait**，
  直到被 `clear` / `changeTypeWithState` 改写。
- **由此推出的实际后果（比结论 ② 更值得警惕）**：若把 `userRemoveTeam` 放回离线分支，
  Java 侧 `MatchMgr.java:155` 的门禁**反而会通过**（type=Match、state=Wait 恒成立），
  而 `dissolve`/`removeOneUser` 的 `inMatch` 门禁在成局回调 `switchMatch(false)`
  （`MatchmakingService.java:498`，Javadoc `:480-485` 说明对齐 C++ `OnBattleMached` 的 `Switch(false)`）之后
  也**不拦** ⇒ 调用会**真的解散队伍**：`allTeamMap.remove` `:167` + 全队
  `clearPlayersOnDestroy()` `:169` → 每位队员 `clear(33)`（`MatchTeam.java:230-232`，`clear(33)` `:231`），
  **副作用波及同队其他玩家**，且原因码 33（队伍作废）与 C++ 的 2（战斗结束）不同。
  ⇒ 移除该调用在 **Java 侧比在 C++ 侧更必要**（C++ 只是空转，Java 会误伤队友）。
- **同源推论（越界发现，未处理）**：`teamStopMatch` 也是尽力而为——Java `MatchMgr.java:209`
  `if (!team.isInMatch()) return false;` 与 C++ `CMatchMgr.cpp:112`
  `if (pTeam->mInMatch==false) return false;` 同门禁，而成局回调已把 `inMatch` 置 false
  ⇒ 该调用在孤儿路径上大概率同样返回 false。这与 spec 改后的「尽力摘出、摘不掉以状态清空为准」口径一致。

#### 13.10.3 本 change 的处置（已落地，本节只登记不改码）

| 项 | 内容 | 落点（工作区实测） |
|---|---|---|
| 代码 | 离线分支**移除** `matchMgr.userRemoveTeam(player)`；**保留** `matchMgr.teamStopMatch(player)`（尽力摘出匹配列表）与 `info.clear(2)` | `BattleManager.java:386-396`（`teamStopMatch` `:392`、`clear(2)` `:395`）；分支注释 `:387-390` 写明「恒被 `MatchMgr.java:155` 的 Match/Wait 校验拒绝，C++ 亦为先 `Clear(2)` 再 `UserRemoveTeam`，同样无效」 |
| spec | `orphan-battle-player-recycle` 离线场景由「SHALL NOT 残留任何匹配队伍归属」改为「**SHALL 尽力把该玩家所属队伍移出匹配列表；队伍仍处于匹配中而不可移除时，SHALL 以战斗状态已清空为准，SHALL NOT 因此判定清除失败**」（MODIFIED） | `openspec/changes/fix-orphan-recycle-team-detach/specs/orphan-battle-player-recycle/spec.md:16-17`（场景 `:12-17`） |
| 未变项 | 在线分支（回 `Match/Wait`，`BattleManager.java:380-385`）、状态清空语义、`resolveBattleInfo`/`findMatchPlayer` 容错、`MatchMgr` 可选依赖（`:61-62`） | 与 §13.9.2/§13.9.3 一致 |
| 回归 | 全模块 `mvn test` 通过（scene-server 1014、central-server 121）；`openspec validate` 通过 | change `tasks.md` 3.2/3.3/3.4 已勾选 |
| 行号漂移 | 因新增 4 行注释：`recycleMatchPlayers` 由 `:362-397` 变为 **`:362-400`**、离线分支由 `:386-393` 变为 **`:386-396`**、`clear(2)` 由 `:392` 变为 **`:395`**、`resolveBattleInfo` `:399-407`→**`:402-410`**、`findMatchPlayer` `:409-424`→**`:412-425`** | §13.9.2 表与索引 ⑧ 中的旧行号**按只增不改原则保留原文**，以本表为准 |

#### 13.10.4 【待确认】（不可外推）

1. **是否要让匹配域提供「强制移除队员（忽略 `inMatch` / 忽略状态门禁）」的能力** —— 当前**不实现**：
   本 change 只做「移除无效调用 + spec 改口径」。若将来确需「孤儿清干净队伍归属」，应先补
   C++ 没有的新 API（`MatchMgr` 目前只有 `userRemoveTeam` `:153` / `teamStopMatch` `:204` /
   `userStopTeam` `:217` 三个 C++ 同名原语），属**超出 C++ 语义的自定义扩展**，需主 agent 决策。
2. **成局后队伍是否仍留在匹配列表里**（影响 `teamStopMatch` 是否真能摘出）—— 本轮只确认
   `inMatch` 被置 false（`MatchmakingService.java:498`），**未追** `IMatchList` 在成局时是否移除队伍
   （`MatchListNomal.removeOneTeam` `:84-86` / `MatchListVsAI.removeOneTeam` `:85-88` 的调用方未查）。
3. **在线分支 `userStopTeam` 的实际效果**：`MatchMgr.java:217-226` 只在队伍内标记 stopped（`team.stop` `:225`），
   玩家此时已不在匹配列表 ⇒ 标记本身无实际效果；C++ `CSBattle.cpp:464` 同样调 `UserStopTeam`，
   **语义一致、暂不改**，是否需要在「队友已散」时跳过未定。
4. **Java 缺 `Wait → Async → Play` 的战斗态推进**（§13.10.2）：C++ 有 `CSBattle.cpp:230-231`
   （`OnCreate` 内 `Assert(Async)` 后置 `Play`），Java 主源码**零写入点**。是否补、在哪里补
   （建战下发前 / SS 回执）属**另一个 change**，本轮只登记。
   **（2026-11-01 已实施：change `align-cpp-battle-state-progression`）—— 缺口已补齐，**
   **落点与语义见 `details/02-Battle主循环-CS侧建战状态机Wait-Async-Play.md`：下发前由**
   **`MatchmakingService.java:726` 调 `BattleManager.markPlayersAsync` 置 `Async` + 写 battleId，SS**
   **成功回执由 `CreateBattleResponseHandler.java:50` 调 `markPlayersInBattle` 置 `Play`，三条发送**
   **失败出口与 `rst=false` 出口统一 `rollbackPlayersToWait`。原文结论保留未删。**
5. **§13.9.6 第 1、3、4 条仍未解除**（建战入口未写 `battleType`；`isUserOnline` 与 C++
   `eUserPlayingStatus_OffLine` 等价性；在线分支 `battleId` 未清零）—— 本 change 未覆盖，继续挂起。

#### 13.10.5 源码定位（本节新增）

| 事实 | 位置 |
|---|---|
| C++ 队伍表 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/CMatchMgr.h:24` `map<UINT32,CCSMatchTeam*> mAllTeamMap;` |
| C++ `UserRemoveTeam` 门禁 | `CMatchMgr.cpp:55`（函数）、`:57`（type != Match）、`:58`（state != Wait）、`:59-60` 查表、`:62-68` 队长 `Dissolve`+`delete`+`erase` `:65`、`:69` `RemoveOneUser` |
| C++ `TeamStopMatch` 同源 `inMatch` 门禁 | `CMatchMgr.cpp:107-116`（`:112` `mInMatch==false` 返回 false、`:113-115` `RemoveOneTeam`） |
| C++ 战斗中置 `Play` | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:223-234` `OnCreate`（`Assert(state==Async)` `:230`、`ChangeState(Play)` `:231`） |
| C++ 入队置 `Match/Wait` | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchTeam.cpp:80` |
| C++ `OnFinish` 先 `Clear(2)` | `CSBattle.cpp:249`（循环 `:243-250`），`ReCreateMatch` 调用 `:253` |
| C++ 离线分支 + 终态 Assert | `CSBattle.cpp:457-462`（`TeamStopMatch` `:458`、`UserRemoveTeam` `:459`、Assert `:460`/`:461`） |
| Java 队伍表与三处写 | `central-server/.../match/mgr/MatchMgr.java:61`（声明）、`:87-88`（`getAllTeamMap`）、`:109`/`:111`/`:167` |
| Java `userRemoveTeam` 门禁 | `MatchMgr.java:153-176`（门禁 `:155`、reject warn `:156-158`、解散 `:165-173`、非队长 `:175`） |
| Java `teamStopMatch` / `userStopTeam` | `MatchMgr.java:204-214`（`inMatch` 门禁 `:209`）/ `:217-226` |
| Java `MatchTeam` `inMatch` 门禁 | `MatchTeam.java:44`（字段）、`:61`（初始 false）、`:168-171`（`removeOneUser`）、`:202-205`（`dissolve`）、`:238-239`（`switchMatch` 唯一写入点）；`clear(33)` `:230-232` |
| Java 成局回调关匹配标记 | `central-server/.../service/MatchmakingService.java:487-518` `onBattleMatched`（`switchMatch(false)` `:498`，Javadoc `:480-485`） |
| Java 战斗中态**无写入点** | 主源码 `grep -rn "BattleState.Play|BattleState.Async"` 零命中；`MatchTeam.java:158` 是生产路径上唯一的 `Wait` 写入点 |
| Java 回收体（本 change 后） | `central-server/.../battle/BattleManager.java:362-400`（门禁 `:363`、在线 `:380-385`、离线 `:386-396`、`teamStopMatch` `:392`、`clear(2)` `:395`、注释 `:387-390`）；`findMatchPlayer` `:412-425` |
| Java 状态重置原语 | `central-server/.../user/UserBattleInfo.java:50-56`（`clear`）、`:64-71`（`changeTypeWithState`，拒 Free `:66-67`） |
| change 的 delta spec | `openspec/changes/fix-orphan-recycle-team-detach/specs/orphan-battle-player-recycle/spec.md:12-17`（离线场景） |



## 14. 本 change 收尾对齐与归档（2026-11-25，change `port-cpp-battle-id-single-source`）

> 本节为**收尾回写**：对应 openspec 活动 change `port-cpp-battle-id-single-source`（归档与 delta spec 同步主 spec
> 由主 agent 单点执行，本节不涉）。上文 §1-§13（含 §11、§12、§13 各追加记录、2026-10-31「已被代码推翻」更正、
> 全部【待确认】与旧行号）**一律只增不改、保留原文**。本节登记的是「代码阶段 1-5 组已全部落地」的
> **收尾对齐结论与生产代码落点**，**不是**「本轮新改了哪些 Java 文件」——2026-11-25 本轮只做
> 「产物订正 + 全量回归 + 文档回写 + 归档」，**没有新增任何 Java 改动**。行号以 2026-11-25 实测为准；
> 旧行号（如 `:41`、`:69`、`:517-520`、`:168-175`）已因后续 change 漂移，仅在旧章节留档、不作为生效口径。

#### 14.1 C++ 语义收口（只读原件，绝对路径 + 2026-11-25 实测行号）

| 事实 | C++ 原件（绝对路径） | 结论 |
|---|---|---|
| 唯一发号器 | `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.h:41` `CCSBattleMgr::GenerateBattleID()` = `++m_un64MaxBattleID`；初值 0 见 `CSBattleMgr.cpp:21` | battleId 由 CentralServer **单点发号**，首个 battleId = 1；匹配 / 房间 / 引导三个建战入口共用同一计数器 |
| SS 只消费、不产号 | `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:26` `OnMsgFromCS_CreateBattle`；`:38-40/46-52` 取 `CSToSS.CreateBattle.battleid()` | battleId 作为 SS 战斗表键与 actor 路由键，SS 侧 SHALL NOT 产号 |
| 对账上报（触发一次） | `SceneServer/SSBattleMgr/SSBattleMgr_MsgPoster.cpp:17-36` 组装 `SSToCS::SyncAllBattleInfo`（`playbattle` 只放进行中、`maxbattleid` 取见过的最大值）；由 `SSBattleMgr.cpp:121-122` 的 `EVT_SS2CS_SyncAllGameInfo` 在（重）连后触发一次 | **SHALL NOT 周期重发**；对账是 SS→CS 单向、建链 / 重连各一次 |
| CS 续号与孤儿清理 | `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:14-50`；`:42-45` 用 `maxbattleid` 续号；`:31-40` 用 `OnFinish(NULL)` + `erase` + `delete` 清理差集孤儿 | 孤儿清理**不**触发奖励 / 成就 / 战绩结算 |
| 未知 battleId 丢弃 | `SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:84` 直接 `break` 丢弃 | Java 只补一条含 battleId 的 warn，不改变「不凭空建战」 |
| 死字段（勿移植） | `SceneServer/SSBattleMgr/SSBattleMgr.cpp:25` `m_un64MaxBattleID`（初值 1） | C++ 全库仅初始化、无更新点 ⇒ 死字段，**SHALL NOT 照抄移植** |

#### 14.2 Java 落点与生产调用点表（2026-11-25 实测，去 Spring Boot 目标态口径）

| 关注点 | Java 生产落点（实测行号，全限定名以仓库为准） | 结论 |
|---|---|---|
| 发号器构造 | `central-server/.../config/CentralBattleConfiguration.java:25-26` `public BattleIdGenerator battleIdGenerator() { return new BattleIdGenerator(); }` | **显式工厂构造 + 编译期 DI 图持有的进程级单例**；无 `@Component` / `@Autowired`，SHALL NOT `getInstance()` 桥接，不新增任何配置项（配置由 XML 提供） |
| 发号器实现 | `central-server/.../battle/BattleIdGenerator.java` | 进程内单一 `AtomicLong maxBattleId(0)`；`long next()` 前自增首个返回 1；`void raiseTo(long)` 只升不降（CAS 循环 `Math.max`）；`long current()`；无 `@Component`、无静态单例 |
| 两个建战入口共用 | `central-server/.../battle/BattleManager.java:84`、`central-server/.../service/MatchmakingService.java:500` 均调 `battleIdGenerator.next()` | 原先各自 `AtomicLong` + `incrementAndGet()` 已删 |
| 8229 handler 装配 | `central-server/.../bootstrap/CentralRuntimeBootstrap.java:242` `handlerFactory.syncAllBattleInfoHandler()` 显式构造；`SyncAllBattleInfoHandler` 只做反序列化 + 单行委托；`CentralServerDeserializerConfig` 注册 8229 → `SSToCS.SyncAllBattleInfo` | 复用 `common/src/main/proto/SSToCS.proto:257` 既有消息，**不改 proto** |
| CS 对账（续号 + 孤儿） | `central-server/.../battle/BattleReconciliationService.java:44` `battleIdGenerator.raiseTo(maxBattleId)` + 差集孤儿清理；后续归档 change `2026-10-31-align-cpp-reconcile-ss-ownership` 补 C++ `GetSSID()` 归属过滤口径 | 孤儿清理 SHALL NOT 触发结算 |
| SS 对账上报 | `scene-server/.../battle/service/BattleSyncAllBattleInfoService.reportToCentral()`：`playbattle` 只放 `BattleState.IN_PROGRESS`，`maxbattleid` 取全部战斗最大值；`ServerConnectionManager.trySendMsg(CENTRAL_SERVER, 8229, payload)` | 走服务器间线格式（A8），不碰客户端线格式 |
| 上报触发点 | `scene-server/.../connection/SceneServerConnector.java:61` 把 `reportToCentral()` 挂到建链 / 重连回调 | 等价 C++ `EVT_SS2CS_SyncAllGameInfo`，SHALL NOT 周期重发 |
| 未知 battleId 不建占位 | `scene-server/.../battle/service/BattleService.java:165-177` `findBattleForEnter(...)` 战斗缺失返回 null + warn（生产调用点 `battle/entry/BattleEntryAppService.java:71`） | **不创建占位战斗**（原 `ensureBattleForEnter` 已删） |
| 消息投递不建占位 | `scene-server/.../battle/manager/EnhancedBattleSessionManager.java:478-485` `submitBattleMessage(...)`：session 不存在 → warn + `return false`；`:41` 已是 `globalActor` | `BATTLE_ID_GENERATOR` 字段与 `updateAndGet` 已删 |

全库 `battleIdGenerator` / `updateAndGet` / `ensureBattleForEnter` / `BATTLE_ID_GENERATOR` 均零命中；
`BattleIdGenerator.java` 无 `@Component`（2026-11-25 实证，生产调用点存在）。

#### 14.3 代码归属（谁完成的，避免归错）

| 阶段 | 内容 | 完成方 |
|---|---|---|
| 阶段 1-3 | 唯一发号器、CS 侧 8229 消费、SS 侧对账上报 | 本 change `port-cpp-battle-id-single-source` **早期批次** |
| 5.1 | 删除 SS 侧死发号字段 `BATTLE_ID_GENERATOR` / `updateAndGet` | 已归档 change `2026-10-31-remove-dead-battle-id-generator` |
| 5.2 / 5.3 / 5.4 | 拒绝重复建战、删除两处本地兜底占位建战、补 `BattleServiceEnterBattleMissingTest` | 已归档 change `2026-10-31-align-cpp-reject-duplicate-create-battle` |
| 阶段 2 增强 | 孤儿对账按 SS 归属过滤（`GetSSID()` 口径）、连接管理器注入限定 | 已归档 change `2026-10-31-align-cpp-reconcile-ss-ownership`、`2026-10-31-fix-server-connection-manager-ambiguity` |

#### 14.4 验证证据（2026-11-25，Java 21）

| 验证项 | 结果 |
|---|---|
| 定向基线 | 14 tests / 0 failures（`BattleIdGeneratorTest` 3 + `BattleReconciliationServiceTest` 7 + `BattleSyncAllBattleInfoServiceTest` 2 + `BattleServiceEnterBattleMissingTest` 2） |
| 模块 / 全量回归 | `mvn -pl central-server test`、`mvn -pl scene-server test`、`mvn clean test` 全绿；全量 surefire 汇总 **1518 tests / 0 failures / 0 errors / 0 skipped**（300 个报告文件） |
| CI 门禁 | `python scripts/ci/check_all.py` 8 步 `ALL CHECKS PASSED`（编码 0 / 语言 0 / 战斗零锁 0 / 热更形态 0 / spotless / checkstyle / 契约测试全过） |
| openspec 校验 | `openspec validate --changes` 10 passed / 0 failed；`openspec validate --specs` 117 passed / 0 failed |
| 工作区 | `git diff --check` CLEAN |
| 运行日志实证（8229 通道生产触发） | `logs/scene-server-2026-11-16-1.log` 8 次 `[BATTLE_SYNC] reported SyncAllBattleInfo`；`logs/central-server-2026-11-16-1.log` 8 次 `SyncAllBattleInfoHandler - Received SyncAllBattleInfo`；`EnterBattle rejected` 0 次 |

#### 14.5 【待确认】遗留风险（不得写成真机通过）

1. **【待确认】本轮未跑 robot-client 真机全流程联调**：「登录 → 匹配 → 建战 → 选英雄 → 加载完成 →
   移动 / 技能，且日志无 `TrySelectHero` 超时」**未复验**。用户已明确裁定以「定向测试 + 全量回归 +
   运行日志实证」替代、走「收尾归档」路径；该项**留待人工联调**，SHALL NOT 写成「联调已通过 / 已验证无超时」。
2. **【待确认】删兜底风险未由真机解除**：归档 change `align-cpp-reject-duplicate-create-battle` 留下的
   【待确认】「删除兜底的风险评估依赖联调复验」（见 `08-Java迁移代码对照表.md` §16.3 第 1 条与 §16.5）
   **仍未由真机解除**；§16.5 的日志实证口径仅为「留存日志内未触发」，不可外推为线上永不触发。

> 上述两点是**验证覆盖边界**，不是代码缺陷；14.4 的测试 / 回归 / 日志实证均**不覆盖** robot-client 真机全流程。

#### 14.6 与本文 §11-§13 的关系（只增不改）

- §11 / §12 / §13 的既有追加记录、**2026-10-31「已被代码推翻」更正**、各【待确认】、旧行号与
  「`BattleIdGenerator` bean / `@Component` / `@Autowired` / `application.yml` / 进程级 Spring 单例」等
  **2026-10-30 考古快照的过时措辞**，一律**保留原文、不删不改、不重编号**。
- 口径订正（去 Spring Boot 目标态）：本节 14.2 一律采用**「显式工厂 + 编译期 DI 图构造并持有进程级单例」**，
  **SHALL NOT 引入 Spring 容器注解或 `getInstance()` 桥接，不新增任何配置项**；历史措辞只在旧章节留档。
- 行号口径：以 14.2 的 2026-11-25 实测为准；旧行号（`:41`、`:69`、`:517-520`、`:168-175` 等）已漂移，
  其中 `EnhancedBattleSessionManager.java:41` 现已是 `globalActor`。
- 本节为**生效口径**；§11-§13 与本节冲突处，以本节为准，但旧文不删。
- 细节与对照表状态见 `08-Java迁移代码对照表.md` §30；索引登记见 `details/00-索引与写作约定.md`「02」条目 2026-11-25 补充。
