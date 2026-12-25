# Proposal

## Why

批 J（`2026-12-25-align-message-handler-manager-scope`）已把 `MessageHandlerManager` 契约作用域对齐并销两份基线各 1 条（线程归属 59 → 58）。剩余 58 条中 16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」，按 `线程归属与零额外加锁规则.md` §3 规则 3 属合法基线、SHALL NOT 销项。另有 6 条 `|process|volatile|` 单字段条目：`ServerInfo`（balance）、`LoginSession` / `UserInfo`（login）、`RobotStateMachine`（robot）、`AsyncPersistenceManager`（central）、`RedisCacheService`（common）。源码注释均写明「属跨线程发布，保留 volatile」，按规则 1「可见性修饰」属违规 API，需把写路径收口到唯一 owner 线程后才能去掉。实测三条已有清晰路径：批 H 已把 `ServerInfo` 的读写全部命令化到 balance 全局 actor；`AsyncPersistenceManager.running` 可由 `shutdownNow()` 中断替代；`RedisCacheService.pool` 可改为构造期 `final` 初始化（`JedisPool` 构造不发起网络连接）。`RobotStateMachine` 全库调用点都在 `NettyRobotClient` 的同一虚拟线程消息链，注释里的「巡检/统计线程可能读取」无实证。登录服 2 条需把 5 个 handler 经具名命令收口到已有的 `LoginGlobalActorRuntime`。本 change 分 3 个子批收口 6 条并销 6 条基线（58 → 52）。

## What Changes

- **子批 1（3 条）**：`ServerInfo` 三个 `volatile` 字段降为普通字段并更新过时注释（批 H 命令化后读写均在 owner 线程）；`AsyncPersistenceManager` 删除 `running` 标志，`stop()` 改 `shutdownNow()` 中断消费线程、`processQueue()` 以 `isInterrupted()` 为循环条件；`RedisCacheService` 的 `volatile JedisPool pool` 改为构造期 `final`，删除懒初始化分支（保持「构造期不触网」语义，日志键与异常口径不变）。
- **子批 2（1 条）**：`RobotStateMachine.battleSubState` 降为普通字段，注释改为「仅由机器人消息链 owner 线程读写」；SHALL NOT 新增跨线程读入口。
- **子批 3（2 条）**：登录服新增具名 `ProcessGlobalCommand` 与无契约标记窄接口，把 5 个 handler 的 `handle()` 改为「解析 + 投递命令」，原 `AuthService` 调用、组包与日志键移入 owner 线程执行；`UserInfo` / `LoginSession` 的 `volatile` 字段随之降为普通字段。`AuthService` 自身的 `AtomicLong,ConcurrentHashMap` 基线不在本批收口范围。
- **基线销 6 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除这 6 个文件的登记条目，58 → 52；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有源码语义锁的基线计数断言 58 → 52；新增批 K 语义锁，把「回添 volatile / 回添基线条目」「恢复跨线程直接写」「改空门禁判据」三类回退变成真红；相关定向测试桩按需适配「立即执行命令」夹具。
- **本 change 不做**：不动其余 52 条基线与 16 条框架合法边界；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改消息 ID、协议线格式与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `volatile-dto-ownership`：定义 6 个值对象的 `volatile` 字段 SHALL 由唯一 owner 线程独占、跨线程写 SHALL 经具名命令或中断信号收口、线程归属基线 SHALL 只减不增销 6 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：6 个值对象文件、`AsyncPersistenceManager` / `RedisCacheService` 的停止与初始化逻辑、登录服 5 个 handler + 新增命令类/窄接口 + 装配接线、`scripts/ci/thread_ownership_allowlist.txt`（销 6 条）、既有语义锁断言适配、新增 `VolatileDtoOwnershipContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=52 used=52 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段修饰、构造器与方法体变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 命令化收口与容器销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
