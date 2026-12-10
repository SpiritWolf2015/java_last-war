---
status: current
owner: lastwar-docs
token: ss
updated: 2026-11-28
---

# 02 - Battle 主循环：CS→SS 建战实例选路与归属绑定

> 2026-10-31 沉淀（openspec change `align-cpp-ss-instance-routing`）。
> 本轮回答三个问题：**C++ 在多台 SceneServer(SS) 之间到底怎么挑一台承载新战斗**、
> **"这台战斗归哪台 SS"这件事落在哪个字段上**、**Java 侧补齐时哪些语义该保留、哪些缺陷不该照抄**。
>
> 本文所有 C++ / Java 行号均 `grep -n` 实测；检索范围排除 `CommonCPlus/` 与 `ThirdFunc/`
> （两个常量定义例外，见 §9 备注）。外部源码只做只读检索。

---

## 1. 背景与范围

- **要解释的问题**：`CentralServer(CS)` 在建战（匹配 / 房间 / 引导三条入口）时如何选定承载战斗的
  `SceneServer` 实例；选定结果如何落到 `CCSBattle` 上并被后续对账复用；Java 侧为什么此前
  "恒取连接池队首"，补齐时又刻意偏离了哪两条 C++ 语义。
- **本文覆盖**：
  - C++ SS 实例表 `m_pcSSInfoList` 的构造与索引口径
  - `CCSKernel::GetMiniBattleNumSS()` 的四条判据与"平局取先"事实
  - `CCSSSInfo::AddBattleNum` 的负载状态机（Free / Busy / Full）
  - SS 实例"进入可选池"的完整状态机（含本轮新发现的唯一入口）
  - 三条建战入口的选路 → 建战 → 计数 → 归属落地主链，以及选路失败时的收敛分支
  - Java `SceneServerRegistry` / `selectedSceneSsId()` / `releaseBattleSlot` 落点
- **本文不覆盖**：
  - battleId 的生成与跨进程对账（见 `02-Battle主循环-battleId来源与CS-SS对账.md`）
  - SS 侧收到 `CSToSS::CreateBattle` 之后的实例化链
    （见 `02.1.1-Battle主循环-CreateBattle到CSSBattle初始化主链.md`）
  - `CSToSS::CreateBattle` 报文字段语义本身

### 1.1 与 `02-Battle主循环-battleId来源与CS-SS对账.md` 的关系（依赖方向）

上一轮（change `align-cpp-reconcile-ss-ownership`）给孤儿对账补了 SS 归属过滤：
`OnMsgFromSS_AllBattleInfo` 只把 `pBattle->GetSSID() == piSSInfo->GetSSID()`
（`CSBattleMgr_SSMsg.cpp:22`）的战斗纳入差集。

**但归属字段 `Battle.ssId` 的水源是建战时刻的选路结果**：CS 先选 SS（本文主题）→ 把
`piSSInfo->GetSSID()` 传给 `new CCSBattle(...)` → 之后对账才能按它过滤。
所以：

- 上一轮文档 §13.7.3 登记的"残余前置依赖（未实现）"**就是本文的主题**；
- 该文 §13.7.3 里那句"若只有对账侧取 ssid 而没有建战侧选路，归属字段会全部相同、
  过滤退化成全清"，正是本文要解决的 `① 建战按 SS 实例选路`；
- 阅读顺序建议：先本文（归属从哪来），再看该文 §13（归属怎么用）。

---

## 2. 结论摘要

1. **C++ 的选路就是一个函数**：`CCSKernel::GetMiniBattleNumSS()`
   （`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:245-273`），返回 `ICSSSInfo*`。
   全库仅 3 个调用点，正好对应三条建战入口（匹配 `CSBattleMgr_AskHandler.cpp:38`、
   房间 `:304`、引导 `CSUserMgr_GCGuideMsg.cpp:80`），**没有任何第二条选路逻辑**。
2. **四条判据缺一不可**（`CSKernel_MainThread.cpp:256-269`）：
   ① 网络态 ∈ {Free, Busy}；② ping 新鲜（`m_tLastPingMilSec + c_tSSPingCSCDTick*2 >= curTime`，
   窗口 20s）；③ 已建连（`m_n32NSID != 0`）；④ 取 `m_n32BattleNum` 最小者。
3. **平局取先**：`pcFindSSInfo` 首个合格者直接兜底（`:265-266`），之后只有
   **严格小于**才替换（`:267`）⇒ 承载数相同时取数组中下标最小（即 `<AllSSIndex>` 里
   靠前）的那台。这个确定性很重要，Java 侧用 `LinkedHashMap` 按注册顺序复刻。
4. **"进入可选池"的唯一入口是 SS 上报对账**（本轮新发现，原考古表未列）：
   SS 注册时只置 `eSNS_Connecting`（`Net/SceneSession.cpp:101`），
   **不是 Free**；直到 SS 推 `SSToCS::SyncAllBattleInfo`、CS 走完
   `OnMsgFromSS_AllBattleInfo` 才 `SetSSNetState(eSNS_Free)`
   （`CSBattleMgr_SSMsg.cpp:47`）——**这是全库唯一一处把 SS 置为 Free 的调用点**。
   之后 Free/Busy 才由 `AddBattleNum` 维护（`CSSSInfo.cpp:41-46`）。
5. **归属落地只有一个字段**：`CCSBattle::m_n32SSID = ssId`（`CSBattle.cpp:25`，构造参数
   见 `:20`），对外 `GetSSID()`（`CSBattle.h:52`）。它是一个**构造期一次定型、
   之后只读**的字段，除对账过滤（`CSBattleMgr_SSMsg.cpp:22`）外无其它消费者。
6. **C++ 的承载计数只涨不跌**（既有缺陷，刻意不照抄）：`AddBattleNum` 的调用点全库
   **3 处且全为 +1**——`CSBattleMgr_AskHandler.cpp:45`、`:353`、
   `CSUserMgr_GCGuideMsg.cpp:131`；**没有任何 -1 调用点**。且断线
   （`SceneSession.cpp:65-77`）只置 Closed、清 NSID，**不清 `m_n32BattleNum`**
   ⇒ 计数跨重连累积。
7. **C++ 无过载熔断**：`AddBattleNum` 里 `eSNS_Full` 分支（`CSSSInfo.cpp:45-46`）
   是**不可达死分支**（前面的 `<` / `>=` 已覆盖全域），而 `Busy` 又属于可选集合
   ⇒ 战斗数 200、2000 都照样被选中。
8. **Java 侧刻意偏离两处**：不做 ping 新鲜判据（改 `channel.isActive()`）；
   承载计数双向（`BattleManager.releaseBattleSlot` 做 -1）。理由见 §7 / §8。

---

## 3. 关键类与职责

| 类 / 文件 | 职责 | 关键成员 |
|---|---|---|
| `CCSKernel`（`CSKernel.h` / `CSKernel.cpp` / `CSKernel_MainThread.cpp`） | CS 主核：持有 SS/GS 静态实例表，提供按 ssid / nsid 反查与选路 | `m_pcSSInfoList`（`CSKernel.cpp:75`）、`GetCSSInfoBySSID()`（`:236`）、`GetMiniBattleNumSS()`（`CSKernel_MainThread.cpp:245`）、`OnMsgFromSS_AskPing()`（`:115`） |
| `CCSSSInfo`（`CSSSInfo.h/.cpp`） | 单台 SS 的静态档案 + 负载/网络态 | `m_n32SSID`、`m_n32NSID`、`m_eSSNetState`、`m_n32BattleNum`、`m_tLastPingMilSec`；`AddBattleNum()`（`:34`）、`ResetPing()`（`:52`）、`SetSSNetState()`（`:29`） |
| `CCSBattle`（`CSBattle.h/.cpp`） | 战斗实体，**持有归属 ssid** | `m_n32SSID`（`CSBattle.cpp:25`）、`GetSSID()`（`CSBattle.h:52`） |
| `CCSBattleMgr`（`CSBattleMgr_AskHandler.cpp` / `CSBattleMgr_SSMsg.cpp`） | 三条建战入口 + SS 消息回执/对账 | `OnBattleMached()`（`:35`）、`OnBattleRoomStart()`（`:301`）、`OnMsgFromSS_AllBattleInfo()`（`CSBattleMgr_SSMsg.cpp:14`） |
| `CSceneSession`（`Net/SceneSession.cpp`） | SS 连接的会话生命周期 | `Msg_Handle_Init()`（`:79` 注册登记）、`OnClose()`（`:65` 置 Closed） |
| Java `SceneServerRegistry`（`central-server/.../connection/`） | ssid →（channel、battleNum）注册表，选路与计数 | `register` `:44`、`unregister` `:66`、`selectLeastLoadedSsid` `:77`、`findChannel` `:100`、`addBattleNum` `:116` |
| Java `ServerConnectionManager`（`common/.../connection/`） | 连接池，**本轮只增不改** | `ConnectionPool.getConnections()` `:325`、`getChannels(ServerType)` `:585`；`getConnection()` `:306` 语义不变 |
| Java `BattleManager` | 战斗表 + 承载计数回收 | `releaseBattleSlot` `:339` |

---

## 4. 主链

### 4.1 配置装载期：SS 静态表怎么来的

```
CSKernel.cpp:57   un32MaxSSNum = <MaxSSNum>            ← 循环上界 / 网络连接表长度
CSKernel.cpp:58   un32SSBaseIdx = <SSBaseIndex>        ← ssid → 数组下标 的基址
CSKernel.cpp:72-74  <AllSSIndex> 按 ';' 切分
CSKernel.cpp:75   m_pcSSInfoList = new CCSSSInfo[ssIndexVec.size()]   ← 数组真实长度 = 条目数
CSKernel.cpp:77-88  每条再按 ',' 切 3 段：ssid / name / userpwd
CSKernel.cpp:155  m_psSSNetInfoList = new SSSNetInfo[un32MaxSSNum]
```

索引口径（`CSKernel.cpp:236-242`）：`un32Idx = n32SSID - m_sCSKernelCfg.un32SSBaseIdx`。
同一算式在 `Net/SceneSession.cpp:69`、`:85` 各出现一次。

### 4.2 SS 实例"从上线到可选"的状态机

```
CCSSSInfo 构造                     → eSNS_Closed     (CSSSInfo.cpp:16)
SS 连上并发 AskRegiste              → eSNS_Connecting (Net/SceneSession.cpp:101, 密码校验 :93-98 之后)
   └ 同时 m_n32NSID = 会话 ID (:102)、m_tLastPingMilSec = 现在 (:110)
SS 推 SyncAllBattleInfo（对账）      → eSNS_Free       (CSBattleMgr_SSMsg.cpp:47)  ★唯一入口
此后每次建战 AddBattleNum(+1)       → Free(<100) / Busy(>=100)  (CSSSInfo.cpp:41-46)
SS 断线                             → eSNS_Closed + NSID=0，但 m_n32BattleNum 保留
                                                       (Net/SceneSession.cpp:70-75)
```

> ⚠️ 注意这条链路上的**鸡与蛋**：`GetMiniBattleNumSS()` 只认 Free/Busy，而把 SS 变成 Free
> 的唯一动作是对账上报；也就是说一台只注册、还没上报对账的 SS **不会被选中**。
> 这恰好让 `AddBattleNum` 的"计数只涨"缺陷在冷启动阶段被掩盖：新 SS 是 Free(0)，
> 跑到 100 场变 Busy 后就再也回不到 Free。

### 4.3 选路 → 建战 → 计数 → 归属（三条入口同构）

```
OnBattleMached      CSBattleMgr_AskHandler.cpp:35    ← 匹配
OnBattleRoomStart   CSBattleMgr_AskHandler.cpp:301   ← 房间
AskCreateGuideBattle CSUserMgr_GCGuideMsg.cpp:60     ← 引导（Guide1/Guide2）

  ① piSSInfo = GetCSKernelInstance()->GetMiniBattleNumSS()      (:38 / :304 / :80)
  ② if (piSSInfo) {
       pBattle = new CCSBattle(..., piSSInfo->GetSSID(), GenerateBattleID(), ...)
                                                                (:42 / :348 / :97 或 :119)
       m_cAllBattleMap.insert(...)                              (:43 / :351 / :98 或 :121)
       pBattle->Start();          // 内部下发 CSToSS::CreateBattle (:44 / :352 / :99 或 :122)
       piSSInfo->AddBattleNum(1);                               (:45 / :353 / :131)
     } else {
       收敛分支，见 §5.3
     }
```

**归属绑定发生在 ② 的构造参数上**：`CCSBattle` 构造函数第 3 个形参 `UINT32 ssId`
（`CSBattle.cpp:20`）→ `m_n32SSID = ssId`（`:25`）。此后只读。

### 4.4 Java 侧主链（本 change 的设计）

```
SsAskRegisteHandler.java:63-64      注册成功 → sceneServerRegistry.register(ssid, channel)
MatchmakingService.java:743-756     selectedSceneSsId()
                                      ├ 注册表可用 → selectLeastLoadedSsid()
                                      └ 注册表不可用 → 退回 SceneServerIdentity.readSsid(getConnection())
MatchmakingService.java:560         registerBattleSnapshot(..., selectedSceneSsId()) → Battle.ssId
MatchmakingService.java:656-736     sendCreateBattleToScene(...)  ← 下发
BattleManager.java:339-344          releaseBattleSlot(battle) → addBattleNum(ssId, -1)
                                      ↑ destroyBattle:328 / removeOrphanBattle:317
```

---

## 5. 技术细节

### 5.1 `GetMiniBattleNumSS()` 逐行（`CSKernel_MainThread.cpp:245-273`）

| 行 | 语义 |
|---|---|
| `:247-249` | `m_pcSSInfoList == NULL` 直接返回 NULL（未装载配置） |
| `:254` | 循环上界 `m_sCSKernelCfg.un32MaxSSNum`——**不是数组真实长度**，见 §7 坑点 3 |
| `:256-258` | 判据①：`eSNS_Free != state && eSNS_Busy != state` → `continue`（Closed / Connecting / Full 全被排除） |
| `:259-261` | 判据②：`m_tLastPingMilSec + c_tSSPingCSCDTick*2 < curTime` → `continue`（**超过 20s 没收到 SS 的 ping 就不再分配**） |
| `:262-264` | 判据③：`0 == m_n32NSID` → `continue`（未建连） |
| `:265-266` | `pcFindSSInfo == NULL` → 首个合格者兜底 |
| `:267-268` | 仅 `>` 才替换 ⇒ **平局取先** |
| `:272` | 全不合格返回 NULL |

`c_tSSPingCSCDTick = 1000 * 10`（`CommonCPlus/Include/FBAll_Const.h:40`，注释"20秒CS未收到SS消息则不分配战斗"）
⇒ 判据② 的实际窗口是 **20 秒**。ping 由 `OnMsgFromSS_AskPing`
（`CSKernel_MainThread.cpp:115-126`）驱动，只调 `ResetPing()`（`:123` → `CSSSInfo.cpp:52-55`），
**不改网络态**。

### 5.2 `AddBattleNum` 与负载阈值（`CSSSInfo.cpp:34-50`）

```cpp
m_n32BattleNum += n32AddNum;                       // :36
Assert(0 <= m_n32BattleNum);                       // :37
if (0 > m_n32BattleNum) m_n32BattleNum = 0;        // :38-40  夹 0
if (m_n32BattleNum <  c_n32MaxBattleInSS / 2) m_eSSNetState = eSNS_Free;  // :41-42
else if (m_n32BattleNum >= c_n32MaxBattleInSS / 2) m_eSSNetState = eSNS_Busy;// :43-44
else m_eSSNetState = eSNS_Full;                    // :45-46  ★不可达
```

`c_n32MaxBattleInSS = 200`（`CommonCPlus/Include/FBAll_Const.h:131`）⇒ Free/Busy 分界 **100**。
字段初值 `m_n32BattleNum = 0`（`CSSSInfo.cpp:21`）。

### 5.3 选路失败时三条入口各自怎么收敛（**不一致，迁移时注意**）

| 入口 | NULL 分支 | 副作用 |
|---|---|---|
| 匹配 `OnBattleMached` | 逐个用户回 `eEC_NullSceneServer`（`CSBattleMgr_AskHandler.cpp:47-59`，回包 `:56`） | **不建战**，用户退回等待态 |
| 房间 `OnBattleRoomStart` | `return eEC_InvalidSSID`（`:360`） | **房间对象不删**（`m_BattleRoomList.erase` 在 `:355`，位于成功分支内） |
| 引导 `AskCreateGuideBattle` | `return eEC_NullSceneServer`（`CSUserMgr_GCGuideMsg.cpp:80-84`） | **不建战**；校验顺序为 map :62-67 → 已在战 :69-73 → logic cfg :75-79 → 选路 GetMiniBattleNumSS() :80-84 → 非 Free :85-88，即「已在战」校验先于选路，选路先于「非 Free」校验 |

### 5.4 Java `SceneServerRegistry` 的关键实现约束

- `LinkedHashMap<Integer, Entry>`（`:34`）+ `synchronized(lock)`（`:36`）：
  遍历顺序 = 注册顺序，配合"严格小于才替换"（`:85-88`）复刻 C++ 的平局取先。
- `isUsable()`（`:143-145`）：`entry != null && channel != null && channel.isActive()`
  ⇒ **C++ 的判据①②③ 在 Java 收敛为一条**（见 §7 差异 1）。
- `register`（`:44-59`）：同 channel 重复注册幂等返回；不同 channel 重注册时
  **保留原 battleNum**（`:54-56`）——对应 C++ 断线不清计数的事实。
- `addBattleNum`（`:116-128`）：`ssid == null` 或未登记 **不动任何计数**；
  结果 `Math.max(0, updated)` 夹 0（对齐 C++ `:38-40` 的夹 0，但无 `Assert`）。

---

## 6. 设计原因

| 设计 | 为什么 |
|---|---|
| 选路放在 CS、SS 无自选举 | 战斗号与归属都在 CS 单点产生（`GenerateBattleID()` + `new CCSBattle(..., ssid, ...)`），SS 只做执行者；SS 侧不知道全局负载 |
| 用"战斗场数"而不是 CPU/内存 | CS 只持有 `m_n32BattleNum` 这一个可获取的负载信号；SS 不向 CS 上报资源指标 |
| 判据②用 ping 新鲜度而非连接态 | C++ 的网络层是 `INetSession` + 主线程轮询，断连检测有滞后；ping 是"SS 还活着且在处理消息"的更强证据 |
| Busy 仍参与选路 | `Busy` 的语义是"半载以上"而非"拒绝"，C++ 没有准入控制（`eSNS_Full` 不可达即为证据） |
| 归属在构造期一次定型 | 之后所有对账/清理都靠它过滤，运行中改写会让差集漂移；`CCSBattle` 无 setter 也是这个意思 |
| 房间路径失败时不删房间 | 房间是用户资产，选路失败属临时故障，保留房间等下一次 `OnBattleRoomStart` |

---

## 7. 优缺点 / 坑点

**C++ 的优点**：判据简单、确定性（平局取先）、单点决策无分布式共识、归属一次定型。

**C++ 的坑点（迁移时不要照抄）**：

1. **计数只涨不跌**：`AddBattleNum` 全库 3 个调用点全为 +1
   （`CSBattleMgr_AskHandler.cpp:45`、`:353`、`CSUserMgr_GCGuideMsg.cpp:131`），
   **无 -1**；`FinishBattle` 结算链、`Abort`、`OnFinish(NULL)` 都不回收。
   长时间运行后所有 SS 都会被推到 Busy 并永久停留（Busy 仍可选，所以症状是
   "选路退化为取下标最小者"，而不是"无法建战"）。
2. **断线不清零**：`OnClose`（`SceneSession.cpp:65-77`）清 NSID / 连接表，
   **不动 `m_n32BattleNum`**（全库 `m_n32BattleNum` 仅 `CSSSInfo.cpp:21/36-43` 与
   `CSKernel_MainThread.cpp:267` 出现）⇒ 重连后计数继续在原值上加。
3. **循环上界用 `un32MaxSSNum` 而数组长度是 `<AllSSIndex>` 条目数**
   （数组 `CSKernel.cpp:75` vs 循环 `CSKernel_MainThread.cpp:254`）：
   当 `MaxSSNum > AllSSIndex` 条目数时越界读——与 GS 侧同类问题一致，
   GS 侧已用 `m_un32GSInfoNum` 修过（`CSKernel.cpp:94-98` 的注释即为此），
   **SS 侧没有等价的 `m_un32SSInfoNum`**。另外 `GetCSSInfoBySSID`（`:236-242`）
   只判上界不判下界，`ssid < SSBaseIndex` 会得到负下标。
4. **`eSNS_Full` 不可达**（`CSSSInfo.cpp:45-46`）⇒ 无过载熔断，
   一台 SS 可以被无限塞战斗。
5. **"进入可选池"依赖对账上报**（`CSBattleMgr_SSMsg.cpp:47`）：
   若某台 SS 的 `SyncAllBattleInfo` 因故未上报，它会永远停在 `eSNS_Connecting`
   而**不被选中、也不报错**——静默少一台容量。

**Java 侧的刻意差异（2 条 + 1 条顺带发现）**：

| # | 差异 | 理由 |
|---|---|---|
| 1 | **不做 C++ 的 ping 新鲜判据** | C++ 靠 SS 周期性 ping 更新 `m_tLastPingMilSec`；Java 的 SS→CS 心跳处理器 `SsToCsHeartbeatHandler` 在 `common` 模块（`common/src/main/java/com/gzc/just/play/last/war/common/heartbeat/SsToCsHeartbeatHandler.java:27`、`:30`），**无法回调 central 的注册表**。改用 Netty `channel.isActive()` + `ServerConnectionManager` 的重连覆盖假死场景 |
| 2 | **承载计数双向** | 不照抄坑点 1；`BattleManager.releaseBattleSlot`（`:339-344`）在 `destroyBattle` / `removeOrphanBattle` 时 -1（`Battle.getSsId()` 为空则不动） |
| 3 | **注册即可选，不等对账上报** | Java 的 `SsAskRegisteHandler` 注册成功即入池（`:63-64`），没有 C++ 的 `Connecting → (对账) → Free` 两阶段。是否刻意见 §10【待确认】 |

---

## 8. Java 迁移提示

1. **选路结果必须落到 `Battle.ssId`，且只能在建战时刻写一次**——
   它是孤儿对账归属过滤（`BattleReconciliationService`）的唯一水源，
   也是本文与 `02-Battle主循环-battleId来源与CS-SS对账.md` 的耦合点。
2. **平局取先要保住**：`LinkedHashMap` + 严格小于才替换。若改成 `HashMap` 或
   `<=`，多 SS 下会出现"选路抖动"（同样的负载选出不同实例），
   单测 `SceneServerRegistryTest#tieGoesToFirstRegistered` 即为此设防。
3. **选路失败不要退回队首**：C++ 的三条入口在 NULL 时都是"不建战 + 明确错误码"，
   不是"随便挑一台"。退回 `trySendMsg` 的队首行为会让"SS 全挂"变成"战斗落在
   已死连接上"，且 `Battle.ssId` 记录错误归属 ⇒ 对账误清。
4. **回收点要覆盖全部出表路径**：`destroyBattle`（正常/结算/超时）与
   `removeOrphanBattle`（对账清孤儿）两条都得 -1，否则计数仍会单向漂移。
   注意 `removeOrphanBattle` 在 C++ 里对应 `OnFinish(NULL)`（不结算），
   它也是一条真实的"战斗消失"路径。
5. **别把 `c_n32MaxBattleInSS=200 / 阈值 100` 当成硬约束移植**：C++ 里它只决定
   Free/Busy 标签，而 Busy 仍可选（坑点 4）。若要引入真正的准入上限，
   那是**新设计**，需另立 change，不要混在"对齐 C++"里。
6. **多 SS 尚无可观测场景**：目前部署是单 SS / all-in-one，选路与归属过滤
   **只有单测覆盖**（与上一轮文档 §13.7.3 的结论一致）。
7. **选路新增 ping 新鲜度过滤（本轮补齐，依据见文末 §12 后续修正）**：
   `SceneServerRegistry.selectLeastLoadedSsid()` 在取 `m_n32BattleNum` 最小者之前，先跳过
   `lastPingTimeMillis + SS_PING_STALE_THRESHOLD_MILLIS(60_000L) < now` 的实例；`findChannel()` /
   `isUsable()` 不叠加该判据（对齐 C++：新鲜度只在「选实例」一步生效，取连接仍只按连接可用性）。
   全部实例不新鲜时返回「无可用实例」而非退回队首（呼应本文提示 3）。新鲜时间由 SS→CS 的 8193 心跳
   经 `SsToCsHeartbeatHandler.touchPing(int ssid)` 刷新，登记即视为新鲜。

---

## 9. 源码定位

### C++（`C:/lastWar/Server_2015021/cpp_lastwar/`，只读检索）

| 能力 | 位置（`grep -n` 实测） |
|---|---|
| SS 静态表分配 / 解析 | `CentralServer/CSBattleMgr/CSKernel.cpp:72-88`（`new` 在 `:75`）；`un32SSBaseIdx` `:58`、`un32MaxSSNum` `:57`、连接表 `:155` |
| ssid → 下标 | `CSKernel.cpp:236-242`；同算式 `Net/SceneSession.cpp:69`、`:85` |
| **选路函数** | `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:245-273`（判据① `:256`、② `:259`、③ `:262`、取最小 `:265-269`） |
| 声明 | `CSKernel.h:131` |
| 负载状态机 | `CentralServer/CSBattleMgr/CSSSInfo.cpp:34-50`（夹 0 `:38-40`、Free `:41-42`、Busy `:43-44`、Full 死分支 `:45-46`）；字段初值 `:21`、`eSNS_Closed` `:16` |
| ping 更新 | `CSKernel_MainThread.cpp:115-126` → `CSSSInfo.cpp:52-55` |
| **置 Free 的唯一入口** | `CentralServer/CSBattleMgr/CSBattleMgr_SSMsg.cpp:47`（对账函数 `:14-50`） |
| 归属落地 | `CSBattle.cpp:20`（形参）/ `:25`（赋值）；getter `CSBattle.h:52`；消费点 `CSBattleMgr_SSMsg.cpp:22` |
| 匹配入口 | `CSBattleMgr_AskHandler.cpp:35-45`（选路 `:38`、建战 `:42`、Start `:44`、+1 `:45`、失败 `:47-59`） |
| 房间入口 | `CSBattleMgr_AskHandler.cpp:301-360`（选路 `:304`、扫描桩 AI `:307-346`、建战 `:348`、Start `:352`、+1 `:353`、失败 `:360`） |
| 引导入口 | `CSUserMgr_GCGuideMsg.cpp:80`（选路）/ `:80-84`（失败）；Guide1 `:93-99`、Guide2 `:101-122`、+1 `:131` |
| 断线 | `Net/SceneSession.cpp:65-77`（`eSNS_Closed` `:70`） |
| `AddBattleNum` 全部调用点 | `CSBattleMgr_AskHandler.cpp:45`、`:353`、`CSUserMgr_GCGuideMsg.cpp:131`（**均 +1**） |
| 常量 | `c_tSSPingCSCDTick = 1000*10` → `CommonCPlus/Include/FBAll_Const.h:40`；`c_n32MaxBattleInSS = 200` → `CommonCPlus/Include/FBAll_Const.h:131`（**检索例外**：仅此两个常量定义在排除目录内，为确认阈值而查） |

### Java（`java_last-war`，只读检索）

| 能力 | 位置 |
|---|---|
| 连接池可枚举（只增不改） | `common/src/main/java/com/gzc/just/play/last/war/common/connection/ServerConnectionManager.java:325`（`ConnectionPool.getConnections()`）、`:585-590`（`getChannels(ServerType)`）；`getConnection()` `:306` 语义不变 |
| SS 实例注册表 | `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/connection/SceneServerRegistry.java:20`（类）；`register` `:44`、`unregister` `:66`、`selectLeastLoadedSsid` `:77`、`findChannel` `:100`、`addBattleNum` `:116`、`getBattleNum` `:136`、`isUsable` `:143` |
| 注册入口 | `central-server/.../handler/SsAskRegisteHandler.java:29`（字段）、`:63-64`（`register`） |
| 选路 + 归属写入 | `central-server/.../service/MatchmakingService.java:471`（字段）、`:743-756`（`selectedSceneSsId`）、`:560`（`registerBattleSnapshot(..., selectedSceneSsId())`）、`:656-736`（`sendCreateBattleToScene`） |
| 回收 | `central-server/.../battle/BattleManager.java:58`（字段）、`:317`（`removeOrphanBattle`）、`:328`（`destroyBattle`）、`:339-344`（`releaseBattleSlot`） |
| 归属字段 | `central-server/.../battle/model/Battle.java` 的 `ssId`（上一轮 change `align-cpp-reconcile-ss-ownership` 引入） |
| 单测 | `central-server/src/test/java/com/gzc/just/play/last/war/centralserver/connection/SceneServerRegistryTest.java`（7 用例：取最小 `:19`、平局取先 `:31`、跳过不可用 `:43`、空表 `:60`、计数双向不为负 `:68`、归属空不动计数 `:81`、重注册保留计数 `:92`） |

---

## 10. 【待确认】

### 10.1 实施状态与 openspec tasks 不一致（★ 重要，本轮实测）

`openspec/changes/align-cpp-ss-instance-routing/tasks.md` 的第 4 节三项
（4.1 定向发送、4.2 选不到不退回队首、4.3 成功后 `addBattleNum(+1)`）**已勾选 [x]**，
但 2026-10-31 对工作区的实测显示这三项**不在代码里**：

- `MatchmakingService.sendCreateBattleToScene`（`:656-736`）的发送语句仍是
  `:719-722 centralServerConnector.getConnectionManager().trySendMsg(SCENE_SERVER, ...)`
  ——即 `ConnectionPool` 队首语义，**没有 `findChannel(ssid)` + `NetUtils.sendServerMessage` 定向发送**。
- `addBattleNum` 在 `src/main` 里**只有一个调用点**：
  `BattleManager.java:343` 的 **-1**。`+1` 无生产调用点
  （`grep -rn 'addBattleNum' --include=*.java .` 全仓命中：`BattleManager:343`、
  `SceneServerRegistry:116` 定义、其余全在 `SceneServerRegistryTest`）。
- `git diff` 显示 `MatchmakingService.java` 本 change 只改了
  `currentSceneSsId()` → `selectedSceneSsId()`（+19/-4），未碰发送路径。
- `SceneServerRegistry.findChannel` 在 `src/main` 中**零调用点**。

**后果（若就此收尾）**：

1. 注册表里所有实例的 `battleNum` 恒为 0 ⇒ `selectLeastLoadedSsid()` 永远走
   "平局取先" ⇒ **所有战斗都落在第一台注册的 SS**，正是本 change 想解决的
   `① 建战按 SS 实例选路` 未被解决；
2. `-1` 被 `Math.max(0, ...)` 夹住 ⇒ 回收动作无副作用但也无意义；
3. 归属字段 `Battle.ssId` 仍是"选出来的"而非"实际发过去的"，多 SS 下
   归属与实际承载可能不一致 ⇒ 对账过滤会误清。

**因此 §4.4 主链中"下发"一步、§8 提示 3、以及 `08` 表对应行的 ✅ 判定，
均以"待上述三项落地后"为前提。本轮不改码，仅登记。**

### 10.2 其它待确认

1. **差异 3（注册即可选）是否为刻意**：Java 没有 C++ 的 `Connecting → (对账) → Free`
   两阶段。Java 的 `SyncAllBattleInfo` 对账已存在且会走 `BattleReconciliationService`，
   但**没有顺带把实例置为可选**的动作（本来也没有"不可选"中间态）。
   影响：SS 刚注册、对账尚未到达时 Java 就会给它派战斗，而 C++ 不会。
   单 SS 部署无差异；多 SS 滚动重启时可能出现"新 SS 先被派满"的时序差异。
2. **`unregister` 无调用点**：`SceneServerRegistry.unregister` 在 `src/main` 中零调用。
   SS 断线后注册表条目不会被移除（只能靠 `channel.isActive()` 跳过）。
   长期运行若 SS 反复重连会累积条目——需确认是否要挂到连接断开回调。
3. **C++ `MaxSSNum` 与 `AllSSIndex` 是否恒等**：坑点 3 的越界读是否会在现网配置下
   触发，取决于现网 `CSKernelCfg.xml` 的两个值，本轮未查配置文件。
4. **房间/引导路径的 Java 实现未纳入本 change**：`selectedSceneSsId` 只在
   `MatchmakingService`（匹配）里；C++ 三条入口都选路，Java 侧房间/引导若另有
   下发点则仍未对齐——本轮未穷尽。

---

## 11. 越界发现（本轮仅报告，未动手改）

1. **`openspec` tasks 勾选与代码不符**（见 §10.1）：3 项已勾 [x] 但未实现。
   属归档前的验收缺口，建议由主 agent 在归档前复核。
2. **`SceneServerRegistry.findChannel` / `unregister` 当前是无生产调用点的 API**（§10.2-2）。
3. **C++ `GetCSSInfoBySSID` 缺下界判断**（`CSKernel.cpp:236-242`）：
   `un32Idx` 可能为负，`GetMiniBattleNumSS` 依赖的表本身也有越界读风险（§7 坑点 3）。
   纯 C++ 侧缺陷，不影响 Java（Java 用 Map 按 ssid 查，无下标）。
4. **原考古表两处条目需更正**（本轮实测）：
   - `AddBattleNum` 调用点是 **3 处**而非 2 处（漏了 `CSUserMgr_GCGuideMsg.cpp:131`
     引导战的统一 +1）；"只涨不跌"的结论不变（仍无 -1）。
   - "房间战/SS 主动 → 请求方自己承载"**不成立**：`CSBattleMgr_AskHandler.cpp:348`
     位于 `OnBattleRoomStart` 的 `if (piSSInfo)` 块内，`piSSInfo` 来自 `:304`
     的 `GetMiniBattleNumSS()`。全库 `new CCSBattle`/`new CCSGuideBattle` 共 5 处
     （`AskHandler:42`、`:348`、`GCGuideMsg:97`、`:119` 及 `BattleMgr.cpp:400` 的
     单例），**没有任何"请求方自己承载"的建战路径**。
5. **`02-Battle主循环-battleId来源与CS-SS对账.md` §13.7.3 已就地标注本 change**，
   原文保留未删。

---

## 12. 后续修正：ping 新鲜判据已补齐（openspec change `align-cpp-heartbeat-handler-ownership`）

> 本节为文末「后续修正」追加小节，遵守只增不覆盖：**§7「Java 侧的刻意差异」表格第 1 条原文保留、不删、不改写**；
> 但该条结论（「不做 C++ 的 ping 新鲜判据」／「`SsToCsHeartbeatHandler` 在 `common` 模块，无法回调 central 的注册表」）
> **现已失效**。本轮两批实施完成、全量回归通过：三个服务器间心跳入站 handler 从 `common` 归服后，
> central 侧处理器已能回调 `SceneServerRegistry`，C++ 的 ping 新鲜判据已补齐。
> 本节 C++ 行号均为本轮对只读原件 `C:/lastWar/Server_2015021/cpp_lastwar/` 的 Read / `grep -n` 实测，
> 与本文 §5.1、§9 所记旧行号不是同一套（原件行号漂移，见 12.7），**以本节实测为准**。

### 12.1 结论摘要

1. **差异 1 失效**：原先「`common` 模块无法回调 central 注册表」的前提消失——`SsToCsHeartbeatHandler` 已
   迁入 `central-server`，可用 `@Autowired(required=false)` 拿到 `SceneServerRegistry`。
2. **判据补齐**：SS→CS 心跳刷新该 SS 实例 `lastPingTimeMillis`；建战选路跳过超过阈值未 ping 的假死实例；
   `findChannel()` / `isUsable()` 不叠加新鲜判据；全部不新鲜返回「无可用实例」。
3. **阈值不照抄**：C++ 是 10s×2=20s，Java 沿用「两倍心跳周期」形态、调足为 60s（推导见 12.4）。
4. **刻意差异收敛为 1 条**：§7 表格第 2 条（承载计数双向）仍成立；第 1 条由「不做判据」改为「判据已补齐、
   仅阈值按 Java 周期调足」。第 3 条（注册即可选）与 §10【待确认】不受本轮影响。

### 12.2 新 Java 落点（两批改动文件）

- **第一批（handler 归服）**：`GsToCsHeartbeatHandler.java`、`SsToCsHeartbeatHandler.java` 从
  `common/.../common/heartbeat/` 迁入 `central-server/.../centralserver/handler/`；
  `GsToSsHeartbeatHandler.java` 迁入 `scene-server/.../sceneserver/handler/`。
  `CentralHandlerConfiguration.java` +2 个 `@Bean`、`SceneHandlerConfiguration.java` +1 个 `@Bean`（各服显式清单）；
  `AllInOneImportConfiguration.java` 删 3 行按类 `@Import`（清单 64→61）；删除
  `common/.../di/CommonHandlerModule.java`、`CommonHandlerComponent.java`、`CommonHandlerComponentTest.java`；
  `ServerHeartbeatHandlersTest.java` 拆出注册断言、发送侧用例留 common。**保留在 common 的**：
  proto（`common/src/main/proto/`）、`ServerConnectionManager`（发送侧）、`HeartbeatTime`、
  `ServerHeartbeatDeserializerConfig`、`CommonDeserializerConfigContribution`。
- **第二批（补齐判据）**：`SceneServerRegistry.java` 的 `Entry` 加 `lastPingTimeMillis`、`register()` 初始化为
  当前时间、新增 `touchPing(int ssid)`、`selectLeastLoadedSsid()` 按 `SS_PING_STALE_THRESHOLD_MILLIS = 60_000L`
  过滤；`findChannel()` / `isUsable()` 不变。`SceneServerIdentity.java` 未改（复用 `readSsid(channel)`）。
  `SsToCsHeartbeatHandler.java` 用 `SceneServerIdentity.readSsid(ctx.channel())` 取 ssid 后
  `sceneServerRegistry.touchPing(ssid)`。测试：`SceneServerRegistryTest` +5 例、`CentralHeartbeatHandlersTest` +2 例。
- **设计原因（分层事实）**：C++ 心跳收发逻辑**分散在各服自己目录**——central 的 `OnMsgFromSS_AskPing` /
  `OnMsgFromGS_AskPing`、gate 的 `CheckCSConnect` / `CheckSSConnect`、scene 的 `CSSWorkThreadMgr::CheckCSConnect`；
  `Share/` 与 `UCore/` **零心跳逻辑**，公共的只有 `ThirdFunc/ProtoFile` 协议定义与
  `ELogging/ELogging/Timer.h:15` 的通用定时器回调 typedef。故「handler 归服、common 只留 proto + 发送侧」
  才是对齐 C++ 分层的形态。

### 12.3 C++ 原件实测定位（`C:/lastWar/Server_2015021/cpp_lastwar/`，只读）

| 能力 | 实测位置 |
|---|---|
| SS→CS 心跳刷新 ping | `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:146-159` `OnMsgFromSS_AskPing`（`:155` `set_time(spAskPing->time())` 回显请求 time、`:156` `piSSInfo->ResetPing()`） |
| GS→CS 心跳（同值 8193，只回包） | `CSKernel_MainThread.cpp:243-257` `OnMsgFromGS_AskPing`，组 `CSToGS::AskPing` 回包（`:251-254`），**不更新任何 ping 时间** |
| 两个 handler 分表注册 | `CentralServer/CSBattleMgr/CSKernel.cpp:178`（GS）/ `:183`（SS），按来源分表共存 |
| ResetPing 语义 | `CentralServer/CSBattleMgr/CSSSInfo.cpp:58-60` = `m_tLastPingMilSec = GetUTCMiliSecond()` |
| 注册初值（登记即新鲜） | `CentralServer/CSBattleMgr/Net/SceneSession.cpp:120` `m_tLastPingMilSec = m_tLastConnMilsec` |
| 选路过滤 | `CSKernel_MainThread.cpp:298-334` `GetMiniBattleNumSS()`（函数体 `:300-334`），`:312` 网络态、`:316` `if (m_tLastPingMilSec + c_tSSPingCSCDTick * 2 < curTime) continue;`、`:320` NSID、`:324-328` 平局取先——**选路时过滤，不是定时剔除** |
| 阈值常量 | `CommonCPlus/Include/FBAll_Const.h:40` `c_tSSPingCSCDTick = 1000 * 10`（注释「20秒CS未收到SS消息则不分配战斗」；为确认阈值而查的检索例外） |
| 心跳周期注册 | `SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:30-32` `AddTimer(..., CheckCSConnect, c_tSSPingCSCDTick, true)` |
| GS 侧 | `GateServer/GSKernel/GSKernel_MainThread.cpp:127` `CheckCSConnect` / `:142` `CheckSSConnect` |

### 12.4 60s 阈值推导（SHALL NOT 照抄 C++ 的 20s）

- C++：`c_tSSPingCSCDTick = 10s`（`FBAll_Const.h:40`），判据窗口 `10s × 2 = 20s`（常量注释即「20秒」）。
- Java：心跳周期是 **30s**（`common/.../connection/ServerConnectionManager.java:697`
  `scheduleAtFixedRate(this::heartbeatTick, 5, 30, TimeUnit.SECONDS)`）。
- **照抄 20s 会让所有 SS 在两次心跳之间（30s > 20s）都被误判为假死、选路永远失败**。
  Java 沿用「两倍周期」的形态，把数值调足为 `2 × 30s = 60s`（`SceneServerRegistry.java:31`
  `SS_PING_STALE_THRESHOLD_MILLIS = 60_000L`）；心跳周期调整时阈值须随之按两倍关系调整。
- delta spec `server-to-server-heartbeat/spec.md` 的 Requirement 2 / Scenario 2.3 已固化
  「阈值是心跳周期的两倍而非固定 20 秒」。

### 12.5 与 §8 第 7 条、delta spec 的一致性核对

- §8「Java 迁移提示」已按「追加、不改原编号」补第 7 条（原 1-6 编号不变），内容即本节 12.1-12.4 的摘要。
- delta spec（由主 agent 编写，**SHALL NOT 改动，本轮只核对**）与本节一致：Requirement 1（SS→CS 8193 刷新、
  记录中心服本地时间而非请求 time 字段、只作用该实例、GS 同值不刷新、登记即新鲜、回包仍 `CSToSS.PingRet`(16385)）、
  Requirement 2（阈值=2×30s=60s、跳过假死、全部不新鲜返回无可用实例、判据只作用选路不作用取连接）；
  `#### Scenario:` 用 `- **WHEN**` / `- **THEN**`、正文 SHALL/SHALL NOT，格式合规。
- **注意区分两个「时间」**：spec 要求「记录的新鲜时间用本地当前时间」指 `Entry.lastPingTimeMillis`
  （Java `touchPing` 用 `clock.getAsLong()`），**不是**回包 `CSToSS.PingRet.time` 字段；后者偏差见 12.6 第 2 点。

### 12.6 【待确认】（规则 5：未通过对抗验证，不写成确定结论）

1. **C++ `SSToGS::AskPingRet`(24577) 全库无任何构造点**：本轮全库 grep 仅命中解析／注册／定义侧——
   `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:47` `OnMsgFromSS_AskPingRet`、`:54`
   `SSToGS::AskPingRet pPingRet;`、`GSKernel.cpp:105-106` 注册 handler、
   `ThirdFunc/ProtoFile/SSToGS.proto:6` 定义 msgId；**未找到任何 `set_time(...)` 后发送该消息的生产构造点**，
   Scene 侧 `BattleLogicThreadActor.cpp:49-53` 处理的是 `CSToSS::eMsgToSSFromCS_AskPingRet`(16385) 而非本消息。
   ⇒ GS→SS 链路的 Scene 侧应答实现**存疑**，本 change 未补齐该链路，仅记录，建议后续另开 change 对抗验证。
2. **心跳回包 `time` 字段**：C++ `OnMsgFromSS_AskPing`（`CSKernel_MainThread.cpp:155`）
   `sPingRet.set_time(spAskPing->time())` **回显请求里的 time**；Java 现状
   `SsToCsHeartbeatHandler.java:50` 用 `System.currentTimeMillis()`。这是**既有偏差**，本 change 未扩范围修改
   （已在 `design.md` 的 Non-Goals 登记），建议后续另开 change 处理，不在本节写成「已对齐」。

### 12.7 越界发现（本轮仅报告，未动手改）

- **既有 change 行号引用存在偏差**：`2026-10-25-align-server-to-server-heartbeat-with-cpp/design.md`
  记 `CSKernel_MainThread.cpp:198-206 OnMsgFromGS_AskPing()`（实测 `:243`）、`CSKernel.cpp:165`
  （实测该注册语句位于 `:177-178`）。本轮文档以实测为准。
- **本文自身行号漂移**：§5.1 / §9 记 `GetMiniBattleNumSS():245-273`、`OnMsgFromSS_AskPing():115-126`，
  本轮实测为 `:298-334` / `:146-159`；同类现象已在 `08-Java迁移代码对照表.md` §24.3 登记
  （疑原件在两次考古间被插入注释/内容）。按只增不改不动旧文，建议另开 change 核对后行内标注。

### 12.8 源码定位（Java，本轮迁移/新增，只读核对）

| 能力 | 位置 |
|---|---|
| 三个心跳入站 handler（归服后） | `central-server/.../centralserver/handler/{GsToCs,SsToCs}HeartbeatHandler.java`、`scene-server/.../sceneserver/handler/GsToSsHeartbeatHandler.java` |
| 显式 @Bean 清单 | `central-server/.../config/CentralHandlerConfiguration.java`(+2)、`scene-server/.../config/SceneHandlerConfiguration.java`(+1) |
| 注册表新鲜时间 | `central-server/.../connection/SceneServerRegistry.java:31`(60_000L)、`:39`(lastPingTimeMillis)、`:104`(touchPing)、`:129/:138`(selectLeastLoadedSsid 过滤) |
| 心跳刷新入口 | `central-server/.../handler/SsToCsHeartbeatHandler.java:40-41`(@Autowired)、`:55`(readSsid)、`:57`(touchPing) |
| 30s 心跳周期 | `common/.../connection/ServerConnectionManager.java:697` |

---

## 13. 后续核对结论（2026-11-17）：原 §12.6 两点已确证

> 本节为文末「后续核对结论」追加小节，遵守只增不覆盖：**§12.6【待确认】原文保留、不删、不改写**。
> 本轮（openspec change `align-cpp-heartbeat-ack-and-pong-time-facts`，用户裁定「只做登记更正、不动 Java 代码」）
> 对只读原件 `C:/lastWar/Server_2015021/cpp_lastwar/` 做全库实证，把 §12.6 两点由【待确认】升级为**确定结论**，
> **并推翻 2026-10-25 归档 change 的考古结论**。完整证据链见该 change 的 `design.md`；本节 C++ 行号为本轮实测，
> 与 §12.3 属同一套实测体系；文档更早的 §5.1 / §9 所记 `:245-273` / `:115-126`
> 是另一批考古的漂移行号（见 §12.7），引用时以 §12.3 与本节实测为准。

### 13.1 结论摘要（两点升级 + 一处澄清）

1. **§12.6 第 1 点已确证并升级**：C++ 的 GS→SS 心跳**没有应答**——Gate 单向发 `GSToSS::AskPing`(16385)，
   Scene 静默吞掉、无任何回包构造；`SSToGS::AskPingRet`(24577) 是未接线的预留协议（全库构造点 0 处）。
   §12.6 原写「Scene 侧应答实现存疑」——现确定为「C++ 根本不应答」。
2. **§12.6 第 2 点已确证并扩面**：心跳回包 `time` 字段 C++ **回显请求 time**、Java **取应答时刻系统时间**，
   偏差真实存在；且不止 §12.6 记的 `SsToCsHeartbeatHandler` 一处，而是 **Java 应答侧 4 处全错**（见 13.4）。
   当前**无功能影响**（Java 不算 RTT，time 只进 debug 日志），但语义已错、将来补 RTT 会踩坑。
3. **归档 change 结论有误（本轮推翻）**：`openspec/changes/archive/2026-10-25-align-server-to-server-heartbeat-with-cpp/`
   的 `design.md:10-12,50,79` 与 `proposal.md` 写的「Scene 回 `SSToGS::AskPingRet`(24577)；Gate 收尾并 `ResetPing()`」
   是**错误考古结论**；主 spec `openspec/specs/server-to-server-heartbeat/spec.md:8,13` 的
   「消息与回包 SHALL 与 C++ 一致」也随之失效（由本 change 的 spec delta 订正，不在本文改动范围）。
   **以本轮实测为准；SHALL NOT 改写归档 change 的任何文件（历史记录保留原貌）。**

### 13.2 结论 1 的完整证据链（GS→SS 无应答）

> 下表「实测位置」均为只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/` + 所列相对路径。

| 环节 | 实测位置 | 事实 |
|---|---|---|
| Gate 发 ping | `GateServer/GSKernel/GSKernel_MainThread.cpp:142-167` `CheckSSConnect()` | 每 160s（`CommonCPlus/Include/FBAll_Const.h:39` `c_tDefaultPingCDTick=1000*160`）发 `GSToSS::AskPing`(16385) |
| Scene 分发表 | `SceneServer/SSBattleMgr/Net/GateSession.cpp:10-15` | 只注册 `eMsgToSSFromGS_AskRegiste`(16386)，其余走 `SetUnKnownMsgHandle(Msg_Handle_Dispath)` |
| Scene 兜底分发 | 同文件 `:65-77` | 剥 8 字节头后**仅当 `n32MsgID == eMsgToSSFromGS_ReportGCMsg`(16387) 才转发**；16385 直接 `return true` 吞掉，**无任何回包构造** |
| 枚举 | `ThirdFunc/ProtoFile/GSToSS.proto:5-10` | Begin=16384 / AskPing=16385 / AskRegiste=16386 / ReportGCMsg=16387 / End=17000 |
| 应答消息 | `ThirdFunc/ProtoFile/SSToGS.proto:6,12` | 定义了 `eMsgToGSFromSS_AskPingRet=24577` 与 `message AskPingRet`，但**全库构造点 0 处** |
| 应答解析/注册 | `GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:54`、`GSKernel.cpp:105-106` | 只在解析侧、handler 注册侧与生成产物中出现，无发送构造点 |
| Gate 收尾 | `GSKernel_MainThread_SSMsgHandler.cpp:47-66` | 只算 `tTickSpan` 打日志，**不调 `ResetPing()`** |
| `ResetPing()` | 全库 | 只在 `CentralServer/CSBattleMgr/CSSSInfo.cpp:58`（SS→CS 链路），**Gate 侧零调用**；`GSKernel.h:164 ResetHeartBeatChange` 仅剩声明 |
| Gate 状态 | `GSKernel_MainThread.cpp:155,161`、`Net/M2CSession.cpp:109`、`Net/M2SSession.cpp:56` | `m_tPingTickCounter` 只做发送节流 / 连接建立清零，**从不因收到 pong 而重置** |
| 运行实证 | `Document/knowledge-base/27-SS连接链路深潜.md:119` | 2026-10-07 实测日志 `SILENT_DROP msgid=16385` |

**Java 侧影响评估（登记为「刻意差异」而非「已对齐」）**：
`scene-server/.../handler/GsToSsHeartbeatHandler.java` 回 24577、
`common/.../connection/ServerConnectionManager.java:798-808` 解析后 `connectionStatus.set(true)`。
这条成对链路是为 Java 自有的 `connectionStatus` / `ConnectionFsm` 健康判定而造，**C++ 没有对应实现**，
不是对齐 C++ 的结果（与归档 change 原有 Non-Goals「不引入 C++ 没有的心跳超时剔除策略」一致），
**SHALL NOT 记为「已对齐」**。

### 13.3 结论 2 的完整证据链（回包 time 语义）

> 下表 C++「实测位置」均为只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/` + 所列相对路径。

| | C++（只读原件） | Java |
|---|---|---|
| 请求 time | `set_time(GetMiliSecond())`（发起时刻） | 正确：`common/.../ServerConnectionManager.java:752-772` 三个分支 `.setTime(now)` |
| 应答 time | **回显请求 time**：`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`（SS→CS）、`:252`（GS→CS）、`SceneServer/SSBattleMgr/SSUser.cpp:53`、`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111` | **4 处全用 `System.currentTimeMillis()`**（见 13.4） |
| 接收方用途 | `now - pong.time()` 算完整 RTT：`GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、`GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53` | `ServerConnectionManager.java:790-813` 把 time 存进 `remoteTime`，**只用于 debug 日志**；健康判定只看 `connectionStatus.set(true)`（`:805-808`），**不计算 RTT** |
| 同仓库正确对照 | — | `gate-server/.../AskPingSSHandler.java:58` `.setTime(askPingSS.getTime())` 回显，`AskPingSSHandlerTest` 断言「time 必须回显请求中的 time」 |

关键细节：三个 Java handler 里 `HeartbeatTime.extract(...)` 已取出请求 time，却只喂 `LOGGER.debug`，
回包另取系统时间——等于取了不用。

**影响评估 / 风险**：当前**无功能影响**（Java 没有 RTT 计算，偏差被两侧「都只打日志」掩盖）；
但 debug 日志 `time=` 语义已错（打印应答时刻而非发起时刻），且将来若补 RTT 监控 / 超时判定，
按 C++ 公式 `now - pong.time` 只会得到「应答→接收」单向延迟（≈0）而非 RTT。
修复面很小（4 处改 `.setTime(remoteTime)`，其中 3 处变量现成），但**本 change 按用户裁定不修**。

### 13.4 【待改文件清单】（回包 time，4 处；本轮仅登记，未改码）

| # | 文件 | 现状 | 应改为 |
|---|---|---|---|
| 1 | `central-server/.../GsToCsHeartbeatHandler.java:44` | 回包 time 取 `System.currentTimeMillis()` | `.setTime(remoteTime)` |
| 2 | `central-server/.../SsToCsHeartbeatHandler.java:50` | 同上 | `.setTime(remoteTime)` |
| 3 | `scene-server/.../GsToSsHeartbeatHandler.java:44` | 同上 | `.setTime(remoteTime)` |
| 4 | `common/.../connection/ServerConnectionManager.java:820` | 同上 | `.setTime(remoteTime)` |

> 三个 handler 里 `remoteTime` 变量现成（`HeartbeatTime.extract(...)` 已取出请求 time、却只喂 `LOGGER.debug`）；
> 改 `.setTime(remoteTime)` 即可。本 change 按用户裁定**不修**，清单供后续单独 change 直接取用。

### 13.5 交叉引用与生效口径

- 归档 change `openspec/changes/archive/2026-10-25-align-server-to-server-heartbeat-with-cpp/`
  的 `design.md:10-12,50,79` 与 `proposal.md` 结论有误，**以本轮实测为准**。
- **SHALL NOT 改写归档 change 的任何文件**（`design.md` / `proposal.md` / `tasks.md` / `specs/`），历史记录保留原貌。
- 同步登记：`08-Java迁移代码对照表.md` §26、`details/00-索引与写作约定.md`「02 - Battle主循环」章节、
  `01-C++消息与线程模型.md` §8 末（追加指向本节）。
- §12.6【待确认】原文保留（规则 5 的历史快照），两点结论以 §13 为准；
  §12 / §8 第 7 条关于「SS→CS ping 新鲜判据已补齐」的结论不受本轮影响。

## 14. 后续实施结论（2026-11-17）：§13.4 四处已修正

> 本节为文末「后续实施结论」追加小节，遵守只增不覆盖：**§13.4【待改文件清单】原文保留、不删、不改写**
> （含其下「本 change 按用户裁定不修」的历史口径）。
> 依据 §13.4 / `08-Java迁移代码对照表.md` §26.4 登记的 4 处清单，openspec change `align-cpp-heartbeat-pong-time-echo`
> 已实施完成、全量回归通过并提交第一批代码（commit `6758dd31`）：把 Java 服务器间心跳回包 `time`
> 从「应答时刻系统时间」改为「回显请求 time」，字段语义与 C++ 对齐。本节为该清单的**销项记录**，
> 后续以 §14 为准；§13.1~§13.3 的 C++ 证据链与「当前无功能影响」的旧评估仍成立（属修正前快照）。

### 14.1 结论摘要

1. **4 处全部修正**：`GsToCsHeartbeatHandler` / `SsToCsHeartbeatHandler` / `GsToSsHeartbeatHandler` /
   `ServerConnectionManager.handleHeartbeatRequest` 的回包 `time` 均为 `remoteTime`（即请求 `time`），
   不再是 `System.currentTimeMillis()`；`msgId` / 消息类型 / 线格式 / 30s 心跳周期均未改动。
2. **状态升级**：§13.3 / §13.4 登记的「回包 time 偏差」由「刻意差异 / 当前无害的既有偏差」
   升级为 **「已修正（字段语义已对齐 C++）」**；「刻意差异」仅保留 §13.2 的 GS→SS 无应答链路（本轮未动）。
3. **不补 RTT**（Non-Goals）：本轮只恢复字段语义、为将来补 RTT 铺路，不新增 C++ 之外的监控行为。

### 14.2 四处改动逐条（新行号，本轮实测）

| # | 文件（新行号） | 改法 | 备注 |
|---|---|---|---|
| 1 | `central-server/src/main/java/.../centralserver/handler/GsToCsHeartbeatHandler.java:44` | `.setTime(System.currentTimeMillis())` → `.setTime(remoteTime)` | `remoteTime` 在 `:39` 由 `HeartbeatTime.extract(...)` 取出，此前只喂 `LOGGER.debug` |
| 2 | `central-server/src/main/java/.../centralserver/handler/SsToCsHeartbeatHandler.java:50` | 同上 | `remoteTime` 在 `:45`；`touchPing` 逻辑未动 |
| 3 | `scene-server/src/main/java/.../sceneserver/handler/GsToSsHeartbeatHandler.java:44` | 同上 | `remoteTime` 在 `:39` |
| 4 | `common/src/main/java/.../common/connection/ServerConnectionManager.java:815-830` `handleHeartbeatRequest` | `:818` 新增 `long remoteTime = ping.hasTime() ? ping.getTime() : 0L;`；`:821` 回包改 `.setTime(remoteTime)`；日志 `:826-827` 复用该变量 | 见 14.3 订正 |

### 14.3 §13.4 第 4 格措辞订正（重要）

§13.4 / §26.4 清单第 4 格写「应改为 `.setTime(remoteTime)`」**不准确**：该处改动前**并没有 `remoteTime` 变量**
（清单下「三个 handler 里 `remoteTime` 变量现成」只覆盖前 3 格，不适用第 4 格）。实际改法是：
从 `ping` **提取** `ping.getTime()` 为新的局部变量 `remoteTime`（带 `hasTime()` 缺省 `0L`），
再让回包与 debug 日志都复用它（改动前回包取 `System.currentTimeMillis()`、日志内联 `ping.hasTime() ? ping.getTime() : 0L`）。
即「回显 `ping.getTime()` 并提取为局部变量」，而非「把现成的 `remoteTime` 填进去」。清单原文按只增不改保留，以本节为准。

### 14.4 排除项（未改，属预期）

全库 `grep -rn "setTime(System.currentTimeMillis())" --include=*.java .` 原有 **5 处**；第 5 处
`central-server/src/main/java/.../centralserver/handler/SsAskRegisteHandler.java:68`
是 `CSToSS.AskRegisteRet` 注册应答的 `curtime`（注册时刻），**不是心跳回包、不在 §13.4 / §26.4 清单内、本轮未改**。
修正后该模式全库只剩这一处，属预期，SHALL NOT 一并改动。

### 14.5 C++ 原件定位（只读，绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`）

| 环节 | 位置 |
|---|---|
| 应答回显请求 time | `CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:155`（SS→CS，`sPingRet.set_time(spAskPing->time())`）、`:252`（GS→CS，`sMsg.set_time(sAskPing->time())`）、`SceneServer/SSBattleMgr/SSUser.cpp:53`（`sPingRet.set_time(pPingSS->time())`）、`GateServer/GSKernel/GSKernel_MainThread_GCMsgHandler.cpp:111`（`retMsg.set_time(msgPing.time())`） |
| 接收方算完整 RTT | `GateServer/GSKernel/GSKernel_MainThread_CSMsgHandler.cpp:48-50`、`GateServer/GSKernel/GSKernel_MainThread_SSMsgHandler.cpp:60-63`、`SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:53`（均为 `now - pong.time()`） |

即 `time` 是「请求发起时刻」的回显字段，不是应答时刻；本轮 4 处 Java 改动即恢复该语义。
C++ 行号沿用 §13.3 同一套实测体系（本轮抽验 4 处 `set_time(...->time())` 均在列）。

### 14.6 边界 / Non-Goals

- **不补 RTT 计算**：C++ 接收方按 `now - pong.time()` 算完整 RTT；Java 接收侧
  `common/.../ServerConnectionManager.java:790-813` `handleHeartbeatResponse` 仍只把 `time`（`remoteTime`）
  用于 `LOGGER.debug`（`:809`），健康判定只看 `connectionStatus.set(true)`（`:805-808`）。
  本轮只恢复字段语义、为将来补 RTT 铺路，**不新增 C++ 之外的监控行为**。
- **不改 GS→SS 应答链路**：该链路仍为 §13.2 / §26.2 登记的刻意差异（C++ 无应答、Java 自有 `connectionStatus` 健康判定），本轮只改其回包 `time` 字段值，不改链路归属。
- **不改心跳周期 30s、不改 msgId / 消息类型 / 线格式**；`touchPing` / 60s 新鲜判据（§12）不受影响。

### 14.7 回归证据

- **4 个语义锁定测试**（断言回包 `time` == 请求 `time` 且 msgId / 消息类型不变）：
  `CentralHeartbeatHandlersTest#scenario3_1_gsToCsPongEchoesRequestTime`、
  `#scenario3_1_ssToCsPongEchoesRequestTime`、
  `SceneHeartbeatHandlersTest#scenario3_1_gsToSsPongEchoesRequestTime`、
  `ServerHeartbeatHandlersTest#scenario3_2_fallbackPongEchoesRequestTime`。
- **真红验证**：4 处临时改回 `System.currentTimeMillis()` 时分模块跑，4 个 `scenario3_*` 用例全部 FAIL
  （expected 请求 time、实际为系统时间戳），其余用例仍全绿；恢复后 15 例全绿。
- **定向 15 例全绿**；**全量 `mvn test` BUILD SUCCESS**（common 93 / scene-server 1135 / gate-server 18 /
  login-server 14 / central-server 172 / balance-server 14 / robot-client 18，0 Failures / 0 Errors）；
  `mvn clean install -DskipTests` BUILD SUCCESS。
- **spec delta**：`openspec/changes/align-cpp-heartbeat-pong-time-echo/specs/server-to-server-heartbeat/spec.md`
  的 ADDED Requirements「回包 time 字段 SHALL 回显请求里的 time」+ Scenario 3.1 / 3.2
  （主 spec 由主 agent 归档时同步，本文不改 spec）。

### 14.8 交叉引用与生效口径

- 本 change：`openspec/changes/align-cpp-heartbeat-pong-time-echo/`（已实施、commit `6758dd31`）；
  delta spec 归档与主 spec 同步由主 agent 单点执行，本文不涉。
- 同步登记：`08-Java迁移代码对照表.md` 文末 **§27**、`details/00-索引与写作约定.md`「02 - Battle主循环」章节
  2026-11-17 追加条目、`01-C++消息与线程模型.md` §8 末追加指向。
- **SHALL NOT 改写归档 change 的任何文件**（历史记录保留原貌）；§13.4 / §26.4【待改文件清单】原文保留，
  两点「当前无功能影响」等历史评估不删，以 §14 / §27 的「后续实施结论」为生效口径。

## 行号订正记录（2026-11-28）

> 本节由活动 change `align-ss-cpp-line-references` 按 C++ 只读原件（绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/` 下的
> `CSUserMgr_GCGuideMsg.cpp` 与 `CSBattleMgr_AskHandler.cpp`）逐项实测订正：把正文与表格里
> 这两个文件的整套偏移旧行号直接替换为实测值，并改正「选路先于已在战」这处写反的校验顺序语义；
> `openspec/changes/archive/` 历史文字 SHALL NOT 改动。

精简映射表（旧值 → 实测值）：

| 语义 | 旧值 | 实测值 |
|---|---|---|
| 引导选路 `GetMiniBattleNumSS()` | `:73` | `:80`（分支 `:80-84`，失败 return `:83`） |
| 引导选路失败 return `eEC_NullSceneServer` | `:74-76` | `:80-84` |
| 引导「已在战」校验 | `:77` | `:69-73` |
| Guide1 分支 | `:87-89` | `:93-99` |
| Guide2 分支 | `:107-109` | `:101-122` |
| `AddBattleNum(1)` | `:118` | `:131` |
| 匹配入口 `OnBattleMached` | `:30-37` | `:35-45`（失败 else `:47-59`，回包 `:56`） |
| 房间入口 `OnBattleRoomStart` | `:253-292` | `:301-360`（失败 return `:360`） |
| 匹配 选路 / 建战 / Start / +1 | `:31` / `:33` / `:35` / `:36` | `:38` / `:42` / `:44` / `:45` |
| 房间 选路 / 桩 AI / 建战 / Start / +1 / erase | `:255` / `:257-279` / `:280` / `:283` / `:284` / `:286` | `:304` / `:307-346` / `:348` / `:352` / `:353` / `:355` |

**校验顺序（订正关键）**：map `:62-67` → 已在战 `:69-73` → logic cfg `:75-79` →
选路 `GetMiniBattleNumSS()` `:80-84` → 非 Free `:85-88`，即「已在战」校验**先于**选路、
选路**先于**「非 Free」校验；原文写成「选路先于已在战」是反的。
简记：校验顺序 = 已在战 `:69-73` → 选路 `:80-84` → 非 Free `:85-88`（「已在战」先于选路、选路先于「非 Free」）。

C++ 引用一律绝对路径，根 `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/`。

**【待确认】**：

- 旧行号来源未实证：可能来自另一版本 C++ 原件或不同分支，本轮只按当前只读原件订正，SHALL NOT 臆测来源。
- 其余 73 篇同类引用未全库核对：本轮按用户裁定「同批全订正」仅覆盖本文与 `details/00-索引与写作约定.md` 里这两个 C++ 文件的引用，其它篇留后续 change 处理。
- 不涉真机：本轮为纯文档行号订正，未做 Unity 真机引导战全流程联调，SHALL NOT 写成已验证。

## 后续结论（2026-12-10，只增不改）：§4.3 `pBattle->Start()` 的下行归属

> 本节为活动 change `align-battle-base-info-source` 的文档回写，只追加、不改写上文任何段落；
> 上文 §4.3 / §4.4 的选路、计数与归属结论不因本轮改动变化。

- §4.3 步骤 ② 的 `pBattle->Start()` 内部下行形态本轮逐行复核：
  `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:123-224`
  只在 `:169` 逐真人 `PostMsgToGC(BattleSeatPosInfo)`（msg 9）、在 `:221-222`
  `PostMsgToSS(CSToSS.CreateBattle)`；本轮 `search_cpp_server.py BattleBaseInfo --server cs`
  实测 `SCANNED FILES: 117` / `MATCHES: 0`，CS 侧从不构造 msg 8。
  `CSBattle.cpp:275-286` 的 `OnCreate()` 只把用户状态 Async → Play。
- msg 8 由 SS 建战成功后发
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp:268-276`），
  Java 侧唯一生产构造点为 `BattleMessageService.java:239`；本轮删除
  `MatchmakingService.createBattle`（`MatchmakingService.java:368-383`）与
  `GuideBattleCreationService.create`（`GuideBattleCreationService.java:195-202`）
  两处 CS 自造的 msg 8 下行，只留 msg 9。
- 因此本轮**不改** §4.4 的 Java 侧选路主链（`selectedSceneSsId()` →
  `registerBattleSnapshot` → `sendCreateBattleToScene` → `releaseBattleSlot`），
  也不改 `AddBattleNum` 计数、§5.2 负载阈值、§12 ping 新鲜判据与 §14 回包 time 结论。
- 254ms 进战竞态的全服务日志时序、A5 唯一归属复核、GS `m_User2SSInfoMap` 差异、
  【待确认】3 条与越界发现见本服新增
  `details/07-匹配与建战-NotifyBattleBaseInfo唯一来源与建战时序.md`；
  引导战同一修正见 `details/03-引导战-CS建战入口与发号归属.md` 末尾「后续修正」小节。
