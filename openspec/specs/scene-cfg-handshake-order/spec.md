# scene-cfg-handshake-order Specification

## Purpose

保证场景服与中央服的配置握手在 Netty handler 注册表就绪后发起，使 CS 回推的全量配置能按 `(namespace, msgId)` 查到唯一归属并被正确路由。

## Requirements

### Requirement: 配置握手 SHALL 在 Netty handler 注册表就绪后发起

`SceneCfgSyncService.init()` SHALL 在 `nettyServer.start()` 之后调用，使 CS 回推的 `CSToSS` 配置消息能被 `owns()` 按 `MessagePeer.CS` 查到唯一归属。

#### Scenario: 启动顺序与源码锁

- **WHEN** 检查 `SceneRuntimeBootstrap` 的装配顺序
- **THEN** `cfgSyncService.init()` SHALL 位于 `nettyServer.start()` 之后且各出现一次，源码锁 SHALL 以真红验证顺序回退即失败
- **AND THEN** SHALL NOT 改 `routeServerMessage` 的唯一归属判定或 `owns()` 的注册表查询口径

### Requirement: CS 下发的全量配置 SHALL 被正确路由

22 个配置 msgId SHALL 路由到对应的 `Notify*CfgList` handler，SHALL NOT 被 `No server owns message` 丢弃。

#### Scenario: 单进程启动

- **WHEN** 以 `ALL_IN_ONE` 启动并等待编排完成
- **THEN** 日志 SHALL NOT 含 `No server owns message ... (source: central)`，SHALL 出现 `[SceneCfgSync] sent AskAllCfgList`，5 个业务端口 SHALL 全部 OPEN，按精确 pid 停止后不残留进程
- **AND THEN** `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步与 `openspec validate` SHALL 全绿
