# Proposal

## Why

批 D（`2026-12-24-demote-user-net-registry-containers`）已完成 `UserNetRegistry` 的读面命令化与容器降级（84 → 83）。路线图批 E 为 `GateServerManager`。实测该类 `implements ProcessService`，持有 `gateServers` / `channelIdToServerMap` / `channelToServerMap` 三张 `ConcurrentHashMap`，`thread_ownership_allowlist.txt:87` 仍登记 `|process|ConcurrentHashMap|`。其写路径并不在全局 actor 线程：`GateServerHandler.registerGateServer`（连接线程）、`SceneNettyServer.onConnectionInactive` 的 `removeGateServer`（连接线程）、`ConnectionCheckTask` 经由 `VirtualExecutors.newVirtualScheduledExecutor` 的 30s 调度线程直接 `checkConnections()` 读写三表；读点 18 处跨连接线程、battle 线程与 owner 线程。`process-global-actor` spec 要求进程级注册表读写 SHALL 只发生在全局线程。本 change 先把定时巡检、Gate 注册与断线清理、连接线程 gsid 解析经具名 `ProcessGlobalCommand` 收口到全局 actor 线程，再把三字段降为普通 `HashMap` 并销 1 条基线（83 → 82）。

## What Changes

- **读面命令化**：新增进程级窄接口 `GateRegistryOwnerSink` 与具名 `ProcessGlobalCommand` 类，把 `ConnectionCheckTask` 的 30s 巡检、`GateServerHandler` 注册、`SceneNettyServer` 断线清理、`GSUserOfflineHandler` / `AskEnterBattleHandler` 的按 channel 反查 gsid 收口到全局 actor 命令体内；`GateServerManager` 提供 `submitGateCommand` 经 `GlobalActorCommandSink` 投递，由图入口 `ProcessGraphEntry` 接线。连接线程只做反序列化 + 投递命令，`submitGateCommand` 不在第 13 步 `DISPATCH_NAMES` 内，SHALL NOT 抬高投递基线 `calls`。
- **三字段降级**：`GateServerManager` 的 `gateServers` / `channelIdToServerMap` / `channelToServerMap` SHALL 由 `ConcurrentHashMap` 改为普通 `HashMap`，`import` 同步收敛；对外 API 与方法体逐字不变，不新增锁、可见性修饰或并发容器兜底。
- **基线销 1 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `GateServerManager.java|process|ConcurrentHashMap|` 条目，83 → 82；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 83 → 82；新增批 E 语义锁，把「恢复连接线程就地读写」「恢复并发容器 / 回添基线条目」「改空判据」三类回退变成真红；测试夹具经 `ImmediateCommandAnswer` 保持定向测试可验证。
- **本 change 不做**：不动其余 82 条基线登记文件；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改协议线格式、消息 ID、战斗数值与 C++ 对齐结论。`BattleMessageOutbound` 与 `EnhancedBattleSessionManager.broadcastToBattle` / `sendToUser` 的 `getGateServer` 只读路径由 battle 内出站调用面共享、命令化会改变下行时序，SHALL 在 design Risks 如实登记为后续「出站命令化」批次，不写成已收口。

## Capabilities

### New Capabilities

- `gate-server-registry-global-actor-demotion`：定义 GS 连接索引表的读写 SHALL 由全局 actor 命令体独占、三字段 SHALL 为普通 `HashMap`、线程归属基线 SHALL 只减不增销项，以及既有对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor` / `thread-ownership-no-lock` / `cross-thread-dispatch-only` / `user-net-registry-global-actor-demotion` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`scene-server` 的 `gs/GateServerManager.java`（字段与 import、窄接口实现、投递入口）、`gs/ConnectionCheckTask.java`、`gs/GateServerHandler.java`、`SceneNettyServer.java`、`bootstrap/ProcessGraphEntry.java`（接线）、`handler/GSUserOfflineHandler.java` / `handler/AskEnterBattleHandler.java`（gsid 解析移入命令体）、新增窄接口与具名命令类、`scripts/ci/thread_ownership_allowlist.txt`（销 1 条）、既有语义锁与测试夹具适配、新增 `GateServerRegistryDemotionContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=82 used=82 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、方法签名与新增命令类属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由全局 actor 独占，跨线程只经命令队列）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、`@BattleScope` 单轨 DI、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
