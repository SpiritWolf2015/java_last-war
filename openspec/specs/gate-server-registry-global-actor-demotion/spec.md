# gate-server-registry-global-actor-demotion Specification

## Purpose
把「GS 连接索引表的读写由全局 actor 命令体独占、三字段由普通 HashMap 持有、线程归属基线只减不增销项」固化为可判定的行为契约，并锁定收口后对外 API、消息时序与门禁判据等价。

## Requirements

### Requirement: GS 连接索引表读写 SHALL 由全局 actor 命令体独占
连接线程与连接巡检调度线程 SHALL 只做反序列化或投递具名 `ProcessGlobalCommand`，Gate 注册、断线清理、连接巡检与按 channel 反查 gsid SHALL 在全局 actor 命令体内执行；进程级编排 SHALL NOT 在连接线程上直接读写该注册表，SHALL NOT 提供 owner 线程内联执行分支或请求-响应同步原语。

#### Scenario: S1 读面收口 SHALL 可判定且回退为真红
- **WHEN** 扫描 `gs/ConnectionCheckTask.java` / `gs/GateServerHandler.java` / `SceneNettyServer.java` / 两个 `handler` 的按 channel 反查入口与具名命令类
- **THEN** 连接线程与调度线程 SHALL 零就地注册表读写，巡检 SHALL 只投递命令，命令体 SHALL 承接原有校验、日志键与动作顺序
- **AND THEN** 恢复任一就地读写 SHALL 令 `GateServerRegistryDemotionContractTest#s1_readWriteShallBeConfinedToGlobalActor` FAIL，字节级恢复后 GREEN；Gate 注册与入站路由相关定向测试 SHALL 全绿

### Requirement: 三字段 SHALL 为普通 HashMap 且基线条目 SHALL 销项
`GateServerManager` 的 `gateServers` / `channelIdToServerMap` / `channelToServerMap` SHALL 为普通 `HashMap`，SHALL NOT 出现并发容器、锁、`volatile` / `Atomic*` 等并发保护 API；`thread_ownership_allowlist.txt` 中该文件的登记条目 SHALL 销项，条目数 SHALL 由 83 降为 82 且 SHALL NOT 追加或抬高其它条目。

#### Scenario: S2 降级与销项 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 `gs/GateServerManager.java` 的三字段声明与 `import`、复核基线 82 条与该文件条目，并跑 GS 连接管理与网络信息相关定向测试
- **THEN** 三字段 SHALL 为 `HashMap`、文件 SHALL 零 `ConcurrentHashMap`，注册 / 断线 / 巡检 / 反查 / 下发的对外 API 与方法体 SHALL 逐字保留，基线 SHALL 为 82 条且 SHALL NOT 含 `GateServerManager.java|`
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添该基线条目 SHALL 令 `GateServerRegistryDemotionContractTest#s2_containersShallBePlainHashMapsAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 82 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `GateServerRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
