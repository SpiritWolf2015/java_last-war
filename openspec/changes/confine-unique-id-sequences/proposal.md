# Proposal

## Why

批 F（`2026-12-25-demote-scene-config-registry-containers`）已销 10 条配置表基线（82 → 72）。剩余 72 条中 17 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 属合法基线、SHALL NOT 销项；其余 55 条里最有依据的一类是 6 条「唯一 ID 序列（待 command 通道收口后评估降级）」：`ServerIdAllocator`（balance）、`TickState`（central）、`GateGlobalTickProbe` / `RobotGlobalTickProbe`（gate / robot）、`BattleRuntimeContext` / `SightSystem`（scene）。规则 §7 第 3 类明确「缺口 2 收口后再评估降级为普通 long」，而心跳链已在批 C/E 命令化、缺口 2 已收口。实测 4 条跨模块共享 `AtomicLong` 的写侧分别是全局 actor tick 回调与 Nacos 订阅回调线程，读侧只有 3 个 `*ProcessGraphSmokeTest` 的轮询（生产零读）；另 2 条 battle 内序列与 `RobotSkillMemory` 的 `ConcurrentHashMap` 均为 battle 单 owner 线程。本 change 把 4 条共享序列经具名 `ProcessGlobalCommand` 收口到 owner 线程后降为普通 `long`，并把 battle 内 3 条机械降级；销 9 条基线（72 → 63，含 2 条 `STALE` 连带销项）。

## What Changes

- **通用计数查询命令**：`common/actor/TickCountQueryCommand` 实现 `ProcessGlobalCommand`，持有 `LongSupplier`（owner 线程内读计数）与 `LongConsumer`（发布不可变 `long` 快照），`execute()` 单行委托；SHALL NOT 提供请求-响应同步原语或内联执行分支。
- **3 服 tick 计数收口**：`GateGlobalTickProbe` / `RobotGlobalTickProbe` 的 `AtomicLong` 降为普通 `long` 并实现 `LongSupplier`；`TickState` 的 `AtomicLong` 降 `long`、`CopyOnWriteArrayList` 降 `ArrayList`（注册在 `start()` 之前完成，线程启动构成 happens-before）并实现 `LongSupplier`。三个 `*GlobalActorRuntime` 删除自身 `AtomicLong` 字段、持有 probe/state，并把 `getTickCount()` 改为 `submitTickCountQuery(LongConsumer)` 经命令通道发布计数；3 个 `*ProcessGraphSmokeTest` 改为提交查询命令后轮询不可变快照。
- **balance ID 序列收口**：新增 `RefreshServersCommand`（`ProcessGlobalCommand`）与 `ServerIdSequence` / `ServerViewRefreshSink` / `GlobalActorCommandSink` 三个窄接口；`ServiceRefreshListener.accept()` 由就地 `refreshService` 改为经窄接口投递命令，`BalanceProcessGraphEntry` 调整为「先启动全局 actor、再订阅 Nacos」。`ServerManager.serverIdGenerator` 降为普通 `long`，`ServerIdAllocator` 改持有窄接口、`apply()` 在 owner 线程内递增。
- **battle 内机械降级**：`BattleRuntimeContext` 2 个 `AtomicLong`、`SightSystem` 5 个 `AtomicLong` 降为普通 `long`（`incrementAndGet` / `getAndDecrement` / `set` 改为等价 `++` / `--` / 赋值，C++ ID 语义与起点常量逐字保留）；`RobotSkillMemory` 的 `ConcurrentHashMap` 降 `HashMap`。
- **基线销 9 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 7 个目标条目（`ServerIdAllocator` / `TickState` / `GateGlobalTickProbe` / `RobotGlobalTickProbe` / `BattleRuntimeContext` / `SightSystem` / `RobotSkillMemory`）与 2 个 `STALE` 连带条目（`GateGlobalActorRuntime` / `RobotGlobalActorRuntime` 已无 `AtomicLong`），72 → 63；`ServerManager` 条目 `allowed_apis` 由 `AtomicLong,ConcurrentHashMap` 收紧为 `ConcurrentHashMap`（条目数不变）。SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 72 → 63；新增批 G 语义锁，把「回添 `AtomicLong` / 回添基线条目」「恢复就地刷新或跨线程直接读计数」「改空门禁判据」三类回退变成真红。
- **本 change 不做**：不动其余 63 条基线登记文件与 17 条框架合法边界；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改协议线格式、消息 ID、tick 间隔、C++ ID 语义与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `unique-id-sequence-ownership`：定义 6 条唯一 ID 序列 SHALL 由 owner 线程独占、跨线程计数查询与 Nacos 刷新 SHALL 经具名命令通道、线程归属基线 SHALL 只减不增销 9 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`common/actor/TickCountQueryCommand.java`（新增）、`gate-server` / `robot-client` / `central-server` 的 probe / state / actor runtime 与 3 个 smoke test、`balance-server` 新增 `RefreshServersCommand` / `ServerIdSequence` 并改 `ServiceRefreshListener` / `ServerManager` / `ServerIdAllocator` / `BalanceProcessGraphEntry`、`scene-server` 的 `BattleRuntimeContext` / `SightSystem` / `RobotSkillMemory`、`scripts/ci/thread_ownership_allowlist.txt`（销 9 条 + 收紧 1 条）、既有语义锁断言适配、新增语义锁。
- 门禁：第 3 步线程归属 `allowlist=63 used=63 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型、`implements` 与构造器签名变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（进程级状态由唯一 owner 独占、跨线程只经命令队列）、**A6**（C++ 单主线程语义，不引入 Java 自造兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
