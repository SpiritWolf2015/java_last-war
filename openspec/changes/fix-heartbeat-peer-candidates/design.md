## Context

`MessageHandlerManager` 按 `(peer, msgId)` 两级索引注册 handler（`handlersByPeer`），
peer 由 `resolvePeer(handler)` 决定：优先 `@MessageHandler(peer=...)`，否则回退
`SimpleMessageHandler.getMessagePeer()`（默认 `GS`）。

入站 TCP 连接不带对端类型标记，因此 `ServerSession` 查询 handler 时必须按"本服务器可能承载的
发送方候选顺序"依次查表——`inboundPeerCandidates()` 返回 `INBOUND_PEER_CANDIDATES` 中按
`serverType` 配置的列表，`findHandler` 取首个命中，不回退。

当前配置（`ServerSession.java:90-99`）：

| serverType | 候选 |
|---|---|
| GATE_SERVER | [GC] |
| LOGIN_SERVER | [GC] |
| BALANCE_SERVER | [GC] |
| ROBOT_CLIENT | [GC] |
| CENTRAL_SERVER | [GS, SS] |
| SCENE_SERVER | [GS, CS] |

login / balance 被归为"只接客户端"一类，但 `ServerConnectionManager` 的服务器间心跳是发给
它们监听端口的 GS 流量，所以 8193 落在 GC 表里查不到。

`ServerHeartbeatRequestHandler` 的 `serverTypes` 已包含 `LOGIN_SERVER` 与 `BALANCE_SERVER`，
启动日志也确认注册成功（`Registered message handler: ServerHeartbeatRequestHandler ... for server: LoginServer`），
所以问题不在注册，而在查询侧的候选列表。

## Goals / Non-Goals

**Goals：**
- login / balance 收到 8193 后正常回 24577，`ServerConnectionManager` 打印
  `Received heartbeat pong from login/balance server`。
- 消除这两条链路每次心跳的 ERROR 日志。
- 让 login / balance 具备处理 GS 命名空间消息的能力（为后续服务器间消息留通路）。

**Non-Goals：**
- 不改 `ServerHeartbeatRequestHandler` 的 peer 与注册方式。
- 不给 GATE_SERVER / ROBOT_CLIENT 加 GS 候选（二者当前确实不承载服务器间流量，避免无依据扩面）。
- 不改 `findHandler` 的"首选命中即返回"语义。
- 不动 `ServerConnectionManager` 的心跳发送逻辑。

## Decisions

**决策 1：候选改为 `[GC, GS]` 而非 `[GS, GC]`。**
理由：GC 是 login / balance 的主流量（客户端登录、服务器列表），保持其为首选可确保
GC 与 GS 命名空间出现同值 msgId 时，仍优先按客户端语义分发——与 `findHandler` 注释
"首选值与历史行为一致"一致，不引入行为跳变。

**决策 2：限定只改 login / balance 两项。**
理由：gate / robot 当前无服务器间入站流量证据；central / scene 已含 GS 且工作正常。
按需最小改动，避免为假设场景扩面。

**决策 3：不改 handler 的 peer 声明来"迁就"候选列表。**
理由：`GSToCS.AskPing` 的发送方在 proto 里就是 GS，把 handler 改成 GC 会让注册表语义失真，
与 `message-peer-routing` spec 的"peer 与 proto 前缀一一对应"要求冲突。

## Risks / Trade-offs

- **风险**：若 login / balance 的 GC 命名空间下已注册与某 GS msgId 同值的 handler，
  GC 优先会屏蔽 GS 的那个——即"回退永不生效"。
  **缓解**：已核查 `login-server` 与 `balance-server` 源码中不存在 msgId 8193 的 GC handler；
  实施时以启动日志的 handler 注册清单复核 GC 表，确认 8193 无占用。
- **风险**：加宽候选后，未来新增 GS handler 会静默生效，可能掩盖漏配。
  **缓解**：`checkNoConflict` 的 fail-fast 仍在，且 `findHandler` 命中即返回，行为可预期。

## Migration / Rollback

无数据迁移。回滚即将两项候选改回 `List.of(GC)`。
