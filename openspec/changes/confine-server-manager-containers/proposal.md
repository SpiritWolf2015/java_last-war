# Proposal

## Why

批 G（`2026-12-25-confine-unique-id-sequences`）已把 `ServerManager` 的 `serverIdGenerator` 降为普通 `long`、Nacos 订阅回调经 `RefreshServersCommand` 收口，并从 `thread_ownership_allowlist.txt` 销 9 条（72 → 63）。`ServerManager` 条目仍登记 `|process|ConcurrentHashMap|`，对应 `servers` 与 `instanceKeyToId` 两张表。实测写侧：`refreshService` 已在全局 actor 命令体内，`addServer` / `removeServer` 生产零调用，`updateServerStatus` 由 `HealthCheckHandler`（连接线程）调用；读侧是 4 个 handler（`HealthCheckHandler` / `LoadBalanceHandler` / `ServerListHandler` / `ServerStatusHandler`）在连接线程读容器并组包 / 记日志。`process-global-actor` 与 `thread-ownership-no-lock` 要求进程级注册表读写 SHALL 只发生在全局 actor 线程。本 change 先把 4 个 handler 的动作链经具名 `ProcessGlobalCommand` 收口到 owner 线程，再把两字段降为普通 `HashMap` 并销 1 条基线（63 → 62）。

## What Changes

- **读面命令化**：新增 4 个进程级窄接口（`HealthCheckOwnerSink` / `LoadBalanceOwnerSink` / `ServerListOwnerSink` / `ServerStatusOwnerSink`）与 4 个具名命令类，把 4 个 handler 的 `handle()` 改为「解析 + 投递命令」，原分支、`serverManager.*` 读写、Map 组包与日志键逐字移入 `xxxInOwnerThread` 方法（owner 线程内执行）。`HealthCheckHandler.handleServerHeartbeat` 的 `updateServerStatus` 一并收口。命令只依赖无契约标记窄接口，SHALL NOT 直接持有 `ProcessService` / `ProcessController` 实现类。
- **装配接线**：`BalanceServerConfiguration` 的 4 个 handler 工厂方法增加 `GlobalActorCommandSink` 参数，`BalanceRuntimeBootstrap` 传 `graphEntry.getGlobalActor()`（批 G 已让 `BalanceGlobalActorRuntime` 实现该窄接口）；`BalanceProcessGraphEntry` 启动顺序（先 actor start 后 init）不变。
- **两字段降级**：`servers` / `instanceKeyToId` 由 `ConcurrentHashMap` 改为普通 `HashMap`，字段保持 `final`，`import` 收敛；对外 API 与方法体逐字不变，不新增锁、可见性修饰或并发容器兜底。降级后读写均在 owner 线程，SHALL NOT 走快照整体替换（无运行期跨线程写）。
- **基线销 1 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `ServerManager.java|process|ConcurrentHashMap|` 条目，63 → 62；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 63 → 62；新增批 H 语义锁，把「恢复连接线程就地读写」「回添并发容器 / 回添基线条目」「改空门禁判据」三类回退变成真红；`BalanceHandlerContractTest` 经「立即执行命令」夹具保持定向测试可验证。
- **本 change 不做**：不动其余 62 条基线登记文件（含 17 条框架合法边界）；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、handler 名称 / 日志器契约、协议线格式与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `server-manager-container-demotion`：定义服务器视图两表 SHALL 由普通 `HashMap` 持有、4 个 handler 的读写 SHALL 经具名命令在全局 actor 线程内执行、线程归属基线 SHALL 只减不增销项，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `process-global-actor` / `thread-ownership-no-lock` / `cross-thread-dispatch-only` / `unique-id-sequence-ownership` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`balance-server` 新增 4 个窄接口 + 4 个命令类、改 4 个 handler、`BalanceServerConfiguration` / `BalanceRuntimeBootstrap`（接线）、`ServerManager.java`（字段与 import）、`scripts/ci/thread_ownership_allowlist.txt`（销 1 条）、既有语义锁与测试夹具适配、新增 `ServerManagerContainerDemotionContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=62 used=62 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、构造器签名与新增命令类属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由唯一 owner 独占，跨线程只经命令队列）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、`@BattleScope` 单轨 DI、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
