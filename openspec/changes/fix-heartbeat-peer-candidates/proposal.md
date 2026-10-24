## Why

`ServerConnectionManager` 每 30s 向 login / balance / scene / central 四个对端各发一次
服务器间心跳 `GSToCS.AskPing`(8193)，对端收到后应回 `CSToGS.AskPingRet`(24577)。
all-in-one 启动日志显示只有一半成功：

```
[vt-scheduler-server-conn-scheduler] Sent heartbeat ping to login server
[vt-scheduler-server-conn-scheduler] Sent heartbeat ping to balance server
[vt-scheduler-server-conn-scheduler] Sent heartbeat ping to scene server
[vt-scheduler-server-conn-scheduler] Sent heartbeat ping to central server
[nioEventLoopGroup-12-1] Submitted message ServerHeartbeatRequestHandler (ID: 8193) ... for server: SceneServer
[nioEventLoopGroup-8-1]  Submitted message ServerHeartbeatRequestHandler (ID: 8193) ... for server: CentralServer
[nioEventLoopGroup-4-1] ERROR ServerSession - submitMessage error,No handler found for message: Unknown (ID: 8193) in session: 1001 for server: LoginServer
[nioEventLoopGroup-6-1] ERROR ServerSession - submitMessage error,No handler found for message: Unknown (ID: 8193) in session: 1001 for server: BalanceServer
[nioEventLoopGroup-2-1] Received heartbeat pong from central server
[nioEventLoopGroup-2-2] Received heartbeat pong from scene server
```

根因在 `common/.../handler/ServerSession.java:90-99` 的 `INBOUND_PEER_CANDIDATES`：
`LOGIN_SERVER` 与 `BALANCE_SERVER` 的入站发送方候选只有 `GC`，而
`ServerHeartbeatRequestHandler` 处理的是 `GSToCS.AskPing`，注册在 `GS` 命名空间下
（`resolvePeer` 取 `@MessageHandler(peer=...)`，该类沿用默认 `GS`）。
`findHandler(8193, [GC])` 只查 GC 表 → 未命中 → 不回 pong。
`CENTRAL_SERVER` / `SCENE_SERVER` 的候选含 `GS`，故正常。

后果不只是日志噪音：

1. **心跳单向断裂**：对 login/balance 的心跳永不回包，`ServerConnectionManager` 侧的
   连接健康判定（超时剔除、重连）拿不到正向反馈，等价于这两条链路长期处于"探测无响应"状态。
2. **每次心跳都打 ERROR**：30s × 2 条 = 每分钟 4 条 ERROR，淹没真实异常。
3. **同类消息会一起失效**：任何注册在 `GS` 命名空间、发给 login / balance 的服务器间消息，
   都会因为候选列表不含 `GS` 而被丢弃——8193 只是当前唯一被实际发送的那一类。

## What Changes

- `ServerSession.INBOUND_PEER_CANDIDATES` 中 `LOGIN_SERVER` 与 `BALANCE_SERVER` 的候选
  由 `List.of(GC)` 改为 `List.of(GC, GS)`：GC 仍为首选（保持历史行为与 GC 客户端语义优先），
  GS 作为回退，只在 GC 表未注册该 msgId 时才命中。
- 同步更新该常量的注释，说明 login / balance 的监听端口同样承载服务器间（GS）流量。
- 不改 `ServerHeartbeatRequestHandler` 的 `peer` 声明（8193 在 proto 中确为 `GSToCS`，GS 是正确归属）。
- 不改 `CENTRAL_SERVER` / `SCENE_SERVER` / `GATE_SERVER` / `ROBOT_CLIENT` 的候选。

## Capabilities

### New Capabilities

（无。）

### Modified Capabilities

- `message-peer-routing`：修正入站发送方候选的覆盖范围——承载服务器间流量的监听端口，
  其候选列表 SHALL 包含该流量实际使用的发送方。
