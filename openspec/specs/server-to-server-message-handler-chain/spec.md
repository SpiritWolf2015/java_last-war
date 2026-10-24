# server-to-server-message-handler-chain Specification

## Purpose
约束 `ServerConnectionManager` 在多服务器共用同一进程、同一条连接（all-in-one）时如何投递服务器间消息：
SHALL 以 (发送方 namespace, msgId) 判定归属，SHALL 只在归属唯一时投递。
（历史事故：单槽位 handler 被 SceneCfgSyncService 覆盖，CSToGS.OrderPostToGC(24581) 登录回包被丢弃，
Unity 客户端登录一直转圈。）

## Requirements

### Requirement: 服务器间消息 SHALL 按 (发送方 namespace, msgId) 归属路由

`ServerConnectionManager` SHALL 允许多个服务器组件以各自的本地身份注册服务器间消息处理器，
注册 SHALL NOT 互相覆盖。归属判定 SHALL 以 (发送方 namespace, msgId) 为键查询各服务器自己的
`MessageHandlerManager`，SHALL NOT 依赖注册顺序或 msgId 白名单。归属唯一时 SHALL 投递给该服务器；
无归属或多归属 SHALL 记 ERROR 且不投递。

#### Scenario: 归属唯一时投递给该服务器
- **WHEN** GateServer 注册了 `CSToGS.OrderPostToGC`(24581, ns=CS) 而 SceneServer 没有
- **THEN** 该消息 SHALL 投递给 GateServer，SHALL NOT 投递给 SceneServer

#### Scenario: 注册顺序不影响路由结果
- **WHEN** 先注册一个不拥有该消息的服务器，再注册拥有它的服务器
- **THEN** 消息 SHALL 仍然投递给拥有者，先注册者 SHALL NOT 收到

#### Scenario: 无归属时丢弃并报错
- **WHEN** 一条服务器间消息在所有已注册服务器中都查不到 (namespace, msgId) 对应的 handler
- **THEN** `ServerConnectionManager` SHALL 记一条 ERROR（含 msgId、来源、已注册服务器列表），SHALL NOT 投递

#### Scenario: 多归属时拒绝投递
- **WHEN** 两个及以上已注册服务器都拥有同一 (namespace, msgId)
- **THEN** `ServerConnectionManager` SHALL 记一条 ERROR 列出冲突双方，SHALL NOT 投递给任何一个

#### Scenario: 同一本地身份重复注册幂等
- **WHEN** 同一个 `ServerType` 被重复注册（例如 GateNettyServer 的初始化被调用两次）
- **THEN** 后注册者 SHALL 替换先注册者，处理器总数 SHALL NOT 增加，且 SHALL NOT 产生伪多归属冲突

#### Scenario: all-in-one 下 Gate 与 Scene 各自收到自己的消息
- **WHEN** 同一进程内 GateServer 与 SceneServer 都注册了处理器
- **THEN** `CSToGS.OrderPostToGC`(24581) SHALL 路由到 gate，`CSToSS.Notify*CfgList`(164xx) SHALL 路由到 scene
- **AND** 日志 SHALL NOT 出现 `No handler found for message: 24581 (ns: CS) for Server: SceneServer`
