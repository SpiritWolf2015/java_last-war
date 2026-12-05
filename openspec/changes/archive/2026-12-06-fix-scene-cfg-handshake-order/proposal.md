# Proposal（修复 CS 配置下发的启动时序竞争）

## Why

all-in-one 启动日志中有 22 条真错误：

```
ERROR ...ServerConnectionManager - No server owns message 16393 (source: central), dropped.
Registered servers: [SCENE_SERVER]
```

这是 CS 向 SS 下发的全量配置表（`CSToSS.Notify*CfgList`）被路由门禁丢弃。
按 `ServerConnectionManager.routeServerMessage` 的「唯一归属」规则，`owns()` 必须查
SceneServer 的 `MessageHandlerManager` 注册表；而日志时序显示配置消息到达时该表尚未填充：

| 时间 | 事件 |
|---|---|
| 23:55:04.638 | `cfgSyncService.init()` 注册 scene 到本地连接管理器、立即启动 TryRegister |
| 23:55:04.726 | SS 收到 `AskRegisteRet` 后发 `SsAskAllCfgList` 请求全量配置 |
| 23:55:04.782 | `MessageHandlerRegistry initialized: 35 explicit handlers` |
| 23:55:04.785–05.149 | CS 回推 22 条配置，`No server owns message ... dropped` |
| 23:55:05.158 | `Starting SceneServer on port: 50001` |
| 23:55:05.175 | `Registered 34 handlers for server type: SceneServer` |

根因：`SceneRuntimeBootstrap.start()` 把 `cfgSyncService.init()` 放在 `nettyServer.start()`
之前，握手（AskRegiste → AskAllCfgList → CS 回推配置）发生在 SS 的 handler 注册表就绪之前。

## What Changes

- 把 `cfgSyncService.init()` 移到 `nettyServer.start()` 之后，保证握手开始时
  `MessageHandlerManager` 已按 `MessagePeer.CS` 分表注册完 34 个 handler。
- 新增源码锁：静态锁定 `SceneRuntimeBootstrap` 中 `cfgSyncService.init()` 位于
  `nettyServer.start()` 之后，回退即真红。
- 不改 `routeServerMessage` 的唯一归属判定、不改 `owns()` 的注册表查询口径、
  不改 handler / proto / 线格式。

## Capabilities

### New Capabilities
- `scene-cfg-handshake-order`：场景服与中央服的配置握手 SHALL 在 Netty handler 注册表就绪后发起。

## Impact

- 改动面：`scene-server` 1 个装配类、1 个新增测试，以及 openspec 产物。
- 验收：启动日志 SHALL NOT 出现 `No server owns message ... (source: central)`，
  22 个配置 msgId SHALL 被正确路由到对应 `Notify*CfgList` handler。
- 无 C++ 语义变更，按 `移植文档沉淀规则.md` 不同步对应服务器知识库。
- 仅本地 commit，SHALL NOT `git push`。
