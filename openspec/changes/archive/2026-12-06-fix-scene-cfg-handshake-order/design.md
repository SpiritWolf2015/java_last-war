# Design（2026-12-05 · 修复 CS 配置下发启动时序竞争）

## 立项实测（动手前）

| 项 | 实测 |
|---|---|
| 错误面 | 本次运行 `logs/all-in-one-server.log` 22 条 `No server owns message <id> (source: central), dropped. Registered servers: [SCENE_SERVER]` |
| 丢弃 msgId | 16393 16394 16395 16396 16404–16420 16426（共 22 个，均为 `CSToSS` 的 `Notify*CfgList` / `SSGameFuncSwitch` 等配置表） |
| 路由门禁 | `ServerConnectionManager.routeServerMessage`（`common/.../ServerConnectionManager.java:685-721`）遍历 `serverMessageHandlers`，用各自 `owns(sourceType, msgId)` 判定；无归属或多归属均 ERROR 不投递 |
| SS 的 owns | `SceneCfgSyncService.owns`（`scene-server/.../SceneCfgSyncService.java:114-122`）除 `AskRegisteRet` 握手特例外，一律 `sceneNettyServer.getHandlerManager().getHandler(messageId, toPeer(sourceType))`；`toPeer(CENTRAL_SERVER)` = `MessagePeer.CS` |
| handler 注解 | 22 个配置 handler（如 `NotifyNPCCfgListHandler`）均标 `@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)`，注解口径本身正确 |
| 启动装配 | `SceneRuntimeBootstrap.start()`：`:162-165` 创建 `SceneNettyServer` 与 `cfgSyncService` 并立即 `cfgSyncService.init()`；`:264` 才 `nettyServer.start()`（内部 `handlerScanner.scanAndRegister()` 填 `MessageHandlerManager`） |
| 定时任务 | `cfgSyncService.init()` 里 `scheduler.scheduleAtFixedRate(new TryRegisterTask(this), 0, 3, SECONDS)` 立即发 `AskRegiste`；收到 `AskRegisteRet` → `requestAllCfgOnce()` → CS 回推全量配置 |
| 连接结论 | `[CONN_FSM]` 全部 `CONNECTING -> CONNECTED (connectSuccess)`，心跳 ping/pong 与健康巡检均正常；这 22 条是启动时序竞争，不是 TCP 连接失败 |
| 既有约束 | 路由唯一归属按 `(namespace, msgId)` 查注册表，SHALL NOT 用硬编码白名单或"首个认领者"责任链绕过 |

## 决策

### D1 · 只调整装配顺序

把 `cfgSyncService.init()` 从 `:165` 移到 `nettyServer.start()`（`:264`）之后、
`LOGGER.info("SceneServer runtime assembly completed...")` 之前；构造仍在原处
（`SceneCfgSyncService` 需要 `nettyServer` 引用）。

理由：握手链路是 `init()` → `TryRegister` → `AskRegiste` → `AskRegisteRet` →
`AskAllCfgList` → CS 回推配置。把起点后移到 handler 注册表就绪之后，
`owns()` 查 `MessagePeer.CS` 分表就能命中 34 个 handler，无需改动路由判定或注册表口径。
Netty 启动前 CS→SS 没有其它业务消息（配置由 SS 主动请求触发），不会因延后注册丢消息。

### D2 · 源码锁

新增定向测试，读 `SceneRuntimeBootstrap.java` 源码，断言
`cfgSyncService.init()` 的行号 > `nettyServer.start()` 的行号，
且两处各出现一次；把 `init()` 移回前面即真红。

### D3 · 验收口径

1. `python scripts/lastwar.py build` 重新生成 exec jar，跑定向测试与真红验证。
2. 带超时启动 `all-in-one` 并轮询 5 个端口 SHALL 全部 OPEN；
   启动日志 SHALL NOT 含 `No server owns message`，SHALL 出现
   `[SceneCfgSync] sent AskAllCfgList` 与配置 handler 被路由的日志；按精确 pid 停止。
3. `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
   `openspec validate` 全绿。

## Risks / Trade-offs

- **[启动时序]** `registerServerMessageHandler(SCENE_SERVER, ...)` 也随 `init()` 后移；
  正常流程里 CS 只会在收到 SS 的 `AskRegiste` 后回 `AskRegisteRet`，故不会因延后而丢握手消息。
- **[范围]** 本轮只修时序竞争；健康巡检每 5 秒短连接造成的 INFO 日志刷屏
  （本次运行 788/1745 行）与 `AllInOneRobotConfig` 初始化失败按用户裁定不在本轮处理。

## 实施复核（2026-12-06 · 收尾前）

- `SceneRuntimeBootstrap.start()` 把 `cfgSyncService.init()` 从构造处移到
  `nettyServer.start()` 之后，并加注释说明「CS 收到 AskAllCfgList 会立即回推 22 条配置」；
  构造位置、`routeServerMessage` 与 `owns()` 均未改。
- 新增 `SceneCfgHandshakeOrderTest` 源码锁：断言 `cfgSyncService.init()` 与
  `nettyServer.start()` 各出现一次且前者行号更大。实测把 `init()` 移回构造处后
  `Tests run: 1, Failures: 1`，恢复后复跑全绿。
- `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` 全 8 模块 BUILD SUCCESS。
- 启动实测：5 个业务端口全部 OPEN；`No server owns message` 为 **0**（修复前 22 条），
  `sent AskAllCfgList` 与 `AskRegisteRet received` 各 1 次，
  出现 23 条 `Routing server message <id> (source: central) to scene`（22 个配置 msgId
  全部命中 + `AskRegisteRet`），证实配置表被正确路由而非丢弃。
  `Missing deserializers` / `[CONFIG ERROR]` / `UnsupportedClassVersionError` /
  `NoClassDefFoundError` 均为 0；按精确 pid 停止进程树后端口全释放。
- 验证：`mvn test`（8 模块）exit=0、`check_all.py` 12 步 `ALL CHECKS PASSED`、
  `openspec validate --changes --specs` 156 passed 0 failed。

## 架构原则对照

- 路由唯一归属：不改 `(namespace, msgId)` 判定，只让判定发生在注册表就绪后。
- 冻结线格式 / 线程归属：零改动。
