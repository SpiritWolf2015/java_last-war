# server-connection-manager-per-server Specification

## Purpose
TBD - created by archiving change isolate-server-connection-manager-per-server. Update Purpose after archive.
## Requirements
### Requirement: 每个服务器角色 SHALL 持有自己的 ServerConnectionManager 实例

每个服务器角色（gate / scene / central / login / balance）SHALL 拥有独立的
`ServerConnectionManager` 实例；连接（`connectionPools`）、连接状态、状态机、心跳目标、
服务器间消息处理器 SHALL NOT 跨角色共享。多角色同进程（all-in-one）时各实例 SHALL 共存且互不影响。

#### Scenario: all-in-one 下各角色实例独立
- **WHEN** 同一进程内同时运行 gate / scene / central / login / balance
- **THEN** 每个角色 SHALL 拿到自己的 `ServerConnectionManager` 实例
- **AND** 一个角色的连接配置 / 心跳目标 / 消息处理器 SHALL NOT 出现在另一个角色里

#### Scenario: Gate 与 Scene 到 Central 的连接不再复用同一条
- **WHEN** GateServer 与 SceneServer 都连接 CentralServer
- **THEN** 两者 SHALL 各持有一条独立连接，SHALL NOT 共享同一个 `CENTRAL_SERVER` 连接池

### Requirement: 多实例 SHALL NOT 导致线程数成倍膨胀，且关闭时 SHALL 释放资源

多实例 SHALL 共享进程级 `EventLoopGroup`（或每个实例至多 1 个 Netty 线程）；
每个实例 SHALL 通过 `@PreDestroy` 调用 `shutdown()` 释放自己的 scheduler 与连接；
共享 `EventLoopGroup` 的关闭 SHALL 只由持有它的 bean 负责。

#### Scenario: 五份实例的 Netty 线程数受控
- **WHEN** all-in-one 启动五个角色的 `ServerConnectionManager`
- **THEN** Netty `nioEventLoopGroup` 线程总数 SHALL NOT 随实例数成倍增长
      （共享 EventLoopGroup，或每实例 `new NioEventLoopGroup(1)`）

#### Scenario: 关闭时优雅释放
- **WHEN** Spring 容器关闭
- **THEN** 每个实例 SHALL 执行 `shutdown()`（关闭 scheduler、连接与回调），
      SHALL NOT 关闭共享的 `EventLoopGroup`（由持有它的 bean 关闭）

