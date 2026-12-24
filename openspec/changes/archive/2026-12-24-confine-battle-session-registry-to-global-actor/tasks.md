# Tasks

本 change 是「战斗会话注册表分批销项」路线图的**前置批次**：交付 CreateBattle 建战链与 GC 入站路由的全局 actor 命令化，不降级容器、不销基线条目。apply 阶段实证后用户裁定改目标归档。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 建战链命令化 | 1.2 / 3.1 | `SceneInboundGlobalActorDispatchContractTest#s1_createBattleChainShallRunInGlobalActor` |
| S2 入站路由命令化 | 2.2 / 3.1 | `SceneInboundGlobalActorDispatchContractTest#s2_inboundRoutingShallRunInGlobalActor` |
| S3 命令只依赖窄接口 | 1.1 / 3.1 | `SceneInboundGlobalActorDispatchContractTest#s3_commandsShallDependOnlyOnNarrowSinks` |

## 0. 实施前实证复核

- [x] 0.1 实测 `check_thread_ownership_no_lock.py` 对 `BattleSessionRegistry.java` 的 `code_hits={'ConcurrentHashMap'}`、`scope_of()=process`，基线 85 条全 `used`、零 `violations` / `stale`；确认 `STALE` 不会自动到期。
- [x] 0.2 全库 grep 复核 6 个写点与读面，确认 `ProcessGraphEntry:114-115` 无条件接线 global actor、`check_cross_thread_dispatch.py` 的 `DISPATCH_NAMES` 不含 `submit`。
- [x] 0.3 复核 `process-global-actor` / `thread-ownership-no-lock` / `cross-thread-dispatch-only` spec 已描述目标行为。
- [x] 0.4 apply 阶段实证：`BattleMessageService.java:85/95/156/169/174` 是同步建战链且 `create-battle-thread-start-order` spec 锁定时序，测试夹具不接线 global actor；据此把命令粒度定为「入站 / 出站编排级」。
- [x] 0.5 继续实证：`BattleService.java` 20+ 处战斗线程反查注册表、`BattleEntryAppService` 2 处、`BattleMessageParser` 1 处；把离线/观战 `offerCommand` 挪进全局命令体会令第 13 步门禁报 `CALLS_INCREASE` 与 3 条 `STALE`。用户裁定回退子阶段 3 并把本 change 收敛为前置批次归档。

## 1. 子阶段 1：建战链命令化

- [x] 1.1 新建 `process/CreateBattleCommand.java`、`process/ClearBattleMappingsCommand.java` 与 `process/CreateBattleSink.java`、`process/InboundMessageRouteSink.java`、`process/BattleMappingsClearSink.java`（各一顶层类型、A10 合规）；验证 `check_hotswap_shape.py --all`、`check_java_size.py --all`、`ProcessLayerContractTest` 绿。
- [x] 1.2 改 `service/BattleMessageService.java`：`handleCreateBattle` 只投递 `CreateBattleCommand`，原逻辑搬入 `handleCreateBattleInOwnerThread`；验证 `CreateBattleThreadStartOrderTest`、`BattleMessageServiceDuplicateCreateBattleTest`、`BattleMessageServiceAiNetInfoTest`、`BattleMessageServicePhaseDeadlineTest`、`AiHeroSelectPhaseTest` 绿。
- [x] 1.3 改 `process/EnhancedBattleSessionManager.java`：新增 `submitGlobalCommand` 窄入口，删除未接线就地清理兜底，`clearAllBattles` 改为投递；验证 `check_thread_ownership_no_lock.py`、`check_cross_thread_dispatch.py` 绿。
- [x] 1.4 新增测试夹具 `ImmediateGlobalActorCommandSink.java` / `ImmediateCommandAnswer.java` 并接线 5 个定向测试；验证 1.2 的定向测试集全绿。
- [x] 1.5 子阶段 1 验收：`python scripts/ci/check_all.py` 14/14 通过、8 个定向测试类全绿；证据：`mvn -q -pl scene-server -Dtest=<8 类> test` exit=0，`check_all.py` exit=0，commit `a5b4c908`。

## 2. 子阶段 2：入站路由命令化

- [x] 2.1 新建 `process/RouteInboundBattleMessageCommand.java`（一顶层类型、A10 合规），承载查表、归属校验与向战斗投递；验证 `check_hotswap_shape.py --all`、`check_java_size.py --all` 绿。
- [x] 2.2 改 `process/EnhancedBattleSessionManager.java`：两个入站窄入口改为投递，原逻辑搬入 `routeInboundMessageInOwnerThread` / `routePlayerMessageInOwnerThread`；改 `handler/ReportGCMsgHandler.java` 移除连接线程读点，失败诊断改为 owner 线程内 `[BATTLE_FLOW] Inbound submit failed`；验证 `check_all.py` 14/14 与定向测试绿，grep 确认 `handler/` 零注册表读点。
- [x] 2.3 子阶段 2 验收：证据 `python scripts/ci/check_all.py` exit=0（14/14），commit `a5b4c908`。

## 3. 语义锁与最终验证

- [x] 3.1 新增 `scene-server/src/test/java/.../process/SceneInboundGlobalActorDispatchContractTest.java`，三个方法分别锁定 S1/S2/S3 形态；真红验证：把 `BattleMessageService.handleCreateBattle` 改回就地装配、把 `submitBattleMessage` 改回就地查表、把 `CreateBattleCommand` 字段改回 `BattleMessageService` 三处分别 SHALL 令对应方法 FAIL，字节级恢复后 GREEN。
- [x] 3.2 最终回归：定向测试集与 `python scripts/ci/check_all.py` 全 14 步、`openspec validate confine-battle-session-registry-to-global-actor --strict` 通过；`git status --short` 确认未触碰 `UserNetRegistry` / `GateServerManager` / 85 条基线与门禁判据。

## Workflow follow-up

- 归档后由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 批 B：`BattleService` / `BattleEntryAppService` / `BattleMessageParser` 读面收口与第 13 步基线口径调整，另开 change。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`、批 E `GateServerManager`、批 F+ 其它模块基线；「基线到期 / 批次判据」门禁增强另开 change。
