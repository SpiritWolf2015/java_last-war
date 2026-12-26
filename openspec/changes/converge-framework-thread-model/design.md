# Design

## Context

`close-thread-ownership-baseline-governance` 归档时把 16 条「可销项」订正为规则 3 第 1 类框架合法边界，条数保持 32，并在 D4 / §7 登记收敛改写为后续独立 change。实测（2026-12-26）：

| 组 | 文件 | 并发 API | 线程来源 |
|---|---|---|---|
| common 9 | `ServerConnectionManager` | AtomicBoolean,AtomicLong,ConcurrentHashMap,CopyOnWriteArrayList,volatile | Netty 连接虚拟线程、Nacos 订阅回调、心跳调度线程（62 个引用方） |
| common 9 | `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` | AtomicLong,ConcurrentHashMap,synchronized,AtomicBoolean | 连接建立/关闭、注册、心跳 |
| common 9 | `InMemoryGateTokenService` / `NacosServiceDiscovery` / `CaffeineCacheService` / `SerializerFactory` / `RedisStore` | ConcurrentHashMap,CopyOnWriteArrayList,synchronized,volatile | 跨实例静态共享、订阅回调、多 battle 读、DCL 单例 |
| robot 7 | `NettyRobotClient` | 5 类 API、13 个 volatile 字段 | 连接线程写、发送线程/巡检/统计线程读 |
| robot 7 | `NacosServiceWatcher` / `RobotClientManager` / `RobotClient` / `RobotPlayer` / `ReconnectFlagAllocator` / `RobotReconnectTask` | synchronized+notifyAll,AtomicBoolean,AtomicLong,ConcurrentHashMap,volatile | 定时调度器 / 重连 / 每机器人 5s 心跳循环 |

`check_thread_ownership_no_lock.py` 的 `scan()` 按 `code_hits` 判定：文件若不再命中登记的 API，条目即报 `STALE` 强制销项；31 处语义锁断言 `32, "线程归属基线"`，`ThreadOwnershipBaselineClosureContractTest` 另断言 32 条 reason 全为框架合法边界。

## Goals / Non-Goals

**Goals**：三类执行器与 Netty/Nacos 回调写收口到单 owner 命令通道；16 文件零并发保护；基线按 STALE 逐批销项；语义锁与门禁计数同步；全 14 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改 `ProcessGlobalActorRuntime` / `ProcessGlobalInbox` 等既有框架 command 通道骨架的合法性；不扩基线条目；不给 `VirtualExecutors` 引入新用法。

## Decisions

### D1 复用既有具名命令骨架，不新建并发结构

沿用 `ProcessGlobalActorRuntime.submit(ThreadDispatchRoute, ProcessGlobalCommand)` 与具名 `*Command` 类（H2 禁 lambda），把跨线程写改为投递命令，命令体在 owner 线程内逐字执行原逻辑。SHALL NOT 新增任何带并发 API 的文件，否则会触发规则 4「不扩基线」。

### D2 单 owner 论证优先于加命令通道

按规则 5：装配期写完、运行期单线程读写的状态 SHALL 直接降级为普通字段，只在注释写明时序边界（沿用批 O 的 D2）。只有实测存在真实越界写时才引入命令。

### D3 结果回传沿用 `TickCountQueryCommand` 回调形态

同步返回值 SHALL 改为「命令体在 owner 线程内读取后经窄 `Consumer` 回调发布不可变值」，SHALL NOT 用 `CompletableFuture` / `CountDownLatch` 在业务文件里等待（仍属并发 API）。

### D4 分批顺序

robot 小类组 → common 小类组 → common Netty/框架组 → robot 大类组，每批独立跑第 3 步门禁、定向测试、单独本地 commit（不 push）。

### D5 Risks / Trade-offs

- **同步 API 变回调**：`ServerConnectionManager` 62 个引用方中同步返回的方法（如 `getChannels` / `isConnected` / `connectToServer`）改为回调形态会波及 8 个模块，SHALL 在 impact 与归档说明显式标注，SHALL NOT 静默改契约。
- **时序**：Netty 连接建立回调由就地写改为命令体写，连接可用时点多一次命令队列往返；`owns()` 判定与消息 ID 不变。
- **不是「全库已零锁」**：其余 16 条框架 command 通道 / 生命周期条目仍合法登记，规则 5 禁令继续有效。

### 逐文件收口方案表（任务 0.2 实证）

| 文件 | 越界写来源 | 同步 API 需改回调 | 收口方案 |
|---|---|---|---|
| `ReconnectFlagAllocator` / `RobotReconnectTask` | 心跳巡检线程 compareAndSet、重连任务线程复位 | 无 | 重连标记改 `boolean`，与 `RobotClientManager` 同 owner（D2） |
| `RobotClient` / `RobotPlayer` | 统计任务线程读计数、连接线程写状态 | `isConnected` / 计数 getter | 状态改普通字段；统计读取改按 tick 驱动，写经具名命令 |
| `RobotClientManager` | 30/60/30s 定时、异步重连、管理线程 | `isRunning` / `getUptime` / `getRobot` | 三类执行器改 `RobotGlobalActorRuntime` 的 `registerPeriodicTask` 时间判断；`runReconnect` 的 `Thread.sleep` SHALL 改 tick 驱动状态机，SHALL NOT 塞进单线程命令队列 |
| `NettyRobotClient` | 连接线程写、发送/巡检/统计线程读（13 volatile） | 大量 getter | 写经具名命令；读按 tick 在 owner 线程内取快照 |
| `NacosServiceWatcher` | 订阅回调 wait/notify、启动线程 | `awaitTcpReady` | `synchronized`+`notifyAll` 改订阅回调投递命令，owner 线程内判定 |
| common 小类 5 文件 | 跨实例静态共享 / 订阅回调 / 多 battle 读 / DCL 单例 | `getSerializer` / `validateAndBindSession` 等 | 静态共享态收口到进程级 owner；DCL 单例改构造期注入或按 D3 回调 |
| common Netty/框架 4 文件 | 连接建立/关闭、注册、心跳（62 引用方） | `getChannels` / `isConnected` / `connectToServer` | 写经具名命令；同步返回按 D3 改回调，SHALL 在 impact 显式标注契约变化 |

**D5 裁定（2026-12-26，用户选择 ①）**：接受「同步 API 改回调命令」并继续把剩余 10 文件做完，
允许较大签名变更与回归面。子批 2b 已据此把 `GateTokenService.validateAndBindSession` 改为
`Consumer<Boolean>` 回调形态（`SimpleLoginHandler` 由具名 `LoginValidationCallback` 承接后续动作），
`RedisGateTokenService` 同步实现改为内联发布结果；`NacosServiceDiscovery` 的 `NamingService` 改为
装配期一次性发布、运行期只读，避免同步查询 API 改回调波及 8 个模块的 mock 契约。
其余同步返回 API 按逐文件实测决定：仅状态确实位于单 owner 通道时才按 D3 改回调，
装配期写完、运行期只读的状态按 D2 直接降级并写明时序边界。

**后续实证（子批 3b 尝试后回退，SHALL 作为下一批设计输入）**：`ServerConnectionManager` 的全量
命令化需要把 `trySendMsg` / `hasServerConfig` / `getConnection` 改为回调形态，实证波及
`MatchmakingService.createBattle` / `sendCreateBattleToScene`、`GuideBattleCreationService.sendCreateBattleToScene`
的**同步 boolean 决策链**（失败时 `rollbackPlayersToLobby` / `battleInfo.clear(1)` / `sendAskRet`），
以及 `SceneCfgSyncService.tryRegisterInOwnerThread` 的配置就绪判定；这些失败分支写在 central 进程
全局 actor 的状态上，回调若直接在连接状态 owner 线程执行会形成新的越界写，必须再经一层
命令回投，属比 D5 预估更大的「跨模块决策链回调化」。本轮已把该尝试完整回退（工作树干净、
门禁与全库测试保持绿），留待后续子批按「命令→回调→命令回投」逐链论证，SHALL NOT 用
降级容器或扩基线绕过。robot 大类组的 `NacosServiceWatcher.awaitTcpReady` 同理是启动线程的
阻塞等待 + Nacos 回调线程 notify，收敛为 tick 驱动 + 回调会改动 `RobotClientManager.initialize()`
的启动时序，亦需单独论证。

**设计冲突（已实证，SHALL 在实施前裁定）**：`RobotProcessGraphEntry` 类注释明确「长期 `Thread.sleep` 循环 SHALL NOT 直接塞进单线程命令队列（会停摆整条线程）」，而 `RobotClientManager.runReconnect` 正含 `Thread.sleep`；`ServerConnectionManager` 有 62 个引用方且多为同步返回。按 D3 全量改回调会波及 8 个模块、31 处语义锁计数断言，属**对外契约级重构**，超出「逐文件降级并发保护」的口径。因此子批 3/4 需先确认是否接受同步 API 改回调形态（见 D5）。

## Architecture Principles Compliance

1. A1：16 文件运行态由唯一 owner 线程独占，跨线程只经具名命令。
2. A3：不新增自定义平台线程池，`VirtualExecutors` 使用面收敛。
3. A6：去掉 Java 自造并发容器 / 原子类兜底，不照抄 C++ 无调用点逻辑。
4. A10：新增命令类一文件一主体、无 lambda / 方法引用 / 匿名类 / switch；改动文件在 2000 / 200 有效行内。
5. 执行点不变：`openspec/config.yaml`、`change-review.js` 的 `thread-ownership` 维度、四个 agent 检查表、`check_all.py` 第 3 步与新增语义锁。
