# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证基线 52 条 = 16 条框架合法边界 + 36 条可销项；`AuthService` 条目为 `|process|AtomicLong,ConcurrentHashMap|`，未登记契约作用域基线。
- [x] 0.2 实证 4 个并发容器字段与 `AtomicLong(100000)` 的 2 处 `incrementAndGet()`；`UserInfo(Long, ...)` 构造器与 `++long` 装箱兼容。
- [x] 0.3 实证 8 个生产调用点：7 个在批 K 命令化的 5 个 `handleInOwnerThread`，1 个 `init()` 在 `LoginRuntimeBootstrap.start()` 启动期；2 个计数方法仅测试调用。
- [x] 0.4 实证 `LoginAuthCommand` / `LoginAuthOwnerSink` / `setGlobalActor` 接线与 `LoginGlobalActorRuntime` 单 owner 语义；既有语义锁断言「线程归属基线 52 条」共 14 个文件；当前门禁值 DI 283 点、投递 8 条、J10 `refs=155`。

## 1. 子阶段 1：容器与 ID 序列降级（S1 / S2）

- [x] 1.1 `AuthService` 4 个 `ConcurrentHashMap` → `HashMap`、`AtomicLong` → `long`，2 处 `incrementAndGet()` → `++userIdGenerator`，删 2 个 import，字段注释补「仅由登录服全局 actor 线程读写」；方法体、日志键与对外 API 零改动。
- [x] 1.2 销 `AuthService` 基线条目（52 → 51），适配 14 个既有语义锁的计数断言为 51；跑 `AuthServiceTest` / `AuthServiceResetFlowTest` 等登录服定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：语义锁与真红（S1 / S2 / S3）

- [x] 2.1 新增 `AuthServiceContainerDemotionContractTest`：`#s1_authServiceShallHoldNoConcurrentContainersAndBaselineShrunk` 断言 4 字段 `HashMap`、`userIdGenerator` 普通 `long`、零 `ConcurrentHashMap` / `AtomicLong`、基线 51 条且目标条目销项；`#s2_writesShallStayInOwnerThread` 断言 7 个调用点只在 `handleInOwnerThread`、5 个 `handle()` 只投递 `LoginAuthCommand`、`init()` 在启动期；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 覆盖门禁判据与跨作用域门禁判据；DI 283 点、`refs=155` 由 `check_all.py` 输出复核。
- [x] 2.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地 `authService` 调用 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 2.3 补证：`openspec validate demote-auth-service-containers --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：最终回归、主 spec 同步与归档

- [x] 3.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 51 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数。
- [x] 3.2 按 `openspec-sync-specs` 把 `auth-service-container-ownership` 同步到主 spec，`openspec validate --specs` 通过。
- [x] 3.3 归档说明注明「纯 Java 容器降级与基线销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-demote-auth-service-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `SDKConnector` 的 `AtomicInteger,ConcurrentHashMap`（含 `CompletableFuture` 请求表需核实 SDK 回调线程归属）与其余 51 条基线按后续批次逐批销项。
- central 5 个纯 `ConcurrentHashMap` 注册表（`GuildManager` / `InventoryManager` / `QuestManager` / `RankingService` / `UserStatusService`）另开批次。
