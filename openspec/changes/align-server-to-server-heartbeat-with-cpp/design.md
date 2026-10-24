## Context

### C++ 服务器间心跳：三条链路，全部由 GateServer / SceneServer 发起

1. **GS → CS**：`CGSKernel::CheckCSConnect()`（`cpp_lastwar/GateServer/GSKernel/GSKernel_MainThread.cpp:119-127`）
   周期发 `GSToCS::Asking`（8193，`eMsgToCSFromGS_AskPing`）；
   Central 侧 `CSKernel.cpp:165` → `CSKernel_MainThread.cpp:198-206 OnMsgFromGS_AskPing()`
   回 `CSToGS::AskPing`（24577）；Gate 侧 `GSKernel_MainThread_CSMsgHandler.cpp:34` 收尾。

2. **GS → SS**：`CGSKernel::CheckSSConnect()`（`GSKernel_MainThread.cpp:132-147`）
   发 `GSToSS::AskPing`（**16385**）；Scene 回 `SSToGS::AskPingRet`（24577）；
   Gate 侧 `GSKernel_MainThread_SSMsgHandler.cpp:39 OnMsgFromSS_AskPingRet()` 并 `ResetPing()`。

3. **SS → CS**：`CSSWorkThreadMgr::CheckCSConnect()`（`cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:249-253`）
   发 `SSToCS::AskPing`（8193，`eMsgToCSFromSS_AskPing`）；
   Central 侧 `CSKernel.cpp:168` → `CSKernel_MainThread.cpp:115-123 OnMsgFromSS_AskPing()`
   回 `CSToSS::PingRet`（16385）；Scene 侧 `BattleLogicThreadActor.cpp:39-43` 只记录往返耗时。

LoginServer / BalanceServer 不参与：目录内 grep `AskPing|ping|heartbeat` 零命中；
Gate→Balance 只有 `ReportGsInfo()` 每 2s 的 `GSToBS::ReportAllClientInf`（`GSKernel_MainThread.cpp:151-158`），是负载上报不是心跳。

### Java 现状

- `ServerConnectionManager.heartbeatTick()` 遍历 `connectionStatus` 的**全部对端**，
  `sendHeartbeat()` 一律发 `buildHeartbeatPayload()`（`GSToCS.Asking` 8193）。
- `ServerHeartbeatRequestHandler` 一个 handler 挂在 CENTRAL / LOGIN / BALANCE / SCENE 四种 serverType，
  peer 沿用默认 GS，统一回 `CSToGS.AskPing`(24577)。
- `handleHeartbeatResponse()` 统一按 `CSToGS.AskPing` 解析。
- 没有 SS→CS 这条链路。

结果：scene / central 能回（日志可见 pong），login / balance 因入站候选只有 `[GC]` 查不到 GS 表的 8193，
每 30s 两条 `No handler found for message: Unknown (ID: 8193)`。

### 数值重叠（本设计的硬约束）

| 数值 | 同时是 |
|---|---|
| 8193 | `GSToCS.AskPing`(GS→CS)、`SSToCS.AskPing`(SS→CS)、`GCToCS.AskLogin`(客户端登录) |
| 16385 | `GSToSS.AskPing`(GS→SS)、`CSToSS.AskPingRet`(CS→SS)、`GCToSS.AskPingSS`(客户端 ping) |
| 24577 | `CSToGS.AskPing`(CS→GS)、`SSToGS.AskPingRet`(SS→GS) |

C++ 靠"会话类型"（GS session / SS session / GC session）区分；Java 的等价机制是
`MessageHandlerManager` 的 `(peer, msgId)` 分表 + `ServerSession` 入站候选列表。
因此心跳 handler 必须**按方向拆开注册**，不能一个 handler 覆盖多种来源。

## Goals / Non-Goals

**Goals：**

- 心跳链路与协议完全对齐 C++：GS→CS(8193/24577)、GS→SS(16385/24577)、SS→CS(8193/16385)。
- LoginServer / BalanceServer 不再收到服务器间心跳。
- 消除每 30s 两条 `No handler found` ERROR。
- 每条心跳消息按 (发送方 namespace, msgId) 分方向注册，能容忍上表的数值重叠。

**Non-Goals：**

- 不改 `ServerSession.INBOUND_PEER_CANDIDATES`，不改 `specs/message-peer-routing`。
- 不改客户端 ping（`GCToSS.AskPingSS` 16385，经 Gate 转发）与 `AskPingSSHandler`。
- 不引入 C++ 没有的心跳超时剔除策略（`ResetPing` / `ConnectionFsm` 行为保持现状）。

## Decisions

**决策 1：`sendHeartbeat` 按对端类型分流——CENTRAL 发 8193、SCENE 发 16385、LOGIN/BALANCE 不发。**

理由：直接对应 C++ 的 `CheckCSConnect()` 与 `CheckSSConnect()` 两条独立函数，二者发的就是两个不同的消息。
login / balance 不发心跳后，其链路健康仍由 TCP 断线检测 + `ConnectionFsm` 重连兜底，与 C++ 一致——
C++ 里这两条连接同样没有心跳。

**决策 2：回包按来源选择解析类型（CS → `CSToGS.AskPing`，SS → `SSToGS.AskPingRet`，同为 24577）。**

理由：两者数值相同但属于不同 proto；当前统一按 `CSToGS.AskPing` 解析虽然字段（time）恰好兼容，
但属于隐式耦合。按来源显式选类型后，将来任一侧加字段都不会互相污染。

**决策 3：心跳 handler 按方向拆分，不再一个 handler 覆盖 4 种 serverType。**

- GS→CS 的 8193：peer=GS，serverType=CENTRAL_SERVER，回 `CSToGS.AskPing`(24577)
- SS→CS 的 8193：peer=SS，serverType=CENTRAL_SERVER，回 `CSToSS.PingRet`(16385)
  —— 这两个同值不同义，正是 C++ `OnMsgFromGS_AskPing` 与 `OnMsgFromSS_AskPing` 的区分方式，靠 peer 分表共存。
- GS→SS 的 16385：peer=GS，serverType=SCENE_SERVER，回 `SSToGS.AskPingRet`(24577)
- LOGIN_SERVER / BALANCE_SERVER 不注册心跳 handler。

**决策 4：补齐 SS→CS 链路（`SSToCS::AskPing` 8193 → `CSToSS::PingRet` 16385）。**

理由：C++ 的 `SSWorkThreadMgr::CheckCSConnect()` 有这条，Java 缺失。
Scene 侧收到回包只记录往返耗时（对齐 `BattleLogicThreadActor.cpp:39-43`），不参与连接健康判定。

**决策 5：不动 `INBOUND_PEER_CANDIDATES` 与 `message-peer-routing`。**

理由：上一版方案要扩 Login/Balance 候选，会与已归档 `2026-10-24-server-session-inbound-peer-candidates`
写入主 spec 的"Gate / Login / Balance / RobotClient → GC"冲突。按 C++ 方向改造后心跳根本不再发给
login / balance，候选表无需改动，主 spec 保持自洽。

## Risks / Trade-offs

- **风险**：停止给 login / balance 发心跳后，这两条链路少了一层主动探测。
  **缓解**：C++ 本来就没有；Java 侧 TCP 断线 + `ConnectionFsm` 重连仍在，行为与 C++ 等价。
- **风险**：GS→SS 心跳改用 16385 后，与客户端 ping `GCToSS::AskPingSS`(16385) 同值。
  **缓解**：客户端 ping 经 Gate 以 `GSToSS.ReportGCMsg` 转发进 Scene，不走服务器间直连；
  且两者 peer 不同（GS vs GC），`MessageHandlerManager` 分表可区分。
- **风险**：`ServerConnectionManager` 的 `HEARTBEAT_REQUEST_MSG_ID` / `HEARTBEAT_RESPONSE_MSG_ID`
  目前是单值常量，改造后需按对端取不同值。
  **缓解**：改为按 `ServerType` 查表（`Map<ServerType, MsgIdPair>`），与决策 1 的分流同一处收敛。

## Migration / Rollback

无数据迁移。回滚即恢复"统一发 8193 + 单一 handler"，会重新出现 8193 ERROR。
