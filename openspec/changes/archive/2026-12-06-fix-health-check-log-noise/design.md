# Design（2026-12-06 · 消除健康巡检探活日志刷屏）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 刷屏量 | 本次运行 `logs/all-in-one-server.log` 1745 行中 788 行（45%）为 `Connection established/closed`、`Started/Stopped server session`、`Started/Stopped message processing loop`、`Started/Stopped virtual thread session`；每 5 秒 10 条 |
| 探活机制 | `ServerHealthChecker.start()` 用 `scheduler.scheduleAtFixedRate(new HealthCheckTask(this), 0, 5000, MILLISECONDS)`；`checkTcpConnection` 对 5 服 `new Socket()` → `connect(..., 3000)` → try-with-resources 立即 close；自身 `Health check for ... successful/failed` 已是 DEBUG |
| 服务端来源 | `VirtualThreadNettyServer.java:184` `Connection established`、`:197` `Connection closed`；`VirtualThreadServerFramework.java:102` `Started virtual thread session`、`:117` `Stopped virtual thread session`；`ServerSession.java:178` `Started server session`、`:199` `Stopped server session`、`:240` `Started message processing loop`、`:280` `Stopped message processing loop`，均为 `LOGGER.info` |
| 日志配置 | `all-in-one/src/main/resources/log4j2.xml`：`Console` 与各 `RollingFile` 只有 `PatternLayout`，无 ThresholdFilter；`<Root level="debug">` 且 `AppenderRef` 指向 `Console` + `AllInOneFile`；各子模块 `<Logger ... level="debug" additivity="false">` 同样指向 `Console` + 各自文件 |
| 结论 | 只降级别不够 —— Console 收 DEBUG，降级后仍会刷控制台；必须同时给 Console 设 INFO 阈值 |
| 连接结论 | `[CONN_FSM]` 全部 `connectSuccess`，健康巡检全部 successful；这是日志噪音而非连接失败 |
| 既有约束 | 日志消息模板 SHALL 用英文；注释用中文（`Java注释与日志语言规则.md`）；`log4j2.xml` 属 `源码与配置文件编码规则.md` 范围（UTF-8 无 BOM、保持行尾） |

## 决策

### D1 · 8 处会话生命周期 INFO → DEBUG

把上述 8 处 `LOGGER.info` 改为 `LOGGER.debug`，消息模板与参数逐字不变。
不改 `Stopped all sessions for server`（关闭路径）与 `processing thread interrupted`
（异常路径），它们不是探活刷屏来源。
SHALL NOT 改 `ServerHealthChecker` 的 5 秒周期、探活方式与 `UNHEALTHY` 状态更新。

### D2 · Console 加 INFO 阈值

在 `log4j2.xml` 的 `Console` appender 内加
`<ThresholdFilter level="info" onMatch="ACCEPT" onMismatch="DENY"/>`。
控制台只输出 INFO 及以上；`Root`/各 `<Logger>` 仍是 debug，DEBUG 继续写入各
RollingFile（符合"改成 debug 级别日志"，排查时仍可查文件）。
SHALL NOT 改 `Root level` 或 RollingFile 配置。

### D3 · 源码锁与验收

1. 新增定向测试：读 3 个 Java 源与 `log4j2.xml`，断言 8 处为 `LOGGER.debug`、
   无残留 `LOGGER.info("Connection established"/...)`、`Console` 含
   `ThresholdFilter level="info"`；回退即真红。
2. `python scripts/lastwar.py build` 重新生成 exec jar。
3. 带超时启动 `all-in-one` 并轮询 5 端口 SHALL 全部 OPEN；控制台输出 SHALL NOT
   含探活会话日志（`Connection established` 等），`all-in-one-server.log` 中这些行
   SHALL 为 `DEBUG` 级别；`No server owns message` / `[CONFIG ERROR]` /
   `UnsupportedClassVersionError` / `NoClassDefFoundError` 均为 0；按精确 pid 停止。
4. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
   `openspec validate` 全绿。

## Risks / Trade-offs

- **[可见性]** 所有连接（不只是探活）的会话生命周期日志在控制台不再显示，
  但文件中仍以 DEBUG 保留；排查时可查文件或临时调阈值。
- **[范围]** 不动探活机制本身；每 5 秒的 TCP 短连接仍存在，只是不再刷控制台。
- **[编码]** `log4j2.xml` 为 UTF-8 无 BOM，改动 SHALL 保持行尾不变。

## 架构原则对照

- 日志语言 / 编码规则：消息模板保持英文，注释中文，行尾不变。
- 冻结线格式 / 路由归属：零改动。

## 实施复核（2026-12-06）

| 项 | 实测 |
|---|---|
| 改动面 | 4 个既有文件 `9 insertions / 8 deletions`：3 个 common 源共 8 处 `LOGGER.info` → `LOGGER.debug`，`log4j2.xml` 的 `Console` 加 1 行 `ThresholdFilter`；消息模板与参数逐字不变。`log4j2.xml` 工作副本改前 / 改后均为纯 CRLF（135 CR / 135 LF → 136 CR / 136 LF），无编码与行尾噪音 |
| 源码锁 | 新增 `common/src/test/java/.../handler/HealthCheckLogLevelContractTest.java` 4 例：8 处 DEBUG + 无残留 INFO、Console 阈值 / Root debug / RollingFile 无阈值、探活 5000 ms 与 `UNHEALTHY` 不变、关闭 / 异常路径 INFO 不误改。真红：R1 把 `Started server session` 改回 INFO → `Failures: 1`；R2 删 Console 阈值 → `Failures: 1`；两次均自动恢复后绿灯 |
| 构建 | `python scripts/lastwar.py build`（`mvn clean install -DskipTests`）：root + 8 模块全部 SUCCESS，重新生成 `all-in-one-1.0.0-exec.jar` |
| 启动实测 | 带超时启动 `ALL_IN_ONE`，pid 18252；24 秒内 5 个业务端口（31001 / 40001 / 50001 / 60001 / 7001）全部 OPEN，再覆盖 4 个以上探活周期。控制台 662 行中 8 个探活模板命中 **0**；`logs/all-in-one-server.log` 新增 1094 行里探活会话日志 396 行**全为 DEBUG**、INFO 为 0；`No server owns message` / `[CONFIG ERROR]` / `UnsupportedClassVersionError` / `NoClassDefFoundError` 控制台与文件均为 0；按精确 pid 停止后 5 端口全 CLOSED，无残留 |
| 回归 | `mvn test` root + 8 模块 `BUILD SUCCESS`；`python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`；`openspec validate --changes` 1 passed / 0 failed，`--specs` 156 passed / 0 failed（2 条存量 Purpose 占位警告与本 change 无关） |
| 范围核对 | `ServerHealthChecker` 零改动（`scheduleAtFixedRate(..., 0, 5000)` 与 `ServerState.UNHEALTHY` 由源码锁锁定）；`Root level="debug"` 与各 `RollingFile` 零改动；`Stopped all sessions for server` 与 `processing thread interrupted` 仍为 INFO |

结论：D1 / D2 / D3 全部落地，控制台不再被探活日志刷屏，文件中仍以 DEBUG 保留，探活机制与状态检测语义不变。
