# battle-context-lookup-elimination Specification

## Purpose

把「battle 内业务代码 SHALL 从本场战斗唯一数据源取得上下文、SHALL NOT 经进程级 service 间接反查注册表」固化为可判定的行为契约，并锁定跨作用域读的收口形态与基线只减不增销项，为后续把进程级注册表降级为普通集合并销掉线程归属基线条目提供前置条件。

## Requirements

### Requirement: battle 内业务代码 SHALL NOT 经进程级 service 反查本场战斗上下文

battle 作用域的 service / controller 源码 SHALL 以本场战斗 `@BattleScope` 图持有的数据源只读视图或能力域窄接口取得 `BattleInfo` / 战斗上下文，SHALL NOT 出现 `battleService.getUserBattle(...)` 等经进程级 service 间接反查注册表的调用。

#### Scenario: S1 battle 内间接反查 SHALL 清零且回归可验证

- **WHEN** 扫描 `battle/combat/BattleCombatAppService.java`、`battle/move/BattleMovementMessageService.java`、`battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java` 对 `battleService.getUserBattle(` 的生产调用，并跑对应的 6 个定向测试类
- **THEN** 4 个文件 SHALL 零反查点、取值 SHALL 来自本场数据源只读视图或能力域窄接口，定向测试 SHALL 全绿
- **AND THEN** 把任一调用面改回 `battleService.getUserBattle(...)` SHALL 令 `BattleContextLookupEliminationContractTest#s1_battleCodeShallNotLookUpProcessRegistry` FAIL，字节级恢复后 GREEN

### Requirement: 跨作用域读 SHALL 由 owner 线程具名命令或窄接口完成且 SHALL NOT 移动已登记投递点

确需跨作用域的读 SHALL 由进程全局 actor 线程上的具名 `ProcessGlobalCommand` 执行，或经无层次契约的进程级窄接口取值；`offerCommand` / `submitCommand` 等投递调用点 SHALL 保持在其已登记文件内，SHALL NOT 因收口而在新文件产生投递调用点，SHALL NOT 抬高 `cross_thread_dispatch_allowlist.txt` 的 `calls` 计数。

#### Scenario: S2 第 13 步门禁与语义锁 SHALL 保持判据不变

- **WHEN** 跑 `check_cross_thread_dispatch.py`、`CrossThreadDispatchContractTest` 与 `check_all.py` 第 13 步，并检查 `cross_thread_dispatch_allowlist.txt` 条目数
- **THEN** 门禁 SHALL 零违规、语义锁 S1/S2/S3 SHALL 全绿，基线 SHALL 由 9 条经 `STALE` 销为 8 条，`UNDECLARED_DISPATCH` / `CALLS_INCREASE` / `MAX_KNOWN_IN_BATTLE_ENTRIES = 0` 判据 SHALL 逐字保留
- **AND THEN** 往基线追加一条新条目或把 `check_cross_thread_dispatch.py` 的判据改空 SHALL 令 `CrossThreadDispatchContractTest` FAIL，字节级恢复后 GREEN

### Requirement: 无生产调用点的反查代码 SHALL 删除且其基线条目 SHALL 经 STALE 销项

`BattleEntryAppService.handlePlayerDisconnect` 这类 `.handlePlayerDisconnect(` 全库零命中的死代码 SHALL 删除，其携带的注册表读点与投递调用点一并退场；`cross_thread_dispatch_allowlist.txt` 对应条目 SHALL 由门禁 `STALE` 检出后销项，SHALL NOT 以「下调 calls」「保留空壳方法」或改写判据的方式规避销项。

#### Scenario: S3 死代码与基线条目 SHALL 同步退场

- **WHEN** 全库 grep `.handlePlayerDisconnect(`、检查 `BattleEntryAppService.java` 与 `cross_thread_dispatch_allowlist.txt`
- **THEN** 死方法 SHALL 不存在、条目 SHALL 不存在，门禁输出 SHALL 为 `allowlist=8 ... violations=0 stale=0`
- **AND THEN** 恢复该死方法或恢复该基线条目 SHALL 分别令门禁报 `UNDECLARED_DISPATCH` / `STALE` 并令 `BattleContextLookupEliminationContractTest#s3_deadLookupCodeShallBeRemovedWithItsBaseline` FAIL，字节级恢复后 GREEN
