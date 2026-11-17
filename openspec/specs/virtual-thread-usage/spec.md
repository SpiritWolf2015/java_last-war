# virtual-thread-usage Specification

## Purpose

统一业务代码的虚拟线程创建入口：SHALL 通过 `VirtualExecutors` 创建并带业务语义名称（线程名以 `vt-<业务名>-` 为前缀），任务体 SHALL 做异常兜底、持有方 SHALL 提供关闭路径；框架自身的线程模型为已知例外。

## Requirements

### Requirement: 业务代码使用虚拟线程 SHALL 通过 VirtualExecutors 创建并带业务语义名称

业务代码（非框架自身线程模型）创建虚拟线程 SHALL 使用
`com.gzc.just.play.last.war.common.thread.VirtualExecutors`，并传入业务语义名称；
产生的线程名 SHALL 以 `vt-<业务名>-` 为前缀。SHALL NOT 直接调用
`Thread.startVirtualThread` 或 `Thread.ofVirtual()`，也 SHALL NOT 自建
`Executors.newVirtualThreadPerTaskExecutor()`。

#### Scenario: 登录回包使用命名 executor
- **WHEN** `LoginMessageHandler` 异步下发 BS 地址列表
- **THEN** SHALL 通过 `VirtualExecutors.newVirtualPerTaskExecutor("login-bsaddr")` 提交
- **AND** 线程名 SHALL 以 `vt-login-bsaddr-` 开头

#### Scenario: 禁止裸 startVirtualThread
- **WHEN** 扫描业务代码（不含 `common/thread` 基础设施与每连接 / 每战斗长期线程）
- **THEN** SHALL NOT 出现 `Thread.startVirtualThread` / `Thread.ofVirtual()` / `newVirtualThreadPerTaskExecutor`

### Requirement: 虚拟线程任务 SHALL 异常兜底，持有方 SHALL 提供关闭路径

提交到虚拟线程的任务体 SHALL 用 `try/catch` 记录业务日志；持有 `ExecutorService` 的一方
SHALL 提供关闭路径（`@PreDestroy` 或 `DisposableBean`），容器销毁时 SHALL 关闭 executor。

#### Scenario: 任务异常进入业务日志
- **WHEN** 任务体抛出未预期异常
- **THEN** SHALL 被 `try/catch` 捕获并记录业务日志，SHALL NOT 落到默认 `UncaughtExceptionHandler` 后静默丢失

#### Scenario: 容器销毁时关闭
- **WHEN** Spring 容器销毁
- **THEN** 持有方 SHALL 关闭其 executor，关闭后 SHALL NOT 接受新任务

### Requirement: 框架自身线程模型为已知例外，且 SHALL 显式命名

以下 SHALL 视为框架自身线程模型，不受"必须走 `VirtualExecutors`"约束，但线程 SHALL 显式命名：
`common/thread` 基础设施内部、`ClientSession` / `ServerSession` 的 `processingThread`、
`BattleActorRuntime`、进程全局 actor 线程、`MessageBroadcaster`、以及 `RobotClientApplication` 的 JVM 关闭钩子。
进程全局 actor 线程与每场战斗线程同属长期虚拟线程，SHALL 各自显式命名，
其任务体 SHALL 做异常兜底，持有方 SHALL 提供关闭路径。

#### Scenario: 例外清单内的线程已命名
- **WHEN** 上述位置创建长期虚拟线程
- **THEN** SHALL 通过 `.name(...)` 显式命名，SHALL NOT 使用 JVM 默认编号

#### Scenario: 全局线程异常不静默
- **WHEN** 进程全局 actor 线程的任务体抛出未预期异常
- **THEN** SHALL 被 `try/catch` 捕获并记录业务日志
- **AND** 该线程 SHALL 继续处理后续命令，SHALL NOT 因单条命令异常而退出

#### Scenario: 全局线程有关闭路径
- **WHEN** 服务器实例关闭
- **THEN** 持有方 SHALL 停止全局线程并等待其退出
- **AND** 关闭后 SHALL NOT 再接受新命令
