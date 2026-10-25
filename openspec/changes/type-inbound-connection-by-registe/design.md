## Context

`ServerSession.inboundPeerCandidates()`（:108）按**本服务器类型**返回候选，
`findHandler(messageId, candidates)` 取首个命中且不回退。这套机制解决的是"端口上会来多种发送方"，
但解决不了"同一条连接上来了两种同值消息该怎么分"——它压根不知道对端是谁。

C++ 的对应机制是会话类型：

- `CSKernel.cpp:164` `GSToCS::eMsgToCSFromGS_AskRegiste` → `OnMsgFromGS_AskRegiste`
  （`CSKernel_MainThread.cpp:128`）→ 后续该会话上的消息走 `m_GSMsgHandlerMap`
- `CSKernel.cpp:168` `SSToCS::eMsgToCSFromSS_AskPing` → `OnMsgFromSS_AskPing`（:115）
  → 走 `m_SSMsgHandlerMap`

即：**先登记、后分派**，两张 handler 表按会话类型分开，不需要候选猜测。

Java 现在的登记覆盖：

| 方向 | 登记消息 | Java 状态 |
|---|---|---|
| GS → SS | `GSToSS.AskRegiste` | ✅ `GateServerConnector.java:59-72` |
| SS → CS | `SSToCS.AskRegiste` | ✅ `SsAskRegisteHandler.java` |
| GS → CS | `GSToCS.AskRegiste`(8194) | ❌ gate 未发、central 无 handler |

## Goals / Non-Goals

**Goals：**

- 补齐 GS→CS 登记，让 CentralServer 能区分 GS 会话与 SS 会话。
- `ServerSession` 入站路由优先使用登记到的 peer，未登记时回退候选列表。
- 让同值不同义的 8193（GS→CS / SS→CS）在同一台 CentralServer 上不再误投。

**Non-Goals：**

- 不改心跳协议与消息内容（8193/16385/24577 保持 C++ 取值）。
- 不改 `INBOUND_PEER_CANDIDATES` 的取值（只把它降级为兜底）。
- 不实现 C++ 的 `AskRegisteRet` 里 `ssinfo` 那套 SS 列表下发（当前没有对应消费方）。
- 不改客户端（GC）链路的判定。

## Decisions

**决策 1：登记结果记在 channel 属性上，路由时优先取。**

理由：`ServerSession` 已经用 `ServerAttributes.SESSION_ID` 之类的 channel 属性做过同样的事
（`SimpleLoginHandler` 里 `ctx.channel().attr(...SESSION_ID).get()`），沿用同一机制成本最低，
且天然按连接隔离——配合 `isolate-server-connection-manager-per-server` 后每条连接一个身份，正好。

**决策 2：候选列表保留为兜底，不删除。**

理由：登记发生在连接建立后的一个 RTT 内，这期间可能有消息到达（例如 gate 建连后立刻发 ReportGCMsg）；
另外部分对端（如尚未改造的链路）可能永不登记。直接删掉候选列表会让这些消息全部变成
`No handler found`。取值保持不变，只在有登记时让登记优先。

**决策 3：GS→CS 登记沿用 C++ 的 `GSToCS::AskRegiste`(8194)，不新造消息。**

理由：proto 里已经存在（`GSToCS.proto:12`），字段与 `GSToSS.AskRegiste` 同构；
C++ 的 `OnMsgFromGS_AskRegiste` 就是用它。自造消息会与 C++ 协议分叉。

**决策 4：`AskRegisteRet` 只回最小字段（registe / curtime），不下发 ssinfo。**

理由：C++ 在 `CSToGS::AskRegisteRet` 里带 `ssinfo`（`CSKernel_MainThread.cpp:175-189`），
Java 侧目前没有消费方；先给最小可用回包，将来需要再补，避免引入无用的数据结构。

## Risks / Trade-offs

- **风险**：登记前到达的消息仍走候选，可能与登记后的判定不一致。
  **缓解**：登记在建连回调里立即发送（与现有 `GSToSS.AskRegiste` 同一时机）；
  且这些消息多为 `ReportGCMsg` 等 GC 语义消息，走 GC 候选本就是对的。
- **风险**：`ServerSession` 多了"先查登记"的分支，若登记到错误的 peer 会系统性误投。
  **缓解**：登记只在收到合法 `AskRegiste` 时写入，并加单测锁定"登记 GS 后 8193 走 GS 表、
  登记 SS 后 8193 走 SS 表"。
- **风险**：`message-peer-routing` 已写入主 spec 的候选取值需要同步改为"兜底"表述。
  **缓解**：本 change 带该 capability 的 MODIFIED delta，归档时由 CLI 合入。

## Migration / Rollback

无数据迁移。回滚即去掉登记写入，路由自动回退到候选列表（行为回到改动前）。
