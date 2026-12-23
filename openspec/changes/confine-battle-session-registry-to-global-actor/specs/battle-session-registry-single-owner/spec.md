# Spec Delta

## Purpose

把场景服战斗会话注册表的三张索引表固化为「进程全局 actor 单线程独占、跨线程只经具名命令、无需并发容器」的可判定行为契约，使既有 `process-global-actor` 与 `thread-ownership-no-lock` 规定的目标状态在代码层面成立并可回归，同时为后续同类注册表的分批销项提供同一族能力落点。

## ADDED Requirements

### Requirement: 战斗会话注册表 SHALL 由进程全局 actor 独占读写且 SHALL NOT 使用并发容器或锁

`battleId -> BattleSession`、`battleId -> BattleInfo`、`userId -> battleId` 三张索引表 SHALL 为进程级 owner-thread-writable 运行态，唯一 owner 是进程全局 actor 虚拟线程，三张表 SHALL 为普通 `HashMap`；连接线程、battle owner 线程与其它线程 SHALL NOT 直接读写这些表，注册表源码与 `thread_ownership_allowlist.txt` 中对应条目 SHALL NOT 残留 `ConcurrentHashMap` / `Atomic*` / `volatile` / 显式锁或同步工具。

#### Scenario: S1 容器降级与基线销项 SHALL 可判定且拒绝回退

- **WHEN** 检查 `BattleSessionRegistry.java` 三个字段声明、`check_thread_ownership_no_lock.py` 的 `code_hits` 结果与 `thread_ownership_allowlist.txt` 的条目数
- **THEN** 三字段 SHALL 均为 `HashMap`、`code_hits` 为空集、基线条目由 85 降为 84 且门禁 `violations=0 stale=0`
- **AND THEN** 把任一字段改回 `ConcurrentHashMap`、或把该条目重新加回基线、或把违规判据改为空实现 SHALL 令 `BattleSessionRegistrySingleOwnerContractTest#s1_registryShallBeOwnedByGlobalActorWithoutConcurrencyApis` FAIL，字节级恢复后 GREEN

### Requirement: 入站与出站编排 SHALL 整体命令化，注册表写操作 SHALL 只在全局 actor 线程的命令体内直接执行

CreateBattle 建战链、GC 入站路由、战斗出站回推与战斗对账上报 SHALL 各由独立 `.java` 的具名 `ProcessGlobalCommand` 承载，跨线程入口只做反序列化与投递；命令体在 owner 线程内 SHALL 直接调用原有业务方法与注册表方法，SHALL NOT 为每个写操作再封装一层命令、SHALL NOT 再经命令通道绕行，SHALL NOT 以 lambda / 方法引用 / 匿名内部类替代具名命令类；建战链 SHALL 保持「装配 → 加人 → 启动 owner 线程 → 回成功响应」的同步时序。

#### Scenario: S2 六个写点 SHALL 落在 owner 线程业务方法内且同步链不断裂

- **WHEN** 全库扫描 `registerBattle` / `unregisterBattle` / `bindUserToBattle` / `unbindUserFromBattle` / `clearBattleMappings` 的生产调用点，并检查 `createBattleWithId` → `startBattle` → `CreateBattleResponse` 链
- **THEN** 写点 SHALL 只出现在 `BattleSessionRegistry.java`、`EnhancedBattleSessionManager` 的 `*InOwnerThread` 业务方法、具名命令 `execute()` 与既有 `BattleUnregisterTask` 内；`*InOwnerThread` 方法的调用方 SHALL 全部是具名命令体
- **AND THEN** 把 `BattleMessageService.handleCreateBattle` 改回连接线程就地执行、或把任一写点改回非 owner 线程就地调用 SHALL 令 `BattleSessionRegistrySingleOwnerContractTest#s2_allRegistryWritesShallBeDeliveredAsNamedCommands` 与 `CreateBattleThreadStartOrderTest` 的 S2 用例 FAIL，恢复后 GREEN；`check_cross_thread_dispatch.py` 第 13 步 SHALL 保持 `EnhancedBattleSessionManager` 的 `calls=1` 不变

### Requirement: 注册表读操作 SHALL 在全局 actor 线程内完成，SHALL NOT 引入跨线程可见性补丁或请求-响应同步

入站消息路由、出站回推、统计与生命周期回调对注册表的查表 SHALL 由全局 actor 线程上的命令体执行，读结果 SHALL 只用于在该线程内定位战斗并向 battle owner 线程投递战斗命令；SHALL NOT 为读侧引入 `volatile` / `AtomicReference` 快照发布、只读视图、`Future` / `CompletableFuture` 请求-响应或加锁读，SHALL NOT 因命令化而静默丢弃入站消息或改变消息 ID、线格式与战斗数值。

#### Scenario: S3 入站与出站读点 SHALL 收敛且投递成败可观测

- **WHEN** 检查 `handler/` 入站分支、`broadcastToBattle` / `sendToUser` 出站链与统计入口对 `getBattleSession` / `getBattleInfo` / `getBattleIdByUser` 的调用
- **THEN** 查表 SHALL 只发生在全局 actor 线程的命令体内，投递失败 SHALL 仍在命令体内以英文日志键记录，消息 ID 与线格式 SHALL 逐字不变
- **AND THEN** 把任一 handler 改回连接线程就地调用 `submitBattleMessage` / `submitPlayerMessageByUser` SHALL 令 `BattleSessionRegistrySingleOwnerContractTest#s3_registryReadsShallRunOnGlobalActor` FAIL，恢复后 GREEN
