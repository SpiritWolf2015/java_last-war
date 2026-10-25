## Why

`ServerConnectionManager`（`common/.../connection/ServerConnectionManager.java:40`）是 `@Component`
**进程级单例**。独立部署时每个进程只有一个服务器角色，这份单例天然只服务一个本地身份；
但 all-in-one 把五个服务器塞进同一个 Spring 上下文，**五个角色共用一份实例**，由此产生三类问题：

1. **连接池按远端 `ServerType` 聚合**（`connectionPools` 是 `Map<ServerType, ConnectionPool>`），
   GateServer 与 SceneServer 连 CentralServer 时落到同一个 `CENTRAL_SERVER` 池、复用同一条 TCP 连接，
   于是"这条连接是谁的"根本没有表达——这是 SS→CS 心跳在 all-in-one 下必然误投的根因
   （详见配套 change `type-inbound-connection-by-registe`）。
2. **心跳目标无法按服务器区分**：单实例的 `heartbeatTick()` 遍历 `connectionStatus` 的全部对端，
   语义上"Gate 的 central/scene 连接"与"Scene 的 central 连接"混在一个表里。
   上一个 change（`2026-10-24-align-server-to-server-heartbeat-with-cpp`，未归档）只能用
   "按 `ServerType` 查表"打补丁，仍然表达不了"同一个 central 连接上 gate 与 scene 各有一份心跳"。
3. **服务器间消息 handler 需要按本地身份 map 才能并存**：已归档的
   `2026-10-24-fix-all-in-one-server-msg-routing` 就是这个冲突的产物——
   `SceneCfgSyncService` 覆盖 `GateNettyServer` 的注册导致登录回包 24581 被丢弃。

根治办法是回到真实部署的语义：**每个服务器角色一份 `ServerConnectionManager` 实例**。

## What Changes

- `common/.../connection/ServerConnectionManager`
  - 去掉 `@Component`，改为普通类，由各服务器模块的 `@Bean` 产出带名字的实例
    （`gateConnectionManager` / `sceneConnectionManager` / `centralConnectionManager` /
    `loginConnectionManager` / `balanceConnectionManager`）。
  - 构造时可传入**共享的 `EventLoopGroup`**（新增进程级共享单例），避免 5 份实例各起一个
    `NioEventLoopGroup()`（默认 `2 × CPU` 线程，all-in-one 下线程数会翻几倍）。
  - 新增 `@PreDestroy` → `shutdown()`：现有 `shutdown()`（:832）没有任何生命周期回调调用它，
    进程关闭时 `workerGroup` 不会优雅退出，多实例后这个缺口必须补上。
- `common/.../connection/NacosAwareConnector`
  - `@Autowired protected ServerConnectionManager connectionManager`（:29-30）改为由子类构造器注入，
    三个子类 `CentralServerConnector` / `GateServerConnector` / `SceneServerConnector` 各拿自己那份。
- 直接注入点按所在模块改成 `@Qualifier` 注入：
  `GateNettyServer`（:49）、`BattleService`、`SceneCfgSyncService`、`BattleMessageService`；
  另有 8 处 `getConnectionManager()` 间接使用需逐一核对归属。

## Capabilities

### New Capabilities

- `server-connection-manager-per-server`：每个服务器角色 SHALL 持有自己的 `ServerConnectionManager`
  实例，连接 / 状态机 / 心跳 / 服务器间消息处理器 SHALL NOT 跨角色共享；
  多角色同进程（all-in-one）时各实例 SHALL 共存且互不影响。

### Modified Capabilities

（无。）
