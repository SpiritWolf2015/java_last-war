# Tasks

本 change 是「战斗会话注册表分批销项」路线图的批 1，以销 `thread_ownership_allowlist.txt` 的 1 条基线条目（85 → 84）为验收边界。用户裁定：只做本批、不改门禁判据、不扩其它基线条目；apply 阶段实证后用户裁定修订产物为「入站 / 出站编排整体命令化」形态；每子阶段独立验证、独立本地 commit（不 push），change 保持 ACTIVE 直到批 1 验收完成。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

### Scenario → 命名验收项 / 测试映射

| Scenario | 命名验收项 | 测试类 / 方法（名称须含该引用） |
|---|---|---|
| S1 容器降级与基线销项 | 4.1 / 4.4 / 5.1 | `BattleSessionRegistrySingleOwnerContractTest#s1_registryShallBeOwnedByGlobalActorWithoutConcurrencyApis` |
| S2 写点落在 owner 线程业务方法内 | 1.4 / 4.3 / 5.1 | `BattleSessionRegistrySingleOwnerContractTest#s2_allRegistryWritesShallBeDeliveredAsNamedCommands` |
| S3 读点在全局 actor 线程完成 | 2.3 / 3.3 / 4.3 | `BattleSessionRegistrySingleOwnerContractTest#s3_registryReadsShallRunOnGlobalActor` |

## 0. 实施前实证复核（已完成）

- [x] 0.1 实测 `check_thread_ownership_no_lock.py` 对 `BattleSessionRegistry.java` 的 `code_hits={'ConcurrentHashMap'}`、`scope_of()=process`，且基线登记为 `process|ConcurrentHashMap|进程级注册表 / 全局单例（跨线程共享，待逐批销项）`；全库实跑 `allowlist=85 used=85 violations=0 stale=0`。
- [x] 0.2 全库 grep 复核 6 个写点（`EnhancedBattleSessionManager.java:104/117/176/196/465/592`）与读面（`handler/`、`service/`、`battle/manager/*Outbound`），确认 `ProcessGraphEntry:114-115` 无条件接线 global actor。
- [x] 0.3 实测 `check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` 不含 `submit`，`cross_thread_dispatch_allowlist.txt` 中 `EnhancedBattleSessionManager` 为 `calls=1`，新增 `GlobalActorCommandSink.submit` 不改变其计数。
- [x] 0.4 复核既有 `process-global-actor` / `thread-ownership-no-lock` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 apply 阶段实证：`BattleMessageService.java:85/95/156/169/174` 是同步建战链且 `create-battle-thread-start-order` spec 锁定时序，测试夹具不接线 global actor；据此修订 design D1/D2/D3/D4、spec S2 与本任务清单为「入站 / 出站编排整体命令化」。

## 1. 子阶段 1：建战链命令化 + 测试夹具（S2）

落地目录为 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/`；命令体在进程全局 actor 线程（唯一 owner，scope=process）内直接调原业务方法。

- [x] 1.1 新建 `CreateBattleCommand.java`（单一顶层类型 `CreateBattleCommand`，`implements ProcessGlobalCommand` 即 `ProcessPojo` 契约，A10 无嵌套 / 匿名 / lambda / 方法引用 / switch；类 ≤2000 有效行、方法 ≤200），持有 `BattleMessageService` 与 `ctx` / `msgId` / `messageBytes`，`execute()` 调 `handleCreateBattleInOwnerThread(...)`；验证：`python scripts/ci/check_hotswap_shape.py` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [x] 1.2 改 `service/BattleMessageService.java`：`handleCreateBattle` 改为经 `EnhancedBattleSessionManager.submitGlobalCommand(new CreateBattleCommand(...))` 投递，原逻辑逐字搬入 `handleCreateBattleInOwnerThread`，返回值语义改为「投递成功」；验证：`mvn -pl scene-server -Dtest=CreateBattleThreadStartOrderTest,BattleMessageServiceDuplicateCreateBattleTest,BattleMessageServiceAiNetInfoTest test` 绿（同步 sink 夹具见 1.3）。
- [x] 1.3 新建测试夹具 `scene-server/src/test/java/.../ImmediateGlobalActorCommandSink.java`（独立具名类，`implements GlobalActorCommandSink`，`submit` 同步执行 `execute()` 并返回 true），并在 `CreateBattleThreadStartOrderTest` / `BattleMessageService` 相关夹具里 `manager.setGlobalActor(new ImmediateGlobalActorCommandSink())` 接线；生产 API SHALL NOT 提供内联执行分支；验证：1.2 三个定向测试绿，且 `python scripts/ci/check_hotswap_shape.py` 通过。
- [x] 1.4 改 `process/EnhancedBattleSessionManager.java`：新增单一窄入口 `submitGlobalCommand(ProcessGlobalCommand)`（内部走既有 `globalActor` 字段），删除 `:465` 未接线就地清理兜底；新建 `ClearBattleMappingsCommand.java`（单一顶层类型、A10 合规）承载 `:592` 全量清空，`clearAllBattles` 改为投递；线程来源为装配 / 连接 / battle owner 线程（确属跨线程），SHALL NOT 新增 `submitCommand` / `offerCommand` 调用点、SHALL NOT 抬高 `cross_thread_dispatch_allowlist.txt` 的 `calls=1`；验证：`python scripts/ci/check_cross_thread_dispatch.py`、`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `python scripts/ci/check_all.py` 第 3 / 13 步通过（本阶段三表仍为 `ConcurrentHashMap`、基线仍 85 条）。
- [ ] 1.5 子阶段 1 验收：`mvn -pl scene-server -Dtest=CreateBattleThreadStartOrderTest,EnhancedBattleSessionManagerDuplicateBattleTest,BattleSessionRegistryTest test` + `python scripts/ci/check_all.py` 全 14 步；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 2. 子阶段 2：入站路由命令化（S3）

- [ ] 2.1 新建 `process/RouteInboundBattleMessageCommand.java`（单一顶层类型、`implements ProcessGlobalCommand`、scope=process、owner=全局 actor 线程；A10 合规、≤2000 / 200 有效行），承载 `submitBattleMessage` / `submitPlayerMessageByUser` 的查表、归属校验与向 `BattleSession` 投递，并把成败日志（`[BATTLE_FLOW]` / `Submit failed` / `submitted` / `battlesTotal` 等英文键）与 `getTotalBattleCount()` 日志参数一并移入命令体；`submit` 返回 false 时记英文 WARN，SHALL NOT 静默丢包；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all` 通过。
- [ ] 2.2 改 `process/EnhancedBattleSessionManager.java`：两个 `submitBattleMessage` / `submitPlayerMessageByUser` 入口改为投递 `RouteInboundBattleMessageCommand`，原查表与投递逻辑逐字搬入 `routeInboundMessageInOwnerThread` / `routePlayerMessageInOwnerThread`；handler 与 `CreateBattleHandler` 调用形态 SHALL NOT 改变、消息 ID 与线格式逐字不变；验证：`mvn -pl scene-server -Dtest=BattleServiceEnterBattleMissingTest,BattleServiceSelectRunePhaseTest,BattleMessageParserTest test` 绿，且 grep 确认 `handler/` 仍只调窄入口、无就地查表。
- [ ] 2.3 补 S3 语义锁 `#s3_registryReadsShallRunOnGlobalActor`：静态断言查表入口只在 `*InOwnerThread` 方法与具名命令体内；验证真红：把 `EnhancedBattleSessionManager.submitBattleMessage` 改回就地执行查表与投递后该测试 SHALL FAIL，字节级恢复后 GREEN，记录两次输出。
- [ ] 2.4 子阶段 2 验收：`python scripts/ci/check_all.py` 全 14 步（含第 3 步 `--self-test`、第 13 步 `check_cross_thread_dispatch.py`）+ 2.2 定向测试；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 3. 子阶段 3：出站与统计读面命令化（S3）

- [ ] 3.1 新建 `process/BattleOutboundCommand.java`、`process/BattleRegistryStatsCommand.java`、`process/UnbindUserFromBattleCommand.java`（各单一顶层类型、`implements ProcessGlobalCommand`、A10 合规、≤2000 / 200 有效行），分别承载 `broadcastToBattle` / `sendToUser` 的查表回推、`BattleSyncAllBattleInfoService.reportToCentral()` 的对账读与上报、以及 `removePlayerFromBattle` 的解绑与「玩家清空则结束战斗」判定；验证：`python scripts/ci/check_hotswap_shape.py`、`python scripts/ci/check_java_size.py --all`、`python scripts/ci/check_cross_scope_dependency.py --self-test` 与 `mvn -pl scene-server -Dtest=CrossScopeDependencyContractTest test` 通过，SHALL NOT 向 `cross_scope_dependency_allowlist.txt` 追加条目或抬高计数。
- [ ] 3.2 改 `process/EnhancedBattleSessionManager.java` 的 `broadcastToBattle` / `sendToUser` / `finishBattleInOwnerThread` 与 `connection/SceneServerConnector.java`、`process/BattleSyncAllBattleInfoService.java`：battle owner 线程与连接线程改为投递 `BattleOutboundCommand` / `BattleRegistryStatsCommand` / `UnbindUserFromBattleCommand` / `FinishBattleCommand` / `BattleUnregisterTask`，保持「战斗到全局只投回调命令」单向；`BattleSessionBroadcastOutbound` / `BattleSessionUnicastOutbound` 仍只做单行委托；验证：`mvn -pl scene-server -Dtest=BattleServiceFinishRulesTest,BattleServiceFinishBattleReportTest,BattleSyncAllBattleInfoServiceTest,BattleMoveSyncOutboundWiringTest,BattleStateDurationTest test` 绿，并 grep 确认 owner / 连接线程侧无就地注册表读写。
- [ ] 3.3 子阶段 3 验收：`python scripts/ci/check_all.py` 全 14 步 + 3.2 定向测试；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 4. 子阶段 4：容器降级与基线销项（S1 / S2 / S3）

- [ ] 4.1 改 `process/BattleSessionRegistry.java`：三字段 `battleSessions` / `battleInfos` / `userToBattle` 由 `ConcurrentHashMap` 降为普通 `HashMap`，删除 `java.util.concurrent.ConcurrentHashMap` import，类级 Javadoc 补「进程级业务运行态，scope=process，唯一 owner 为进程全局 actor 虚拟线程」；SHALL NOT 新增 `volatile` / `Atomic*` / 锁 / 同步工具；验证：`python -c` 调 `check_thread_ownership_no_lock.py` 的 `code_hits` 返回空集，`python scripts/ci/check_thread_ownership_no_lock.py --self-test` 与 `python scripts/ci/check_all.py` 第 3 步通过，`python scripts/ci/check_hotswap_shape.py` 与 `python scripts/ci/check_java_size.py --all` 通过。
- [ ] 4.2 销项 `scripts/ci/thread_ownership_allowlist.txt`：删除 `scene-server/.../process/BattleSessionRegistry.java|process|ConcurrentHashMap|...` 1 条（85 → 84），SHALL NOT 删除其它条目、SHALL NOT 修改脚本判据；验证：`python scripts/ci/check_thread_ownership_no_lock.py --root .` 输出 `allowlist=84 used=84 violations=0 stale=0`，`python scripts/ci/check_all.py` 全 14 步绿。
- [ ] 4.3 新建 `scene-server/src/test/java/.../BattleSessionRegistrySingleOwnerContractTest.java`，补齐 S1 `#s1_registryShallBeOwnedByGlobalActorWithoutConcurrencyApis` 与 S2 `#s2_allRegistryWritesShallBeDeliveredAsNamedCommands`（方法名与映射表一致）：断言三字段类型、`code_hits` 空集、基线条目数、6 写点只出现在 `*InOwnerThread` / 命令体 / `BattleUnregisterTask`；验证真红（四处，各记录 FAIL / GREEN 两次输出）：把 `BattleSessionRegistry.java:22` 改回 `ConcurrentHashMap`、把该条目重新加回基线、把 `check_thread_ownership_no_lock.py` 的 `API_PATTERN` 改空、把 `BattleMessageService.handleCreateBattle` 改回就地执行；四处 SHALL 分别令对应测试 FAIL，字节级恢复后 GREEN。
- [ ] 4.4 子阶段 4 验收：`mvn -pl scene-server -Dtest=BattleSessionRegistrySingleOwnerContractTest,BattleSessionRegistryTest,CreateBattleThreadStartOrderTest test`；勾选时记录证据：完整命令、退出码、用例数与被测树 commit hash，随后单独本地 commit（不 push）。

## 5. 集成回归（仅集成检查）

- [ ] 5.1 全量回归：`mvn -pl scene-server test` 与 `mvn test`（8 模块）在同一 commit 上跑；勾选时记录证据：完整命令、退出码、用例数与该 commit hash；`python scripts/ci/check_all.py` 全 14 步同树通过；`openspec validate confine-battle-session-registry-to-global-actor --strict` 通过。
- [ ] 5.2 复核「不静默扩范围」：`git status --short` 与 `git diff --name-only origin/main` 确认未触碰 `UserNetRegistry` / `GateServerManager` / 其它 84 条基线条目与任何门禁脚本判据；`python scripts/ci/check_hotswap_structural_diff.py` 报告 P1/P6 结构变更并确认按停服更新发布；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

## Workflow follow-up

- 批 1 验收完成后按项目节奏归档本 change，并由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 批 2 `UserNetRegistry`、批 3 `GateServerManager`、批 4+ 其它模块基线各另开 change，沿用 D2 的具名命令形态与 D5 销项判据。
- 「基线到期 / 批次判据」门禁增强另开 change，不在本 change 内。
