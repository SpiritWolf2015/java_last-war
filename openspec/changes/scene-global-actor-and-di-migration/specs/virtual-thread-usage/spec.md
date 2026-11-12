# Spec Delta

## MODIFIED Requirements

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
