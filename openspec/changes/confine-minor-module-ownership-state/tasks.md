# Tasks

## 0. 实施前实证复核

- [x] 0.1 实证基线 38 条 = 16 条框架合法边界 + 22 条可销项；用户裁定本轮做「小模块合并 6 条」（all-in-one 2 / scene-server 2 / gate 1 / login 1），6 个条目均为 `|process|`，未登记契约作用域基线。
- [x] 0.2 实证 2 个跨线程入口（`TryRegisterTask` 调度线程读 `registered`、`SceneCfgSyncMessageHandler` 入站连接线程写两个 flag）；`ServerStateManager` / `ServerHealthChecker` 为装配期单线程 + 运行期健康检查任务单 owner；`GateNettyServer` 的 `ConcurrentHashMap` 只在返回类型；`DamageService.calculateDamage` 与 `SDKConnector.checkLoginAsync/checkLogin` 生产零调用。
- [x] 0.3 实证 scene-server 命令化骨架（`SceneGlobalActorRuntime` / `GlobalActorCommandSink` / `ProcessGlobalCommand`、`ProcessGraphEntry.getGlobalActor()` 包级可见、`cfgSyncService.init()` 在图初始化之后）；`check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` 不含 `submit`。
- [x] 0.4 基线门禁值来自批 N 最终回归：第 3 步 38 条、第 4 步 DI 283 点、第 13 步投递 8 条、第 14 步 `refs=155`；既有语义锁断言「线程归属基线 38 条」共 15 文件 / 26 处。

## 1. 子阶段 1：2 个配置握手入口命令化（S2）

- [x] 1.1 新增 `SceneCfgSyncTryRegisterCommand` / `SceneCfgSyncServerMessageCommand`；`TryRegisterTask` / `SceneCfgSyncMessageHandler` 改为投递命令，`SceneCfgSyncService` 加 `setGlobalActor` 与两个 `InOwnerThread` 主体；`SceneRuntimeBootstrap` 在图初始化后接线；3s 调度周期、消息 ID 与 `owns()` 判定不变。
- [x] 1.2 跑 scene-server / login-server / all-in-one 定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：6 个文件降级与销 6 条基线（S1）

- [ ] 2.1 6 个文件 `ConcurrentHashMap` → `HashMap`、`AtomicBoolean` → `boolean`、`AtomicInteger` → `int` + `++field`、`getActiveConnections()` 返回类型 → `Map`；删对应 import，字段注释补 owner 线程；方法体业务逻辑、日志键与对外 API 零改动。
- [ ] 2.2 销 6 条基线（38 → 32），适配 15 个既有语义锁共 26 处计数断言为 32；跑定向测试与 `check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：语义锁、真红、最终回归与归档（S1 / S2 / S3）

- [ ] 3.1 新增 `MinorModuleOwnershipDemotionContractTest`：`#s1_sixFilesShallHoldNoConcurrentProtectionAndBaselineShrunk` 断言 6 文件零违规 API、基线 32 条且 6 个条目销项；`#s2_configHandshakeShallGoThroughCommands` 断言 2 个入口零就地写、命令类与 bootstrap 接线在位；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`、DI 覆盖门禁判据与跨作用域门禁判据；DI 283 点、`refs=155` 由 `check_all.py` 输出复核。
- [ ] 3.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回并发容器 / 原子类或回添基线条目 → `S1_TRUE_RED exit=1`；恢复任一就地 `tryRegister` / `onServerMessage` 调用 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.3 补证：`openspec validate confine-minor-module-ownership-state --strict` exit=0；`git status --short` 确认未触碰其余登记文件、5 个 `.proto` 与任何门禁脚本判据；本地 commit（未 push）并记录 hash。
- [ ] 3.4 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 32 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；全库测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `minor-module-ownership-demotion` 同步到主 spec，`openspec validate --specs` 通过。
- [ ] 3.5 归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」（`移植文档沉淀规则.md` §4）与「字段类型 / 返回类型窄化属 P1 结构变更，发布走停服更新」；change 目录移至 `openspec/changes/archive/<date>-confine-minor-module-ownership-state/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- common 9 条框架耦合项（`ServerConnectionManager` / `VirtualThreadNettyServer` / `VirtualThreadServerFramework` / `NacosAwareConnector` 等）需先论证框架入口的 owner 线程归属，再决定是命令化收口还是按规则 3 登记为合法边界，SHALL NOT 直接降级容器。
- `SDKConnector` 后续接线时 SHALL 先把 `SdkLoginCheckTask` 的 `pendingRequests.remove` 经命令通道收口；`DamageService` 遗留入口删除时一并移除 once-flag。
- 其余 32 条基线（含 16 条框架合法边界）与 robot-client 7 条按后续批次逐批销项。
