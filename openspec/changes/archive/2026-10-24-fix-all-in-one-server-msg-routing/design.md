## Context

`ServerConnectionManager`（common，`@Component`）负责服务器间 TCP 连接池、心跳与重连，入站的服务器间消息
由 `handleServerMessage(ctx, sourceType, msg)` 交给 `serverMessageHandler` 回调。

独立部署时每个服务器一个 JVM，一个 `ServerConnectionManager` 只服务一个本地服务器身份，单槽位没有问题。
all-in-one 把五个服务器塞进同一个 Spring 上下文，于是：

1. 一个 `ServerConnectionManager` 实例被 Gate / Scene / Login / Balance 共用；
2. 到 CentralServer 的连接池按 `ServerType.CENTRAL_SERVER` 聚合，Gate 与 Scene 复用同一条物理连接，
   入站消息无法按 channel 区分归属；
3. 两个 `@PostConstruct` 抢同一个槽位，后注册者静默胜出。

客户端侧已有成熟的对应机制：`MessageHandlerManager` 按 `(MessagePeer, msgId)` 分表，
`ServerSession` 按本服务器类型的发送方候选列表查找。服务器间这一路缺的正是同一层"归属判定"。

## Goals / Non-Goals

**Goals：**

- 服务器间消息 SHALL 按 (发送方 namespace, msgId) 归属投递，与客户端消息分发同一判据。
- 归属 SHALL 唯一；歧义 SHALL 显式报错而非静默挑一个。
- Gate 与 Scene 在 all-in-one 下互不干扰；任何一方注册 SHALL NOT 影响另一方。

**Non-Goals：**

- 不拆分 `ServerConnectionManager` 为"每服务器身份一个实例"（改动面覆盖全部 connector 与连接池）。
- 不改动服务器间线格式、心跳与重连逻辑。
- 不改动 `MessageHandlerManager` 的分表/冲突检测逻辑。

## Decisions

**决策 1：以 (发送方 namespace, msgId) 查注册表判定归属，而不是"首个认领者消费"。**

理由：责任链本质上是"按注册顺序猜"，一旦两个服务器在同一 (namespace, msgId) 上都有 handler，先注册者会静默
吃掉消息——这与本次事故的成因（静默覆盖）是同一类错误，只是把覆盖点从注册阶段搬到了投递阶段。
归属判据必须与客户端消息分发一致：只有 (namespace, msgId) 二元组才是唯一键，因为不同 proto 命名空间的
msgId 数值段是重叠的。

**决策 2：`ServerMessageHandler` 拆成 `owns()` + `handle()` 两步。**

理由：归属判定必须是无副作用的查询，才能先收集全部归属者、判定唯一性、再一次性投递。
把"认领+处理"合成一步（返回 boolean 的 handle）无法在投递前知道是否存在多个归属者。

**决策 3：按本地服务器身份 `ServerType` 注册，同一身份重复注册幂等替换。**

理由：`GateNettyServer.setupServerMessageHandling()` 在启动时被调用两次（历史行为）。
若用列表追加，同一服务器会出现两次，进而在"多归属"判定里与自己冲突（伪冲突）。
按身份做 map 后天然幂等，日志也能看出"哪些本地服务器接了这条链路"。

**决策 4：0 个归属 / 多个归属均记 ERROR 且不投递。**

理由：与 `MessageHandlerManager.checkNoConflict()` 的 fail-fast 取向一致——宁可显式报错漏注册，
也不静默投给"看起来像"的那一个。历史日志中这两类情况当前均为 0 条，不会引入噪音。

**决策 5：移除 Gate 侧 8300（SS->CS CreateBattleResponse）兼容分支。**

理由：该分支在全部历史日志中从未触发（`grep 'Ignored SS->CS message in Gate'` = 0）；
归属路由下 8300 若真到达，会走"无归属"ERROR，反而是更诚实的信号。
保留它等于让 `owns()` 退回 msgId 白名单，与决策 1 冲突。

## Risks / Trade-offs

- **风险**：将来 Gate 与 Scene 在同一 (namespace, msgId) 都注册 handler 时，消息会被拒绝投递（ERROR）。
  **缓解**：这是有意的——歧义暴露出来由人解决（拆分为不同 msgId，或按本地服务器身份拆分
  `ServerConnectionManager`），而不是让系统静默选一个。ERROR 会列出冲突双方。
- **风险**：`owns()` 依赖 `MessageHandlerManager` 注册表，某服务器漏注册 handler 会表现为"无归属"丢弃。
  **缓解**：ERROR 会打印 msgId、来源与已注册的本地服务器列表。

## Migration / Rollback

无数据迁移。回滚即恢复单槽位 `setServerMessageHandler`（会重新引入登录回包被丢弃的问题）。
