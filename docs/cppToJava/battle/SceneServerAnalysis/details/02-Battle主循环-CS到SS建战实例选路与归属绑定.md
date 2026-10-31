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
   全库仅 3 个调用点，正好对应三条建战入口（匹配 `CSBattleMgr_AskHandler.cpp:31`、
   房间 `:255`、引导 `CSUserMgr_GCGuideMsg.cpp:73`），**没有任何第二条选路逻辑**。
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
   **3 处且全为 +1**——`CSBattleMgr_AskHandler.cpp:36`、`:284`、
   `CSUserMgr_GCGuideMsg.cpp:118`；**没有任何 -1 调用点**。且断线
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
| `CCSBattleMgr`（`CSBattleMgr_AskHandler.cpp` / `CSBattleMgr_SSMsg.cpp`） | 三条建战入口 + SS 消息回执/对账 | `OnBattleMached()`（`:30`）、`OnBattleRoomStart()`（`:253`）、`OnMsgFromSS_AllBattleInfo()`（`CSBattleMgr_SSMsg.cpp:14`） |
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
OnBattleMached      CSBattleMgr_AskHandler.cpp:30    ← 匹配
OnBattleRoomStart   CSBattleMgr_AskHandler.cpp:253   ← 房间
AskCreateGuideBattle CSUserMgr_GCGuideMsg.cpp:73     ← 引导（Guide1/Guide2）

  ① piSSInfo = GetCSKernelInstance()->GetMiniBattleNumSS()      (:31 / :255 / :73)
  ② if (piSSInfo) {
       pBattle = new CCSBattle(..., piSSInfo->GetSSID(), GenerateBattleID(), ...)
                                                                (:33 / :280 / :87 或 :107)
       m_cAllBattleMap.insert(...)                              (:34 / :282 / :88 或 :108)
       pBattle->Start();          // 内部下发 CSToSS::CreateBattle (:35 / :283 / :89 或 :109)
       piSSInfo->AddBattleNum(1);                               (:36 / :284 / :118)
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
| 匹配 `OnBattleMached` | 逐个用户回 `eEC_NullSceneServer`（`CSBattleMgr_AskHandler.cpp:38-45`） | **不建战**，用户退回等待态 |
| 房间 `OnBattleRoomStart` | `return eEC_InvalidSSID`（`:291`） | **房间对象不删**（`m_BattleRoomList.erase` 在 `:286`，位于成功分支内） |
| 引导 `AskCreateGuideBattle` | `return eEC_NullSceneServer`（`CSUserMgr_GCGuideMsg.cpp:74-76`） | **不建战**；注意此处 `GetMiniBattleNumSS()` 在 `:73` 先于 `:77` 的"用户已在战斗中"校验执行 |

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
   （`CSBattleMgr_AskHandler.cpp:36`、`:284`、`CSUserMgr_GCGuideMsg.cpp:118`），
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
| 匹配入口 | `CSBattleMgr_AskHandler.cpp:30-37`（选路 `:31`、建战 `:33`、Start `:35`、+1 `:36`、失败 `:38-45`） |
| 房间入口 | `CSBattleMgr_AskHandler.cpp:253-292`（选路 `:255`、扫描桩 AI `:257-279`、建战 `:280`、Start `:283`、+1 `:284`、失败 `:291`） |
| 引导入口 | `CSUserMgr_GCGuideMsg.cpp:73`（选路）→ `:74-76`（失败）；Guide1 `:87-89`、Guide2 `:107-109`、+1 `:118` |
| 断线 | `Net/SceneSession.cpp:65-77`（`eSNS_Closed` `:70`） |
| `AddBattleNum` 全部调用点 | `CSBattleMgr_AskHandler.cpp:36`、`:284`、`CSUserMgr_GCGuideMsg.cpp:118`（**均 +1**） |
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
   - `AddBattleNum` 调用点是 **3 处**而非 2 处（漏了 `CSUserMgr_GCGuideMsg.cpp:118`
     引导战的统一 +1）；"只涨不跌"的结论不变（仍无 -1）。
   - "房间战/SS 主动 → 请求方自己承载"**不成立**：`CSBattleMgr_AskHandler.cpp:280`
     位于 `OnBattleRoomStart` 的 `if (piSSInfo)` 块内，`piSSInfo` 来自 `:255`
     的 `GetMiniBattleNumSS()`。全库 `new CCSBattle`/`new CCSGuideBattle` 共 5 处
     （`AskHandler:33`、`:280`、`GCGuideMsg:87`、`:107` 及 `BattleMgr.cpp:400` 的
     单例），**没有任何"请求方自己承载"的建战路径**。
5. **`02-Battle主循环-battleId来源与CS-SS对账.md` §13.7.3 已就地标注本 change**，
   原文保留未删。
