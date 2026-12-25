# message-handler-manager-scope-alignment Specification

## Purpose

把「MessageHandlerManager 契约族与包路径作用域一致、4 处跨族引用经无契约标记窄接口、两份基线只减不增销项」固化为可判定的行为契约，并锁定收口后 J10 / DI / 对外 API 等价。

## Requirements

### Requirement: MessageHandlerManager 契约族 SHALL 与包路径作用域一致
`MessageHandlerManager` SHALL 声明 `ProcessDao` 且 SHALL NOT 声明 `TcpSessionDao` 等其它契约族；`handlersByPeer` SHALL 为普通 `HashMap`，文件 SHALL 零 `ConcurrentHashMap` / `putIfAbsent`；`thread_ownership_contract_scope_allowlist.txt` 中该文件的错位条目 SHALL 销项（26 → 25），`thread_ownership_allowlist.txt` 中该文件的条目 SHALL 销项（59 → 58）。

#### Scenario: S1 契约对齐与销项 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 `MessageHandlerManager.java` 的 `implements` 与 `import`、复核两份基线的条目数与该文件条目，并跑 `CommonLayerContractTest` / `MessageHandlerConflictTest` 等定向测试
- **THEN** SHALL 声明 `ProcessDao`、文件 SHALL 零 `TcpSessionDao` / `ConcurrentHashMap` / `putIfAbsent`，`table(MessagePeer)` SHALL 以 `get` + `put` 建表；线程归属基线 SHALL 为 58 条、契约作用域基线 SHALL 为 25 条且两者均不含 `MessageHandlerManager.java`
- **AND THEN** 把契约声明改回 `TcpSessionDao`、把字段改回 `ConcurrentHashMap` 或回添任一条目 SHALL 令 `MessageHandlerManagerScopeContractTest#s1_contractShallMatchScopeAndBaselinesShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 4 处跨族引用 SHALL 经无契约标记窄接口
`ServerSession` 的字段与 2 个构造参数 SHALL 为 `InboundHandlerLookup`，`VirtualThreadServerFramework` 的字段 SHALL 为 `InboundHandlerRegistry`；两个窄接口 SHALL NOT 声明 `Process*` / `TcpSession*` / `InBattle*` 契约。`getHandlerManager()` 返回类型与外部调用方 SHALL 逐字不变；J10 `refs` SHALL 保持 155、DI 覆盖点 SHALL 保持 283。

#### Scenario: S2 跨族引用收口 SHALL 由 J10 与契约测试共同验证
- **WHEN** 扫描 `ServerSession` / `VirtualThreadServerFramework` 的字段与构造参数、跑 `python scripts/ci/check_cross_scope_dependency.py` 与 `check_all.py` 全 14 步
- **THEN** 4 处引用 SHALL 无 `MessageHandlerManager` 具体类型，跨族目标数 SHALL 不增加，`cross-scope-dependency: refs=155 targets=54 violations=0`
- **AND THEN** 恢复任一具体类型字段 SHALL 令 `MessageHandlerManagerScopeContractTest#s2_crossFamilyRefsShallGoThroughNarrowInterfaces` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 58 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `MessageHandlerManagerScopeContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
