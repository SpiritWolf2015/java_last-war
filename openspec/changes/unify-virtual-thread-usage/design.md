## Context

项目已有统一的虚拟线程基础设施 `com.gzc.just.play.last.war.common.thread.VirtualExecutors`
（配套 `VirtualScheduledExecutor`），线程名统一为 `vt-<业务名>-N`。既定用法见
`ServerConnectionManager`、central `BattleManager`、`MatchmakingService`、`RobotClientManager`、
`ServerHealthChecker` 等。项目约束也已写入 `.codebuddy/rules/虚拟线程使用规则.md`
（规则 1：必须走 `VirtualExecutors`；规则 2：带业务语义名称；规则 3：任务内异常兜底；
规则 4：持有方提供关闭路径）。

全量扫描 `*/src/main/java` 后的实际使用分布（三类）：

**A 类：业务代码直接 `Thread.startVirtualThread` —— 本 change 必须整改**

| 位置 | 用途 |
|---|---|
| `login-server/.../handler/LoginMessageHandler.java:103` | 异步下发 BS 地址列表 |
| `balance-server/.../handler/BalanceLoginHandler.java:81` | 异步下发 Gate 地址（与登录同构） |
| `robot-client/.../NettyRobotClient.java:378` / `:848` | 机器人客户端临时异步 |
| `all-in-one/.../robot/AllInOneRobotConfig.java:39` | all-in-one 机器人装配 |
| `robot-client/.../RobotClientApplication.java:77` | 进程关闭钩子（`unstarted` + `addShutdownHook`，一次性，见决策 3） |

**B 类：业务代码自建 `Executors.newVirtualThreadPerTaskExecutor()` —— 同类问题（无业务命名）**

| 位置 | 已有关闭路径？ |
|---|---|
| `central-server/.../guild/GuildManager.java:60` | 需核对 |
| `central-server/.../inventory/InventoryManager.java:64` | 需核对 |
| `central-server/.../quest/QuestManager.java:38` | 需核对 |
| `central-server/.../persistence/AsyncPersistenceManager.java:28` | ✅ 有 `@PreDestroy`（:44-53） |
| `login-server/.../sdk/SDKConnector.java:51` | ✅ 有 `@PreDestroy`（:59-67） |
| `common/.../share/communication/MessageBus.java:39` | ✅ 有 `shutdown()`（:277-288） |
| `common/.../share/performance/AsyncTaskExecutor.java:26-27` | 需核对 |
| `common/.../share/performance/VirtualThreadManager.java:23` | 需核对 |

**C 类：框架自身的线程模型 —— 本 change 不动**

- `common/.../thread/` 基础设施内部：`VirtualExecutors:22/:64`、`VirtualScheduledExecutor:85/:88/:282`、
  `VirtualThreadMessageProcessor:41`
- 每连接 / 每战斗一个长期虚拟线程：`ClientSession:76`、`ServerSession:180`、`BattleActorRuntime:44`、
  `MessageBroadcaster:78`

## Goals / Non-Goals

**Goals：**

- A 类全部改为 `VirtualExecutors` 创建，且带业务语义名称。
- 每个 A 类任务体加异常兜底（`try/catch` 记业务日志），不再静默丢给默认 `UncaughtExceptionHandler`。
- A 类的持有方提供关闭路径（`@PreDestroy` 或 `DisposableBean`）。
- B 类统一走 `VirtualExecutors` 取得命名线程；已有关闭路径的只补命名，不重复造生命周期。
- 单测锁定线程名前缀约定 `vt-<业务名>-`。

**Non-Goals：**

- 不动 C 类（框架自身线程模型），也不改 `VirtualExecutors` / `VirtualScheduledExecutor` 的内部实现。
- 不改业务语义：异步下发地址列表的时序与内容不变。
- 不引入新的并发模型（不改造为固定并发度 / 队列），只替换创建入口。

## Decisions

**决策 1：A 类按"一个业务用途一个 executor"持有，而不是每次请求临时创建。**

理由：`VirtualExecutors.newVirtualPerTaskExecutor(name)` 返回的 executor 复用成本极低（每任务一个虚拟线程），
持有一个即可；比每个请求自建更能体现"可归因 + 可关闭"。登录 / 余额回包都是高频短任务，
持有型 executor 不会堆积资源。

**决策 2：任务体内必须 `try/catch` 记业务日志。**

理由：虚拟线程上的未捕获异常只会走默认 `UncaughtExceptionHandler`，不进业务日志——
登录回包失败会完全静默，是最难排查的一类故障。

**决策 3：`RobotClientApplication:77` 的关闭钩子保持原生 `Thread.ofVirtual()`，但要求显式命名。**

理由：它是 JVM 关闭钩子，`ExecutorService` 语义不适用（容器不会为它调用 `@PreDestroy` 的时机不可控）。
规则原文允许"C 类框架自身线程模型"例外；此处按例外处理，但必须 `.name(...)` 显式命名（现状已命名
`robot-client-shutdown`），并在本 change 中记录为已知例外，避免被后续扫描误判为违规。

**决策 4：B 类只补命名与统一入口，不强行改生命周期。**

理由：B 类多数已有 `shutdown` 路径且语义正确，问题主要是"线程无名、无法归因"。
把它们整体换成 `VirtualExecutors` 即可解决；生命周期部分逐项核对，缺的才补，避免大范围改动。

**决策 5：不改 `VirtualExecutors` 本身的 API。**

理由：它的三个工厂（一次性 / 定时 / 固定并发度）已覆盖现有用法；本 change 是"收敛用法"而非"改造基础设施"。

## Risks / Trade-offs

- **风险**：给高频路径（登录）换成持有型 executor 后，如果忘记关闭，虚拟线程 carrier 上的任务会滞留。
  **缓解**：`@PreDestroy` 关闭 + 单测断言关闭后不再接受任务。
- **风险**：B 类改动面比 A 类大，逐个替换可能引入回归（尤其 `AsyncTaskExecutor` / `VirtualThreadManager` 被多处复用）。
  **缓解**：B 类拆成独立任务组，逐个替换并跑对应模块单测；发现被高频复用时先只补线程命名，暂不改创建方式。
- **风险**：`MessageBus` / `AsyncPersistenceManager` 等在 common / central 被多处注入，改构造可能触发循环依赖。
  **缓解**：只改字段初始化表达式（`Executors.newVirtualThreadPerTaskExecutor()` → `VirtualExecutors.newVirtualPerTaskExecutor(name)`），
  不动构造签名。

## Migration / Rollback

无数据迁移。回滚即恢复 `Thread.startVirtualThread`（会重新出现"无名线程 + 无关闭路径 + 异常静默"）。
