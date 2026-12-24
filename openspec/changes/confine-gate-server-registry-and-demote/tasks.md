# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**批 E**：先把 `GateServerManager` 主要读写入口经具名 `ProcessGlobalCommand` 收口到全局 actor 线程，再把三字段降为普通 `HashMap` 并销 1 条 `thread_ownership_allowlist.txt`（83 → 82）。不改门禁判据、不动其余 82 条登记文件、不改投递基线 8 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。每条验收记录命令、退出码、定向用例数与 commit hash。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 读面收口 | 1.x / 2.x | `GateServerRegistryDemotionContractTest#s1_readWriteShallBeConfinedToGlobalActor` |
| S2 降级与销项 | 3.1 / 3.2 | GS 连接管理 / Gate 注册 / 入站路由定向测试 + `GateServerRegistryDemotionContractTest#s2_containersShallBePlainHashMapsAndBaselineShrunk` |
| S3 门禁与基线保持 | 3.2 / 4.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `GateServerRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `GateServerManager.java` 三字段 `ConcurrentHashMap`、`ProcessService`、13 个对外 API、`VirtualExecutors.newVirtualScheduledExecutor` 30s 巡检；基线 `:87` 登记 `|process|ConcurrentHashMap|`，实测 83 条。
- [x] 0.2 实证写路径：`GateServerHandler:55` / `SceneNettyServer:53`（连接线程）与 `ConnectionCheckTask`（调度线程）；`BattleMessageService:245/276` 已在 `CreateBattleCommand` 命令体内。
- [x] 0.3 实证读点 18 处与线程归属；`ReportGCMsgHandler` 反查已在批 D 的 owner 线程 sink 内，`BattleMessageOutbound` / manager 出站为 battle 线程只读路径。
- [x] 0.4 实证既有命令形态与 `submitGateCommand` 不在第 13 步判据内；`ProcessGraphEntry:114` 是全局 actor 接线点。
- [x] 0.5 实证既有语义锁断言「线程归属基线 83 条」清单，销项后 SHALL 同步适配为 82。

## 1. 子阶段 1：窄接口、命令类与 owner 线程承接（S1）

- [x] 1.1 新增 `GateRegistryOwnerSink` 与具名命令类（`CheckGateConnectionsCommand` / `RegisterGateServerCommand` / `RemoveGateServerCommand`，A10 合规），`GateServerManager` 实现 sink、新增 `setGlobalActor` / `submitGateCommand`，`ProcessGraphEntry` 接线；验证 `mvn -q -pl scene-server -DskipTests compile` exit=0、`check_di_contract_coverage.py`（283 点）、`check_cross_thread_dispatch.py`（8 条）、`check_layer_hygiene.py --all` 通过。
- [x] 1.2 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：调用面收口（S1 / S2）

- [x] 2.1 `ConnectionCheckTask.run()` 改为投递 `CheckGateConnectionsCommand`；`GateServerHandler.handle` 解析后投递 `RegisterGateServerCommand`（`ok` 判定与 `close` 移入命令体）；`SceneNettyServer.onConnectionInactive` 投递 `RemoveGateServerCommand`。
- [x] 2.2 `GSUserOfflineHandler` / `AskEnterBattleHandler` 的按 channel 反查 gsid 移入命令体经 `GateRegistryOwnerSink` 解析；`GsUserOfflineCommand` / `AskEnterBattleCommand` 扩展 sink 入参，校验、日志键与动作顺序逐字保留。
- [x] 2.3 适配测试夹具（mock `submitGateCommand` / `submitGlobalCommand` 接 `ImmediateCommandAnswer`）与定向测试；跑 GS 连接 / Gate 注册 / 入站路由 / 离线 / 入场定向测试 exit=0 并记录用例数。
- [x] 2.4 子阶段 2 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：容器降级、语义锁与归档（S2 / S3）

- [ ] 3.1 `GateServerManager.java` 三字段降为 `HashMap`、`import` 收敛，13 个对外 API 与方法体逐字不动；从 `thread_ownership_allowlist.txt` 销 1 条（83 → 82），第 3 步 STALE 判据自然满足；同步适配既有语义锁基线计数断言为 82。
- [ ] 3.2 新增 `GateServerRegistryDemotionContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_readWriteShallBeConfinedToGlobalActor` 断言巡检 / 注册 / 断线与两个 handler 零就地读写且命令类在位；`#s2_containersShallBePlainHashMapsAndBaselineShrunk` 断言三字段 `HashMap`、文件零 `ConcurrentHashMap`、基线 82 条且不含 `GateServerManager.java|`；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`。
- [ ] 3.3 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；恢复任一就地读写 → `S1_TRUE_RED exit=1`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.4 补证：`openspec validate confine-gate-server-registry-and-demote --strict` exit=0；`git status --short` 确认未触碰其余登记文件与任何门禁脚本判据。
- [ ] 3.5 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 82 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；`scene-server` 全量测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `gate-server-registry-global-actor-demotion` 同步到主 spec，`openspec validate --specs` 通过；归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」；change 目录移至 `openspec/changes/archive/<date>-confine-gate-server-registry-and-demote/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 归档后由用户手动 push（`.codebuddy/rules/Git操作边界规则.md`：AI 只做本地 commit）。
- `BattleMessageOutbound` 与 manager 出站路径的 `getGateServer` 只读读点、出站命令化另开批次，SHALL NOT 写成已收口。
- 批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位与「基线到期 / 批次判据」门禁增强另开 change。
- 本次字段类型 / 方法签名变更属 P1 结构变更，发布走停服更新，SHALL NOT 作为 hotfix patch。
