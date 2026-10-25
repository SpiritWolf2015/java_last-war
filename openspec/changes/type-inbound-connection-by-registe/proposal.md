## Why

服务器间消息里存在大量"同值不同义"：8193 同时是 `GSToCS.AskPing`(GS→CS)、`SSToCS.AskPing`(SS→CS)、
`GCToCS.AskLogin`(客户端登录)；16385 同时是 `GSToSS.AskPing`(GS→SS)、`CSToSS.AskPingRet`(CS→SS)、
`GCToSS.AskPingSS`(客户端 ping)。

Java 现在的入站判定靠 `ServerSession.INBOUND_PEER_CANDIDATES`（按**本服务器类型**给一组候选，
`findHandler` 取首个命中，已写进 `specs/message-peer-routing:43-46`）。这个机制的问题是：
**acceptor 不知道对端是谁**，只能猜。典型后果——CentralServer 上同时有 `(GS,8193)` 与 `(SS,8193)`
两个 handler 时，`findHandler(8193, [GS, SS])` 永远先返回 GS 的，SS→CS 的 8193 会被误投给
`GsToCsHeartbeatHandler` 并回一个错误的 `CSToGS.AskPing`。这正是 SS→CS 心跳（C++ 第 3 条链路）
在 Java 里做不出来的直接原因。

C++ 的解法是**登记**：对端连上来先发 `AskRegiste`，acceptor 据此建立会话类型——
`GSToCS::AskRegiste`(8194) → `CCSKernel::OnMsgFromGS_AskRegiste`
（`cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.cpp:164`、`CSKernel_MainThread.cpp:128`）建立
`ICSGSInfo`；`SSToCS::AskRegiste` 建立 `ICSSSInfo`。此后 8193 才能分派到
`OnMsgFromGS_AskPing`（`CSKernel.cpp:165`）与 `OnMsgFromSS_AskPing`（`CSKernel.cpp:168`）。

Java 现状缺一环：
- ✅ GS→SS 登记：`GateServerConnector.java:59-72` 发 `GSToSS.AskRegiste`
- ✅ SS→CS 登记：`central-server/.../handler/SsAskRegisteHandler.java`
- ❌ **GS→CS 登记缺失**：proto 里 `GSToCS.AskRegiste = 8194`（`GSToCS.proto:12`）已有，
  但 gate 没有发、central 没有 handler

（配套 change `isolate-server-connection-manager-per-server` 负责让 gate 与 scene 各持一条独立连接；
本 change 负责让 acceptor 认出每条连接对端的身份。两者缺一不可。）

## What Changes

- `gate-server`：连上 CentralServer 后发 `GSToCS.AskRegiste`(8194)
  （与现有 `GSToSS.AskRegiste` 对称，携带 gsid / 口令）。
- `central-server`：新增 GS 登记 handler，记录该连接的身份并回 `CSToGS.AskRegisteRet`。
- `common/.../handler/ServerSession`：连接完成登记后，把对端的 `MessagePeer` 记到 channel 属性上；
  入站路由**优先用登记到的 peer** 查表，未登记的连接才回退到 `INBOUND_PEER_CANDIDATES`
  （候选表退化为兜底，取值不变，`specs/message-peer-routing` 相应改为"未登记时的兜底"）。
- 不改心跳协议，不改各 `AskRegiste` 既有语义。

## Capabilities

### New Capabilities

- `inbound-connection-peer-typing`：服务器间入站连接 SHALL 由对端的 `AskRegiste` 登记确定
  `MessagePeer`，并记在连接上；后续消息 SHALL 按登记的 peer 路由。

### Modified Capabilities

- `message-peer-routing`：候选列表的定位由"唯一判定依据"调整为"未登记连接的兜底"，
  取值不变（Gate/Login/Balance/RobotClient → GC；Central → GS,SS；Scene → GS,CS）。
