# scene-inbound-global-actor-dispatch Specification

## Purpose

把场景服 CreateBattle 建战链与 GC 入站路由固化为「由具名全局命令在进程全局 actor 线程内执行」的可判定行为契约，使连接线程只做反序列化与投递，为后续把进程级注册表降级为普通集合并销掉线程归属基线条目提供前置条件。

## Requirements

### Requirement: CreateBattle 建战链 SHALL 由具名全局命令在进程全局 actor 线程内整体执行

CreateBattle 入站消息 SHALL 只做反序列化与投递 `CreateBattleCommand`，装配、加人、启动 owner 线程与回成功响应 SHALL 全部在该命令体内由全局 actor 线程执行；命令体 SHALL 直接调用原有业务方法，SHALL NOT 为链上的注册表写操作再封装命令，且 SHALL 保持「装配 → 加人 → 启动 → 回包」的同步时序。

#### Scenario: S1 建战链 SHALL 不断裂且投递为真红

- **WHEN** 检查 `BattleMessageService.handleCreateBattle` 与 `handleCreateBattleInOwnerThread`、`CreateBattleCommand.execute()`，以及 `CreateBattleThreadStartOrderTest` 的 S1/S2 用例
- **THEN** 前者 SHALL 只投递命令，后者 SHALL 在 owner 线程内包含完整装配链，两个用例 SHALL 通过
- **AND THEN** 把 `handleCreateBattle` 改回连接线程就地执行装配，或把 `CreateBattleCommand` 改回依赖 `ProcessService` 实现类 SHALL 令 `SceneInboundGlobalActorDispatchContractTest#s1_createBattleChainShallRunInGlobalActor` FAIL，字节级恢复后 GREEN

### Requirement: GC 入站路由 SHALL 由具名全局命令执行且连接线程 SHALL NOT 就地查注册表

`submitBattleMessage` / `submitPlayerMessageByUser` 两个窄入口 SHALL 只投递 `RouteInboundBattleMessageCommand`，查表、归属校验与向战斗投递 SHALL 在该命令体内由全局 actor 线程执行；handler 层 SHALL NOT 出现注册表读方法调用，失败诊断日志 SHALL 在 owner 线程内记录且含真实战斗总数。

#### Scenario: S2 入站读面 SHALL 收敛且同步链可回归

- **WHEN** 全库扫描 `handler/` 对 `getBattleSession` / `getBattleInfo` / `getUserBattleInfo` / `getTotalBattleCount` / `getUserBattleSession` 的生产调用，并检查 `ReportGCMsgHandler` 与 `routeInboundMessageInOwnerThread` 的日志键
- **THEN** handler 层 SHALL 零注册表读点，`[BATTLE_FLOW]` 失败诊断 SHALL 只在 owner 线程方法内出现，`cross_thread_dispatch_allowlist.txt` 中 `EnhancedBattleSessionManager` 的 `calls=1` SHALL 不变
- **AND THEN** 把 `submitBattleMessage` 改回就地执行查表与投递 SHALL 令 `SceneInboundGlobalActorDispatchContractTest#s2_inboundRoutingShallRunInGlobalActor` FAIL，字节级恢复后 GREEN

### Requirement: 全局命令 SHALL 只依赖进程级窄接口且 SHALL NOT 提供内联执行分支

具名 `ProcessGlobalCommand` 实现类属 `ProcessPojo` 层，SHALL 只以字段 / 构造参数依赖无层次契约的进程级窄接口，SHALL NOT 依赖 `ProcessService` 实现类；命令体在 owner 线程内 SHALL 直接调业务方法，SHALL NOT 再经命令通道绕行；生产 API SHALL NOT 提供 owner 线程内联执行分支，同步执行能力 SHALL 只存在于 src/test 夹具。

#### Scenario: S3 四层单向依赖与 A10 形态 SHALL 被强制

- **WHEN** 跑 `ProcessLayerContractTest#dependenciesAreOneWay` 与 `check_hotswap_shape.py --all`，并检查 `ImmediateGlobalActorCommandSink` / `ImmediateCommandAnswer` 的位置
- **THEN** 三个命令类 SHALL 零 `ProcessService` 字段，门禁 SHALL 零违规，两个夹具 SHALL 只存在于 `src/test`
- **AND THEN** 把任一命令类字段改回 `EnhancedBattleSessionManager` 或 `BattleMessageService` SHALL 令 `ProcessLayerContractTest` 与 `SceneInboundGlobalActorDispatchContractTest#s3_commandsShallDependOnlyOnNarrowSinks` FAIL，字节级恢复后 GREEN
