# Design：三作用域线程归属与零额外加锁门禁

## 定位

把「层内单线程、零额外加锁；跨线程只用并发队列投递命令」从战斗内推广到进程级 /
TCP 会话级 / 战斗内三作用域，并把门禁从 `scene-server` 单点扩到全库 8 模块。本 change
同时收口 `MatchmakingService` 的越界写入，作为规则的首个落地样本。

## 实证结论（2026-11-28，全库只读）

### 全库并发 API 分布

用 `check_battle_no_lock.py` 的 `API_PATTERN` / `code_hits` 扫 8 模块 `src/main/java`，
剔除 import / 注释 / 字符串后：**87 文件 / 358 处**命中。

| 模块 | 命中文件 | 命中处 | 现有门禁 |
|---|---|---|---|
| `scene-server` | 22 | 58 | 全覆盖（22 项 ALLOWED，零违规） |
| `common` | 27 | 116 | **盲区** |
| `central-server` | 16 | 93 | **盲区** |
| `robot-client` | 10 | 61 | **盲区** |
| `gate-server` | 3 | 6 | **盲区** |
| `login-server` | 4 | 11 | **盲区** |
| `balance-server` | 3 | 8 | **盲区** |
| `all-in-one` | 2 | 5 | **盲区** |

合计盲区 **65 文件 / 300 处**，`scene-server` 未登记项为 0（现有门禁本就绿）。

### 三作用域与合法跨线程边界

| 作用域 | owner 线程 | 契约族 | 典型对象 |
|---|---|---|---|
| 进程级 | 全局 actor（`ProcessGlobalActorRuntime`） | `Process*` | `MatchmakingService`、`MatchMgr`、各 server 的 `*Manager`、配置表 |
| TCP 会话级 | 每连接一条虚拟线程（`ServerSession` / `ClientSession`） | `TcpSession*` | 会话状态、每连接 inbox |
| 战斗内 | 每 battle 一个 `BattleActorRuntime` 虚拟线程 | `InBattle*` | `BattleSession`、各 `*TickSystem`、world 运行态 |

**合法跨线程边界**（用户裁定「不同线程用并发队列投递命令消息通信」）：
`common/handler/ServerSession`、`ClientSession`、`battle/manager/BattleInbox`、
`ActorCommandSink` / `globalActor.submit` 的 `ConcurrentLinkedQueue` 等**命令队列**；
以及 `common/thread/*`（`VirtualExecutors` 家族，`虚拟线程使用规则.md` 明确列为例外的
框架自身线程模型）。这些 SHALL 按文件登记为白名单，SHALL NOT 与业务运行态容器混为一谈。

**要收口的业务态**（本次样本）：`MatchmakingService#matchPlayers`（ConcurrentHashMap）、
`lastSceneNotReadyLogMs`（volatile）；`central-server` 的 `AchievementManager` /
`LeaderboardManager` / `TeamManager` 带 `ReadWriteLock` / `ConcurrentHashMap` /
`CopyOnWriteArrayList`，以及 `UserStatusService` / `RankingService` 等，登记基线留后续销项。

### `MatchmakingService` 的越界写入链（实测）

- 消息线程：`ReportGCMsgHandler`（`@MessageHandler(peer=MessagePeer.GS)`，
  `ReportGCMsgHandler.java:21-22`）在 `:134/143/152/161` **直接调用**
  `handleCreateMatchTeam` / `handleStartMatch` / `handleStopMatch` /
  `handleRequestMatchTeamList` → `getOrCreateMatchPlayer`（`:230`）→ `matchPlayers.put`（`:237`）。
- 全局 actor：`CentralProcessGraphEntry.java:131` 注册 100ms periodicTask →
  `UpdateMatchMgrTask.run()` → `updateMatchMgr()` → `matchMgr.update()` →
  `onBattleMatched()`（`:319`）→ `createBattle()`（`:361`）。
- `onBattleMatched` 从 `teamList` 取 `CsMatchPlayer` 并读 `getGateCtx()`（`:342`），
  与消息线程的 `updateGateCtx`（`:239`）共享同一对象——并发 Map 保护不了对象字段可见性。
- `lastSceneNotReadyLogMs`（`:310`）只在 `createBattle`（actor 线程）读写（`:369-370`），
  注释「匹配调度线程与消息线程均可能读写」与实证不符，属历史遗留错误注释（规则 29）。

## 设计决策

### D1 改名去作用域限定

规则文档 → `线程归属与零额外加锁规则.md`；脚本 → `check_thread_ownership_no_lock.py`。
原名带「战斗内 / battle」，扩到三作用域后会误导。同步**现行**引用：
`CODEBUDDY.md:87`、`check_all.py:111,130`、`check_hotswap_shape.py:20`、
`docs/cppToJava/servers/00-服务器知识库索引与写作约定.md:150,170-171`、
`SceneServerAnalysis/01-C++消息与线程模型.md:265-267`、
`SceneServerAnalysis/08-Java迁移代码对照表.md:2365,2377-2379`、
`SceneServerAnalysis/details/01-...:320`。`openspec/changes/archive/` 历史文字按
「只增不改」冻结，SHALL NOT 因改名被编辑（用户 2026-11-27 裁定）。

### D2 三作用域统一规则

每个作用域内的业务运行态 SHALL 由唯一 owner 线程串行访问；该作用域源码 SHALL NOT 出现
违规 API（监视器锁 / volatile / 显式锁 / 原子类 / 并发容器 / 同步工具）。跨作用域或跨线程
SHALL 只经**并发队列投递不可变命令 / 快照**，由 owner 线程消费后写状态；
SHALL NOT 共享可变对象、SHALL NOT 用加锁替代收口。三套契约族
（`Process*` / `TcpSession*` / `InBattle*`）天然互斥，作为作用域判定的代码级依据。

### D3 门禁全库化 + 基线白名单 + STALE

- 扫描 8 模块 `src/main/java`（排除 `target` / `generated-sources` / `__pycache__`），
  按包路径判定 scope：`scene-server/.../sceneserver/battle|system|sight|...` → 战斗内；
  `common/.../handler/ServerSession|ClientSession|tcpsession` → TCP 会话级；
  其余 → 进程级。`allowed_apis` 用「白名单条目登记该文件的 API 集合」，命中未登记 API
  即违规——这样存量白名单文件若新增另一种并发 API 也会被拦，不是一次性永久后门。
- `thread_ownership_allowlist.txt` 基线 = 现有 22 项（迁移并补 scope/allowed_apis）+ 65 个
  盲区文件（逐条 reason）。门禁对「不在基线 / 命中未登记 API」硬阻断；
  基线里已无违规 API 的条目报 `STALE` 强制销项（照 `di_contract_allowlist.txt` 57→0 模式）。
- `--self-test` 覆盖：新增违规报 VIOLATION、命令队列合法、STALE 检出、三作用域分类、
  未登记 API 检出、恢复 GREEN。

### D4 命令队列例外，不是「全库禁并发 API」

`common/thread/*`、`ServerSession` / `ClientSession` / `BattleInbox` 等框架基础设施的
`ConcurrentLinkedQueue` / `AtomicBoolean` 生命周期标志，是**跨线程边界本身**，按
`虚拟线程使用规则.md` 与 §10.3 例外逐文件登记；规则禁止的是**业务运行态**用并发容器兜底。
SHALL NOT 把框架层也一刀切改成普通集合。

### D5 `MatchmakingService` 收口形态

`ReportGCMsgHandler` 复用既有 `commandSink`（`configureGuideBattle` 已注入，
`:48,70-74`），把 8280 / 8284 / 8285 / 8287 四个分支改为
`commandSink.accept(new XxxMatchCommand(matchmakingService, nsid, msg, ctx))`。
4 个命令各自独立 `.java`、`implements Runnable`（A10 一文件一主体、禁 lambda /
方法引用 / 匿名类 / enum-switch），`run()` 单行委托对应 `handle*`。
收口后 `matchPlayers` 只被全局 actor 访问 → 降级 `HashMap`；`lastSceneNotReadyLogMs`
去 `volatile`；`:309` 注释按实测订正。引导战 8240 分支保持既有命令形态不变。

### D6 强制执行点补齐

按「规范文档必须有强制执行点」约定，除 `check_all.py` 第 3 步外，SHALL 注入
`openspec/config.yaml` 的 context / design / tasks rules、
`.codebuddy/workflows/change-review.js` 的评审维度、相关 agent 检查表。
现状：config.yaml / workflows / agents **均未引用**该规则，属缺口。

### D7 docs 引用同步的行尾与 front matter

4 处 SceneServerAnalysis / servers docs 均在 `docs_baseline.txt` 且 3 篇无 front matter，
改动后进入受检集 → SHALL 补 `status/owner/token/updated`。行尾实测：
`01-C++消息与线程模型.md` 纯 CRLF、其余 3 篇纯 LF、`servers/00-索引` 已有 front matter。
SHALL 用按字节读写的脚本逐文件按其 eol 精确替换，SHALL NOT 整文件规范化。

### D8 不静默扩范围

65 个存量文件只登记基线 + 逐批销项计划（写入 tasks 与规则文档），本轮 SHALL NOT 改
它们的业务代码；也不改 `openspec/changes/archive/` 历史文字。

## Architecture Principles Compliance（检查表 1-18）

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及。规则管「线程归属 + 零锁」；脚本只做可判定扫描；`MatchmakingService` 收口后职责不变。 |
| 2 | OCP | 触及。门禁按 scope / allowed_apis 声明式扩展，SHALL NOT 为新增模块改扫描逻辑。 |
| 3 | LSP | 不涉及。无继承改写。 |
| 4 | DIP | 触及。命令只依赖窄 `Consumer<Runnable>` / service 接口，SHALL NOT 传全局 actor 本体。 |
| 5 | ISP | 触及。沿用 `Runnable` / `Consumer<Runnable>` / 三套空标记契约，SHALL NOT 新增胖接口。 |
| 6 | LoD | 触及。命令只委托 service 公开方法，SHALL NOT 穿透到内部 Map。 |
| 7 | CARP | 触及。收口靠组合注入的 commandSink，SHALL NOT 用继承复用。 |
| 8 | A1 BattleSession 边界 | 不涉及。不触碰 `BattleSession`。 |
| 9 | A2 编译期 DI / 无 Spring | 满足。命令由 `ReportGCMsgHandler` 显式 `new` 后投递，SHALL NOT 引入容器注解 / 反查。 |
| 10 | A3 VirtualExecutors | 满足。SHALL NOT 新建虚拟线程；复用既有全局 actor 命令队列（框架自身线程模型例外）。 |
| 11 | A4 Nacos 无兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 触及。8240 与 8280/8284/8285/8287 各自唯一入口，SHALL NOT 新建第二认领者。 |
| 13 | A6 完整复刻 / 无死代码 | 触及。规则对齐 C++ 三作用域单线程 + concurrent_queue 跨线程；SHALL NOT 照抄 C++ 死代码；本轮不改存量业务代码只登记基线。 |
| 14 | A7 实体 GUID | 不涉及。 |
| 15 | A8 线格式冻结 | 满足。`.proto` 零改动。 |
| 16 | A9 外部源码只读 | 满足。C++ / Unity 只读，引用绝对路径。 |
| 17 | A10 一文件一主体 / 禁语法糖 | 触及（重点）。4 个新命令各 1 个顶层类型、显式 `implements Runnable`，SHALL NOT lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch。 |
| 18 | A10 结构变更 / patch | 触及。新增 4 类 + 改 `configure` / 注解值属 P1 结构变更，按**停服更新**发布，SHALL NOT 走热更 patch。 |

## 发布口径

停服更新。放行条件：`mvn clean test`、`check_all.py` 10 步、`openspec validate
--changes/--specs`、`git diff --check`、编码 / 行尾、真红（门禁回退 + 命令投递回退）。
change 实施完成后保持 ACTIVE，待用户手动 push 后按同一流程同步主 spec 并归档。

## 【待确认】

- **存量 65 文件的逐批销项**：本轮只登记基线；`central-server` 16 个（含
  `ReadWriteLock` 三处）、`common` 27 个框架层例外论证等，SHALL 另开 change 逐批处理，
  SHALL NOT 写成「全库已零锁」。
- **多 GS 部署下的 nsid 冲突**：现形态 `matchPlayers` 按 nsid 索引，多 Gate 实例时
  nsid 可能重复；本轮按单 Gate 现行配置收口，多 GS 口径留【待确认】。
- **C++ 三作用域的逐服行号**：本轮依据既有审计文档，SHALL NOT 展开新的 C++ 考古。

## 文档沉淀声明

本 change 涉及 C++ 线程模型语义（三作用域单线程 + concurrent_queue 跨线程）的成文规则
推广，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 0 节，结论 SHALL 按 server token
回写对应知识库：`ss`（`docs/cppToJava/servers/ss/00-索引.md` 为单一导航入口，
`battle/SceneServerAnalysis/` 73 篇原地保留）与 `common`（`docs/cppToJava/servers/common/`）。
tasks 全部勾选之后、归档之前 SHALL 派 `doc-syncer` 以 server token 回写，主 agent 复核后提交。
