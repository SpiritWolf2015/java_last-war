## Why

`port-cs-ss-config-and-hero` 引入的 `SceneCfgSyncService`（commit `6c4b302`）在 `@PostConstruct` 里调用
`ServerConnectionManager.setServerMessageHandler(this::onServerMessage)`。而 `ServerConnectionManager` 是
`common` 里的 `@Component` **进程级单例**，只有一个 `serverMessageHandler` 槽位；`GateNettyServer` 在
`@PostConstruct` 里也往同一个槽位注册了自己的处理器。

all-in-one 下五个服务器共用一个 Spring 上下文、共用这一个 `ServerConnectionManager`，且到 CentralServer 的
连接池按 `ServerType.CENTRAL_SERVER` 聚合，Gate 与 Scene 实际复用同一条物理连接——入站消息无法按 channel
区分归属。注册互相覆盖（`GateNettyServer` 21:10:19.946 早于 `SceneCfgSyncService` 21:10:19.980，后者胜出），
于是 CentralServer 下发给 GateServer 的消息被投递到 **SceneServer** 的 `MessageHandlerManager`：

```
21:11:01.455 ERROR MessageHandlerManager - No handler found for message: 24581 (ns: CS) for Server: SceneServer
21:11:01.464 ERROR ... 24581
21:11:01.475 ERROR ... 24581
```

24581 = `CSToGS.OrderPostToGC`，CentralServer 的登录成功回包、`HeroList`、`NotifyCSHeroList` 全部由它承载。
三条被丢弃，Unity 客户端连上 GateServer 后收不到登录结果，只能维持心跳（每秒一条 16385）——"登录一直转圈"。
CentralServer 侧日志显示 `Sent login success response to Gate for user 1`，服务端"看起来"登录成功，
问题出在 Gate 侧的归属判定。独立部署（每服务器独立 JVM）不会触发，只有 all-in-one 会。

## What Changes

把服务器间消息的投递改成**与客户端消息分发同一套思路：以 (发送方 namespace, msgId) 为键判定归属**，
而不是靠注册顺序抢一个槽位。

- `common/.../connection/ServerConnectionManager`
  - `ServerMessageHandler` 接口改为 `boolean owns(sourceType, msgId)` + `void handle(...)`：
    归属查询与投递分离。
  - 单槽位 `serverMessageHandler` → `Map<本地服务器身份, ServerMessageHandler>`；
    `registerServerMessageHandler(ServerType self, handler)` 按本地身份注册，同一身份重复注册幂等替换。
  - 新增 `routeServerMessage(...)`：向每个已注册的本地服务器问 `owns()`，**唯一归属者**消费；
    0 个归属 -> ERROR 丢弃；多个归属 -> ERROR 拒绝投递（不静默挑一个）。
- `gate-server/.../GateNettyServer`：以 `GATE_SERVER` 身份注册；`owns()` 查
  `framework.getHandlerManager().getHandler(msgId, toPeer(sourceType))`，不再硬编码 24581/24579 白名单，
  也移除不再需要的 8300 兼容分支（该分支在历史日志中从未触发）。
- `scene-server/.../connection/SceneCfgSyncService`：以 `SCENE_SERVER` 身份注册；新增 `owns()`
  （AskRegisteRet 握手 + 注册表命中），`onServerMessage` 回归为纯粹的投递入口。
- 测试：`common` 新增 `ServerMessageRoutingTest`（唯一归属 / 注册顺序无关 / 无归属 / 多归属拒绝 /
  重复注册幂等，5 例）；`SceneCfgSyncServiceTest` 改为断言 `owns()`。

## Capabilities

### New Capabilities

- `server-to-server-message-handler-chain`：all-in-one（多服务器共用进程与连接）场景下，
  `ServerConnectionManager` 对服务器间消息的归属路由约束——SHALL 以 (发送方 namespace, msgId) 判定归属，
  SHALL 只在归属唯一时投递，SHALL NOT 按注册顺序挑第一个。

### Modified Capabilities

（无。）
