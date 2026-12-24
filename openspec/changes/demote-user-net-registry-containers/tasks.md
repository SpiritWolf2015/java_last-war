# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**批 D**：先把 `UserNetRegistry` 主要读写入口经具名 `ProcessGlobalCommand` 收口到全局 actor 线程，再把两字段降为普通 `HashMap` 并销 1 条 `thread_ownership_allowlist.txt`（84 → 83）。不改门禁判据、不动 `GateServerManager` 与其余 83 条登记文件、不改投递基线 8 条 / J10 `BattleService|6|0|` / `refs=155` / DI 283 点。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。每条验收记录命令、退出码、定向用例数与 commit hash。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 读面收口 | 1.x / 2.x | `UserNetRegistryDemotionContractTest#s1_readWriteShallBeConfinedToGlobalActor` + `SceneInboundGlobalActorDispatchContractTest`（既有） |
| S2 降级与销项 | 3.1 / 3.2 | 网络信息 / 入站路由 / 注册表定向测试 + `UserNetRegistryDemotionContractTest#s2_containersShallBePlainHashMapsAndBaselineShrunk` |
| S3 门禁与基线保持 | 3.2 / 4.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `UserNetRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `UserNetRegistry.java` 两字段 `ConcurrentHashMap`、`ProcessDao`、9 个对外 API、私有 `packNetInfoKey`，方法体无同步原语；基线 `:76` 登记 `|process|ConcurrentHashMap|`，实测 84 条。
- [x] 0.2 实证写路径：`NotifyUserNetInfoChangeHandler:56` / `NotifyUserOnlineHandler:56` / `GSUserOfflineHandler:69` / `NotifyUserOfflineHandler:50` 在连接线程；`BattleMessageService:143` 与 `clear()` 已在命令体内。
- [x] 0.3 实证读路径：`AskEnterBattleHandler:51`、`ReportGCMsgHandler` 的 `resolveGuidFromGateForward`（23 处调用）、`GSUserOfflineHandler:63`、`BattleService:708/:1364`、`BattleMessageOutbound:46`。
- [x] 0.4 实证既有命令形态（`CreateBattleCommand` / `RouteInboundBattleMessageCommand` / 3 个进程级窄接口 / `ImmediateCommandAnswer`）与 `submitGlobalCommand` 不在第 13 步 `DISPATCH_NAMES` 内。
- [x] 0.5 实证 5 个既有语义锁断言「线程归属基线 84 条」，销项后 SHALL 同步适配为 83；`openspec validate --strict` 产物通过。

## 1. 子阶段 1：窄接口、命令类与 owner 线程承接（S1）

- [x] 1.1 新增 `UserNetRegistryOwnerSink` 等进程级窄接口与具名 `ProcessGlobalCommand` 类（一文件一主体、A10 合规），`EnhancedBattleSessionManager` 实现 sink 并在 `xxxInOwnerThread` 方法内承接网络信息更新 / 清理、离线标记链、guid 反查分发、`ReportGCMsg` 分发与出站下发；验证 `mvn -q -pl scene-server -DskipTests compile` exit=0、`check_di_contract_coverage.py`（283 点）、`check_cross_thread_dispatch.py`（8 条）、`check_layer_hygiene.py --all` 通过。
- [x] 1.2 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 2. 子阶段 2：handler 与 BattleService 调用面收口（S1 / S2）

- [x] 2.1 改 6 个 `handler/*Handler.java` 的 `handle` 为「反序列化 + 校验 + `submitGlobalCommand(new XxxCommand(...))`」，原主体改名 `xxxInOwnerThread` 由 sink 在 owner 线程内调用，校验、日志键与动作顺序逐字保留；`ReportGCMsgHandler` 23 个私有分发方法原地不动。
- [x] 2.2 `BattleService.broadcastToBattle` / `sendToSingleUser` 的 2 处 `getUserNetInfo` 改为投递具名命令，命令体经 sink 在全局 actor 线程读 netInfo 并聚合下发，保留 `missingNetInfo` 计数、`[BATTLE_FLOW]` 日志键与 `OrderPostToGC` 组包形态。
- [x] 2.3 适配测试夹具（mock `submitGlobalCommand` 接 `ImmediateCommandAnswer`）与定向测试；跑网络信息 / 入站路由 / 阶段 / 入场 / 出站相关定向测试 exit=0 并记录用例数；`git diff` 复核未触碰 `GateServerManager` 与其余登记文件。
- [x] 2.4 子阶段 2 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0；本地 commit（未 push）并记录 hash。

## 3. 子阶段 3：容器降级、语义锁与归档（S2 / S3）

- [x] 3.1 `UserNetRegistry.java` 两字段降为 `HashMap`、`import` 收敛，9 个对外 API 与方法体逐字不动；从 `thread_ownership_allowlist.txt` 销 1 条（84 → 83），第 3 步 STALE 判据自然满足；同步适配 5 个既有语义锁基线计数断言为 83。
- [x] 3.2 新增 `UserNetRegistryDemotionContractTest`（S1/S2/S3 源码语义锁、一文件一主体、A10 合规）：`#s1_readWriteShallBeConfinedToGlobalActor` 断言 6 个 handler 与 `BattleService` 零就地读写且命令类在位；`#s2_containersShallBePlainHashMapsAndBaselineShrunk` 断言两字段 `HashMap`、文件零 `ConcurrentHashMap`、基线 83 条且不含 `UserNetRegistry.java|`；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串、投递基线 8 条、`BattleService|6|0|`。
- [ ] 3.3 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；恢复任一就地读写 → `S1_TRUE_RED exit=1`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 3.4 补证：`openspec validate demote-user-net-registry-containers --strict` exit=0；`git status --short` 确认未触碰 `GateServerManager` 等其余登记文件与任何门禁脚本判据。
- [ ] 3.5 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 83 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；`scene-server` 全量测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `user-net-registry-global-actor-demotion` 同步到主 spec，`openspec validate --specs` 通过；归档说明注明「纯 Java 命令化收口与容器销项，无 C++ 语义变更，不同步对应服务器知识库」；change 目录移至 `openspec/changes/archive/<date>-demote-user-net-registry-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 归档后由用户手动 push（`.codebuddy/rules/Git操作边界规则.md`：AI 只做本地 commit）。
- `BattleMessageOutbound` 的 `getUserNetInfo` 只读路径与出站命令化另开批次，SHALL NOT 写成已收口。
- 批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位与「基线到期 / 批次判据」门禁增强另开 change。
- 本次字段类型 / 方法签名变更属 P1 结构变更，发布走停服更新，SHALL NOT 作为 hotfix patch。
