# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**批 C 容器降级与首次基线销项批次**：把 `BattleSessionRegistry` 三字段降为普通 `HashMap`，从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84）。不改门禁判据、不动 `UserNetRegistry` / `GateServerManager` 等其余 84 条登记文件、不改 `cross_thread_dispatch_allowlist.txt` 8 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|` / `refs=155` 与 DI 覆盖 283 点。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。每条验收记录命令、退出码、定向用例数与 commit hash。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 降级与销项 | 1.1 / 1.2 / 2.1 | `BattleSessionRegistryDemotionContractTest#s1_containersShallBePlainHashMapsAndBaselineShrunk` |
| S2 注册表读写等价 | 1.1 / 2.1 | `BattleSessionRegistryTest` / `BattleConcurrentLifecycleTest` / `CreateBattleThreadStartOrderTest` / `EnhancedBattleSessionManagerDuplicateBattleTest` + `BattleSessionRegistryDemotionContractTest#s2_registryApiShallStayEquivalent` |
| S3 门禁与基线保持 | 1.2 / 2.2 / 3.1 | `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`（既有）+ `BattleSessionRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 实证 `BattleSessionRegistry.java` 三字段 `battleSessions` / `battleInfos` / `userToBattle` 均为 `ConcurrentHashMap`，`import java.util.concurrent.ConcurrentHashMap`，18 个对外方法体无同步原语。
- [x] 0.2 实证写路径已命令化：`CreateBattleCommand` / `BattleUnregisterTask` / `ClearBattleMappingsCommand` / `RouteInboundBattleMessageCommand`，`submitGlobalCommand` 是唯一跨线程写入口，无内联执行分支。
- [x] 0.3 实证基线第 75 行 `BattleSessionRegistry.java|process|ConcurrentHashMap|`；`check_thread_ownership_no_lock.py` 实测 `allowlist=85 used=85 violations=0 stale=0`，`STALE` 判据按「已无登记违规 API」判定。
- [x] 0.4 实证测试面：`BattleSessionRegistryTest` / `BattleConcurrentLifecycleTest`（`PARALLELISM=4` 并发创建但不写注册表）/ `CreateBattleThreadStartOrderTest` / `EnhancedBattleSessionManagerDuplicateBattleTest` / `BattleMoveSyncOutboundWiringTest`；无对三字段的并发写测试。
- [x] 0.5 实测其余门禁：投递 8 条、J10 `BattleService|6|0|` 与 `refs=155`、DI 覆盖 283 点；`check_all.py` 14 步当前全绿。
- [x] 0.6 复核 `process-global-actor` / `thread-ownership-no-lock` / `battle-state-datasource` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement；如实登记 `BattleService` 剩余 13 处 manager 读点为后续批次，不在本 change 范围。

## 1. 子阶段 1：三字段降级与基线销项（S1 / S2 / S3）

- [x] 1.1 改 `BattleSessionRegistry.java`：`import` 与三字段声明/初始化改为 `HashMap`，其余 18 个方法、Javadoc 与类注释逐字不动；验证 `python scripts/ci/check_thread_ownership_no_lock.py` 在删条目后 `allowlist=84 used=84 violations=0 stale=0`、`python scripts/ci/check_hotswap_shape.py --all` / `check_java_size.py --all` / `check_layer_hygiene.py --all` 通过。
- [x] 1.2 从 `scripts/ci/thread_ownership_allowlist.txt` 删除第 75 行条目（85 → 84）；`mvn -q -pl scene-server -Dtest=BattleSessionRegistryTest,BattleConcurrentLifecycleTest,CreateBattleThreadStartOrderTest,EnhancedBattleSessionManagerDuplicateBattleTest,BattleMoveSyncOutboundWiringTest test` exit=0 并记录用例数；同步适配 4 个既有源码语义锁的「线程归属基线 85 条」断言为 84 条；`git diff` 复核未触碰其余登记文件、三份基线与任何门禁脚本判据。
- [x] 1.3 子阶段 1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 84 条、第 4 步 283 点、第 13 步 8 条、第 14 步 `refs=155`）；本地 commit（未 push）并记录 hash。

## 2. 语义锁与真红验证（S1 / S2 / S3）

- [ ] 2.1 新增 `scene-server/src/test/java/.../sceneserver/process/BattleSessionRegistryDemotionContractTest.java`（一文件一主体、A10 合规、沿用 `readRepo` 兼容 surefire cwd 形态）：`#s1_containersShallBePlainHashMapsAndBaselineShrunk` 断言三字段为 `HashMap`、文件零 `ConcurrentHashMap`、线程归属基线 84 条且不含 `BattleSessionRegistry.java|`；`#s2_registryApiShallStayEquivalent` 断言 8 类具名入口与既有方法体仍在；`#s3_gatesAndBaselinesShallStayIntact` 断言第 3 步判据字符串（`STALE` / `UNDECLARED_API` / `CONTRACT_SCOPE_CHANGED`）、投递基线 8 条、`BattleService|6|0|`。
- [ ] 2.2 真红验证（记录每处 exit）：`BASELINE_GREEN exit=0`；把任一字段改回 `ConcurrentHashMap` 或回添基线条目 → `S1_TRUE_RED exit=1`；删注册表任一具名入口 → `S2_TRUE_RED exit=1`；往投递基线追加条目 → `S3_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。恢复用 `git checkout -- <file>`，SHALL NOT 残留探针。
- [ ] 2.3 补证：`openspec validate demote-battle-session-registry-containers --strict` exit=0；`git status --short` 确认未触碰 `UserNetRegistry` / `GateServerManager` 等其余登记文件与任何门禁脚本判据。

## 3. 最终回归与归档

- [ ] 3.1 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0（含第 3 步 84 条、第 4 步 283 点、第 5 步 `--all`、第 11 步 J1~J9、第 12 步规模、第 13 步 8 条、第 14 步 `refs=155`）；全部定向测试 exit=0 并记录用例数；按 `openspec-sync-specs` 把 `battle-session-registry-container-demotion` 同步到主 spec，`openspec validate --specs` 通过；归档说明注明「纯 Java 容器形态与基线销项，无 C++ 语义变更，不同步对应服务器知识库」；change 目录移至 `openspec/changes/archive/<date>-demote-battle-session-registry-containers/`，本地 commit 后报告 hash（未 push）。

## Workflow follow-up

- 归档后由用户手动 push（`.codebuddy/rules/Git操作边界规则.md`：AI 只做本地 commit）。
- 批 D `UserNetRegistry`（含 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位与「基线到期 / 批次判据」门禁增强另开 change。
- `BattleService` 剩余 13 处 `enhancedBattleSessionManager.` 进程级编排侧读点的进一步收口另开批次，SHALL NOT 写成已收口。
- 本次字段类型变更属 P1 结构变更，发布走停服更新，SHALL NOT 作为 hotfix patch。
