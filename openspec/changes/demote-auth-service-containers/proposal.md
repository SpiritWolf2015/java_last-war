# Proposal

## Why

批 K（`2026-12-25-confine-volatile-dto-fields`）已把登录服 5 个 handler 的 `handle()` 收口为「解析 + 投递具名 `LoginAuthCommand`」，原动作链（含 `AuthService` 调用、Map 组包与日志键）移入 `handleInOwnerThread`，由图内 `LoginGlobalActorRuntime`（`ProcessGlobalActorRuntime` 子类，无 tick 节拍）在唯一 owner 线程执行。批 K 的 design D4 与 tasks follow-up 明确把 `AuthService` 自身的 `AtomicLong,ConcurrentHashMap` 留作后续批次。

实测本批起点：`thread_ownership_allowlist.txt` 52 条 = 16 条 reason 为「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」+ 36 条可销项。`AuthService` 登记 `|process|AtomicLong,ConcurrentHashMap|`，含 4 个 `ConcurrentHashMap`（`userCache` / `emailToUsername` / `loginSessions` / `resetRequests`）与 1 个 `AtomicLong userIdGenerator`（起点 100000）。全库 8 个生产调用点：7 个在 5 个 handler 的 `handleInOwnerThread`（已在 owner 线程），1 个 `authService.init()` 在 `LoginRuntimeBootstrap.start()` 启动期（图构建/启动单线程，早于任何连接线程）；`getOnlineUserCount` / `getTotalUserCount` 仅测试调用。该类未登记在 `thread_ownership_contract_scope_allowlist.txt`，改动不触发 `CONTRACT_SCOPE_CHANGED`。

因此本批无需新增命令、无需改 DI 构造点，可直接按批 C/F 的「装配期/单 owner 后降级」模式把 4 个并发容器降为 `HashMap`、`AtomicLong` 降为普通 `long`，并销 1 条基线（52 → 51）。

## What Changes

- **`AuthService` 容器降级**：4 个 `new ConcurrentHashMap<>()` → `new HashMap<>()`（字段声明类型仍为 `Map`，对外 API 与方法体零改动）；`private final AtomicLong userIdGenerator = new AtomicLong(100000)` → `private long userIdGenerator = 100000`，2 处 `incrementAndGet()` → `++userIdGenerator`（首次仍返回 100001，装箱为 `Long` 与 `UserInfo(Long, ...)` 构造器兼容）。删除 `java.util.concurrent.ConcurrentHashMap` 与 `java.util.concurrent.atomic.AtomicLong` 两个 import，字段注释补「仅由登录服全局 actor 线程读写」。
- **基线销 1 条**：从 `scripts/ci/thread_ownership_allowlist.txt` 删除 `login-server/.../service/AuthService.java` 条目，52 → 51；SHALL NOT 改判据、SHALL NOT 追加或抬高其它条目。
- **语义锁与测试桩**：同步适配既有 14 个源码语义锁中「线程归属基线 52 条」断言为 51；新增 `AuthServiceContainerDemotionContractTest`，把「回添并发容器 / 回添基线条目」「恢复就地跨线程调用」「改空门禁判据 / 抬高基线」三类回退变成真红。
- **本 change 不做**：不动其余 51 条基线与 16 条框架合法边界；不改 `check_all.py` 任何一步判据、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt`（`BattleService|6|0|`、`refs=155`）与 DI 覆盖 283 点；不改 `LoginSingletonModule` / `LoginProcessGraphEntry` 的构造点；不改消息 ID、协议线格式与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `auth-service-container-ownership`：定义 `AuthService` 的 4 个缓存容器与 1 个用户 ID 序列 SHALL 由登录服全局 actor 线程独占、SHALL 零并发容器与原子类，ID 起点与递增方向 SHALL 保持等价，线程归属基线 SHALL 只减不增销 1 条，以及对外 API 与门禁判据 SHALL 保持等价的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。既有 `thread-ownership-no-lock` / `process-global-actor` / `cross-thread-dispatch-only` 的 Requirement 已描述目标行为，本 change 不修改其文字。

## Impact

- 代码：`login-server/.../service/AuthService.java`、`scripts/ci/thread_ownership_allowlist.txt`（销 1 条）、既有 14 个语义锁的计数断言适配、新增 `AuthServiceContainerDemotionContractTest` 语义锁。
- 门禁：第 3 步线程归属 `allowlist=51 used=51 violations=0 stale=0`；第 4 步 DI 覆盖率 283 点、第 5 步热更形态、第 11 步四层卫生（含 J9/J10）、第 12 步源码规模、第 13 步跨线程投递 8 条、第 14 步跨作用域依赖 `refs=155` 判据与计数均不变。
- **BREAKING**：无外部 API / 协议变化；字段类型与修饰符变更属 `JVM热更友好编码规范` 的 P1 结构变更，本次发布 SHALL 走停服更新，SHALL NOT 作为 hotfix patch。
- 架构原则与项目约束：触及 **A1**（线程归属与职责边界）、**A6**（不引入 Java 自造并发兜底）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A2/A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 容器降级与基线销项，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
