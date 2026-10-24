## ADDED Requirements

### Requirement: 服务器的入站发送方候选 SHALL 覆盖该端口实际承载的全部发送方
`ServerSession.INBOUND_PEER_CANDIDATES` 为每种 `serverType` 配置的候选列表 SHALL 包含该服务器监听端口上实际会收到的所有发送方命名空间；承载服务器间流量的服务器 SHALL 将 `GS`（以及实际存在的其它服务器方命名空间）纳入候选。候选列表 SHALL 有序：主流量发送方在前、回退项在后，`findHandler` 取首个命中即返回，不回退。

#### Scenario: LoginServer 与 BalanceServer 可处理服务器间心跳
- **WHEN** `ServerConnectionManager` 向 login server 或 balance server 的监听端口发送 `GSToCS.AskPing`(8193)，且 `ServerHeartbeatRequestHandler` 已注册在该服务器的 GS 命名空间
- **THEN** `ServerSession` SHALL 查到该 handler，SHALL 回 `CSToGS.AskPingRet`(24577)，SHALL NOT 打印 `No handler found for message`

#### Scenario: 客户端命名空间优先于回退项
- **WHEN** 同一服务器的 GC 与 GS 命名空间都注册了某个同值 msgId
- **THEN** `findHandler` SHALL 返回 GC 命名空间下的 handler

#### Scenario: 未承载服务器间流量的服务器不扩面
- **WHEN** 为 GATE_SERVER 或 ROBOT_CLIENT 查找 GS 命名空间消息
- **THEN** 候选列表 SHALL 保持 `[GC]`，不因本变更而改变
