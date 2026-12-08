# 01-消息与线程模型-六服入口线程模型对照与全局 actor 收敛

> 沉淀日期：2026-11-16
> 关联 change：`openspec/changes/scene-global-actor-and-di-migration`（全局 actor + 编译期 DI 图 + 六服线程模型收敛，活动状态、待归档）
> 本文所有 C++ 行号均为只读外部源绝对路径 `C:/lastWar/Server_2015021/cpp_lastwar/...:行号`，来源为 change `design.md` 的「C++ 线程模型对照」表与 D7.1~D7.4 逐服复核结论，并经本轮 Read/Grep 抽查各服入口主循环、`Start()`、`Update()/MainLoop()`、心跳注册点核实。
> 与既有 `details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md` **互补、不覆盖**：那篇（2026-10-31，change `audit-battle-thread-ownership`）只讲「战斗内」N+1 / 零同步原语 / 战斗状态归属；本文讲「跨六服」入口线程模型异构 + 进程级全局 actor + 编译期 DI 图收敛。

---

## 1. 背景与范围

**要回答的问题**：Java 侧把「其余 5 服也照 SceneServer 建 N 个 actor / 每服配统一心跳」是不是对的？C++ 六个服务器进程的入口线程模型究竟是不是同构？为什么本 change 反复强调「绝不同构、按服配节拍、SHALL NOT 假定与 SceneServer 完全相同」？

change `scene-global-actor-and-di-migration` 的 `design.md`（D7 要求「批次 8 开工前逐个复核各服 C++ 原件的线程模型」）在批次 8.2c 前置复核中以只读方式扫过 `cpp_lastwar` 六个服的入口与线程创建全集（排除 `CommonCPlus/` 与 `ThirdFunc/` 第三方），结论是：**只有 SceneServer 是 N+1，其余 5 服都是「单主线程 `while(true){ ... Update(); ... Sleep(1); }`」**。这批 C++ 语义考古结论此前只留在 change 的 `design.md` 里，从未回写到 `SceneServerAnalysis`，本文按「移植结论必须沉淀」规则补上。

**本文覆盖**：

- 六服入口主循环、业务线程拓扑、心跳节拍的逐服对照（C++ 绝对路径 + 行号）
- 为什么只有 SceneServer 需要 N+1、其余服单主线程就够
- 共用基础设施线程（网络 I/O / 日志 / 崩溃转储）与业务主循环的边界
- Java 侧 `ProcessGlobalActorRuntime` + 各服 bootstrap 图入口 + Dagger 根组件的承载点，以及逐服 tick 节拍落点
- 有意差异、范围外项、死代码不移植依据

**本文不覆盖**：

- 战斗内 N+1 的结构性隔离、`Buffer`、`m_pActive->Send()`、删战斗两阶段、同步原语清点 → `details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md` 与主文档 `01-C++消息与线程模型.md` §1~§6
- 心跳内部各 `Check*` 业务语义 → `details/08.1.1-心跳架构对齐-C++OnHeartBeat到Java-onHeartBeat迁移记录.md`、`details/02.2.1-Battle主循环-生命周期与重连恢复.md`
- 编译期 DI 图的逐批落地细节（`*ProcessSingletonSeed` / `*SingletonModule` / `*HandlerModule` / 注解清除）、`@Lazy` 循环依赖修复、启动冒烟 → change 自身的 `design.md` / `tasks.md`（本文只记 C++ 语义与 Java 承载点，不记 Java 工程化过程）

---

## 2. 结论摘要

1. **六服绝不同构**：只有 `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/` 是 **N+1**（1 条 `CSSWorkThreadMgr::Update()` 主线程 + N 个 `BattleLogicThreadActor`，N = CPU 核数）；`CentralServer/CSBattleMgr`、`GateServer/GSKernel`、`LoginServer/LoginServer`、`BalanceServer/BalanceServer`、`Robot/RobotConsole` 五服都是**单主线程主循环**，业务状态天然串行、零锁。
2. **主循环形态统一**：五服的 `main()` 或 `MainLoop()` 都是 `while(true){ kbhit 命令; <网络/业务> Update(); [定时器 Run();] Sleep(1); }`。差别只在「Update 里做什么」和「有没有 timer」，不在线程数。
3. **心跳语义逐服不同，SHALL NOT 套统一全局常量**：gate 是**全局 100ms** `OnHeartBeat`（`tHeartPack = 100`）；central 是**每 tick** `OnHeartBeatImmediately()` + `m_BattleTimer.Run()`；balance / login / robot **无独立 timer**（全靠主循环 `Update()`）；scene 是**每战斗 100ms** `OnBattleHeartBeat`（actor 自带定时器）。这四种「100ms / 每 tick / 无 / 每战斗」互不等价。
4. **共用基础设施线程不进业务主循环**：`UCore`/`ELogging`/`Share/DbgLib` 下的 `pthread_create` / `_beginthreadex` 只是网络 I/O 拆帧、日志 actor、崩溃转储 handler；网络线程只投递 `Buffer`，业务状态全落在主线程 / actor 线程。对应 Java 的 Netty boss/worker + 每连接虚拟线程只拆帧。
5. **Java 侧收敛目标**：C++ 原型「单主线程 + 共用网络线程」，而 Java 各服散落独立 executor / scheduler（`VirtualExecutors` 命中 common 6 / central 6 / scene 3 / robot 3 / all-in-one 3 / login 2 / balance 1）。收敛 SHALL NOT 只是「加一条全局线程」，还 SHALL 把逐服定时器语义归位。
6. **一处有意差异**：C++ 是「N 个 actor 承载多场战斗」，Java 是「每场战斗一个 `BattleActorRuntime` 虚拟线程」（虚拟线程成本极低带来的合理偏离），语义上**不等于** C++ 的 N+1；`design.md` D7.3 判定 4 明确 SHALL NOT 记为「已完整对齐」。
7. **范围外**：C++ `LogServer` 独立进程与 `ELogging` 日志 actor、`GateServer/GSConsole` 独立进程，Java 9 个模块无对应项，仅登记、不迁移。
8. **对齐状态**：入口线程模型异构与网络线程边界已对齐；心跳逐服配节拍、编译期 DI 图接管业务对象为**部分对齐**（多个 follow-up 顺延 / 另开 change，见 §8、§10）；有意差异与范围外进程项**未覆盖**。三态逐项登记见 `08-Java迁移代码对照表.md` §24。

---

## 3. 关键类与职责

| 服 | C++ 入口类 / 主循环函数 | 线程拓扑 | Java 承载点（本 change） |
| --- | --- | --- | --- |
| SceneServer | `CSSWorkThreadMgr::Start()` / `Update()`、`BattleLogicThreadActor` | N+1（主线程 + CPU 核数个 actor，每 actor 一条 `boost::thread`） | `SceneGlobalActorRuntime`（进程全局）+ 每场战斗 `BattleActorRuntime`（有意差异） |
| CentralServer | `CCSKernel::Start()` / `MainLoop()` | 单主线程 | `CentralGlobalActorRuntime` + `CentralProcessGraphEntry` |
| GateServer | `CGSKernel::Start()` → `MainLoop()` | 单主线程 | `GateGlobalActorRuntime` + `GateProcessGraphEntry` |
| LoginServer | `_tmain()` 内联 `while(true)` + `Run()` | 单主线程 + 1 条 SDK 异步 I/O 线程 | `LoginGlobalActorRuntime` + `LoginProcessGraphEntry` |
| BalanceServer | `_tmain()` 内联 `while(true)` + `Run()` | 单主线程（线程创建计数 0） | `BalanceGlobalActorRuntime` + `BalanceProcessGraphEntry` |
| Robot | `main()` 内联 `while(true)` + `CRobotMgr::Update()` | 单主线程 | `RobotGlobalActorRuntime` + `RobotProcessGraphEntry` |
| 共用（非业务） | `INetSessionMgr::Update()` / `CDebugFx` / 日志 actor | 网络 I/O / 崩溃转储 / 日志 | Netty boss/worker + 每连接虚拟线程（`ServerSession`） |

**Java common 三件套（8.2c-1）**：`ProcessGlobalActorRuntime`（`ProcessController`：单虚拟线程 + 命令队列 + `submit/start/shutdown`，`tickIntervalMillis` + `LongConsumer` 成对提供逐服可配 tick，未提供时退化为固定 50ms 轮询纯命令队列）、`ProcessGlobalInbox`（`ProcessDao` 有界队列）、`ProcessGlobalCommand`（`ProcessPojo` 函数式接口）。各服 `*GlobalActorRuntime` 均继承此基类。

---

## 4. 核心函数与调用链（六服主链）

> 下列所有 `C:/lastWar/Server_2015021/cpp_lastwar/...` 均为只读绝对路径，行号来自 design.md D7.1 复核 + 本轮 Read 抽查。

### 4.1 SceneServer（唯一 N+1）

```
C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/main.cpp:17-39
  main(): Init() :32 → Start() :33 → Update() :34（Update 内部死循环，不再返回）
    │
    ├─ Start()  C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:92-110
    │    N = GetSystemInfo().dwNumberOfProcessors / sysconf(_SC_NPROCESSORS_ONLN)（:94-100）
    │    for 0..N: new BattleLogicThreadActor(); actor->Start(); 登记 m_ThreadID2KernelMap（:101-108）
    │    每个 actor 一条 boost::thread
    │      C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/SSActive.cpp:185-198
    │    actor 构造时注册 100ms OnBattleHeartBeat
    │      C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:14-16
    │    battle→actor 由 GetMiniLoadActor()（PendingWorkNum 最小者）固定绑定
    │      C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp:19-32
    │
    └─ Update()  C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:281-295
         while(true){ INetSessionMgr::Update(); CheckDelBattleCallbackQueue();
                      ++m_RunCounts; m_BattleTimer.Run(); Sleep(1); }   （:283-294）
```

**死配置**：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:78` 把配置 `ThreadNum` 读入 `m_ThreadNum`，但 `Start()` 用的是核数（`:97`/`:99`），未使用该字段 ⇒ 属死配置，按 A6 不移植其「可配线程数」语义。

### 4.2 CentralServer（单主线程）

```
C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/main.cpp:14-36
  main(): Initialize() :29-31 → Start() :33 → MainLoop() :35
    ├─ Start()  C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.cpp:190-202
    │    只注册 BattleMgr / UserMgr 的消息 handler（:194-197），不起线程
    │    （ProfileReport 5000ms 定时器注册在 Initialize 尾部 CSKernel.cpp:185）
    └─ MainLoop()  C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:17-71
         while(true){ kbhit 命令; INetSessionMgr::Update() :61;
                      GetCSUserMgrInstance()->OnHeartBeatImmediately() :63;
                      ++m_RunCounts :65; m_BattleTimer.Run() :67; Sleep(1) :69; }   （:40-70）
```

`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/async.cpp` 是 vendored Redis 库，不是业务线程。`CCSMatchMgr::Update`（`c_matcherDelay = 100`，`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604`）、每用户 `CCSUser::CheckDbSaveTimer`（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserMgr.cpp:157`）、`CCSMatchMgr` 注册（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp:34`）全部挂在**主线程 timer**（`CSKernel_MainThread.cpp:40-70`），无任何独立线程。

### 4.3 GateServer（单主线程 + 全局 100ms 心跳）

```
C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/main.cpp:14-54
  main(): Initialize() :30 → Start() :39
    └─ Start()  C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel.cpp:123-140
         只建 listener/connector（:125-133）→ MainLoop() :137
         └─ MainLoop()  C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:12-47
              tHeartPack = 100（:16）
              while(true){ ProfileReport; tTickElaps = now - lastHB;
                           if (tTickElaps >= 100) OnHeartBeat(...)（:25-35）;
                           GSNetSessionMgr::Update() :39; Sleep(1) :43; }
              OnHeartBeat（:49 起）= CheckCSConnect / CheckSSConnect / ChechUserToken / ReportGsInfo
```

`C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_UIThread.cpp` 全为注释掉的旧代码、无 UI 线程；`C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSConsole/main.cpp:13` 是独立进程，非 GSKernel 内线程。

### 4.4 LoginServer（单主线程 + 1 条 SDK I/O 线程）

```
C:/lastWar/Server_2015021/cpp_lastwar/LoginServer/LoginServer/LoginServer.cpp:17-52
  _tmain(): Init() :21 → while(true)（:27-48）
              kbhit 命令 :29-44
              SdkConnector::GetInstance().Update() :45
              Run() :46（定义在 :90-93，转 INetSessionMgr::Update()）
              Sleep(1) :47
  SDK 异步 I/O 线程：C:/lastWar/Server_2015021/cpp_lastwar/LoginServer/LoginServer/SDKAsynHandler.cpp:589
              boost::thread thread1(run)（curl + asio），结果经回调队列回主线程
  无独立 timer；SDKAsynHandler.cpp:780 的 Active::CreateActive 是注释掉的死代码
```

### 4.5 BalanceServer（最简，单主线程）

```
C:/lastWar/Server_2015021/cpp_lastwar/BalanceServer/BalanceServer/BalanceServer.cpp:14-48
  _tmain(): Init() :18 → while(true)（:24-44）
              kbhit 命令 :26-41；Run() :42（定义在 :82-85，转 INetSessionMgr::Update()）；Sleep(1) :43
  无独立 timer；线程创建计数 0
```

### 4.6 Robot（单主线程 + 时间驱动 Update）

```
C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotConsole.cpp:33-72
  main(): gRobotMgr->Init() :55 → Start() :56 → while(true)（:60-67）
              pNetMgr->Update() :63
              gRobotMgr->Update(curTime, curTime - lastTime) :64
              Sleep(1) :66
  CRobotMgr::Start()  C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotMgr.cpp:103-114
              只 new CCClient、不起线程
  时间驱动：CRobotMgr::Update 遍历每个 robot 的 OnHeartBeat
              C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotMgr.cpp:191-199
  C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotMgr_NetThread.cpp 文件名误导，grep 无任何线程创建
```

### 4.7 共用基础设施线程（D7.2，所有服、非业务）

| 线程 | 绝对路径:行 | 性质 |
| --- | --- | --- |
| `pthread_create`（Linux 网络） | `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/linux/connectctrl.cpp:50`、`C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/linux/epollctrl.cpp:81` | 网络 I/O，对应 Java Netty boss/worker 只拆帧 |
| `_beginthreadex`（Windows 网络） | `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/win/connectctrl.cpp:86`、`C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/win/iocpctrl.cpp:55` | 同上 |
| 日志 actor | `C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/Logging.cpp:198` | 独立进程 / 日志设施，Java 无对应项 |
| 崩溃转储 handler | `C:/lastWar/Server_2015021/cpp_lastwar/Share/DbgLib/DebugFx.cpp:81` | 异常路径，非业务 |

网络线程只投递 `Buffer`，业务状态全部落在主线程 / actor 线程，与 Java 两级线程模型（进程全局 + 每连接 / 每战斗）一致。

---

## 5. 算法语义 / 技术细节

1. **单主循环的串行语义**：五服主循环都是「一次 `Update()` 处理完当前所有网络事件 → 一次 timer/心跳判定 → `Sleep(1)` 让出」。业务状态（user 表、match 队列、robot 列表、gate 连接表）只被这一条线程读写，因此 C++ 侧不需要锁、`ConcurrentHashMap`、`volatile`。这与 Java 侧「进程级状态有唯一 owner 线程」的目标同构。
2. **SceneServer 的分片算法**：`Start()` 按核数建 actor（`SSWorkThreadMgr.cpp:92-110`）；建战时 `GetMiniLoadActor()` 取 `PendingWorkNum` 最小的 actor（`BattleLogicThreadActor.cpp:19-32`）并把 `battleId→actor` 固定写入 `m_BattleID2ActorIDMap`，此后该 battle 的所有消息只投给这一个 actor。这是「按战斗分片提高并行度」，不是「每战斗一线程」。
3. **gate 心跳是全局节拍、不是 per-connection**：`MainLoop()` 用 `tTickElaps >= tHeartPack(100)` 的时间累加判定（`GSKernel_MainThread.cpp:22-35`），一个循环内只触发一次全局 `OnHeartBeat`，不是每个连接各自计时。Java `GateGlobalActorRuntime` 配 100ms tick 对齐的是这颗**全局**节拍，SHALL NOT 与 scene 的每战斗 100ms 或 robot 的 50ms 混淆。
4. **robot 心跳是时间驱动 `Update(curTime, delta)`**：没有 timer 对象，靠主循环把「当前时间 + 帧间隔」传进 `CRobotMgr::Update`，再遍历每个 robot 的 `OnHeartBeat`（`RobotMgr.cpp:191-199`）。Java `RobotGlobalActorRuntime` 的 50ms tick 是这颗驱动时钟的近似，长期 `Thread.sleep` 循环 SHALL NOT 直接塞进单线程命令队列。
5. **central 定时器全在主线程**：`CCSMatchMgr::Update` / `CCSUser::CheckDbSaveTimer` / `ProfileReport` 都注册在 `m_BattleTimer`（`CSKernel_MainThread.cpp:67` 每 tick `Run()`），不是独立调度线程。Java `CentralGlobalActorRuntime` 的 50ms 只是**基线驱动时钟**，各业务定时任务触发间隔由 8.2c-6b 按「保持现有 1000 / 2000 / 60000ms 语义」单独判断，SHALL NOT 据此把 `matchMgr.update()` 从 1000ms 改成 100ms（裁定①，见 §10）。
6. **双向 command 边界**（对应 C++ `m_pActive->Send()` 与 `NotifyDelBattle` 回调队列）：连接线程 →（投递）→ 全局线程 →（建战/加人/超时/结束 command）→ 战斗 owner 线程；战斗 owner 线程 →（销毁回调 battleId）→ 全局线程 → 清理注册表。全局线程内部的命令队列是唯一保留的并发结构，其余注册表退化为普通 `HashMap`/`HashSet`。
7. **复核口径**（D7.4）：`cpp_lastwar` 只读；线程创建关键字 `boost::thread` / `CreateThread` / `_beginthread` / `pthread_create` / `Active::CreateActive` / `std::thread`，必须用 `grep -E`（BRE 交替 `\|` 在本环境会静默零命中），并排除 `CommonCPlus/` 与 `ThirdFunc/`。C++ 源文件为 GBK + CRLF，Read 工具可直接解码中文注释。

---

## 6. 为什么这样设计

1. **单主线程是为了让业务状态天然串行**：gate / central / balance / login / robot 的职责（连接表、匹配队列、负载表、SDK 回调、robot 列表）都是「收包 → 查表 → 改表 → 回包」的轻逻辑，一条线程顺序处理即可，无需并发容器，也不必处理内存可见性。引入多线程反而要加锁。
2. **只有 SceneServer 需要 N+1**：战斗逻辑（寻路、伤害、AOI、技能）计算重且可并行，`Start()` 按 CPU 核数分片、每场战斗固定归属一个 actor，把「并行度 = 核数」写死进拓扑；这是负载驱动的取舍，不是六服通例。
3. **网络层与逻辑层用字节流解耦**：所有服共用 `INetSessionMgr::Update()` 的网络 I/O 线程，只投递 `Buffer`，业务对象引用从不在线程间传递。Java 用 Netty boss/worker + 每连接虚拟线程承担同样的「只拆帧」职责，业务状态只归全局 / owner 线程。
4. **心跳按服配节拍而非统一常量**：各服心跳干的事完全不同（gate 检查连接/token/上报、central 推进匹配与落库、scene 推进战斗阶段、robot 驱动每个机器人的状态机、balance/login 无），节拍自然不可能统一。`design.md` D7.3 判定 2 明确「SHALL NOT 套用统一全局常量」。
5. **Java 用虚拟线程、保留 Spring Boot 启动壳**：虚拟线程成本极低，可以把 C++ 的「N 个 actor 复用」换成「每场战斗一条」，规避同 actor 内长尾战斗阻塞（C++ 的已知局限）；Spring Boot 壳保留用于复用配置加载（`application*.yml`/profile）、Spring Cloud Alibaba Nacos 服务发现封装、数据源等框架能力，只把**业务对象**移出 Spring 容器、改由编译期 Dagger 图持有。
6. **收敛 SHALL NOT 只是加一条线程**：Java 各服散落的独立 executor / scheduler 是 C++ 原型里根本不存在的自造结构；只加全局线程而不把逐服定时器语义归位，等于把并发结构换个地方继续留着（D7.3 判定 3）。

---

## 7. 优点 / 局限 / 坑点

- **优点**：C++ 五服逻辑层完全按单线程编写，读代码不必推断内存可见性；无锁竞争、无死锁面。六服对照结论让 Java 侧「每服一条全局线程」有明确的 C++ 依据，而不是拍脑袋统一建模。
- **局限**：C++ 单主线程做阻塞 I/O 会停摆整服主循环（Java 侧 `AsyncPersistenceManager` 的 JDBC、`login-bsaddr` 的 60s Nacos 等待、`SDKConnector` 的 curl+asio 都因此被裁定「保留为独立 I/O，SHALL NOT 收进单线程命令队列」）；SceneServer 的 N 写死为核数，无法按负载伸缩。
- **坑点 1 —— 绝不能假定六服同构**：这是本 change 最核心的复核结论（D7、D7.3 判定 1 反复强调）。若照 SceneServer 给其余 5 服也建 actor 池 / per-battle actor，属结构性错误。
- **坑点 2 —— 四种「100ms / 每 tick / 无 / 50ms」互不通用**：gate 全局 100ms ≠ scene 每战斗 100ms ≠ robot 50ms ≠ central 50ms 基线 ≠ balance/login 无 tick。比较时必须区分「全局主循环心跳」与「战斗阶段推进」与「驱动时钟」。
- **坑点 3 —— 文件名误导、别照抄死代码（A6）**：`RobotMgr_NetThread.cpp` 零线程创建、`GSKernel_UIThread.cpp` 全注释、`SDKAsynHandler.cpp:780` 的 `Active::CreateActive` 是注释死代码、`SSWorkThreadMgr.cpp:78` 的 `ThreadNum` 是死配置、`async.cpp` 是 vendored Redis 库。均不得作为「该服有额外线程 / 可配线程数」的依据。
- **坑点 4 —— 有意差异不能记成已对齐**：D7.3 判定 4 与批次 8.2c-7 均明确「C++ N actor 承载多场战斗」与「Java 每场战斗一个 `BattleActorRuntime`」不等价，SHALL NOT 记为「已完整对齐」；本批只对齐「进程全局执行体」骨架，SHALL NOT 改动 `BattleActorRuntime` 的 50ms tick / 100ms 心跳。
- **坑点 5 —— 检索口径**：线程创建统计必须用 `grep -E`，BRE 交替会静默返回空，极易得出「该服零线程」的假阴性/假阳性结论（见 §5.7）。
- **坑点 6（行号漂移，见 §11）**：既有 details/01 与本轮 design.md 对同一批 `SSWorkThreadMgr.cpp` 函数给出的行号不同，引用时须以本文 §4 / §9 的实测绝对路径为准。

---

## 8. Java 迁移提示

1. **逐服配节拍**：common `ProcessGlobalActorRuntime` 用 `tickIntervalMillis` + `LongConsumer` 成对提供 tick；落点为 balance 无 tick（D7.1 无独立 timer）、login 无 tick、robot 50ms tick、gate 100ms tick（对齐 `tHeartPack=100`）、central 50ms 基线 tick + 定时注册表（8.2c-6b：processMatching 2000ms / updateMatchMgr 1000ms / cleanupExpiredBattles 60000ms）、scene 无全局 tick（每战斗 100ms 心跳保留在 `BattleActorRuntime`）。
2. **SHALL NOT 复制 actor 池**：其余 5 服各一条全局虚拟线程 + 每 TCP 连接一条虚拟线程即可；SHALL NOT 引入 per-battle actor / actor 池。
3. **编译期 DI 图**：各服 `bootstrap/*ProcessGraphEntry`（`@PostConstruct` 建图、`@PreDestroy` 停 actor）+ Dagger 2.51.1 `*RootComponent` + `*SingletonModule` + `*ProcessSingletonSeed`（具名字段显式集合，不向图传 `ApplicationContext`）；Spring Boot 保留为启动壳但不持有业务 bean，`SpringBridgeModule` 删除。
4. **网络线程只投递**：全局/连接线程 SHALL NOT 持有战斗状态引用，只经 command / `Buffer` 投递；双向 command 的销毁回调为 fire-and-forget。
5. **有意差异显式记录**：scene 保持「每场战斗一个 `BattleActorRuntime`」，在文档与对照表里标为有意差异而非已对齐。
6. **范围外仅登记**：`LogServer` / `ELogging` 日志 actor / `GSConsole` 独立进程 Java 无对应项，标「未覆盖」。
7. **对齐程度（三态）**：逐项见 `08-Java迁移代码对照表.md` §24.1 —— 入口异构、网络线程边界、`ProcessGlobalActorRuntime` 逐服可配为 ✅ 已对齐；心跳逐服语义、编译期 DI 图接管为 ⚠️ 部分对齐（follow-up 顺延）；有意差异与范围外进程项为 ❌ 未覆盖。

---

## 9. 源码定位

C++（只读，全部绝对路径；行号来自 design.md D7.1~D7.4 复核并经本轮 Read 抽查）：

| 文件（绝对路径） | 行 | 内容 |
| --- | --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/main.cpp` | 17-39 | `main()`：Init / Start / Update |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp` | 78 / 92-110 / 281-295 | `ThreadNum` 死配置 / `Start()` 按核数建 N actor / `Update()` 主线程 `while(true)` |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/BattleLogicThreadActor.cpp` | 14-16 / 19-32 / 155 / 165 | 注册 100ms `OnBattleHeartBeat` / `GetMiniLoadActor()` 固定绑定 / `m_pActive->Send()` |
| `C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/SSActive.cpp` | 181 / 185-198 | `m_ThreadTimer.Run()` 驱动 actor 心跳 / 每 actor 一条 `boost::thread` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/main.cpp` | 14-36 | `main()`：Initialize / Start / `MainLoop()` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.cpp` | 185 / 190-202 | `ProfileReport` 5000ms timer / `Start()` 只注册 handler、不起线程 |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSKernel_MainThread.cpp` | 17-71 / 40-70 | `CCSKernel::MainLoop()` / `while(true)` 循环体（Update + OnHeartBeatImmediately + m_BattleTimer.Run + Sleep(1)） |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattleMgr.cpp` | 34 | `CCSMatchMgr::Update` 注册主线程 timer |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserMgr.cpp` | 157 | `CCSUser::CheckDbSaveTimer` 注册主线程 timer |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h` | 604 | `c_matcherDelay = 100` |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/async.cpp` | — | vendored Redis 库，非业务线程 |
| `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/main.cpp` | 14-54 | `main()`：Initialize / Start / Stop |
| `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel.cpp` | 123-140 | `Start()` 建 listener/connector → `MainLoop()` |
| `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp` | 12-47 / 49 | `MainLoop()`（`tHeartPack=100` 全局 100ms）/ `OnHeartBeat` 定义 |
| `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSKernel/GSKernel_UIThread.cpp` | — | 全注释死代码，无 UI 线程 |
| `C:/lastWar/Server_2015021/cpp_lastwar/GateServer/GSConsole/main.cpp` | 13 | 独立进程，非 GSKernel 内线程 |
| `C:/lastWar/Server_2015021/cpp_lastwar/LoginServer/LoginServer/LoginServer.cpp` | 17-52 / 90-93 | `_tmain()` 单主线程 `while(true)` / `Run()` |
| `C:/lastWar/Server_2015021/cpp_lastwar/LoginServer/LoginServer/SDKAsynHandler.cpp` | 589 / 780 | SDK 异步 I/O `boost::thread` / 注释掉的 `Active::CreateActive` 死代码 |
| `C:/lastWar/Server_2015021/cpp_lastwar/BalanceServer/BalanceServer/BalanceServer.cpp` | 14-48 / 82-85 | `_tmain()` 单主线程 `while(true)` / `Run()` |
| `C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotConsole.cpp` | 33-72 / 60-67 | `main()` / `while(true){ Update(); Update(curTime,delta); Sleep(1); }` |
| `C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotMgr.cpp` | 103-114 / 191-199 | `CRobotMgr::Start()` 只 new CCClient / `Update()` 遍历 `OnHeartBeat` |
| `C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotMgr_NetThread.cpp` | — | 文件名误导，零线程创建 |
| `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/linux/connectctrl.cpp` | 50 | `pthread_create`（网络 I/O） |
| `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/linux/epollctrl.cpp` | 81 | `pthread_create`（网络 I/O） |
| `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/win/connectctrl.cpp` | 86 | `_beginthreadex`（网络 I/O） |
| `C:/lastWar/Server_2015021/cpp_lastwar/UCore/src/net/win/iocpctrl.cpp` | 55 | `_beginthreadex`（网络 I/O） |
| `C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/Logging.cpp` | 198 | 日志 actor |
| `C:/lastWar/Server_2015021/cpp_lastwar/Share/DbgLib/DebugFx.cpp` | 81 | 崩溃转储 handler（异常路径） |

结论来源（活动 change，只读）：`openspec/changes/scene-global-actor-and-di-migration/design.md` —— 「C++ 线程模型对照」表（约 :28-36）、D7（:504-510）、D7.1（:517-526）、D7.2（:528-534）、D7.3（:536-552）、D7.4（:554-558），以及各 8.2c 批次逐服裁定（:208-:426）、8.2c-6 前置实测（:300-326）。

---

## 10. 【待确认】（规则 5：未对抗验证 / 顺延 / 偏差另开 change 的 C++ 行为，不写成确定结论）

以下为 change `design.md` 明确标注「未对抗验证」「顺延后续子批」「偏差另开 change」的项目，**均不得写成已对齐的确定结论**：

1. **central 匹配节拍 10 倍偏差（裁定①，另开 change 对抗验证）**：C++ `c_matcherDelay = 100`（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604`）与 Java `processMatching` 1000/2000ms 存在节拍差；`design.md` 8.2c-6 裁定「10 倍偏差属 C++ 语义修正、牵动 `match-ai-fill-wait` 时序，另开 change 对抗验证，SHALL NOT 在本 change 内对齐」。偏差是否属需修正的 C++ 语义、正确节拍取值，均【待确认】；本 change 只把调度来源换成全局 actor tick、保持 1000/2000/60000ms 触发间隔语义不变。
2. **`AsyncPersistenceManager` 与 C++ `CheckDbSaveTimer` 等价性（裁定②，需对抗验证）**：Java 10 条 `while(running)` 消费循环 + JDBC 阻塞 I/O 保留为独立 I/O 消费者、代码零改动、收敛范围外；「与 C++ 每用户 `CCSUser::CheckDbSaveTimer`（`CSUserMgr.cpp:157`）是否等价需对抗验证」，【待确认】。
3. **central 其余主线程 timer 的 Java 覆盖度**：`ProfileReport`（5000ms，`CSKernel.cpp:185`）等主线程定时器是否已被 8.2c-6b 的三个定时任务（1000/2000/60000ms）完整覆盖，`design.md` 未给全量对照，【待确认】。
4. **gate 四项 `OnHeartBeat` 语义收敛（顺延）**：`CheckCSConnect` / `CheckSSConnect` / `ChechUserToken` / `ReportGsInfo` 的语义收敛登记为 Workflow follow-up 顺延后续子批；8.2c-5 本轮只建带 100ms tick 的骨架、tick 探针仅计数、SHALL NOT 接管任何基础设施线程，【待确认 / 顺延】。
5. **robot 三类执行器收敛（顺延）**：`robot-client-scheduler` 的 30/60/30s 定时、异步重连、每机器人 `asyncExecutor` 的 5s `Thread.sleep` 心跳循环，按 D7.3 判定 3 SHALL 收敛为全局 actor tick 驱动（去掉 sleep 循环、定时任务改按时间判断触发），但收敛改写登记为 Workflow follow-up 顺延后续子批；8.2c-4 本轮只建带 50ms tick 骨架，【待确认 / 顺延】。
6. **login `SDKConnector` 死代码（另开 change）**：`SDKConnector` 全库零生产调用点（仅自身文件内引用），本轮不删不接，登记 Workflow follow-up、需另开 change 处理，【待确认 / 另开 change】。
7. **`BattleManager.asyncGuardTask` / `ASYNC_GUARD_INTERVAL_MILLIS` 死字段（另开 change）**：裁定③登记 follow-up、本轮不删、另开 change 清理，【待确认 / 另开 change】。
8. **SceneServer `ThreadNum` 死配置**：`design.md` D7.1 判定「读入 `m_ThreadNum` 但 `Start()` 未使用，属死配置」；本轮只核实 `SSWorkThreadMgr.cpp:78` 读入与 `Start()` 用核数两处，未对该字段全库逐点复跑读取点，【待确认】（沿用 design.md 结论）。
9. **死代码判定沿用复核结论**：`GSKernel_UIThread.cpp` 全注释、`SDKAsynHandler.cpp:780` 的 `Active::CreateActive`、`RobotMgr_NetThread.cpp` 零线程创建，均按 design.md D7.1 复核结论登记为「不移植」依据；本轮未逐文件独立全量复跑线程创建关键字（仅按 D7.4 口径抽查），【待确认】。
10. **change 自身未收口状态**：`design.md`「归档前状态收口补充」明确批次 8 / 8.2d / 8.2d-2 / 8.2d-2-2 / 8.2d-3 父项保持未勾选（common 死代码与 `TcpSession*` 契约另开 change）、9.2 部分验收口径（仪表盘/日志）未验证、归档（`openspec archive` + 同步主 spec）未执行；故「六服线程模型 + 全局 actor + 编译期 DI 图」整体对齐状态为**部分对齐**，【待确认 / 待归档】，SHALL NOT 写成「已完整对齐」。

---

## 11. 越界发现（本轮仅报告，未动手改）

- **行号口径漂移**：既有 `details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md` §2/§4.1/§10.1 记 `CSSWorkThreadMgr::Start()` 为 `SSWorkThreadMgr.cpp:88`、`Update()` 为 `:241`、`GetMiniLoadActor()` 为 `BattleLogicThreadActor.cpp:16`；而本轮实测（及 change `design.md` D7.1）为 `Start():92-110`、`Update():281-295`、`GetMiniLoadActor():19-32`。同一批函数出现两套行号，可能是 `cpp_lastwar` 原件在两次考古之间被插入过内容，或两批 grep 口径不同 —— 原因未对抗验证。按「只增不改」不动既有文档，本文 §4/§9 一律以本轮实测绝对路径为准；建议另开 change 核对后行内标注（不覆盖原文）。【待确认】
- **C++ 侧注释内含迁移叙事**：`C:/lastWar/Server_2015021/cpp_lastwar/Robot/RobotConsole/RobotConsole.cpp:26-29` 的 `#else` 分支注释直接提到「改用与 6 个服务器一致的 DbgLib Linux core dump 机制（见 design D7）」，`main.cpp` 系列也普遍有 `LASTWAR_NO_DBG_HANDLER`（ASan/gdb）注释。这些注释显然晚于原版 C++，说明 `cpp_lastwar` 原件在移植过程中被补过跨平台/调试注释 —— 与上一条行号漂移可能同源。仅登记，不据此改动任何 C++ 文件或既有文档。
- 其余模块（消息路由、战斗结束、AOI、技能等）不在本轮主题范围，未做检查。

---

## 12. 与其它文档的边界

- 战斗内 N+1 / 零同步原语 / 战斗状态归属：`details/01.3.1-消息与线程模型-战斗状态线程归属与C++零同步原语设计.md`（互补，本文不覆盖）
- 基础形态（actor / `Buffer` / 100ms 心跳 / 三张路由表）：`SceneServerAnalysis/01-C++消息与线程模型.md` §1~§6
- 心跳业务语义：`details/08.1.1-心跳架构对齐-C++OnHeartBeat到Java-onHeartBeat迁移记录.md`
- 主文档追加小节：`01-C++消息与线程模型.md` §7（2026-11-16 追加）
- 索引登记：`details/00-索引与写作约定.md`「01 - 消息与线程模型」章节
- 对照表条目：`08-Java迁移代码对照表.md` §24
