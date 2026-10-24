## Why

上一版本 proposal 的方向是"把 LoginServer / BalanceServer 的入站发送方候选扩成 `[GC, GS]`，让它们能应答 8193"。
查完 C++ 原件后确认**这个方向是在给一个 C++ 不存在的行为补洞**，本 proposal 改为按 C++ 设计完整对齐。

### C++ 服务器间心跳的实际设计（三条链路，无第四条）

1. **GateServer → CentralServer**：`CGSKernel::CheckCSConnect()`（`cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:119-127`）
   周期发 `GSToCS::Asking`（8193 = `eMsgToCSFromGS_AskPing`）；
   Central 侧 `CSKernel.cpp:165` 注册 → `CSKernel_MainThread.cpp:198-206 OnMsgFromGS_AskPing()`
   回 `CSToGS::AskPing`（24577 = `eMsgToGSFromCS_AskPingRet`）；
   Gate 侧 `GSKernel_MainThread_CSMsgHandler.cpp:34 OnMsgFromCS_AskPingRet()` 收尾。

2. **GateServer → SceneServer**：`CGSKernel::CheckSSConnect()`（`GSKernel_MainThread.cpp:132-147`）
   发 `GSToSS::AskPing`（**16385**，不是 8193）；Scene 回 `SSToGS::AskPingRet`（24577）；
   Gate 侧 `GSKernel_MainThread_SSMsgHandler.cpp:39 OnMsgFromSS_AskPingRet()` + `ResetPing()`。

3. **SceneServer → CentralServer**：`CSSWorkThreadMgr::CheckCSConnect()`（`cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:249-253`）
   发 `SSToCS::AskPing`（8193 = `eMsgToCSFromSS_AskPing`）；
   Central 侧 `CSKernel.cpp:168` → `CSKernel_MainThread.cpp:115-123 OnMsgFromSS_AskPing()`
   回 `CSToSS::PingRet`（16385）；Scene 侧 `BattleLogicThreadActor.cpp:39-43` 只记录往返耗时。

**LoginServer / BalanceServer 全程不参与服务器间心跳**：两个目录 grep `AskPing|ping|heartbeat` 零命中。
Gate 到 Balance 只有 `CGSKernel::ReportGsInfo()`（`GSKernel_MainThread.cpp:151-158`）每 2s 上报
`GSToBS::ReportAllClientInf`——负载上报，不是心跳。

### Java 现状偏离了三处

- `ServerConnectionManager.heartbeatTick()` 遍历 `connectionStatus` 里**所有已配置对端**，
  `sendHeartbeat()` 一律发 `buildHeartbeatPayload()`（`GSToCS.Asking`, 8193）——
  给 login / balance / scene / central 全发一遍。C++ 里 8193 只有 GS→CS 与 SS→CS 两个方向。
- 给 Scene 发的是 `GSToCS.Asking`，而 C++ 给 Scene 发的是 `GSToSS::AskPing`(16385)。
- 回包统一按 `CSToGS.AskPing` 解析（`handleHeartbeatResponse`），但 SS 回的是 `SSToGS::AskPingRet`。
- Java 完全没有 C++ 的第 3 条链路（SS→CS）。

### 现象

```
[nioEventLoopGroup-4-1] ERROR ServerSession - submitMessage error,No handler found for message: Unknown (ID: 8193) in session: 1001 for server: LoginServer
[nioEventLoopGroup-6-1] ERROR ServerSession - submitMessage error,No handler found for message: Unknown (ID: 8193) in session: 1001 for server: BalanceServer
```

每 30s × 2 条。上一版方案想通过扩候选消除它，但那会要求改写 `specs/message-peer-routing` 中
已归档的"Gate / Login / Balance / RobotClient → GC"这条 requirement（`specs/message-peer-routing/spec.md:43-46`），
与该 change 的 ADDED delta 并存后主 spec 自相矛盾。按 C++ 方向改造后**不需要动这张候选表**。

### 数值重叠（设计时必须先认清）

- **8193** 同时是 `GSToCS.AskPing`(GS→CS)、`SSToCS.AskPing`(SS→CS)、`GCToCS.AskLogin`(客户端登录)
- **16385** 同时是 `GSToSS.AskPing`(GS→SS)、`CSToSS.AskPingRet`(CS→SS)、`GCToSS.AskPingSS`(客户端 ping)
- **24577** 同时是 `CSToGS.AskPing`(CS→GS)、`SSToGS.AskPingRet`(SS→GS)

C++ 靠"会话类型"区分（GS session / SS session / GC session），不靠 msgId。
Java 侧对应机制是 `(peer, msgId)` 分表 + 入站候选列表——所以心跳 handler 必须按方向拆开注册，
不能沿用现在这种"一个 handler 挂在 CENTRAL/LOGIN/BALANCE/SCENE 四种 serverType 上"的写法。

## What Changes

- `common/.../connection/ServerConnectionManager`
  - `sendHeartbeat(serverType)` 按对端类型分流：`CENTRAL_SERVER` 发 `GSToCS.Asking`(8193)；
    `SCENE_SERVER` 发 `GSToSS.AskPing`(16385)；`LOGIN_SERVER` / `BALANCE_SERVER` **不发心跳**。
  - `handleHeartbeatResponse` 按来源选类型解析：CS 回包按 `CSToGS.AskPing`、SS 回包按 `SSToGS.AskPingRet`（同值 24577）。
- `common/.../heartbeat/ServerHeartbeatRequestHandler`
  - 拆为按方向注册的两类：GS→CS 的 8193（peer=GS，serverType=CENTRAL_SERVER）与
    GS→SS 的 16385（peer=GS，serverType=SCENE_SERVER）；不再向 LOGIN/BALANCE 注册。
- `scene-server`：补齐 C++ 第 3 条链路——`SSToCS::AskPing`(8193) 发往 CentralServer，
  并登记 `CSToSS::PingRet`(16385) 的回包处理（只记录往返耗时，对齐 `BattleLogicThreadActor.cpp:39-43`）。
- **不改** `ServerSession.INBOUND_PEER_CANDIDATES`：Login / Balance 保持 `[GC]`，
  `specs/message-peer-routing` 无需修订，与已归档 change 的冲突自然消失。

## Capabilities

### New Capabilities

- `server-to-server-heartbeat`：服务器间心跳的链路与协议约束——
  SHALL 只有 GS→CS（8193 / 回 24577）、GS→SS（16385 / 回 24577）、SS→CS（8193 / 回 16385）三条；
  LoginServer / BalanceServer SHALL NOT 参与；心跳消息 SHALL 按 (发送方 namespace, msgId) 分方向注册 handler。

### Modified Capabilities

（无——本方案刻意不动 `message-peer-routing`，避免与已归档的 `2026-10-24-server-session-inbound-peer-candidates` 冲突。）
