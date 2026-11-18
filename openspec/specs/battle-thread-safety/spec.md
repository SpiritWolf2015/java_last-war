# battle-thread-safety Specification

## Purpose
战斗逻辑层运行态零并发保护 API 的 **CI 门禁执行层**：违规 API 枚举、
`docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md §10.3` 跨线程边界文件白名单、
stale 销项与「新增违规走 command 通道不得扩白名单」纪律。归属层（battle 状态唯一
owner 线程、SHALL NOT 施加并发控制）见既有 capability `battle-thread-ownership`；
本 capability 只描述可判定的 CI 拦截行为。

## Requirements
### Requirement: 战斗逻辑层运行态 SHALL NOT 使用并发保护 API，例外限于 §10.3 跨线程边界
依据 C++ N+1 线程模型（每场战斗固定归属一个 actor 线程、battle 逻辑层零锁零并发容器），战斗逻辑层 per-battle / per-unit 运行态所在的包 SHALL NOT 出现 `synchronized` / `volatile` / `ReentrantLock` / `ReadWriteLock` / `.lock()` / `.unlock()` / `Atomic*` / `ConcurrentHashMap` / `ConcurrentLinkedQueue` / `CopyOnWriteArrayList` / `newKeySet()` / `CountDownLatch` / `Semaphore` / `CyclicBarrier` / `StampedLock`；并发保护 SHALL 只保留在 `BATTLE_THREAD_OWNERSHIP_AUDIT.md §10.3` 论证过的跨线程边界（进程级注册表、框架 command 通道、ID 序列、进程级配置表、static 全局、按 battleId 索引的单例服务）。

#### Scenario: 3.1 业务运行态新增并发 API 被拦下
- **WHEN** 在扫描范围内且不在白名单的 `.java`（如 `battle/world`、`battle/system`、`battle/model`、`battle/combat`、`gameobject/` 等）出现违规 API
- **THEN** 扫描器 SHALL 报出「文件:行 + 命中的 API」并以退出码 1 失败
- **AND** `check_all.py` 该步骤 SHALL 因失败而中断

#### Scenario: 3.2 §10.3 保留清单不误报
- **WHEN** 白名单文件（`battle/manager/*` 的进程级注册表/框架/ID 序列、`battle/system/SightSystem` 的 ID 序列）含违规 API
- **THEN** 扫描器 SHALL 因文件在白名单而放行
- **AND** 范围外的进程级配置表 / 单例 / static 全局（`config/`、`ai/robot/`、`connection/`、`gs/`、`damage/`、`passive/`）SHALL NOT 纳入扫描

#### Scenario: 3.3 白名单 stale 销项
- **WHEN** 白名单里某个文件已不再含任何违规 API
- **THEN** 扫描器 SHALL 报出「stale 白名单项」并以退出码 1 失败，要求同步销项
- **AND** 新增违规 SHALL NOT 通过扩充白名单放行，须走 command 通道收口

#### Scenario: 3.4 全库存量合规
- **WHEN** 对当前全库 scene-server 战斗逻辑层运行扫描器
- **THEN** 现存 22 个使用并发 API 的文件 SHALL 全部落在 §10.3 白名单或扫描范围外，违规数 SHALL 为 0
- **AND** 扫描器 SHALL 以退出码 0 结束
