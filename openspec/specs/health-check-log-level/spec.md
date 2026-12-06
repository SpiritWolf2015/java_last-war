# health-check-log-level Specification

## Purpose

健康巡检每 5 秒对 5 个服发起的 TCP 探活短连接会在服务端被当成正常会话，产生连接与会话生命周期日志。本 capability 约束这类日志 SHALL 为 DEBUG 级别且控制台 SHALL 设 INFO 阈值，使控制台不被刷屏、文件中仍可排查，同时探活周期与 UNHEALTHY 状态更新语义保持不变。

## Requirements

### Requirement: 探活触发的会话生命周期日志 SHALL 为 DEBUG 级别

`VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `ServerSession` 中 8 处连接与会话生命周期日志 SHALL 用 `LOGGER.debug`，消息模板与参数不变，控制台 SHALL 有 INFO 阈值。

#### Scenario: 级别与源码锁

- **WHEN** 检查 3 个 common 源文件与 `all-in-one/src/main/resources/log4j2.xml`
- **THEN** 8 处 SHALL 为 DEBUG 且无残留 INFO 形态，`Console` appender SHALL 含 `ThresholdFilter level="info"`，源码锁 SHALL 以真红验证回退即失败
- **AND THEN** SHALL NOT 改 `ServerHealthChecker` 的探活周期、方式与 `UNHEALTHY` 状态更新，文件 RollingFile SHALL 继续保留 DEBUG

### Requirement: 控制台 SHALL NOT 被探活日志刷屏

启动后控制台 SHALL 只输出 INFO 及以上，5 服 SHALL 仍全部就绪。

#### Scenario: 单进程启动

- **WHEN** 以 `ALL_IN_ONE` 启动并等待编排完成
- **THEN** 控制台输出 SHALL NOT 含 `Connection established` / `Started server session` 等探活会话日志，文件中这些行 SHALL 为 DEBUG 级别，5 个业务端口 SHALL 全部 OPEN，按精确 pid 停止后不残留进程
- **AND THEN** `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿
