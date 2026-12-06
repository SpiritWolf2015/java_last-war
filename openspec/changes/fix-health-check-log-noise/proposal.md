# Proposal（消除健康巡检探活日志刷屏）

## Why

`all-in-one` 运行日志（23:54:42–23:56:36 共 1745 行）里 **788 行（45%）** 是
`Connection established` / `Started server session` / `Connection closed` /
`Stopped ...` 这类会话生命周期日志，每 5 秒固定刷 10 条。

根因：`ServerHealthChecker` 每 5 秒对 5 个服做一次裸 TCP connect 后立即 close
（`ServerHealthChecker.java:68,164-189`，`checkTcpConnection` 自身的
`Health check for ... successful/failed` 已是 DEBUG）。服务端把这个短连接当成正常客户端会话，
由 `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `ServerSession`
打印 8 处 INFO 级别生命周期日志。

而 `all-in-one/src/main/resources/log4j2.xml` 的 `<Root level="debug">` 且 Console
与 RollingFile 均无 ThresholdFilter，DEBUG/INFO 全部输出到控制台与文件。
因此只把 INFO 降为 DEBUG 不足以消除控制台刷屏，还需给 Console 设 INFO 阈值。

## What Changes

- 把 8 处探活触发的会话生命周期日志从 `LOGGER.info` 改为 `LOGGER.debug`：
  `VirtualThreadNettyServer` 的 `Connection established` / `Connection closed`、
  `VirtualThreadServerFramework` 的 `Started/Stopped virtual thread session`、
  `ServerSession` 的 `Started/Stopped server session` 与
  `Started/Stopped message processing loop`。
- 给 `log4j2.xml` 的 `Console` appender 加 `ThresholdFilter level="info"`，
  控制台只输出 INFO 及以上；文件仍保留 DEBUG（按用户要求"改成 debug 级别日志"）。
- 新增源码锁：锁定这 8 处为 DEBUG、Console 阈值存在，回退即真红。
- 不改 `ServerHealthChecker` 的探活周期 / 语义、不改路由、proto 或线格式。

## Capabilities

### New Capabilities
- `health-check-log-level`：健康巡检探活触发的会话生命周期日志 SHALL 为 DEBUG 级别，
  控制台 SHALL NOT 被这类日志刷屏。

## Impact

- 改动面：`common` 3 个 `.java`、`all-in-one` 1 个 `.xml`、1 个新增测试，以及 openspec 产物。
- 验收：启动实测控制台 SHALL NOT 出现探活会话日志，文件中这些行 SHALL 为 DEBUG；
  5 服仍全部 OPEN，功能与状态检测不变。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。
