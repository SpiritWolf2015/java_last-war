## Why

`login-server` 的 `LoginMessageHandler#handle` 在处理登录时，直接使用 JDK 原生 API 起虚拟线程下发 BS 地址列表：

`@java
// LoginMessageHandler.java:103
Thread.startVirtualThread(() -> sendServerBSAddr(ctx));
`@

而项目已有统一的虚拟线程基础设施 `com.gzc.just.play.last.war.common.thread.VirtualExecutors`（另有 `VirtualScheduledExecutor`），且已是既定用法——`ServerConnectionManager`、central `BattleManager`、`MatchmakingService`、`ServerRegistry`、`RobotClientManager`、`ServerHealthChecker` 等都通过它创建，线程名统一以 `vt-` 为前缀。

绕过它直接 `startVirtualThread` 带来三个问题：

1. **无法归因**：线程没有业务语义名称（只有 JVM 默认编号），jstack / 线程 dump / 日志里看不出这条线程是「登录回包」，排查困难。
2. **生命周期无管理**：随每个登录请求无限创建，没有 shutdown 路径；任务内异常直接抛给默认 `UncaughtExceptionHandler`，不进业务日志，失败静默。
3. **违反项目约束**：`VirtualExecutors` 的类注释明确写着「工程代码不创建自定义平台线程池（允许 JVM carrier）」，统一的入口即 `VirtualExecutors`。

同类写法还有 `balance-server` 的 `BalanceLoginHandler:81`（`Thread.startVirtualThread(() -> sendGateAddress(...))`），回包路径与登录完全同构，应一并处理。

> 说明：该写法由 2025-12-28 的提交 `0328172` 引入，并非本次 peer 重构引入（本次只改了这两个类的 `peer` 注解）。但它确实需要修正，故单开本 change。

## What Changes

- `LoginMessageHandler` 改为持有 `VirtualExecutors.newVirtualPerTaskExecutor("login-bsaddr")`，在 `handle` 中通过 `submit` 下发 BS 地址列表，替代 `Thread.startVirtualThread`。
- `BalanceLoginHandler` 同样改造，使用独立命名的 executor（如 `"balance-gateaddr"`）。
- 任务体内补充异常兜底：`try/catch` 记录业务日志，避免异常落到默认 handler 后静默丢失。
- 两个 handler 提供关闭路径（`@PreDestroy` 或 `DisposableBean`），在 Spring 容器销毁时关闭各自 executor。
- 评估并一并处理其它业务侧的临时虚拟线程：`AllInOneRobotConfig:39`、`NettyRobotClient:378/848`。
- 明确**不改动**的范围：`common/thread` 基础设施内部（`VirtualExecutors` / `VirtualScheduledExecutor` / `VirtualThreadMessageProcessor`）、`ClientSession` / `ServerSession` 的 processingThread、`BattleActorRuntime` / `MessageBroadcaster` 的长期线程——这些是框架自身的线程模型（每连接/每战斗一个长期虚拟线程，有明确的 start/join 语义），改为 Executor 收益不明且风险较高，另行评估。

## Capabilities

### New Capabilities

- `virtual-thread-usage`: 业务代码使用虚拟线程的统一约束——必须通过 `VirtualExecutors` 创建并带业务语义命名，禁止直接 `Thread.startVirtualThread` / `Thread.ofVirtual()`；任务需异常兜底，持有方需提供关闭路径。

### Modified Capabilities

（无。）

## Impact

- `login-server/src/main/java/.../loginserver/handler/LoginMessageHandler.java`
- `balance-server/src/main/java/.../balanceserver/handler/BalanceLoginHandler.java`
- 可能涉及 `all-in-one/.../robot/AllInOneRobotConfig.java`、`robot-client/.../NettyRobotClient.java`
- 行为影响：线程名变为 `vt-login-bsaddr-N` / `vt-balance-gateaddr-N`，可在线程 dump 中归因；任务异常进入业务日志。功能语义（异步下发地址列表）不变。
- 无 proto 改动、无客户端改动。
- 回归验证：登录链路实连（客户端能收到 BS 地址列表并进入下一跳）；`mvn -pl login-server -am test`、`mvn -pl balance-server -am test`。
- 新增单测可行性：可断言 executor 线程名前缀符合 `vt-<业务名>-` 约定。
