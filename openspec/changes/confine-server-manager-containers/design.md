# Design

## Context

批 G 归档后 `thread_ownership_allowlist.txt` 剩 63 条。`ServerManager` 条目 `|process|ConcurrentHashMap|` 对应两张表：`servers`（`Long -> ServerInfo`）与 `instanceKeyToId`（`String -> Long`）。实测调用面：

- **写侧**：`refreshService`（批 G 已由 `RefreshServersCommand` 在全局 actor 线程内执行）在 `instanceKeyToId.computeIfAbsent` 与 `servers.put` / `remove`；`addServer` / `removeServer` 生产零调用（仅测试）；`updateServerStatus` 由 `HealthCheckHandler.handleServerHeartbeat` 在连接线程调用，写的是 `ServerInfo` 对象状态。
- **读侧**：4 个 handler 在连接线程读容器并组 Map / 记日志：`LoadBalanceHandler`（`getLeastLoadedServerByType` / `getLeastLoadedServer`）、`ServerListHandler`（`getServersByType` / `getAllServers`）、`ServerStatusHandler`（`getServerStatus` / `getAllServerStatus`）、`HealthCheckHandler`（`getServerHealthStatus` / `getStartTime` / `getActiveConnectionCount` / `getTotalServerCount`）。按 `BalanceHandlerContractTest` 的类注释，这些 handler 当前是示例 / 占位实现，只组装 Map、打日志，不真正向 `ctx` 写下行协议。
- **装配**：`BalanceServerConfiguration` 的 4 个工厂方法 `xxxHandler(ServerManager)` 由 `BalanceRuntimeBootstrap.start()` 显式调用；批 G 已让 `BalanceGlobalActorRuntime` 实现 `GlobalActorCommandSink`，且 `BalanceProcessGraphEntry.getGlobalActor()` 是同包可访问的方法。

## Goals / Non-Goals

**Goals**：4 个 handler 的动作链经具名命令收口到全局 actor 线程；两字段降为普通 `HashMap`；销 1 条基线（63 → 62）；消息 ID / 名称 / 日志器契约、日志键、Map 组包字段与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动其余 62 条登记文件；不改 `ServerManager` 对外 API 签名；不改 `BalanceProcessGraphEntry` 的启动顺序（批 G 已调整为先 start 后 init）；不改任何门禁脚本判据或基线计数口径（除本批销项）；不补齐 handler 的真实下行协议（属示例实现，另开批次）。

## Decisions

### D1 沿用「具名命令 + 无契约标记窄接口 + InOwnerThread」（主线）

新增 4 个窄接口（`HealthCheckOwnerSink` / `LoadBalanceOwnerSink` / `ServerListOwnerSink` / `ServerStatusOwnerSink`，各一个 `xxxInOwnerThread` 方法）与 4 个具名 `ProcessGlobalCommand`（`HealthCheckCommand` / `LoadBalanceCommand` / `ServerListCommand` / `ServerStatusCommand`）。每个 handler 实现对应 sink，`handle()` 改为 `commandSink.submit(new XxxCommand(this, message, ctx))`，原 `handle` 主体整段搬进 `xxxInOwnerThread`。命令体只依赖窄接口，SHALL NOT 持有 `ServerManager`（`ProcessService`）或 `ProcessGlobalActorRuntime`（`ProcessController`），满足 `BalanceServerLayerContractTest.dependenciesAreOneWay`。这是批 D/E 已验证的模式，且这些 handler 的「组包下发」只是日志，无请求-响应同步原语。

### D2 装配与测试夹具

`BalanceServerConfiguration` 的 4 个工厂方法增加 `GlobalActorCommandSink` 参数，`BalanceRuntimeBootstrap` 传 `graphEntry.getGlobalActor()`。`BalanceHandlerContractTest` 用一个「立即执行命令体」的 `GlobalActorCommandSink` mock 夹具（`submit` 的 answer 直接 `command.execute()`），保持 5 个用例的 `assertDoesNotThrow` 与消息契约断言可验证；`ServerManagerTest` / `ServiceRefreshListenerTest` 不动。

### D3 两字段直接降级，不做快照整体替换

命令化后 `servers` / `instanceKeyToId` 的读写全部发生在全局 actor 线程：写只在 `refreshService`（`RefreshServersCommand`）与 `updateServerStatus`（`HealthCheckCommand`），读只在 4 个 `xxxInOwnerThread`。因此两字段可直接由 `ConcurrentHashMap` 改为普通 `HashMap`、`final` 保留，无需批 F 的「构造完整快照后整体替换字段」；`import` 同步收敛，方法体逐字不动。

### D4 路线图与回滚

按 3 个子批推进：① 4 个窄接口 + 4 个命令类 + 4 个 handler 改造 + 装配接线；② 两字段降级、销 1 条基线、语义锁计数适配；③ 语义锁 / 真红 / 回归 / 归档。每子批独立跑定向测试 + 全 14 步门禁 + 本地 commit。回滚按 `git revert` 单个子批 commit；恢复就地读写会被语义锁真红与第 3 步 `UNDECLARED_API` 拦截。

## Risks / Trade-offs

- **handler 是示例实现**：`sendXxxResponse` 只记日志、不写 `ctx`，命令化后 `ctx` 仅作为参数传入 `xxxInOwnerThread`，不改变下行时序（当前无下行）。后续补齐真实协议时 SHALL 在 owner 线程内完成组包，SHALL NOT 回退到连接线程就地读容器。
- **`ctx` 跨线程传递**：`ChannelHandlerContext` 作为命令参数从连接线程传给 owner 线程，当前只用于 `ctx.channel().attr(...)` 解析与日志占位，不写 channel；SHALL 在 design 如实登记，不声称已做完整下行命令化。
- **命令类数量**：4 个窄接口 + 4 个命令类共 8 个新文件，均为一文件一主体、无 lambda / 匿名类 / switch（A10 / H1~H3 合规），不新增 DI 构造点（DI 283 点不变）。
- **未收口项**：其余 62 条基线（含 17 条框架合法边界）、配置下发命令化、`SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag，SHALL 在 follow-up 如实登记为后续批次。

## Architecture Principles Compliance

- **A1**：进程级注册表由唯一 owner 独占，跨线程只经并发队列投递不可变命令。
- **A6**：沿用 C++ 单主线程语义，不引入 Java 自造的并发兜底。
- **A10**：新增类一文件一主体、无 lambda / 匿名类 / switch；不改 DI 图构造对象数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
