# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证剩余基线 58 条、16 条框架合法边界；6 条 `|process|volatile|` 单字段条目清单。
- [x] 0.2 实证 `ServerInfo` 写点全在批 H 已命令化的 `ServerManager.updateServerStatus`；`AsyncPersistenceManager.running` 由 `stop()` 与 10 个消费线程共享；`RedisCacheService.pool` 为懒初始化 DCL 式可见性。
- [x] 0.3 实证 `RobotStateMachine` 全库读写点只在 `NettyRobotClient` 消息链；`LoginSession` / `UserInfo` 写点全在 `AuthService`，后者由 5 个 handler 调用且登录服已有 `LoginGlobalActorRuntime`。
- [x] 0.4 实证既有语义锁断言「线程归属基线 58 条」清单 11 个文件，以及 `check_all.py` 当前门禁值（DI 283 点、投递 8 条、J10 `refs=155`、线程归属 58 条）。

## 1. 子阶段 1：3 条有清晰路径的收口（S1）

- [x] 1.1 `ServerInfo` 三个 `volatile` 降为普通字段并更新过时注释；`AsyncPersistenceManager` 删除 `running`、`stop()` 改 `shutdownNow()`、`processQueue()` 改 `isInterrupted()` 循环；`RedisCacheService.pool` 改构造期 `final`、`jedisPool()` 改单行返回。
- [x] 1.2 销这 3 条基线（58 → 55），同步适配既有语义锁计数为 55；跑 3 个模块定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：RobotStateMachine 单 owner 论证（S1）

- [x] 2.1 `battleSubState` 降为普通字段、注释改为「仅由机器人消息链 owner 线程读写」；销 1 条基线（55 → 54），语义锁计数适配为 54；跑 robot-client 定向测试与门禁；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：登录服 2 条命令化收口（S1 / S2）

- [x] 3.1 新增 1 个 `LoginAuthCommand` 与 1 个 `LoginAuthOwnerSink`，5 个 handler 的 `handle()` 改解析 + 投递命令、原主体移入 `handleInOwnerThread`；`LoginRuntimeBootstrap` 在 `initializeGraph()` 之后经 `setGlobalActor` 接线图内全局 actor。
- [x] 3.2 `LoginSession` / `UserInfo` 的 `volatile` 降为普通字段；销 2 条基线（54 → 52），语义锁计数适配为 52；跑登录服定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 4. 子阶段 4：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [x] 4.1 新增 `VolatileDtoOwnershipContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_dtosShallHaveNoVolatileAndBaselineShrunk` 断言 6 文件零 `volatile`、基线 52 条且 6 个条目销项；`#s2_crossThreadWritesShallGoThroughCommands` 断言 5 个 `handle` 只投递命令、`shutdownNow()` / `final pool` 形态在位；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`。
- [ ] 4.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `volatile` 或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地 `authService` 调用 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 4.3 补证：`openspec validate confine-volatile-dto-fields --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据。
- [ ] 4.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 52 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `volatile-dto-ownership` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 4.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段修饰 / 构造器变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-volatile-dto-fields/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `AuthService` 的 `AtomicLong,ConcurrentHashMap` 与其余 52 条基线按后续批次逐批销项。
- 6 条 volatile 之外含 `volatile` 的复合条目（`ConnectionFsm` / `ScheduledTask` / `ServerConnectionManager` 等）另开批次。
