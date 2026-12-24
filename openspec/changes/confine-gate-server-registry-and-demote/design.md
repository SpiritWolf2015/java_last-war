# Design

## Context

见 `proposal.md` 的 Why。实测上下文（2026-12-24）：

- `GateServerManager`（`sceneserver/gs/`，`ProcessService`，`SceneRuntimeConfiguration:67` 显式 `new`）三字段 `gateServers` / `channelIdToServerMap` / `channelToServerMap` 均为 `private final Map<...> = new ConcurrentHashMap<>()`，另有 `ScheduledExecutorService scheduler = VirtualExecutors.newVirtualScheduledExecutor("scene-gate-server-manager")`。对外 API 含 `addGateServer` / `onGateServerDisconnected` / `sendToGateServer` / `broadcastToAllGS` / `getGateServer` / `getGateServersMap` / `getChannelToServerMap` / `getActiveGateServers` / `getGateServerCount` / `removeGateServer` / `checkConnections` / `getGateServerByChannel` / `registerGateServer`。
- 写路径（非全局 actor 线程）：`GateServerHandler:55 registerGateServer`（连接线程）、`SceneNettyServer:53 removeGateServer`（连接线程）、`ConnectionCheckTask.run()` → `checkConnections()`（30s 调度线程，同时更新 `GateServerInfo.pingTime` 并可能 `channel.close()`）。`init()` 在 `SceneRuntimeBootstrap:155` 调度 `ConnectionCheckTask`，早于 `ProcessGraphEntry:114` 的 `setGlobalActor` 接线，但首次执行在 30s 后，接线已完成。
- 读点 18 处：`AskEnterBattleHandler:50` / `GSUserOfflineHandler:56` / `ReportGCMsgHandler:701`（后者已在批 D 的 owner 线程 sink 内）、`SceneNettyServer:52`、`BattleMessageOutbound:51`（battle 线程只读）、`EnhancedBattleSessionManager:320/336/399/411`（出站只读）与 `:697/:703`（批 D 的 owner 线程窄接口）、`BattleMessageService:245/276`（`handleCreateBattleInOwnerThread` 内，已在 `CreateBattleCommand` 命令体，合法 owner 线程）。
- 基线 `scene-server/.../gs/GateServerManager.java|process|ConcurrentHashMap|`（`:87`），实测 `allowlist=83 used=83 stale=0`；`STALE` 判据按「已无登记违规 API」判定。`submitGlobalCommand` / `submitGateCommand` 不在第 13 步 `DISPATCH_NAMES` 内，新增投递不抬高 `calls`。
- 既有命令形态（批 A/D）：具名 `ProcessGlobalCommand` + 无契约标记窄接口 sink + `xxxInOwnerThread`；`EnhancedBattleSessionManager` 已在 `ProcessGraphEntry:114` 经 `setGlobalActor` 接线。测试夹具 `ImmediateCommandAnswer` 让 mock 的投递同步执行。

## Goals / Non-Goals

**Goals:** 把定时巡检、Gate 注册、断线清理与连接线程 gsid 反查收口到全局 actor 命令体；三字段降为 `HashMap`、基线销 1 条（83 → 82）；门禁判据与其余基线（投递 8 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点）零变化；语义锁把三类回退变成真红。

**Non-Goals:** 不命令化 `BattleMessageOutbound` 与 manager 出站路径的 `getGateServer` 只读读点（见 Risks），不动其余 82 条登记文件；不改门禁判据 / 基线（除销项）/ 线格式 / C++ 对齐结论；不引入新线程、调度器、锁、`volatile` / `Atomic*` 或请求-响应同步原语。

## Decisions

### D1 沿用「具名命令 + 无契约标记窄接口 + InOwnerThread」（主线）

新增 `GateRegistryOwnerSink`（`sceneserver/gs/`）由 `GateServerManager` 实现，暴露 `registerGateServerInOwnerThread` / `removeGateServerInOwnerThread` / `checkConnectionsInOwnerThread` / `getGateServerByChannelInOwnerThread`；`GateServerManager` 新增 `setGlobalActor(GlobalActorCommandSink)` 与 `submitGateCommand(ProcessGlobalCommand)`（唯一跨线程入口，无内联执行分支），由 `ProcessGraphEntry` 在图构建后接线。新增具名命令类 `CheckGateConnectionsCommand` / `RegisterGateServerCommand` / `RemoveGateServerCommand`（一文件一主体、A10 合规），命令体单行委托 sink。

`ConnectionCheckTask.run()` 改为 `manager.submitGateCommand(new CheckGateConnectionsCommand(manager))`；`GateServerHandler.handle` 解析后投递 `RegisterGateServerCommand`（`boolean ok` 判断与 `channel.close()` 移入命令体，日志键保留）；`SceneNettyServer.onConnectionInactive` 投递 `RemoveGateServerCommand`（命令体内先按 channel 判空再清理）；`GSUserOfflineHandler` 与 `AskEnterBattleHandler` 的 `getGateServerByChannel` 由命令体经 `GateRegistryOwnerSink` 在 owner 线程解析（`GsUserOfflineCommand` / `AskEnterBattleCommand` 扩展 sink 入参）。

命令类只依赖无契约标记窄接口与纯数据 / Netty 类型，不持有 `GateServerManager`（`ProcessService`）具体类型，避免 `ProcessLayerContractTest` 的层间单向违规（批 D 已实证）。

**否决的备选**：① 在 `checkConnections` 内加 owner 线程判定内联执行 —— 违反「命令通道 SHALL NOT 提供同线程内联执行分支」；② 把 30s 调度器收进全局 actor —— 会改 `VirtualExecutors` 框架节拍与 `init()` 时序，超出本批；③ 用 `Map.copyOf` 快照替换字段 —— 写路径仍在连接线程，字段替换无可见性保证。

### D2 命令体承接原有判断与日志

`RegisterGateServerCommand` 命令体内保留 `registerGateServer` 的返回值判定、WARN/INFO 日志键与 `channel.close()`；`RemoveGateServerCommand` 保留 `getGateServerByChannel(...) != null` 前置条件；`CheckGateConnectionsCommand` 只委托 `checkConnectionsInOwnerThread`，巡检周期与 `ConnectionCheckTask` 具名类形态不变。

### D3 门禁与测试夹具

命令类由 `new` 构造（非图构造），不新增 DI 构造点（283 点）；`submitGateCommand` 不在第 13 步判据内（8 条不变）；命令类不声明 `InBattle*` 契约、不持有根对象字段（J9）、无 `static final` 业务常量（J1）。测试夹具对 mock `submitGateCommand` 接 `ImmediateCommandAnswer`。语义锁 `GateServerRegistryDemotionContractTest` 落 `sceneserver/gs/` 测试包，沿用 `readRepo` 兼容 surefire cwd 形态。

### D4 路线图与回滚

批次：批 A~D（均已归档）→ **本 change（批 E 命令化 + 三字段降级 + 销 1 条，83 → 82）** → 批 F+ 其它模块基线。内部按 3 个子阶段推进：① 窄接口 / 命令类与 owner 线程承接；② 调用面与测试桩适配；③ 降级、销项、语义锁、真红、最终回归与归档。每子阶段独立验证、独立本地 commit（不 push）；失败即回滚该子阶段本地 commit。

## Risks / Trade-offs

- **只读出站路径未命令化**：`BattleMessageOutbound:51` 与 `EnhancedBattleSessionManager` 出站方法的 `getGateServer` 由 battle 内出站调用面共享，命令化会改变下行时序与 boolean 返回语义；本 change 如实登记为后续「出站命令化」批次，SHALL NOT 写成已收口。写路径已全部落在全局 actor 线程，读写并发面较批 D 进一步收窄。
- **命令化引入一帧延迟**：连接线程改为 fire-and-forget，成败日志移入命令体，键与英文模板保持可检索；`ProcessGlobalActorRuntime.drainOneFrame` 不新增节拍。
- **`init()` 早于 actor 接线**：巡检首次执行在 30s 后，`setGlobalActor` 已完成；`submitGateCommand` 在未接线时记 WARN 返回 false，SHALL NOT 就地执行。
- **STALE 判据天然满足**：降级后仍有登记的违规 API 残留会报 `STALE` 并阻断；销项 SHALL 与降级在同一子阶段完成。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 SRP | 满足 | 注册表仍只做索引维护与查询，命令类只做投递委托 |
| 2 OCP | 满足 | 通过新增具名命令与窄接口扩展收口，不改框架契约 |
| 3 LSP | 不适用 | 无继承 / 子类替换 |
| 4 DIP | 满足 | 命令依赖无契约标记窄接口，不依赖上层 controller 实现 |
| 5 ISP | 满足 | sink 按动作域具名声明，不新增跨战斗全局反查入口 |
| 6 LoD | 满足 | 连接线程不穿透注册表，命令体只调直接注入的 sink |
| 7 CARP | 满足 | 用组合（构造器注入 sink）而非继承 |
| 8 A1 | 满足 | 进程级注册表由全局 actor 独占，跨线程只经并发队列投递命令 |
| 9 A2 | 满足 | 无 Spring 容器注解 / `getInstance()`；命令类由 `new` 构造、不进图 |
| 10 A3 | 不适用 | 不新增虚拟线程 / 调度器 |
| 11 A4 | 不适用 | 不涉服务发现 |
| 12 A5 | 不适用 | 路由归属形态由既有 `registerGateServer` 承接 |
| 13 A6 | 满足 | 对齐 C++ 单主线程语义，不引入 Java 自造兜底 |
| 14 A7 | 不适用 | 不涉 ID 生成与下发 |
| 15 A8 | 满足 | 消息 ID、两种线格式、protobuf payload 与战斗数值逐字不变 |
| 16 A9 | 满足 | 只写 `java_last-war`，未触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 满足 | 新命令类 / 窄接口 / 语义锁各一顶层类型，无嵌套 / 匿名 / lambda / 方法引用 / switch |
| 18 A10 / P1-P6 | 注意 | 字段类型、方法签名与新增命令类属 P1 结构变更，本次发布 SHALL 走停服更新 |
| 19 A10 / 4.1.2 | 满足 | 新类不声明 `InBattle*` 契约、不持有 `BattleSession` 字段（J9），无新增 `static final` 常量（J1）/ `transient`（J4）/ 业务 `*Utils`（J8） |
| 20 A10 / 规模规范 | 满足 | 改动有效行数远低于 2000 / 200 阈值 |
| 21 A10 / 4.1.3 | 满足 | 不新增跨契约族字段，J10 计数与三份基线（除销项外）零变化 |
