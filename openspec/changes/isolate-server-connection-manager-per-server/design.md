## Context

`ServerConnectionManager` 现在是 `@Component`（:40），字段里持有：

- `connectionPools: ConcurrentHashMap<ServerType, ConnectionPool>`（按**远端**类型聚合）
- `connectionStatus` / `fsms` / `serverConfigs` / `onConnectedCallbacks`（同样按远端类型聚合）
- `serverMessageHandlers`（上一个 change 已改成按本地服务器身份的 map）
- `workerGroup = new NioEventLoopGroup()`（:138）
- `scheduler = VirtualExecutors.newVirtualScheduledExecutor("server-conn-scheduler")`（:117）

注入方：

- `NacosAwareConnector:29-30`（基类，`CentralServerConnector` / `GateServerConnector` /
  `SceneServerConnector` 三个子类继承自它）
- `GateNettyServer:49`、`BattleService`、`SceneCfgSyncService`、`BattleMessageService`
- 8 处通过 `getConnectionManager()` 间接使用

独立部署时每进程一个角色，语义正确；all-in-one 下一个实例服务五个角色，于是"本地身份"这个维度丢失了。

## Goals / Non-Goals

**Goals：**

- 每个服务器角色一份实例，连接与状态按角色隔离。
- all-in-one 与独立部署的行为一致（同一份类，只是实例数不同）。
- 多实例不导致线程数成倍膨胀，且关闭时能优雅释放。

**Non-Goals：**

- 不改心跳协议、不改服务注册/发现逻辑、不改 `ServerConnectionManager` 的连接与重连算法。
- 不抽接口、不搞继承体系（各角色的连接管理行为目前完全一致）。
- 本 change 不解决"入站连接如何知道对端是 GS 还是 SS"——那是配套 change
  `type-inbound-connection-by-registe` 的事（即使实例拆开，acceptor 仍不知道对端身份）。

## Decisions

**决策 1：同一份类按角色各实例化一份，不抽接口也不继承。**

理由：五个角色对连接管理的诉求目前完全相同（建连、心跳、重连、发消息）。
抽接口只在行为开始分化时才划算，现在抽会凭空多一层抽象和各角色空实现。
用户提出的"不继承、直接各服务器引用 `ServerConnectionManager` 类逻辑"即此方案。

**决策 2：共享 `EventLoopGroup`，并把 `shutdown()` 挂到 `@PreDestroy`。**

理由：`new NioEventLoopGroup()` 默认线程数 = `2 × CPU`。all-in-one 下从 1 份变 5 份，
线程数会翻几倍（8 核机器即 16 → 80），而这类连接上的流量极小（30s 一次心跳 + 少量业务包）。
做法：新增一个进程级共享的 `EventLoopGroup` bean（或 `static` 持有），各实例构造时注入；
若注入缺失则回退 `new NioEventLoopGroup(1)`，保证最坏情况也只有 1 线程/实例。
共享组由共享 bean 自己负责关闭，各实例的 `@PreDestroy` 只关自己的连接与 scheduler，不关共享组（区分 ownership）。
另外现有 `shutdown()`（:832）没有任何生命周期回调调用它，本次一并补上 `@PreDestroy`
——这是既有缺陷，不是多实例引入的。

**决策 3：scheduler 保持每实例一份，不共享。**

理由：它走 `VirtualExecutors.newVirtualScheduledExecutor`，是虚拟线程调度器，
创建成本与占用远低于平台线程池；每实例独立反而让日志里的线程名可区分
（建议名字带角色前缀，如 `gate-server-conn-scheduler`）。

**决策 4：注入方式用子类构造器 + `@Qualifier`，基类不再字段注入。**

理由：`NacosAwareConnector` 在 common 里，无法写死某个 qualifier；
把 `connectionManager` 改成由子类通过构造器传入（基类留抽象取值方法或 protected final 字段），
各模块在自己的 `@Bean`/`@Component` 上标注 `@Qualifier("xxxConnectionManager")`，职责清晰。
all-in-one 以 `--spring.main.allow-bean-definition-overriding=false` 启动，bean 名必须互不重复。

## Risks / Trade-offs

- **风险**：实例变多后，每份都有自己的心跳定时任务，all-in-one 日志里会出现多条
  `Sent heartbeat ping ...`（每个角色一条）。
  **缓解**：这是期望行为（本来就应有 gate→central、gate→scene、scene→central 多条）；
  用带角色前缀的线程名/日志前缀区分。
- **风险**：共享 `EventLoopGroup` 时，若某实例误关共享组会连带打掉其他实例的连接。
  **缓解**：共享组由独立 bean 持有并只在它自己的 `@PreDestroy` 关闭；实例的 `shutdown()`
  只关 `scheduler`、连接池与自己的回调。
- **风险**：`getConnectionManager()` 的 8 处调用可能在新拓扑下拿到"别的角色"的实例。
  **缓解**：实施时逐一核对归属，必要时把方法下沉到对应角色的 connector 并加断言/单测。

## Migration / Rollback

无数据迁移。回滚即恢复 `@Component` 单例（会重新出现连接池/心跳/处理器跨角色共享的问题）。
