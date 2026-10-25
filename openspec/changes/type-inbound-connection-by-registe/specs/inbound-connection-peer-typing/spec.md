## ADDED Requirements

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
- **WHEN** 某入站连接所在端口没有固定发送方，且连接未登记
- **THEN** SHALL 按 `INBOUND_PEER_CANDIDATES` 查找，行为与分端口前一致

## MODIFIED Requirements

### Requirement: 入站连接 SHALL 按服务器类型的发送方候选列表查找
（修订为：候选列表是**端口未固定且连接未登记**时的兜底判定依据。）

ServerSession 处理的入站连接 SHALL 优先使用监听端口固定的 `MessagePeer`；
其次使用连接在 `AskRegiste` 阶段登记到的 `MessagePeer`；
两者都没有时 SHALL 按本服务器类型取得有序的发送方候选列表，并按顺序查找首个命中的 handler：
Gate / Login / Balance / RobotClient → GC；CentralServer → GS 然后 SS；SceneServer → GS 然后 CS。

（修订原因：候选列表只能表达"这个端口可能来哪些发送方"，无法表达"这条连接的对端是谁"；
8194 在 GS→CS 与 SS→CS 两个方向字段布局完全相同，单端口上不可区分——实测补一个
peer=GS 的 8194 handler 会抢走 SceneServer 的登记请求。对齐 C++ 的 SSPort / GSPort 双端口。）
