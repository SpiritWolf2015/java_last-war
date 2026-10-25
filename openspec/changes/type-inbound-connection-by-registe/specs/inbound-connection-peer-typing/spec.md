## ADDED Requirements

### Requirement: 服务器间入站连接 SHALL 由 AskRegiste 登记确定 MessagePeer

服务器间入站连接建立后，对端 SHALL 发送对应的 `AskRegiste`（GS→CS 用 `GSToCS.AskRegiste` 8194、
GS→SS 用 `GSToSS.AskRegiste`、SS→CS 用 `SSToCS.AskRegiste`）；
acceptor SHALL 把登记到的 `MessagePeer` 记在该连接上，后续消息 SHALL 按登记的 peer 路由。
未登记的连接 SHALL 回退到 `INBOUND_PEER_CANDIDATES` 候选列表。

#### Scenario: GS 登记后 8193 走 GS 表
- **WHEN** 一条入站连接登记为 GS，随后收到 8193
- **THEN** SHALL 命中 `(GS, 8193)` 的 handler，SHALL NOT 命中 `(SS, 8193)`

#### Scenario: SS 登记后 8193 走 SS 表
- **WHEN** 一条入站连接登记为 SS，随后收到 8193
- **THEN** SHALL 命中 `(SS, 8193)` 的 handler，SHALL NOT 回退到 `(GS, 8193)`

#### Scenario: 未登记连接回退候选
- **WHEN** 一条入站连接尚未完成登记
- **THEN** SHALL 按 `INBOUND_PEER_CANDIDATES` 的顺序查找，行为与登记前一致

## MODIFIED Requirements

### Requirement: 入站连接 SHALL 按服务器类型的发送方候选列表查找
（修订为：候选列表是**未登记连接**的兜底判定依据。）

ServerSession 处理的入站连接 SHALL 优先使用连接在 `AskRegiste` 阶段登记到的 `MessagePeer` 查表；
**未登记时** SHALL 按本服务器类型取得有序的发送方候选列表，并按顺序查找首个命中的 handler：
Gate / Login / Balance / RobotClient → GC；CentralServer → GS 然后 SS；SceneServer → GS 然后 CS。
首选发送方未命中时 SHALL 继续按后续候选查找，SHALL NOT 直接判定为无 handler。

（修订原因：候选列表只能表达"这个端口可能来哪些发送方"，无法表达"这条连接的对端是谁"；
8193 在 GS→CS 与 SS→CS 两个方向同值不同义，仅靠候选会永远命中排在前面的 GS。
与 C++ `ICSGSInfo` / `ICSSSInfo` 两种会话类型的做法对齐。）
