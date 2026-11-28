---
status: current
owner: lastwar-docs
token: all
updated: 2026-11-28
---

# 02-线程模型-进程级与 TCP 会话级线程归属及命令通道

> 沉淀日期：2026-11-28
> 关联 change：`openspec/changes/enforce-thread-ownership-no-lock/`（三作用域线程归属与零额外加锁，已实施、保持 ACTIVE 待归档）
> 本页按 server token `common`（规则第 0 节映射：`share` / `ucore` / `proto` + `all` 兜底）落到
> `docs/cppToJava/servers/common/details/`；front matter `token: all` 与本目录 `00-索引.md`、
> `details/01-跨服路由-guid与SUserNetInfo解耦.md` 保持一致。
> 本文是**成文规则推广记录，不是新一轮 C++ 考古**：C++ 语义只引用既有审计结论、SHALL NOT 展开逐服行号复核。
> 与 `docs/cppToJava/battle/SceneServerAnalysis/details/01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md`
> **互补、不覆盖**：那篇是全库门禁 + 战斗内 + `MatchmakingService` 落地样本的主记录，本页只写
> 「进程级 / TCP 会话级」两作用域以及 `common` 承载的**框架 command 通道本身**。

---

## 背景与范围

**要回答的问题**：C++ 老服在**战斗之外**的进程级与会话级也是「层内单线程、零额外加锁」吗？
Java `common` 里的 `ConcurrentLinkedQueue` / `VirtualExecutors` / 每连接 inbox 为什么不算违规？
「进程级服务」是不是就可以被多条线程写？

change `enforce-thread-ownership-no-lock` 把「层内单线程、零额外加锁；跨线程只经并发队列投递命令消息」
从战斗内推广到三作用域，并把门禁扩到全库 8 模块。本页只沉淀其中落在 `common` 视角的两条结论：
① 进程级 / TCP 会话级的 owner 线程语义与 C++ 原型；② 框架 command 通道是**合法跨线程边界本身**，
与业务运行态容器必须分开判定。

**不覆盖**：战斗内 N+1 / 零同步原语 / 门禁全库化主记录 → `SceneServerAnalysis/details/01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md`；
六服入口主循环逐服对照 → `SceneServerAnalysis/details/01-消息与线程模型-六服入口线程模型对照与全局actor收敛.md`；
协议线格式与 MsgID 全景 → 本目录 `00-索引.md`「已知事实」。

---

## 结论摘要

1. **C++ 战斗之外同样层内零锁**：五服（central / gate / login / balance / robot）都是
   「单主线程 `while(true){ ...Update(); ...Sleep(1); }`」，业务状态（连接表、匹配队列、负载表、
   SDK 回调、robot 列表）只被这一条线程读写；每 TCP 连接由会话线程串行处理；真正的跨线程面只有
   `Active` 的 `concurrent_queue`（基础设施层）。结论来自既有审计，本轮未展开新考古。
2. **三作用域中本页负责两作用域**：进程级（全局 actor，`Process*`）与 TCP 会话级
   （每连接一条虚拟线程，`TcpSession*`）；战斗内（`InBattle*`）由 `ss` 侧 details 承载。
3. **空标记接口不表达线程归属**：`ProcessService` / `TcpSessionService` / `InBattleService`
   只表达 DI 作用域与层次依赖；`implements ProcessService` SHALL NOT 被当作「可以跨线程写」的依据。
4. **合法跨线程边界 = 框架 command 通道**：`common/thread/*`（`VirtualExecutors` 家族）、
   `ServerSession` / `ClientSession` / `BattleInbox` 的 `ConcurrentLinkedQueue`、
   `ActorCommandSink` / `globalActor.submit`、actor 生命周期标志。这些 SHALL **逐文件登记基线**，
   SHALL NOT 与业务运行态容器混为一谈，也 SHALL NOT 被一刀切改成普通集合。
5. **禁止的是业务运行态兜底**：进程级 / 会话级业务状态用加锁 / `volatile` / 并发容器 / 原子类替代
   command 收口，是把「越界写入」压成症状，不是修正归属（既有审计 §10.4 口径）。
6. **门禁把两作用域纳入全库扫描**：按模块 + 包路径判 scope（`battle` / `tcpsession` / `process`），
   SHALL NOT 用裸 `/battle/` 子串推断；基线 `rel_key|scope|allowed_apis|reason`，
   命中未登记 API / 不在基线 / scope 不符报 `VIOLATION`，基线已无违规 API 报 `STALE`。
7. **本轮不写成「全库已零锁」**：`common` 27 文件 / 116 处命中里大部分是框架层例外论证与存量业务态，
   本轮只登记基线、不改业务代码；【待确认】见文末。

---

## 关键类与职责

### 三作用域与本页落点

| 作用域 | 唯一 owner 线程 | 契约族 | 典型对象 | 本页 |
| --- | --- | --- | --- | --- |
| 进程级 | 全局 actor（`ProcessGlobalActorRuntime` / 各服 `*GlobalActorRuntime`） | `Process*` | `MatchmakingService`、`MatchMgr`、各服 `*Manager`、配置表、进程级注册表 | ✅ 本页 |
| TCP 会话级 | 每连接一条虚拟线程（`ServerSession` / `ClientSession`） | `TcpSession*` | 会话状态、每连接 inbox、会话级协议适配 | ✅ 本页 |
| 战斗内 | 每 battle 一个 `BattleActorRuntime` 虚拟线程（20Hz tick） | `InBattle*` | `BattleSession`、各 `*TickSystem`、world 运行态 | ❌ 由 `ss` details 承载 |

### `common` 承载的框架 command 通道（合法跨线程边界）

| 类 / 文件 | 层次 | 职责 | 为什么合法 |
| --- | --- | --- | --- |
| `common/thread/*`（`VirtualExecutors` 家族） | 框架自身线程模型 | 虚拟线程统一创建、命名 | `虚拟线程使用规则.md` 明确列为例外；业务代码 SHALL NOT 直接 `startVirtualThread` / `ofVirtual` |
| `common/handler/ServerSession` / `ClientSession` | 每连接 inbox | 每连接 `ConcurrentLinkedQueue`，收包侧只投递 | 跨线程边界本身；对象引用不跨线程传递 |
| `battle/manager/BattleInbox` | 每战斗 inbox | `ConcurrentLinkedQueue`，命令入队给 owner 线程 | 同上 |
| `ActorCommandSink` / `globalActor.submit` | 命令通道 | 把具名 `Runnable` 命令投递到全局 actor | 只传不可变命令 / 快照，不共享可变对象 |
| `ProcessGlobalActorRuntime` | 进程级执行体 | 单虚拟线程 + 命令队列 + `submit/start/shutdown`，逐服可配 tick | 由编译期 DI 图持有，SHALL NOT 引入 `getInstance()` / 容器反查 |
| `ProcessGlobalInbox` / `ProcessGlobalCommand` | 进程级队列 / 命令 | 有界队列 + 函数式命令接口 | 框架层，按文件登记基线 |

### 业务运行态（禁止并发保护兜底）

`MatchmakingService`（进程级匹配表）、`MatchMgr`、各服 `*Manager`、配置表、会话级业务状态、
`UserStatusService` / `RankingService` 等：SHALL 由唯一 owner 线程串行读写，SHALL 用普通
`Map` / `List` / `long` 字段。

---

## 核心函数与调用链（主链）

### C++ 原型（既有审计结论，只引用不展开）

```
CentralServer 主线程：C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSKernel/CSKernel_MainThread.cpp
  while(true){ INetSessionMgr::Update(); OnHeartBeatImmediately(); m_BattleTimer.Run(); Sleep(1); }
   → CCSMatchMgr::Update / CCSUser::CheckDbSaveTimer 全挂主线程 timer，无独立线程、无锁

网络会话线程（共用基础设施）：INetSessionMgr::Update() 只投递 Buffer
   → 业务对象引用从不在线程间传递

跨线程唯一通道：C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/SSActive.cpp
   Active 的 concurrent_queue + m_pActive->Send()（字节 / 命令）
```

### Java 收口链（进程级样本，2026-11-28 复核）

```
【GS→CS 连接虚拟线程 · TCP 会话级】
ReportGCMsgHandler（@MessageHandler(peer=MessagePeer.GS)）反序列化 8280/8284/8285/8287
  → commandSink.accept(new CreateMatchTeamCommand / StartMatchCommand /
                       StopMatchCommand / RequestMatchTeamListCommand (...))
        ⇩ 线程边界：命令对象不可变，会话线程到此为止
【全局 actor · 进程级 owner 线程】
  → 4 个具名 Runnable 命令的 run() 单行委托 matchmakingService.handle*(...)
  → 匹配表 matchPlayers（HashMap）与日志节流字段只在 owner 线程读写
```

`ProcessService` 是空标记接口：`MatchmakingService implements ProcessService` 只说明它是进程级
DI 作用域，**不说明**它可以被「消息线程 + 全局 actor」两条线程同时写。收口前正是把它误读成
「进程级单例可多线程写」，才用 `ConcurrentHashMap` + `volatile` 兜底（越界链与降级细节见
`ss` 侧 details §4 / §5）。

---

## 算法语义 / 技术细节

### scope 判定（模块 + 包路径，SHALL NOT 裸 `/battle/` 子串）

- `scene-server/.../sceneserver/battle|system|sight|combat|heartbeat|processor` → `battle`
- `/tcpsession/` / `ServerSession.java` / `ClientSession.java` → `tcpsession`
- 其余（含 `common` 绝大多数、`central-server` / `gate-server` 等业务态）→ `process`

### 基线格式与判据

`scripts/ci/thread_ownership_allowlist.txt` 每行
`<模块>/<相对 src/main/java 的路径>|<scope>|<allowed_apis 逗号分隔>|<reason>`。
`allowed_apis` 是「该文件允许出现的 API 集合」：命中未登记 API 也报违规；条目已无违规 API 报
`STALE` 强制销项。三类 `VIOLATION`：`MISSING`（不在基线）/ `UNDECLARED_API`（未登记 API）/
`SCOPE_MISMATCH`（声明与实测不符）。`--self-test` 7 CASE 含「命令队列合法」一例，
专门验证框架 command 通道不被误判。

### 框架例外 vs 业务态的判定口径

1. 是不是**跨线程边界本身**（队列、inbox、actor 生命周期标志、虚拟线程工厂）？是 → 逐文件登记基线，合法。
2. 是不是**业务运行态**（匹配表、注册表、配置表、会话业务状态）？是 → SHALL 普通集合 + 唯一 owner 线程，
   出现锁 / `volatile` / 并发容器 / 原子类即越界写入症状，走 command 收口，SHALL NOT 扩基线放行。
3. 基线分四类：① 框架 command 通道 / 生命周期；② 进程级注册表 / 全局单例；③ 唯一 ID 序列；
   ④ 进程级配置表 / static 全局。后三类属存量待逐批销项，SHALL NOT 写成「已零锁」。

### 全库盲区分布（2026-11-28 实测，供后续逐批销项）

`common` 27 文件 / 116 处、`central-server` 16 / 93、`robot-client` 10 / 61、`gate-server` 3 / 6、
`login-server` 4 / 11、`balance-server` 3 / 8、`all-in-one` 2 / 5，合计 **65 文件 / 300 处**盲区；
`scene-server` 22 文件本就在旧门禁白名单内。基线迁移 22 项 + 登记 65 项，本轮 `MatchmakingService`
收口销项 1 条 → **86 条**（实测 `thread_ownership_allowlist.txt` 非注释非空行 86）。

---

## 为什么这样设计

1. **单主线程让业务状态天然串行**：C++ 五服「收包 → 查表 → 改表 → 回包」轻逻辑一条线程即可，
   引入多线程反而要加锁；Java 的全局 actor / 每连接虚拟线程在独占语义上等价。
2. **网络层与逻辑层用字节 / 命令解耦**：C++ 网络线程只投递 `Buffer`，业务对象引用从不在线程间传递；
   Java 用 Netty boss/worker + 每连接虚拟线程承担同样「只拆帧」职责，业务状态只归 owner 线程。
3. **契约不表达线程**：四层契约是空标记接口，只管 DI 作用域与层次依赖；把「进程级单例」误当成
   「可以多线程写」是 `MatchmakingService` 用并发 Map 兜底的根因。
4. **命令队列例外不是「全库禁并发 API」**：框架基础设施的队列 / 生命周期标志是跨线程边界本身，
   按 `虚拟线程使用规则.md` 与既有审计 §10.3 例外逐文件登记；SHALL NOT 把框架层一刀切改成普通集合。
5. **只管战斗内会留盲区**：旧门禁只扫 `scene-server`，`common` / `central-server` 等 65 文件完全不扫；
   门禁全库化后按包路径声明式扩展（OCP），SHALL NOT 为新增模块改扫描逻辑。
6. **不静默扩范围**：存量文件本轮只登记基线，SHALL NOT 顺手改业务代码；也不改归档历史文字。

---

## 优点 / 局限 / 坑点

- **优点**：把「C++ 战斗之外也零锁」从散在六服对照文档里的结论收口为两作用域通用契约，
   并让 `common` 框架 command 通道有明确的「合法边界」名分，避免被误判为违规。
- **局限**：`common` 27 处命中里框架例外论证与存量业务态混杂，逐文件定性尚未全部完成，
   SHALL NOT 写成「公共层已零锁」；scope 判据是按包路径的启发式分类。
- **坑点 1 —— 空标记接口不是线程凭证**：`implements ProcessService` 不是跨线程写的许可。
- **坑点 2 —— 命令队列与业务容器同名但性质相反**：`ConcurrentLinkedQueue` 出现在 inbox 是合法边界，
   出现在业务态服务里就是越界写入症状；判定看层次不看类名。
- **坑点 3 —— 每连接虚拟线程 ≠ 每连接独立业务状态**：会话线程只做拆帧与投递，
   业务状态归全局 actor（进程级）或战斗 owner 线程。
- **坑点 4 —— 销项不做会报 STALE**：收口后不同步从基线删除条目，CI 按「已无违规 API」硬阻断。
- **坑点 5 —— SHALL NOT 用裸 `/battle/` 子串判 scope**：`common` / `central-server` 里含 battle 字样
   的包路径一律按 `process` 处理，须按模块 + 包路径完整判定。

---

## Java 迁移提示

1. 进程级业务对象由编译期 DI 图显式构造并持有，SHALL NOT 引入 Spring 容器注解 / `getInstance()`
   单例桥接 / 全局反查表；运行态一律普通 `Map` / `List` / `long`。
2. 跨线程只经既有 command 通道（`ActorCommandSink` / `globalActor.submit` / `commandSink` /
   `BattleInbox`），传不可变命令 / 快照，SHALL NOT 共享可变对象。
3. 虚拟线程统一走 `VirtualExecutors` 家族并命名；业务代码 SHALL NOT 直接
   `startVirtualThread` / `ofVirtual`，也 SHALL NOT 新建第二个命令认领者。
4. 新增命令类一文件一主体、`implements Runnable`（A10），显式 `new` 后投递；
   结构变更（新增类 / `implements` / 注解值）按停服更新发布，SHALL NOT 走热更 patch。
5. CI 报 `VIOLATION` 先判断是否越界写入，是则走 command 收口，不要加锁 / 扩基线；
   报 `STALE` 同步销项。本轮落地样本与门禁全库化主记录见
   `docs/cppToJava/battle/SceneServerAnalysis/details/01-消息与线程模型-三作用域线程归属与零额外加锁门禁推广.md`、
   `docs/cppToJava/battle/SceneServerAnalysis/08-Java迁移代码对照表.md` §34。

---

## 源码定位

C++（**只读，绝对路径**；本轮不展开新考古，逐服行号与结论以既有审计 / 已沉淀 details 为准）：

| 文件（绝对路径） | 语义出处 |
| --- | --- |
| `C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSKernel/CSKernel_MainThread.cpp` | CS 单主线程主循环、匹配 / 落库 timer 全在主线程 |
| `C:/lastWar/Server_2015021/cpp_lastwar/ELogging/ELogging/SSActive.cpp` | `Active` 的 `concurrent_queue` + Timer（基础设施层唯一跨线程面） |
| `C:/lastWar/Server_2015021/cpp_lastwar/Share/Net/INetSession.h` | 会话基类 / 网络会话线程只投递字节 |
| `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp` | 删战斗回调队列「只投递 int64、主线程独占清表」的原型 |

Java（现行落点，路径相对 `java_last-war/`）：

| 文件 | 落点 |
| --- | --- |
| `common/.../thread/*`（`VirtualExecutors` 家族） | 框架自身线程模型，虚拟线程统一创建 / 命名 |
| `common/.../handler/ServerSession.java` / `ClientSession.java` | 每连接 `ConcurrentLinkedQueue` inbox |
| `common/.../ProcessGlobalActorRuntime` / `ProcessGlobalInbox` / `ProcessGlobalCommand` | 进程级单虚拟线程 + 命令队列 + 逐服可配 tick |
| `battle/manager/BattleInbox`、`ActorCommandSink` | 每战斗 inbox / 命令投递 |
| `central-server/.../handler/ReportGCMsgHandler.java:137/146/155/164` | 四分支 `commandSink.accept(new XxxMatchCommand(...))` |
| `central-server/.../service/MatchmakingService.java:69` / `:309` | `HashMap` 匹配表 / 普通 `long` 日志节流 |
| `.codebuddy/rules/线程归属与零额外加锁规则.md` | 三作用域成文规则 |
| `scripts/ci/check_thread_ownership_no_lock.py` / `thread_ownership_allowlist.txt` | 门禁 + 86 条基线 |
| `scripts/ci/check_all.py` / `openspec/config.yaml` / `.codebuddy/workflows/change-review.js` / `.codebuddy/agents/architecture-reviewer.md` | 四处强制执行点 |

权威 Java 结论文档（已在批 0-1 同步引用，本轮只增不改留档）：
`docs/topics/thread/01-线程-战斗线程归属审计.md` §10、
`docs/cppToJava/battle/SceneServerAnalysis/01-C++消息与线程模型.md` §6。

---

## 【待确认】（规则 5：顺延项，SHALL NOT 写成已闭环）

1. **存量 65 个盲区文件逐批销项**：本轮只登记基线 + 逐批销项计划，**不改业务代码**；
   `common` 27 个框架层例外论证等 SHALL 另开 change 逐批处理，基线 86 条 SHALL 逐批收缩，
   SHALL NOT 写成「全库已零锁 / 公共层已零锁」。
2. **多 GS 部署下的 nsid 冲突**：`matchPlayers` 按 nsid 索引，多 Gate 实例时 nsid 可能重复；
   本轮按单 Gate 现行配置收口，多 GS 口径留【待确认】。
3. **未展开新的 C++ 逐服考古**：本轮依据既有审计文档与已沉淀 details 成文，C++ 进程级 /
   TCP 会话级的逐服行号 SHALL NOT 在本轮展开新复核；上表绝对路径只作只读参考与出处索引。

---

## 越界发现（本轮仅报告，未动手改）

- **change `design.md` 的 `MatchmakingService` / `ReportGCMsgHandler` 行号为实施前口径**：
  与现行代码（`ReportGCMsgHandler.java:137/146/155/164`、`MatchmakingService.java:69` / `:309`）
  存在行号漂移、非语义差异；change 产物按「不改 openspec 产物」留档。
- 其余模块（协议路由、心跳、战斗结束、AOI、技能等）不在本轮主题范围，未做检查。
