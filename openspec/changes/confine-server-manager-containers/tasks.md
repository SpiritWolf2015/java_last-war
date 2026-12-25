# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证 `ServerManager` 基线 `:9` 登记 `|process|ConcurrentHashMap|`、两字段 `servers` / `instanceKeyToId`，当前 63 条。
- [x] 0.2 实证写侧：`refreshService` 已在 `RefreshServersCommand` 命令体、`addServer` / `removeServer` 生产零调用、`updateServerStatus` 由 `HealthCheckHandler` 连接线程调用。
- [x] 0.3 实证读侧：4 个 handler 在连接线程读容器并组 Map / 记日志；`BalanceHandlerContractTest` 注明它们不真正写下行协议。
- [x] 0.4 实证装配链：`BalanceServerConfiguration` 4 个工厂方法由 `BalanceRuntimeBootstrap.start()` 显式调用，`graphEntry.getGlobalActor()` 同包可访问且 `BalanceGlobalActorRuntime` 实现 `GlobalActorCommandSink`。
- [x] 0.5 实证既有语义锁断言「线程归属基线 63 条」清单 8 个文件，以及 `check_all.py` 当前门禁值（DI 283 点、投递 8 条、J10 `refs=155`、线程归属 63 条）。

## 1. 子阶段 1：4 个 handler 读面命令化（S2）

- [x] 1.1 新增 4 个窄接口（`HealthCheckOwnerSink` / `LoadBalanceOwnerSink` / `ServerListOwnerSink` / `ServerStatusOwnerSink`）与 4 个具名命令类（A10 合规、无 lambda / switch），命令体经窄接口在 owner 线程内承接原分支、容器读写、Map 组包与日志键。
- [x] 1.2 改 4 个 handler：`handle()` 只做解析 + 投递命令，原主体搬入 `xxxInOwnerThread`；`BalanceServerConfiguration` 的 4 个工厂方法加 `GlobalActorCommandSink` 参数，`BalanceRuntimeBootstrap` 传 `graphEntry.getGlobalActor()`。
- [x] 1.3 适配 `BalanceHandlerContractTest` 的「立即执行命令体」夹具；跑 `balance-server` 全量测试与 `check_all.py` 全 14 步 exit=0（投递基线 8 条、DI 283 点不变）；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：两字段降级与基线销项（S1 / S2）

- [x] 2.1 `ServerManager` 两字段由 `ConcurrentHashMap` 改为普通 `HashMap`（`final` 保留），`import` 收敛，对外 API 与方法体逐字不动。
- [x] 2.2 从 `scripts/ci/thread_ownership_allowlist.txt` 销 1 条（63 → 62），第 3 步 `STALE` 判据自然满足；同步适配 8 个既有语义锁基线计数断言为 62；跑 `balance-server` 全量测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [ ] 3.1 新增 `ServerManagerContainerDemotionContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_containersShallBePlainHashMapsAndBaselineShrunk` 断言两字段 `HashMap`、文件零 `ConcurrentHashMap`、基线 62 条且不含 `ServerManager.java|`；`#s2_readWriteShallBeConfinedToGlobalActor` 断言 4 个 `handle` 只投递命令、`xxxInOwnerThread` 在位、4 个命令类与工厂接线在位；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 283 点。
- [ ] 3.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；恢复任一就地读写 → `S1_TRUE_RED exit=1`；把任一字段改回 `ConcurrentHashMap` 或回添该基线条目 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.3 补证：`openspec validate confine-server-manager-containers --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据。
- [ ] 3.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 62 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `server-manager-container-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 3.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / 构造器签名变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-server-manager-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 4 个 handler 的真实下行协议补齐（`sendXxxResponse` 当前只记日志）另开批次，SHALL 在 owner 线程内组包。
- 其余 62 条基线按后续批次逐批销项；配置下发命令化与 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag 留后续批次。
