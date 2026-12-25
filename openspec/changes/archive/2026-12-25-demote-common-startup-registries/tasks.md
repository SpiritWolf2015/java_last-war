# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证剩余基线 62 条，17 条「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」按规则 §3 规则 3 SHALL NOT 销项；`common` 3 张表登记 `|process|ConcurrentHashMap|`。
- [x] 0.2 实证 `MessageHandlerManager` 的契约作用域错位与 J10 跨族依赖冲突（改契约声明会令 `refs` 155 → 159），按用户裁定本批回退该文件、留专门批次。
- [x] 0.3 实证 `ThreadedMessageRouter` 单字段、`MessageDeserializerRegistry.register` 生产零调用（仅 `MessageDeserializerFactory` 读静态接口）、`ServiceInstance.addMetadata` 在 `serviceRegistry.register(...)` 之前完成。
- [x] 0.4 实证 `ServiceInstance.getMetadata()` 4 处读调用面与 `setMetadata` 2 处构造期调用；`SerializerFactory` 的 DCL volatile 注释明确 SHALL NOT 删除。
- [x] 0.5 实证既有语义锁断言「线程归属基线 62 条」清单 9 个文件，以及 `check_all.py` 当前门禁值（DI 283 点、投递 8 条、J10 `refs=155`、线程归属 62 条）。

## 1. 子阶段 1：4 表降级与基线销项（S1 / S2）

- [x] 1.1 `ThreadedMessageRouter` / `MessageDeserializerRegistry` / `ServiceInstance` 的 `ConcurrentHashMap`（含防御性拷贝）改为普通 `HashMap`，`import` 收敛，字段 `final` / `static final` 保持；`MessageDeserializerRegistry` 的 `putIfAbsent` 改为装配期单线程等价的 `get` + `put`；对外 API 与日志键逐字不动。
- [x] 1.2 从 `scripts/ci/thread_ownership_allowlist.txt` 销 3 条（62 → 59），第 3 步 `STALE` 判据自然满足；同步适配 10 个既有语义锁基线计数断言为 59；跑 `common` 全量测试与 `check_all.py` 全 14 步 exit=0（DI 283 点、投递 8 条、J10 `refs=155` 不变）；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [x] 2.1 新增 `CommonStartupRegistryDemotionContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_registriesShallBePlainHashMapsAndBaselineShrunk` 断言 3 文件零 `ConcurrentHashMap` / `putIfAbsent`、基线 59 条且 3 个条目销项；`#s2_writesShallStayInStartupAssembly` 断言静态注册表模块表以 `get` + `put` 建表、`MessageDeserializerRegistry.register` 生产零调用；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`。
- [x] 2.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一 `putIfAbsent` → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 2.3 补证：`openspec validate demote-common-startup-registries --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据。
- [x] 2.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 59 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `common-startup-registry-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [x] 2.5 归档说明注明「纯 Java 容器形态与基线销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-demote-common-startup-registries/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `MessageHandlerManager` 的契约作用域错位 + J10 跨族依赖专门批次（需先对齐契约声明或收口 `ServerSession` 等 4 处持有者）。

- `MessageDeserializerRegistry` 静态注册表的死代码治理（生产零 `register` 调用）另开批次。
- 其余 59 条基线（含 17 条框架合法边界）、`SerializerFactory` 的 DCL volatile、配置下发命令化与 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag 按后续批次逐批处理。
