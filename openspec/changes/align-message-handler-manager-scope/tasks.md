# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证剩余线程归属基线 59 条、契约作用域基线 26 条；`MessageHandlerManager` 同时登记在两份基线里（`|process|ConcurrentHashMap|` 与 `declared=tcpsession measured=process`）。
- [x] 0.2 实证 4 处跨族引用：`ServerSession` 字段 + 2 个构造参数、`VirtualThreadServerFramework` 字段；`cross_refs()` 只扫描字段 / 构造参数，不看方法返回类型。
- [x] 0.3 实证 `getHandlerManager()` 调用面（`VirtualThreadNettyServer` / `MessageHandlerScanner` / `GateNettyServer` / `SceneNettyServer` / `SceneCfgSyncService`），`CommonLayerContractTest` 的 TCP 会话链清单为 5 个类。
- [x] 0.4 实证批 I 回退原因：改契约声明为 `ProcessDao` 会令 J10 `refs` 155 → 159；本批需先收口 4 处引用再改契约，并同时降级容器才能销线程归属条目。
- [x] 0.5 实证既有语义锁断言「线程归属基线 59 条」清单 10 个文件，以及 `check_all.py` 当前门禁值（DI 283 点、投递 8 条、J10 `refs=155`、线程归属 59 条）。

## 1. 子阶段 1：窄接口、契约对齐、容器降级与基线销项（S1 / S2）

- [x] 1.1 新增 `InboundHandlerLookup` / `InboundHandlerRegistry` 两个无契约标记窄接口；`MessageHandlerManager implements ProcessDao, InboundHandlerRegistry`；`ServerSession` 字段与 2 个构造参数改为 `InboundHandlerLookup`，`VirtualThreadServerFramework` 字段改为 `InboundHandlerRegistry`，`getHandlerManager()` 返回类型与外部调用点逐字不动。
- [x] 1.2 `MessageHandlerManager` 的 `handlersByPeer` 两级 `ConcurrentHashMap` 降为普通 `HashMap`，`table(MessagePeer)` 的 `putIfAbsent` 改为 `get` + `put`，`import` 与局部变量泛型收敛；分表语义、`checkNoConflict` fail-fast 与日志键逐字保留。
- [x] 1.3 `CommonLayerContractTest` 的 `TCP_SESSION_CHAIN_CLASSES` 由 5 个收敛为 4 个（移除 `MessageHandlerManager`），注释与 Scenario 标题更新；从两份基线各销 1 条（59 → 58、26 → 25），同步适配 10 个既有语义锁基线计数断言为 58；跑 `common` 全量测试与 `check_all.py` 全 14 步 exit=0（J10 `refs=155`、DI 283 点不变）；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [ ] 2.1 新增 `MessageHandlerManagerScopeContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_contractShallMatchScopeAndBaselinesShrunk` 断言声明 `ProcessDao`、文件零 `TcpSessionDao` / `ConcurrentHashMap` / `putIfAbsent`、两份基线 58 / 25 条且不含该文件条目；`#s2_crossFamilyRefsShallGoThroughNarrowInterfaces` 断言 4 处引用为窄接口、两个窄接口无契约标记、`getHandlerManager()` 返回类型不变；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`。
- [ ] 2.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把契约改回 `TcpSessionDao`、字段改回 `ConcurrentHashMap` 或回添任一条目 → `S1_TRUE_RED exit=1`；恢复任一跨族具体类型字段 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 2.3 补证：`openspec validate align-message-handler-manager-scope --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据。
- [ ] 2.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 58 条 / 契约作用域 25 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `message-handler-manager-scope-alignment` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 2.5 归档说明注明「纯 Java 契约声明与基线销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「implements / 构造器参数类型变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-align-message-handler-manager-scope/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 其余 58 条线程归属基线与 25 条契约作用域基线按后续批次逐批销项。
- 6 条 volatile DTO、central 5 个注册表、`MessageDeserializerRegistry` 静态注册表死代码治理另开批次。
