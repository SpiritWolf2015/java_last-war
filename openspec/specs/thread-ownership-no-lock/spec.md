# thread-ownership-no-lock Specification

## Purpose

把 C++ 老服「层内单线程、零额外加锁，跨线程只经并发队列投递命令」的线程模型固化为覆盖进程级 / TCP 会话级 / 战斗内三作用域的可判定契约，并由全库 CI 门禁强制，使任一作用域的业务运行态都不依赖并发保护兜底。

## Requirements

### Requirement: 三作用域业务运行态 SHALL 在唯一 owner 线程内串行访问且 SHALL NOT 使用额外并发保护

进程级（全局 actor）、TCP 会话级（每连接虚拟线程）、战斗内（每 battle 一个 actor 虚拟线程）三作用域，各自的业务运行态 SHALL 由唯一 owner 线程串行读写；这些作用域的 `src/main` 源码 SHALL NOT 出现监视器锁、`volatile`、显式锁、原子类、并发容器或同步工具。三套四层契约族互斥，作为作用域判定的代码级依据。

#### Scenario: S1 门禁 SHALL 全库扫描并按三作用域分类拦截未登记并发保护

- **WHEN** 运行 `check_thread_ownership_no_lock.py` 扫描 8 个模块 `src/main/java`，并跑其 `--self-test`
- **THEN** SHALL 覆盖 8 模块、按 scope 分类、命中违规 API 且文件不在基线或命中未登记 API 时 FAIL；`check_all.py` 第 3 步 SHALL 调用该脚本，删除该步骤或把违规判据改为空实现 SHALL 令语义锁测试 FAIL，恢复后 GREEN

### Requirement: 跨线程通信 SHALL 只用并发队列投递命令消息

不同线程 / 不同作用域之间 SHALL 只经并发队列投递不可变命令或快照，由 owner 线程消费后写状态；SHALL NOT 共享可变对象、SHALL NOT 用加锁或并发容器兜底替代命令收口。命令队列所在的框架基础设施文件 SHALL 按文件登记为合法跨线程边界。

#### Scenario: S2 命令队列例外 SHALL 可判定且新增业务态容器 SHALL 被拒

- **WHEN** 检查基线里 `ServerSession` / `ClientSession` / `BattleInbox` / `common/thread/*` 的登记，并在基线文件里新加一种未登记的违规 API
- **THEN** 前者 SHALL 判为合法跨线程边界、后者 SHALL 报 `VIOLATION`；往业务运行态类加 `ConcurrentHashMap` SHALL 令门禁 FAIL，恢复后 GREEN

### Requirement: 门禁 SHALL 有全库基线白名单、STALE 销项与至少一处强制执行点

`thread_ownership_allowlist.txt` SHALL 逐文件登记 scope / allowed_apis / reason；基线里已无违规 API 的条目 SHALL 报 `STALE` 并失败。规则 SHALL 至少挂到 `check_all.py` 与 `openspec/config.yaml` 两处可执行注入点，SHALL NOT 只留在文档里。

#### Scenario: S3 STALE 销项与注入点 SHALL 被强制

- **WHEN** 制造一条已无违规 API 的基线条目、或移除 `config.yaml` 的规则注入、或删掉 `check_all.py` 第 3 步
- **THEN** 门禁 SHALL 分别报 `STALE` / 注入点缺失 / 步骤缺失并 FAIL，恢复后 GREEN；`openspec validate --strict` SHALL 通过

### Requirement: 匹配请求 SHALL 只在进程级 owner 线程内处理

8280 / 8284 / 8285 / 8287 四个匹配请求 SHALL 经 `commandSink` 投递具名 `Runnable` 命令到全局 actor，由 owner 线程调用匹配服务；消息线程 SHALL 只做反序列化与投递、SHALL NOT 直接读写进程级匹配状态。收口后 `matchPlayers` SHALL 降级为普通 `HashMap`，日志节流字段 SHALL NOT 保留 `volatile`。

#### Scenario: S4 四个匹配分支 SHALL 经具名命令投递且可真红拒绝回退

- **WHEN** 检查 `ReportGCMsgHandler` 的四个 `othermsgid` 分支与 `commandSink.accept(new XxxMatchCommand` 调用，并检查 4 个命令类
- **THEN** 四分支 SHALL 全部改为命令投递、4 个命令 SHALL 各为独立 `.java` 且 `implements Runnable`；把任一分支改回直接调用 `matchmakingService.handle*` SHALL 令 `ThreadOwnershipContractTest#s4_matchShallBeDispatchedViaCommands` FAIL，字节级恢复后 GREEN

#### Scenario: S5 收口后 SHALL NOT 残留冗余并发保护与矛盾注释

- **WHEN** 检查 `MatchmakingService.java` 的 `matchPlayers` 声明、`lastSceneNotReadyLogMs` 声明与 `:309` 注释
- **THEN** `matchPlayers` SHALL 为 `HashMap`、`lastSceneNotReadyLogMs` SHALL NOT 含 `volatile`、注释 SHALL 与实测线程归属一致；恢复任一冗余 API SHALL 令 `ThreadOwnershipContractTest#s5_noRedundantConcurrencyApis` FAIL

### Requirement: 框架执行器 SHALL 收敛到单 owner 命令通道

Netty 连接、Nacos 订阅回调、心跳与重连执行器 SHALL 收口到单 owner 命令通道；跨线程写 SHALL 经具名命令投递，业务运行态 SHALL 由唯一 owner 线程串行读写，SHALL NOT 依赖锁、volatile、原子类或并发容器兜底。收口后对应基线条目 SHALL 按 STALE 逐批销项，SHALL NOT 用降级容器压住真实越界写入。

#### Scenario: S5 框架线程收敛 SHALL 可回归

- **WHEN** 逐文件复核 16 个框架耦合文件的并发 API、owner 线程与命令投递点，并恢复任一已收口的并发保护
- **THEN** 目标文件 SHALL 零并发保护、对应基线条目 SHALL 已销项；恢复并发保护 SHALL 报 `VIOLATION MISSING` 或 `STALE` 并 FAIL，字节级恢复后 GREEN
- **AND THEN** 其余框架 command 通道 / 生命周期条目 SHALL 合法保留，`check_all.py` 全 14 步与全库测试 SHALL 通过

### Requirement: 契约作用域对齐 SHALL 先经三道门禁实证

`thread_ownership_contract_scope_allowlist.txt` 的错位条目 SHALL 在改契约声明前
先按第 14 步跨族引用、第 15 步 ProcessPojo 贫血与第 17 步异族 pojo 所有权
逐条实证；只有三道门禁零新增违规的类 SHALL 对齐 `scope_of()` 并销项。
对齐 SHALL NOT 靠扩基线、抬计数或改判据放行；有 X3/X1 调用方依赖的类
SHALL 先收口调用方，留后续子批处置。

#### Scenario: S6 契约作用域对齐 SHALL 可回归

- **WHEN** 把任一已对齐类改回 `InBattlePojo`、回添第 3 步基线条目，
  或让语义锁计数断言与基线实际条数不一致
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_MISMATCH` / `STALE` /
  `CONTRACT_SCOPE_CHANGED`，或语义锁 SHALL FAIL，恢复后 GREEN
- **AND THEN** 第 14 / 15 / 17 步与全库测试 SHALL 保持绿

### Requirement: 可达路径就绪后 SHALL 对齐契约族并销项

第 17 步异族调用收口完成且临时改契约族实证零违规后，
`declared != measured` 的错位类 SHALL 把契约声明对齐 `scope_of()`，
并从 `thread_ownership_contract_scope_allowlist.txt` 销项；
语义锁清单与计数断言 SHALL 同步，SHALL NOT 放宽形态锁。

#### Scenario: S7 剩余错位 SHALL 可回归

- **WHEN** 把任一已对齐类改回原契约族、回添第 3 步基线条目，
  或让语义锁计数与基线实际条数不一致
- **THEN** 第 3 步 SHALL 报 `CONTRACT_SCOPE_MISMATCH` / `STALE` /
  `CONTRACT_SCOPE_CHANGED`，或语义锁 SHALL FAIL，恢复后 GREEN
- **AND THEN** 第 14 / 15 / 17 步与全库测试 SHALL 保持绿
