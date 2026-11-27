## 背景与范围

这篇文档沉淀活动 change `openspec/changes/activate-battle-full-chain/`（实施阶段、**尚未归档**）在
2026-11-27 对 `cpp_lastwar/CentralServer/` 做的**只读考古**结论，以及本轮 Java 侧对应的落点。
server token = `cs`。结论单一事实来源是 `design.md`「C++ 语义实证结论（2026-11-27 只读考古，token=cs）」
小节，以及两条 spec delta：`specs/match-cadence-alignment/spec.md`（S1/S2）、
`specs/gsid-single-source/spec.md`（S3/S4）。

它重点覆盖：

- **匹配节拍**：C++ 单个 100ms 匹配判定定时器（`c_matcherDelay`）的注册与 `CCSMatchMgr::Update` 主链，
  以及 Java 两个匹配周期任务收敛到 100L 的落点。
- **GSID 基准**：C++ `GSBaseIndex` 单一配置来源的读取 / 下发 / 索引换算链，以及 Java 收敛到
  `ServerConfig.xml` 的 `gate.server.id` 单一真值的落点。
- 本轮 Java 改动文件清单与语义锁测试（供后续对照表 / 复查引用）。
- 未实证行为与越界发现（【待确认】段落 + 越界发现段落）。

本文不展开：

- 建战状态机 `Wait→Async→Play`、battleId 单点发号、SS 实例负载选路（已有部分结论在
  `battle/SceneServerAnalysis/details/02-*.md`，见本服 `00-索引.md`「已有资料（不搬迁）」）。
- 匹配超时 / 组队 / 房间状态机、战报与排行榜持久化、心跳应答语义（仍留 `00-索引.md`
  「待沉淀主题」候选）。
- 匹配算法本身（`CMatchMgr` 各匹配类型的成局判定）、协议线格式。

C++ 引用一律绝对路径（根 `C:/lastWar/Server_2015021/cpp_lastwar/`），行号经
`search_cpp_server.py --server cs` 与 `grep -n` 实测；`cpp_lastwar/` 全程只读、SHALL NOT 写入。

---

## 结论摘要

- **C++ 匹配判定只有单个 100ms 周期定时器**：`CSUserDBDataStruct.h:604` 定义
  `const UINT16 c_matcherDelay = 100`；`CSBattleMgr.cpp:32-37` 的 `CCSBattleMgr::Initialize()`
  只调用一次 `AddTimer(std::bind(&CCSMatchMgr::Update, m_pMatchMgr, _1, _2), c_matcherDelay, true)`
  （`c_matcherDelay` @`:35`、`true` 周期标志 @`:36`），全库无第二个匹配判定定时器。
- **`CCSMatchMgr::Update` 按毫秒节拍遍历全部匹配列表**：声明 `CMatchMgr.h:20`，实现
  `BattleMatcher/src/CMatchMgr.cpp:141-150`，签名 `Update(int64_t tUTCMilsec, int64_t tTickSpan)`，
  函数体双层遍历 `eMatchType_Total` × `mAllMatchList[i]`，逐个 `it->second->Update()`；毫秒参数
  是节拍入参而非阈值判定。**这是活代码**：定时器注册点 `CSBattleMgr.cpp:34-36` 是唯一调用点，
  非 C++ 死代码，符合 A6「先确认 C++ 侧确有调用点」。
- **Java 原 1000ms / 2000ms 是 10 倍 / 20 倍偏差**：本轮把
  `CentralProcessGraphEntry.MATCHING_INTERVAL_MILLIS`（`:68`）与
  `MATCH_MGR_UPDATE_INTERVAL_MILLIS`（`:71`）均收敛为 `100L`，`initializeGraph()` 的
  `:132` / `:133` 两个 `registerPeriodicTask` 按 100ms 触发（工作树实测）。
- **C++ GSID 基准只有一个配置来源、不是硬编码常量**：`CSKernelCfg.xml:10` 的
  `<GSBaseIndex>30000</GSBaseIndex>` 由 `CSKernel.cpp:62` 读入 `m_sCSKernelCfg.un32GSBaseIdx`；
  `Net/SceneSession.cpp:34` 下发为 `CSToSS.AskRegisteRet.basegsid`；`CSKernel.cpp:314` 与
  `Net/GateSession.cpp:69` 用 `GSID - un32GSBaseIdx` 换算 `m_pcGSInfoList` 索引。
- **C++ 的 30000 与 Java 的 1 是部署形态差异，SHALL NOT 把 30000 硬塞进 Java**：Java 单 Gate
  部署的对应单一真值是 `common/src/main/resources/ServerConfig.xml:25` 的 `gate.server.id`（值 1）。
- **Java 三处收敛到同一配置键**：`MatchmakingService.defaultGateServerId`、
  `SsAskRegisteHandler` 下发的 `AskRegisteRet.basegsid`、`GateServerConnector` 注册 gsid 全部来自
  `gate.server.id`；删除 `BASE_GS_ID` 硬编码与 `defaultGateServerId` 默认 0（源码已无
  `BASE_GS_ID`，工作树实测）。
- **两条 spec delta 提供语义锁**：`match-cadence-alignment` 的 S1（常量 100ms）/ S2（真红拒绝
  节拍回退）、`gsid-single-source` 的 S3（三处同源且无第二套常量）/ S4（真红拒绝 GSID 回退），
  配套 `MatchCadenceAlignmentTest` / `GsidSingleSourceTest` / `CentralBattleChainWiringTest`。
- **未实证边界**：`AskRegisteRet.basegsid` 在 SS 侧零消费、Java 自造 `waitingPlayers` 队列、
  `SsToCsHeartbeatHandler.sceneServerRegistry` 零注入、真机联调未跑 —— 全部留【待确认】，
  SHALL NOT 写成「全链路已激活 / 已对齐」的确定结论（规则 5）。

---

## 关键类与职责

### C++ 侧（只读原件）

- `CCSBattleMgr`（`CSBattleMgr/CSBattleMgr.cpp`）：中央服战斗总控。`Initialize()` 只负责装配
  匹配判定定时器，把节拍交给 `CCSMatchMgr::Update`；发号另有 `GenerateBattleID()`（不在本文范围）。
- `CCSMatchMgr`（`CSBattleMgr/BattleMatcher/CMatchMgr.h` / `src/CMatchMgr.cpp`）：匹配管理器。
  持有 `mAllMatchList[]`（按 `eMatchType_Total` 分类型），`Update(int64_t, int64_t)` 是全量匹配
  判定的唯一周期入口。
- `CCSKernel`（`CSBattleMgr/CSKernel.cpp` / `CSKernel.h`）：装载 `CSKernelCfg.xml`，
  `m_sCSKernelCfg.un32GSBaseIdx`（`CSKernel.h:40`）是 GSID 基准的唯一运行时载体；
  `m_pcGSInfoList` 按 `<AllGSIndex>` 条目数分配（`:98`）。
- `Net/SceneSession`（`CSBattleMgr/Net/SceneSession.cpp`）：SS 注册应答 `CSToSS.AskRegisteRet`
  组装处，把基准写进 `basegsid`。
- `Net/GateSession`（`CSBattleMgr/Net/GateSession.cpp`）：GS 会话侧，用 `GSID - 基准` 定位
  `pcGSInfo`。

### Java 侧（本轮落点，工作树实测）

- `central-server/.../bootstrap/CentralProcessGraphEntry.java`：两个匹配节拍常量 +
  全局 actor 的两个周期任务注册。
- `central-server/.../bootstrap/CentralRuntimeBootstrap.java`：进程级对象构造与显式注入、
  `gate.server.id` 读取（`:225`）、`init` 顺序；删除死工厂后直接构造 `SceneServerRegistry` 等。
- `central-server/.../service/MatchmakingService.java`：`defaultGateServerId` 改由 9 参数
  `configure(...)` 注入（`:102` / `:111`），`:642` / `:671` 用它 `.setN32GSID(...)`；删 null 短路。
- `central-server/.../battle/BattleManager.java` / `BattleSettlementService.java`：`configure` 注入。
- `central-server/.../handler/SsAskRegisteHandler.java`：`configure(SceneServerRegistry, int baseGsId)`
  （`:44`），`:78` `.setBasegsid(baseGsId)`；`:72` 注册 SS 实例。
- `central-server/.../connection/SceneServerRegistry.java`：A5 归属歧义报错（唯一归属判定）。
- `common/.../ServerConfig.xml` / `gate-server/.../GateRuntimeBootstrap.java`（`:113`）/
  `gate-server/.../connection/GateServerConnector.java`（`:85`）：`gate.server.id` 单一真值的
  读取与 Gate 注册 gsid 链路。

---

## 核心函数与调用链

### 1. 匹配节拍主链（C++ → Java）

```
[C++ 装配]  CCSBattleMgr::Initialize()            CSBattleMgr.cpp:32-37
   → AddTimer(bind(&CCSMatchMgr::Update, m_pMatchMgr, _1, _2), c_matcherDelay=100, true)   :34-36
[C++ 周期]  CCSMatchMgr::Update(tUTCMilsec, tTickSpan)   CMatchMgr.cpp:141-150
   → for (i < eMatchType_Total) for (it : mAllMatchList[i]) it->second->Update()
```

```
[Java 装配]  CentralProcessGraphEntry.initializeGraph()
   → registerPeriodicTask(MATCHING_INTERVAL_MILLIS=100L,  new ProcessMatchingTask(...))   :132
   → registerPeriodicTask(MATCH_MGR_UPDATE_INTERVAL_MILLIS=100L, new UpdateMatchMgrTask(...)) :133
```

说明：

- C++ 是「**一个**定时器驱动全量匹配列表」；Java 用全局 actor 承载**两个**周期任务
  （`ProcessMatchingTask` 走 `waitingPlayers` 队列、`UpdateMatchMgrTask` 走 `matchMgr`）。
  本轮**只收敛节拍数值**（1000/2000 → 100），SHALL NOT 在本 change 内删除 `ProcessMatchingTask`
  ——它是 Java 自造并行路径，按 A6 另开 change 登记清理（见【待确认】）。
- 语义边界：对齐的是「**判定节拍 = 100ms**」，不是「C++ 有两个定时器」；Java 两个任务同节拍
  属工程化承载差异，不是 C++ 语义。

### 2. GSID 基准主链（C++ → Java）

```
[C++ 装载]  CSKernelCfg.xml:10  <GSBaseIndex>30000</GSBaseIndex>
   → CSKernel.cpp:62  m_sCSKernelCfg.un32GSBaseIdx = atoi(...FirstChildElement("GSBaseIndex")->GetText())
[C++ 下发]  Net/SceneSession.cpp:34  aAskRegisteRet.set_basegsid(...GetKernelCfg().un32GSBaseIdx)
[C++ 换算]  CSKernel.cpp:314      un32Idx = (UINT32)n32GSID - un32GSBaseIdx → m_pcGSInfoList[un32Idx]
            Net/GateSession.cpp:69 pos    = pcGSInfo->GetGSID() - un32GSBaseIdx
```

```
[Java 单一真值]  common/src/main/resources/ServerConfig.xml:25  <gate.server.id>1</gate.server.id>
   → CentralRuntimeBootstrap.java:225  configXml.intConfig(config, "gate.server.id", 1)
        ├→ MatchmakingService.defaultGateServerId（configure 注入）→ .setN32GSID(...)  :642/:671
        └→ SsAskRegisteHandler.configure(..., gateServerId)  :274 → .setBasegsid(baseGsId)  :78
   → GateRuntimeBootstrap.java:113（gate 侧读同一键）→ GateServerConnector.java:85 .setGsid(...)
```

说明：

- C++ 无论「下发给 SS 的 basegsid」还是「本地按 GSID 反查 GSInfo」，都取**同一个**
  `un32GSBaseIdx` 字段；Java 本轮把「建战下发 / SS 注册回包 / Gate 注册」三处收敛到**同一个**
  配置键 `gate.server.id`，删除此前的 `BASE_GS_ID` 硬编码与默认 0（第二套值）。
- **数值不迁移**：C++ 30000 是多 Gate 号段基准，Java 单 Gate 部署是 1。对齐的是「单一配置来源 +
  三处同源」这一结构，SHALL NOT 把 30000 写进 Java、SHALL NOT 改动协议里的 GSID 数值。

---

## 算法语义 / 技术细节

### 1. 匹配节拍：100ms 是唯一周期，不是阈值

- `c_matcherDelay = 100`（`UINT16`，毫秒）：单位由 `Update(int64_t tUTCMilsec, int64_t tTickSpan)`
  的毫秒入参与 `AddTimer(..., c_matcherDelay, true)` 的周期标志共同印证。
- `CMatchMgr.cpp:141-150` 的函数体只做「遍历全部匹配列表 → 逐个 `Update()`」，没有独立的
  时间差阈值短路；节拍控制完全在 `CSBattleMgr::Initialize()` 的定时器注册。
- 因此把 Java 的 1000 / 2000ms 收敛到 100ms 是**修正确有的 10 倍 / 20 倍偏差**，不是新增语义。

### 2. GSID 基准：单一配置源 + 索引偏移

- `CSKernelCfg.xml:10` `GSBaseIndex=30000`，`:12` `<AllGSIndex>` 列出 `30000..30004` 五个 GS 条目；
  `CSKernel.cpp:98` 的 `m_pcGSInfoList` 按条目数分配。
- `un32Idx = GSID - un32GSBaseIdx`（`CSKernel.cpp:314`）把「GSID 号段」映射为「数组下标」；
  `GateSession.cpp:69` 用同一减法。基准若出现第二套常量，下发值与反查下标会立刻错位 —— 这正是
  Java 侧要消除「默认 0 + `BASE_GS_ID` 硬编码」的原因。
- Java 单 Gate 部署下 `gate.server.id=1` 兼任「建战下发 gsid」「SS 注册回包 basegsid」「Gate 注册
  gsid」三处的同一真值；`GateRuntimeBootstrap:113` 读它、`GateServerConnector:85` 用 `.setGsid(...)`
  向 Scene 注册，全链路自洽。

### 3. 本轮 Java 改动文件清单（供对照表 / 复查引用，工作树实测）

| 文件 | 本轮要点 |
|---|---|
| `central-server/.../bootstrap/CentralRuntimeBootstrap.java` | 进程级对象构造与显式注入、`gate.server.id` 读取（`:225`）、init 顺序；删除死工厂后直接 new |
| `central-server/.../bootstrap/CentralProcessGraphEntry.java` | 两个节拍常量收敛 `100L`（`:68` / `:71`） |
| `central-server/.../service/MatchmakingService.java` | 9 参数 `configure`、删 null 短路、`defaultGateServerId` 注入 |
| `central-server/.../battle/BattleManager.java`、`BattleSettlementService.java` | `configure` 注入 |
| `central-server/.../handler/SsAskRegisteHandler.java` | `configure` + `baseGsId` 下发（`:78`） |
| `central-server/.../connection/SceneServerRegistry.java` | A5 归属歧义报错 |
| `central-server/.../config/CentralMiscConfiguration.java` | **删除**（零调用死工厂，工作树已不存在） |
| `central-server/src/test/.../bootstrap/CentralBattleChainWiringTest.java` | 装配 / 注入回归（新增） |
| `central-server/src/test/.../bootstrap/MatchCadenceAlignmentTest.java` | S1/S2 节拍语义锁，`:21-22` 断言 `100L`（新增） |
| `central-server/src/test/.../bootstrap/GsidSingleSourceTest.java` | S3/S4 GSID 语义锁（新增） |

> 注：`git status --short` 复核时这批文件已**不在**未提交清单（design.md 记「每阶段独立本地
> commit，不 push」），即改动已落盘并提交；本文落点以工作树实测为准，未凭 tasks.md 勾选推断
> 「已生效」。真机行为仍留【待确认】。

---

## 为什么这样设计

### 1. 匹配判定用单一定时器驱动全量列表

- 设计目标：匹配判定是「扫全表找可成局组合」，一个稳定周期节拍即可覆盖所有匹配类型；
  `Update` 收毫秒参数但不内置阈值，把「多久判一次」集中到装配层（`c_matcherDelay`），
  改节拍只需改一处常量，不必改匹配算法。
- 工程取舍：C++ 把节拍放在 `CCSBattleMgr::Initialize()` 而非 `CCSMatchMgr` 内部，是装配层与
  算法层分离；Java 对应把节拍常量放在 `CentralProcessGraphEntry`（装配层）而非 `MatchmakingService`。

### 2. GSID 基准走配置、且全链路只认一个字段

- 设计目标：GS 号段基准是部署参数（多 Gate 才需要 30000 这种大号段），硬编码进逻辑会让
  「下发值」与「反查下标」在多环境里漂移。C++ 用 `CSKernelCfg.xml` 的单一 `GSBaseIndex`，
  Java 用 `ServerConfig.xml` 的单一 `gate.server.id`，两者是同一角色在不同部署形态下的取值。
- 与其它模块的职责边界：基准由 Kernel / Bootstrap（装配层）读取后注入业务层，业务层
  （`MatchmakingService` / `SsAskRegisteHandler` / `GateServerConnector`）SHALL NOT 各自定义默认值 ——
  这正是 D5 / A8「不维护第二套常量」的动机。

---

## 优点 / 局限 / 坑点

### 优点

- 节拍与 GSID 两条语义都有「C++ 绝对路径 + 实测行号 + Java 落点 + 语义锁测试」四件套，
  后续复查不用重新考古。
- 删除死工厂、显式注入后，装配链可静态追踪；`gate.server.id` 单一真值消除默认 0 / 硬编码漂移。

### 局限

- 本文只覆盖「节拍数值」与「GSID 来源」两处语义，**不代表建战全链路已激活**：真机
  robot-client 全流程联调与 `BATTLE_FLOW` / `BATTLE_FINISH` 日志实证未跑（见【待确认】）。
- Java 的 `ProcessMatchingTask` / `waitingPlayers` 是并行自造路径，本轮刻意保留，节拍对齐后
  两条路径同时按 100ms 跑，其交互尚未验证。

### 迁移时最容易踩的坑

- **把部署形态差异当数值差异**：C++ 30000 / Java 1 是单 Gate vs 多 Gate 之别，把 30000 硬塞进
  Java 会破坏 `gate.server.id` 单一真值；反之把 Java 的 1 写回 C++ 结论也是错误归档。
- **把「节拍 100ms」写成「C++ 有两个定时器」**：C++ 只有一个 `AddTimer`；Java 两个任务是承载差异。
- **照抄 C++ 无调用点的代码**：本轮结论先确认了 `CSBattleMgr.cpp:34-36` 是 `CCSMatchMgr::Update`
  的活调用点才沉淀；`waitingPlayers` 这类 Java 自造、C++ 无对应的结构 SHALL NOT 当成 C++ 语义移植。
- **把 tasks.md 勾选当落地证据**：本轮以 `git status` + 全库 grep 关键常量 / 字段实证复核，
  未凭勾选写「✅ 已对齐」。

---

## Java 迁移提示

1. **保住哪层语义**：① 匹配判定节拍 = 单个 100ms 周期；② GSID 基准只有一个配置来源，
   建战下发 / SS 注册回包 / Gate 注册三处同源，SHALL NOT 维护第二套常量或默认 0；
   ③ 协议里的 GSID 数值不因对齐改动。
2. **允许工程化调整的点**：Java 用全局 actor 承载两个 `registerPeriodicTask`（C++ 单定时器），
   两个任务同 100ms 即可；单 Gate 部署用 `gate.server.id=1` 而非 30000；显式 `configure(...)` 注入
   替代死工厂 / `getInstance()`（A2）。
3. **优先补哪些回归**：`MatchCadenceAlignmentTest`（S1/S2）、`GsidSingleSourceTest`（S3/S4）、
   `CentralBattleChainWiringTest`（装配）；真机 robot-client 全流程联调另跑，SHALL NOT 与契约
   治理混在同一批次（D7）。

---

## 【待确认】

> 按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5，以下未通过对抗验证 / 真机实证的行为
> 显式列为质疑点，**SHALL NOT 写成确定结论**。

1. **`AskRegisteRet.basegsid` 在 SS 侧零消费**：`scene-server/src/main/java` 全库 Grep
   `basegsid` / `getBasegsid` / `BASE_GS_ID` 命中 **0** 条（本轮只读实测）。三处同源后是否需补
   SS 侧消费、以及为何 C++ 下发而 Java 无人读，须真机联调（tasks 8.1）实证，**未确认**。
   SHALL NOT 写成「basegsid 已被 SS 消费 / 全链路闭环」。
2. **`ProcessMatchingTask` / `waitingPlayers` 是 Java 自造、C++ 全库无对应调用点**：
   `ProcessMatchingTask.java:6`、`CentralProcessGraphEntry.java:132`、`MatchmakingService.java:53`
   的 `waitingPlayers` 队列在 C++ 匹配链里无对应结构（C++ 是 `mAllMatchList` + 单 `Update`）。
   按 A6「禁止照抄 C++ 无调用点的死代码」应另开 change 登记清理，本 change 只收敛节拍数值、
   SHALL NOT 静默删除该队列。清理的时机与影响面**未确认**。
3. **`SsToCsHeartbeatHandler.sceneServerRegistry` 生产装配零注入**（本轮新发现缺口）：
   该 handler 持有字段 `SceneServerRegistry`（`SsToCsHeartbeatHandler.java:41`）、在 `:56-57` 用它
   `touchPing(ssid)`，但 `CentralRuntimeBootstrap.java:279` 只 `handlerFactory.ssToCsHeartbeatHandler()`、
   工厂 `CentralHandlerConfiguration.java:82-83` 是 `new SsToCsHeartbeatHandler()`（无参），全链路
   无 `configure(...)` 注入该字段 ⇒ `sceneServerRegistry` 恒 null、`touchPing` 分支恒跳过。
   是否补注入、与 `SceneServerRegistry` 归属如何统一，按规则 5 另开 change 登记，**未确认**，
   本文只报告、不动手改。
4. **真机全流程联调未跑**：robot-client 登录→匹配→建战→选英雄→加载→移动/技能全流程与
   `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志实证 AI 无法代跑，留待人工；SHALL NOT 写成
   「全链路已激活 / 已验证」。

---

## 越界发现

> 按文档同步员边界「只做自己那份工作」，以下属其它模块 / 其它 change 的问题，**仅登记报告，
> 未修改任何 Java 代码、openspec 产物或归档动作**。

- 待确认 2（`waitingPlayers` 自造队列清理）、待确认 3（`SsToCsHeartbeatHandler` 零注入）均按
  A6 / 规则 5「另开 change 登记」，不并入本 change、不静默放过。
- `CentralBattleConfiguration.java`（同类零调用死工厂）本轮**仍在**（工作树实测存在）；
  design.md D2 裁定「SHALL NOT 在本轮一并删除，另开 change 登记」，本文只记录、处置由主 agent 排期。
- `common/src/test/java/.../InjectionAnnotationMigrationTest.java` 另有未提交改动（`git status`
  可见），与本 change 的 C++ 语义无关，本文不涉入。

---

## 源码定位

### C++ 主干（只读，绝对路径；行号实测）

- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604` — `c_matcherDelay = 100`
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:32-37` — `Initialize()` 单个 `AddTimer`（`:34-36`）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/CMatchMgr.h:20` — `Update(int64_t, int64_t)` 声明
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchMgr.cpp:141-150` — `Update` 全量遍历
- `C:/lastWar/Server_2015021/cpp_lastwar/conf/CSConfig/CSKernelCfg.xml:10` — `<GSBaseIndex>30000</GSBaseIndex>`（`:12` `<AllGSIndex>`）
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.cpp:62` — 读 `un32GSBaseIdx`；`:314` — `GSID - 基准` 换算；`:98` — `m_pcGSInfoList` 分配
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.h:40` — `un32GSBaseIdx` 字段
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/Net/SceneSession.cpp:34` — `set_basegsid(...)` 下发
- `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/Net/GateSession.cpp:69` — `GSID - 基准` 换算

### Java 对应面（工作树实测）

- `common/src/main/resources/ServerConfig.xml:25` — `gate.server.id=1`
- `central-server/.../bootstrap/CentralRuntimeBootstrap.java:225` / `:274` / `:279` — 读取、`configure` 注入、心跳 handler 装配
- `central-server/.../bootstrap/CentralProcessGraphEntry.java:68` / `:71` / `:132` / `:133` — 两个 `100L` 与两个周期任务
- `central-server/.../service/MatchmakingService.java:50` / `:102` / `:642` / `:671` — `defaultGateServerId` 与 `.setN32GSID(...)`
- `central-server/.../handler/SsAskRegisteHandler.java:44` / `:78` — `configure` 与 `.setBasegsid(...)`
- `central-server/.../handler/SsToCsHeartbeatHandler.java:41` / `:56-57` — 零注入字段与 `touchPing`（【待确认】3）
- `gate-server/.../bootstrap/GateRuntimeBootstrap.java:113` / `.../connection/GateServerConnector.java:85` — gate 侧读取与 `.setGsid(...)`

### 结论来源（活动 change，未归档）

- `openspec/changes/activate-battle-full-chain/design.md`「C++ 语义实证结论（2026-11-27 只读考古，token=cs）」、
  「决策 D1–D7」、「【待确认】」
- `openspec/changes/activate-battle-full-chain/specs/match-cadence-alignment/spec.md`（S1/S2）
- `openspec/changes/activate-battle-full-chain/specs/gsid-single-source/spec.md`（S3/S4）

---

## 一句话记忆法

> **C++ 匹配只有一个 100ms 定时器、GSID 基准只有一个 `GSBaseIndex` 配置；Java 对齐的是
> 「100ms 节拍」与「`gate.server.id` 单一真值」，不是把 30000 搬过来，更不是宣称全链路已激活。**

---

## 后续结论（residual change 2026-11-27，只增不覆盖）

> 本节由活动 change `openspec/changes/register-central-battle-chain-residual-gaps/`
> （实施阶段、**尚未归档**；token=`cs`）的文档沉淀追加，按「只增不覆盖」约定：
> 上方【待确认】与「越界发现」段落的任何文字 SHALL NOT 改写 / 删除，原有结论
> SHALL NOT 被改写成「已对齐」。本节只登记「哪些历史遗留缺口已由后续 change 解决」，
> 完整 C++ 绝对路径行号、改动清单、语义锁与验证证据见同服
> `details/02-匹配与注册-建战全链路残留缺口清理.md`。

- **本文【待确认】2（`ProcessMatchingTask` / `waitingPlayers` 自造队列）已由本 change 解决**：
  C++ 全库实证只有单个匹配判定定时器
  （`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:34-36`
  绑定 `CCSMatchMgr::Update` @ `c_matcherDelay=100`；
  `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/BattleMatcher/src/CMatchMgr.cpp:141-150`
  遍历 `mAllMatchList`），无第二套匹配队列。按 A6 删除整条 Java 自造匹配链
  （`ProcessMatchingTask` / `waitingPlayers` 及老队列方法 / `MatchmakingHandler` msgId=3003 /
  `MatchmakingStatus` / `MATCHING_INTERVAL_MILLIS` / 第三个 periodicTask），全局 actor 只保留
  `MATCH_MGR_UPDATE_INTERVAL_MILLIS=100L` 与 `BATTLE_CLEANUP_INTERVAL_MILLIS=60_000L`
  两个周期任务，`CentralProcessGraphSmokeTest` 计数 3→2。跨 change 联动：上游
  `activate-battle-full-chain` 的 `specs/match-cadence-alignment/spec.md` 与
  `MatchCadenceAlignmentTest` 收敛为「唯一匹配判定常量 100L」口径，S1/S2 编号与语义锁保留、
  **非降低门禁**。
- **本文【待确认】3（`SsToCsHeartbeatHandler.sceneServerRegistry` 零注入）已由本 change 解决**：
  给 handler 补 `configure(SceneServerRegistry)`，由 `CentralRuntimeBootstrap` 注入与
  `MatchmakingService` / `SsAskRegisteHandler` / `BattleManager` 共享的**同一实例**，删除
  `!= null` 静默短路（A4 / A5），SHALL NOT 引入 `getInstance()` / 容器反查（A2）。C++ 依据
  `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:156`
  的 `piSSInfo->ResetPing()`。工作树实证：`CentralRuntimeBootstrap.java:225` 唯一注册表、
  `:277` 注入、`SsToCsHeartbeatHandler.java:66` `touchPing(ssid)`。
- **本文「越界发现」段的 `CentralBattleConfiguration.java` 已由本 change 解决**：第二个零调用
  死工厂按 A6 删除（`CentralRuntimeBootstrap` 全程显式 `new` 构造 battle 层对象，删除
  SHALL NOT 改变装配结果）。`details/02`「越界发现」段继续登记其它未涉入项。
- **仍然成立、SHALL NOT 改写的原结论**：本文【待确认】1（`AskRegisteRet.basegsid` 在 SS 侧
  零消费）与【待确认】4（真机 robot-client 全流程联调未跑）在 residual change 后仍未实证，
  `details/02` 的【待确认】段落继续保留这两条；SHALL NOT 写成「全链路已激活 / 已验证」。
  `git status --short` 复核为空（4 个本地 commit 已落盘、不 push），本追加只做文档登记，
  未改任何 Java 代码 / openspec 产物 / 归档动作、未 git commit。
