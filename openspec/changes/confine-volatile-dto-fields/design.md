# Design

## Context

批 J 归档后 `thread_ownership_allowlist.txt` 剩 58 条，其中 16 条为框架合法边界。6 条 `|process|volatile|` 单字段条目的源码注释均写「属跨线程发布，保留 volatile」，属规则 1 明令禁止的可见性修饰。实测各文件：

- `ServerInfo`（balance）：3 个 volatile 字段的写点全在 `ServerManager.updateServerStatus`，批 H 已把该调用经 `HealthCheckCommand` 收口到 balance 全局 actor；读点也在批 H 命令化的 4 个 handler 内。注释描述的心跳/查询线程已不复存在。
- `AsyncPersistenceManager`（central）：`running` 由 `stop()` 置 false、10 个消费线程读循环条件；`stop()` 已持有 `ExecutorService`，可改用 `shutdownNow()` 中断 + `isInterrupted()` 循环条件，无需共享标志。
- `RedisCacheService`（common）：`volatile JedisPool pool` 与 `jedisPool()` 懒初始化；`new JedisPool(host, port)` 只创建连接池对象、不发起网络连接，改为构造期 `final` 既去掉 volatile 又保持「构造期不触网」语义，且消除多线程重复创建。
- `RobotStateMachine`（robot）：`battleSubState` 全库读写点都在 `NettyRobotClient` 的同一虚拟线程消息链（`ResetBattleSubStateAction` 经构造参数由状态机 onEntry 触发，同链），注释中「巡检/统计线程可能读取」无生产调用点支撑。
- `LoginSession` / `UserInfo`（login）：写点全在 `AuthService`，后者由 5 个 handler 在连接线程调用且自身登记 `AtomicLong,ConcurrentHashMap`。登录服已有 `LoginGlobalActorRuntime`（图内 `@Singleton`），可沿用批 D/E/H 的「具名命令 + 无契约标记窄接口 + InOwnerThread」模式把 5 个 handler 收口到 owner 线程。

## Goals / Non-Goals

**Goals**：6 文件零 `volatile`；登录服跨线程写经具名命令；销 6 条基线（58 → 52）；对外 API、日志键、消息 ID 与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 `AuthService` 自身的 `AtomicLong,ConcurrentHashMap` 与其余 52 条基线；不改 `LoginSingletonModule` 的 DI 构造点；不改 `check_all.py` 判据或基线计数口径（除本批销项）。

## Decisions

### D1 按文件分 3 个子批

① `ServerInfo` + `AsyncPersistenceManager` + `RedisCacheService`（3 条）；② `RobotStateMachine`（1 条）；③ 登录服 5 个 handler 命令化 + `LoginSession` / `UserInfo`（2 条）。每子批独立跑定向测试 + 全 14 步门禁 + 本地 commit。

### D2 去掉 volatile 的三种合规形态

- **已命令化**：`ServerInfo` 直接降普通字段并更新过时注释（规则 29：改代码同步改注释）。
- **中断信号替代共享标志**：`AsyncPersistenceManager.stop()` 改 `executorService.shutdownNow()`，`processQueue()` 循环条件改 `!Thread.currentThread().isInterrupted()`；`poll(1s)` 被中断抛 `InterruptedException` 后 `interrupt()` + `break` 的既有兜底不变。
- **构造期 final**：`RedisCacheService` 构造器末尾 `this.pool = new JedisPool(host, port)`，`jedisPool()` 改为返回 `pool` 单行（保留方法名避免改调用点）；类注释改为「构造期创建连接池对象，SHALL NOT 发起网络连接」。

### D3 登录服命令化沿用批 H 模式

新增 1 个 `LoginAuthCommand` 与 1 个 `LoginAuthOwnerSink`（单个 `handleInOwnerThread` 方法），5 个 handler 的 `handle()` 只做解析 + 投递命令，原 `AuthService` 调用、Map 组包与日志键逐字移入 owner 线程方法。`LoginRuntimeBootstrap` 在 `graphEntry.initializeGraph()` 之后经 `setGlobalActor` 把图内 `LoginGlobalActorRuntime` 逐个接线给 5 个 handler。测试夹具用「立即执行命令体」的 `ProcessGlobalActorRuntime` mock 保持 `assertDoesNotThrow` 可验证。命令只依赖无契约标记窄接口，SHALL NOT 直接持有 `AuthService`（`ProcessService` 实现类）。

### D4 Risks / Trade-offs

- **`JedisPool` 构造不触网**：改构造期初始化后，`RedisCacheService()` 无参构造也会创建池对象；实测 Jedis/Commons-Pool2 构造惰性，不建立连接，SHALL NOT 因此回退懒初始化。
- **`shutdownNow()` 的停止时序**：原 `stop()` 用 `shutdown()` 等 5s 再 `shutdownNow()`；改直接 `shutdownNow()` 后消费线程被立即中断、队列中未持久化 User 被丢弃（与原实现 `shutdown()` 下继续消费至队列空不同）。SHALL 在 design 如实登记该行为差异，并由 `awaitTermination` 兜底。
- **命令化后 handler 是示例实现**：登录服 handler 的组包下发当前只记日志 / 返回 Map，命令化不改变下行时序。
- **未收口项**：`AuthService` 的两个 `ConcurrentHashMap` 与 `AtomicLong`、其余 52 条基线（含 16 条框架合法边界），SHALL 在 follow-up 如实登记。

## Architecture Principles Compliance

- **A1**：值对象状态由唯一 owner 线程独占，跨线程只经命令队列或中断信号。
- **A6**：不引入 Java 自造的可见性兜底。
- **A10**：新增命令类一文件一主体、无 lambda / 匿名类 / switch，不改 DI 构造点数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
