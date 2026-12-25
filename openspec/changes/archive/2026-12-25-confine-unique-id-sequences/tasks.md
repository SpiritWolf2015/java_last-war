# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证剩余基线 72 条，其中 17 条「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」按规则 §3 规则 3 SHALL NOT 销项；6 条 reason 为「唯一 ID 序列」。
- [x] 0.2 实证 4 条共享 `AtomicLong` 的装配链：`GateGlobalActorRuntime` ↔ `GateGlobalTickProbe`、`RobotGlobalActorRuntime` ↔ `RobotGlobalTickProbe`、`CentralGlobalActorRuntime` ↔ `CentralTickAction` ↔ `TickState`、`ServerManager` ↔ `ServerIdAllocator`；生产代码零 `getTickCount()` 调用，仅 3 个 `*ProcessGraphSmokeTest` 轮询。
- [x] 0.3 实证 `TickState` 的 `CopyOnWriteArrayList` 注册在 `start()` 之前完成；`ServiceRefreshListener` 在 Nacos 回调线程就地 `refreshService`；`BalanceProcessGraphEntry` 先 `init()` 后 `start()`。
- [x] 0.4 实证 `BattleRuntimeContext` 2 个 `AtomicLong`、`SightSystem` 5 个 `AtomicLong`、`RobotSkillMemory` 的 `ConcurrentHashMap` 均在 battle 单 owner 线程内；既有语义锁断言「线程归属基线 72 条」清单 7 个文件。
- [x] 0.5 实证 `check_all.py` 当前门禁值：DI 283 点、投递 8 条、J10 `refs=155` 与 `BattleService|6|0|`、线程归属 72 条。

## 1. 子阶段 1：battle 内 3 条机械降级（S1）

- [x] 1.1 `BattleRuntimeContext` 2 个 `AtomicLong` 降为普通 `long`，`SightSystem` 5 个 `AtomicLong` 降为普通 `long`，`RobotSkillMemory` 的 `ConcurrentHashMap` 降 `HashMap`；`incrementAndGet` / `getAndDecrement` / `set` 改为等价运算，C++ 注释与起点常量逐字保留。
- [x] 1.2 销这 3 条基线（72 → 69），同步适配 7 个既有语义锁基线计数断言为 69；跑 `BattleRuntimeContextObjGuidTest` 等定向测试、`scene-server` 全量测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：通用计数查询命令与 3 服 tick 计数收口（S1 / S2）

- [x] 2.1 新增 `common/actor/TickCountQueryCommand`（`LongSupplier` + `LongConsumer`，`ProcessGlobalCommand`）；`GateGlobalTickProbe` / `RobotGlobalTickProbe` 降 `long` 并实现 `LongSupplier`，`TickState` 降 `long` + `ArrayList` 并实现 `LongSupplier`。
- [x] 2.2 三个 `*GlobalActorRuntime` 删除自身 `AtomicLong` 字段、持有 probe/state，`getTickCount()` 改 `submitTickCountQuery(LongConsumer)`；3 个 `*ProcessGraphSmokeTest` 改为提交查询命令后轮询不可变快照。
- [x] 2.3 销 3 条目标基线 + 2 条 `STALE` 连带条目（69 → 64），同步适配既有语义锁计数为 64；跑 4 个模块定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：balance ID 序列命令化（S1 / S2）

- [x] 3.1 新增 `RefreshServersCommand` 与 `ServerIdSequence` / `ServerViewRefreshSink` / `GlobalActorCommandSink` 窄接口；`ServiceRefreshListener` 改投递命令，`ServerManager.init()` 初次拉取走命令体，`serverIdGenerator` 降 `long` 并实现窄接口，`ServerIdAllocator` 改持有窄接口；`BalanceProcessGraphEntry` 调整为先 `globalActor.start()` 再 `serverManager.init()`。
- [x] 3.2 销 `ServerIdAllocator` 条目（64 → 63），`ServerManager` 条目 `allowed_apis` 收紧为 `ConcurrentHashMap`，同步适配既有语义锁计数为 63；跑 balance 定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 4. 子阶段 4：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [x] 4.1 新增 `UniqueIdSequenceOwnershipContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_sequencesShallBeOwnerThreadPlainState` 断言 7 文件零 `AtomicLong` / `CopyOnWriteArrayList` / `ConcurrentHashMap`；`#s2_crossThreadReadsShallGoThroughCommands` 断言 actor runtime 无 `getTickCount()`、`ServiceRefreshListener` 零就地 `refreshService`、命令类在位；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、基线 63 条。
- [x] 4.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `AtomicLong` 或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地读计数 / 就地刷新 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [x] 4.3 补证：`openspec validate confine-unique-id-sequences --strict` exit=0；`git status --short` 确认未触碰其余 63 个登记文件与任何门禁脚本判据。
- [x] 4.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 63 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；`scene-server` 全量测试与 4 个相关模块定向测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `unique-id-sequence-ownership` 同步到主 spec，`openspec validate --specs` 通过。
- [x] 4.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / implements / 构造器签名变更属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-unique-id-sequences/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- `ServerManager` 的两个 `ConcurrentHashMap` 与其余 63 条基线按后续批次逐批销项。
- 配置下发的连接会话线程 → 全局 actor 命令化、`SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag 另开批次。
