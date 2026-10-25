# inbound-connection-peer-typing Specification

## Purpose
TBD - created by archiving change type-inbound-connection-by-registe. Update Purpose after archive.
## Requirements
### Requirement: 承载服务器间流量的监听端口 SHALL 固定其入站发送方

CentralServer SHALL 为 SceneServer 与 GateServer 各开一个服务器间监听端口（对齐 C++
`CSKernelCfg.xml` 的 `SSPort` / `GSPort`），每个端口的入站 `ServerSession` SHALL 固定一个
`MessagePeer`。入站发送方判定 SHALL 按优先级：端口固定值 > 连接登记值 > 候选列表。
同值不同义的消息（8193 / 8194）SHALL 因端口不同而命中各自的 handler。

#### Scenario: SS 端口上的 8194 走 SS 语义
- **WHEN** SceneServer 连 SSPort 并发 `SSToCS.AskRegiste`(8194)
- **THEN** SHALL 命中 `(SS, 8194)` 的 handler，回 `CSToSS.AskRegisteRet`
- **AND** SHALL NOT 命中 `(GS, 8194)`

#### Scenario: GS 端口上的 8193 走 GS 语义
- **WHEN** GateServer 连 GSPort 并发 `GSToCS.AskPing`(8193)
- **THEN** SHALL 命中 `(GS, 8193)` 的 handler，回 `CSToGS.AskPing`
- **AND** 将来 SS→CS 的 8193 走 SS 端口时 SHALL 命中 `(SS, 8193)`，互不干扰

#### Scenario: 端口未固定时回退
- **WHEN** 某入站连接所在端口没有固定发送方
- **THEN** SHALL 按登记值或候选列表判定，行为与分端口前一致

