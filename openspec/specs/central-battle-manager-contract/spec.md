# central-battle-manager-contract Specification

## Purpose
定义 `centralserver.battle.BattleManager` 作为编译期 DI 图进程级单例的契约与线程边界：它 SHALL 声明且只声明一个进程级作用域契约，运行态容器 SHALL 与已实证的单线程写入边界一致，SHALL NOT 保留为跨线程兜底而引入的并发保护 API；本轮 SHALL NOT 激活尚未接线的建战 / 结算 / 回滚流程，相关缺口 SHALL 另开 change 登记。

## Requirements

### Requirement: BattleManager SHALL 声明进程级作用域契约

`central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/BattleManager.java` SHALL `implements ProcessService`（`common/layer/process`），且 SHALL NOT 同时实现或混用 `InBattle*` / `TcpSession*` 契约。门禁 SHALL 把它从 `di_contract_allowlist.txt` 的存量未合规条目移入合规集合，对应条目 SHALL 销项，SHALL NOT 遗留 STALE。

#### Scenario: S8 BattleManager SHALL 成为进程级契约实现类

- **WHEN** 检查 `BattleManager` 类声明与 `CentralServerLayerContractTest`
- **THEN** SHALL 恰好实现 `ProcessService` 一个层次契约，且 `everyImplementationDeclaresExactlyOneContract` / `scopesAreNotMixed` / `dependenciesAreOneWay` SHALL 全部通过

#### Scenario: S9 allowlist SHALL 同步销项

- **WHEN** 执行 DI 门禁默认模式
- **THEN** `BattleManager.java` SHALL NOT 再出现在 allowlist，且输出 SHALL 为 `violations=0 stale=0`

### Requirement: 运行态容器 SHALL 与实证的单线程写入边界一致

实证：`CentralRuntimeBootstrap.close()` 里 `graphEntry.shutdownGraph()`（停全局 actor 并 `awaitTermination`）**先于** `battleManager.destroy()`；唯一周期性写入方 `BattleCleanupTask` 经 `CentralProcessGraphEntry.registerPeriodicTask` 运行在全局 actor 单线程；`createRoom` / `createBattleRoom` 生产调用点零命中。因此 `battleMap` / `battleRoomMap` / `userToBattleId` / `userToRoomId` SHALL 由 `ConcurrentHashMap` 降级为 `HashMap`，`AtomicLong roomIdGenerator` SHALL 降级为 `long` 自增，源码 SHALL NOT 再出现 `ConcurrentHashMap` / `AtomicLong` import 或使用。

#### Scenario: S10 关闭时序 SHALL 保证降级后无并发写

- **WHEN** 检查 `CentralRuntimeBootstrap.close()` 与 `CentralProcessGraphEntry.initializeGraph()`
- **THEN** `shutdownGraph()` SHALL 在 `battleManager.destroy()` 之前，且 `BattleCleanupTask` SHALL 只经全局 actor 的 `registerPeriodicTask` 触发

#### Scenario: S11 并发保护 API SHALL 清零

- **WHEN** 检查 `BattleManager.java` 源码与 import
- **THEN** SHALL NOT 残留 `ConcurrentHashMap` / `AtomicLong`，且 `mvn -pl central-server -am test` SHALL 通过

### Requirement: 依赖未接线缺口 SHALL 另开 change 登记且不静默激活

实证：`MatchmakingService` / `FinishBattleHandler` / `CreateBattleResponseHandler` / `BattleReconciliationService` 的 `battleManager` 字段全库零注入点，各自以 `!= null` / `== null` 空保护短路；运行日志 `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` / `Async state timeout` / `Cleaning up expired battle` 全部 0 命中。本 change SHALL NOT 补齐这些注入、SHALL NOT 改变上述消息处理路径的行为；缺口 SHALL 以独立活动 change `wire-central-battlemanager-dependencies` 登记范围与实证证据。

#### Scenario: S12 注入缺失 SHALL 被显式登记

- **WHEN** 检查 `openspec/changes/wire-central-battlemanager-dependencies/`
- **THEN** SHALL 存在 proposal 与 tasks 草稿，写明零注入点清单与运行日志 0 命中证据，且本 change SHALL NOT 修改上述四个类的注入路径

#### Scenario: S13 现有消息处理行为 SHALL 不变

- **WHEN** 运行 `central-server` 定向与全量测试
- **THEN** 两个 `@MessageHandler` 与 `MatchmakingService` 对 `battleManager` 的空保护分支行为 SHALL 与本轮改动前一致
