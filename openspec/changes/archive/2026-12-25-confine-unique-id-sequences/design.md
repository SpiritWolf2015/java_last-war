# Design

## Context

批 F 归档后 `thread_ownership_allowlist.txt` 剩 72 条（process 63 / battle 6 / tcpsession 3）。按 reason 分：31 条「存量业务态并发保护」、17 条「进程级注册表 / 全局单例」、17 条「框架自身线程模型 / 跨线程命令队列（合法跨线程边界）」、6 条「唯一 ID 序列（待 command 通道收口后评估降级）」、1 条「进程级配置表」。17 条框架合法边界按 `线程归属与零额外加锁规则.md` §3 规则 3 属基础设施层（`ProcessGlobalActorRuntime` 的 `AtomicBoolean`、`BattleInbox` 的 `ConcurrentLinkedQueue` 等），SHALL NOT 销项。

规则 §7 第 3 类写明：「唯一 ID 序列：`battle/manager/BattleRuntimeContext`（AtomicLong）、`battle/system/SightSystem`（5 个 AtomicLong）。§10.4 明确缺口 2（心跳线程 `bootstrapBattleWorldIfNeeded` 直接创建单位）收口为 command 通道前去掉原子性会产生重复 objGuid，**缺口 2 收口后**再评估降级为普通 `long`」。实测心跳链已在批 C2/C3（`BattleHeartbeatTickSystem` 经 `BattlePhaseTickSink` 在 battle actor tick 内推进）与批 E（GS 读面命令化）收口，缺口 2 已不存在。

实测 6 条 ID 序列分两类：

1. **4 条跨模块共享 `AtomicLong`**：`GateGlobalActorRuntime` 与 `GateGlobalTickProbe` 共享一个 `AtomicLong tickCount`（actor tick 回调内 `incrementAndGet`，`getTickCount()` 从外部线程 `get`）；`RobotGlobalActorRuntime` / `RobotGlobalTickProbe` 同构；`CentralGlobalActorRuntime` / `CentralTickAction` / `TickState` 共享 `AtomicLong tickCount` + `CopyOnWriteArrayList tasks`（注释称「注册列表用 CopyOnWriteArrayList 保证启动期注册的可见性」，但 `registerPeriodicTask` 在 `start()` 之前完成，线程启动即构成 happens-before）；`ServerManager` 的 `AtomicLong serverIdGenerator` 传给 `ServerIdAllocator`，后者在 `ConcurrentHashMap.computeIfAbsent` 里被 `ServiceRefreshListener`（Nacos 订阅回调线程）调用。全库生产代码零 `getTickCount()` 调用，唯一跨线程读是 3 个 `*ProcessGraphSmokeTest` 的轮询。
2. **2 条 battle 内单 owner 序列**：`BattleRuntimeContext`（`objectIdSeq` / `uniqueEffectIdSeq`）、`SightSystem`（5 个递减 objGuid 序列），全部在 battle actor 线程内；另有 `RobotSkillMemory`（battle，`ConcurrentHashMap`）同属单 owner，一并机械降级。

## Goals / Non-Goals

**Goals**：4 条共享序列经具名 `ProcessGlobalCommand` 收口到 owner 线程后降为普通 `long`；battle 内 3 条机械降级；销 9 条基线（72 → 63）；C++ ID 起点/递增/归零语义、`ok/bad` 统计、日志键、tick 间隔与门禁判据零变化；新增语义锁与真红验证。

**Non-Goals**：不动 17 条框架合法边界与其余 46 条登记文件；不改 `ProcessGlobalActorRuntime` 基类的 `AtomicBoolean` 生命周期标志；不改 `ServerManager` 的 `ConcurrentHashMap`（仅收紧其 `allowed_apis`）；不改任何门禁脚本判据或基线计数口径（除本批销项）。

## Decisions

### D1 通用 `TickCountQueryCommand`：owner 线程内发布不可变 long 快照（主线）

`common/actor/TickCountQueryCommand` 实现 `ProcessGlobalCommand`，构造持有 `LongSupplier source` 与 `LongConsumer observer`，`execute()` 内 `observer.accept(source.getAsLong())`。三个 probe/state 实现 `LongSupplier`（`getAsLong()` 返回 owner 线程独占的 `long`），构造命令时直接传 probe/state 对象，SHALL NOT 用方法引用（H2）。三个 `*GlobalActorRuntime` 把 `getTickCount()` 改为 `submitTickCountQuery(LongConsumer)`，内部 `submit(new TickCountQueryCommand(state, observer))`；3 个 smoke test 用 `AtomicLong` 接收快照并轮询（测试代码不受 `src/main/java` 门禁约束）。这把「跨线程读共享可变对象」变成「投递命令 → owner 线程发布不可变快照」，符合 A1 与 `cross-thread-dispatch-only`。

### D2 balance：Nacos 刷新经 `RefreshServersCommand` 收口

`ServiceRefreshListener.accept()` 由就地 `serverManager.refreshService(...)` 改为 `commandSink.submit(new RefreshServersCommand(sink, serviceName, instances))`；命令与监听器只依赖无契约标记窄接口，SHALL NOT 直接持有 `ProcessService` / `ProcessController` 实现类，命令体在 owner 线程内调用 `refreshService`；`ServerManager.init()` 的初次拉取属装配期就地初始化（在全局 actor 启动后、单线程执行，不存在跨线程写入缺口），只有运行期订阅回调经命令通道。`BalanceProcessGraphEntry.initializeGraph()` 调整为「先 `globalActor.start()`、再 `serverManager.init(globalActor)`」，否则命令提交时 actor 未运行会被 `submit()` 丢弃。`ServerManager.serverIdGenerator` 降为普通 `long` 并提供 `nextId()`；新增 `ServerIdSequence` 窄接口（`long nextId()`）由 `ServerManager` 实现，`ServerIdAllocator` 改持有该窄接口，`apply()` 在 owner 线程内递增。这样 `ServerIdAllocator` 文件零并发保护 API，可销项。

### D3 battle 内机械降级

`BattleRuntimeContext`：`AtomicLong.incrementAndGet()` → `++objectIdSeq` 返回、`uniqueEffectIdSeq.set(0L)` → 赋值；`SightSystem` 的 `getAndDecrement()` → `seq--` 返回、`set(...)` → 赋值。`RobotSkillMemory` 的 `ConcurrentHashMap` → `HashMap`。C++ 注释（`SSBattle.h:455` / `SSBattle.cpp:866-870` 等）与起点常量逐字保留，不新增顶层类型（A10 一文件一主体、DI 283 点不变）。

### D4 基线口径与 STALE 连带

本批目标销 7 条；`GateGlobalActorRuntime` / `RobotGlobalActorRuntime` 删除自身 `AtomicLong` 字段后零违规 API，按第 3 步 `STALE` 判据必须连带销 2 条，合计 9 条（72 → 63）。`ServerManager` 条目的 `allowed_apis` 由 `AtomicLong,ConcurrentHashMap` 收紧为 `ConcurrentHashMap`（条目数不变、`used` 仍在，符合「只减不增」）。既有 7 个源码语义锁断言「线程归属基线 72 条」SHALL 同步适配为 63。

### D5 路线图与回滚

按 4 个子批推进：① battle 内 3 条机械降级；② common 命令 + 3 服 probe/state/actor/smoke test；③ balance 命令化；④ 语义锁 / 真红 / 回归 / 归档。每子批独立跑全量或定向测试 + 全 14 步门禁 + 本地 commit。回滚按 `git revert` 单个子批 commit；恢复 `AtomicLong` 会被第 3 步 `UNDECLARED_API` / `STALE` 与语义锁真红拦截。

## Risks / Trade-offs

- **smoke test 的轮询语义**：改为提交查询命令后，`observer` 在 owner 线程内回调，测试用 `AtomicLong` 收集快照；等待逻辑（2s deadline、10ms sleep）与断言「tick 累计 ≥ 2」逐字保留，只把读路径换成命令通道。
- **balance 启动时序**：`BalanceProcessGraphEntry` 原顺序是 `serverManager.init()` → `globalActor.start()`；改成先 start 后 init，SHALL 保证运行期订阅回调的命令能被消费（初次拉取仍是装配期就地初始化）。`shutdownGraph()` 顺序（先 actor 后 manager）不变。
- **`CopyOnWriteArrayList` 的可见性论证**：`TickState.register` 只在 `start()` 之前由图入口调用，`VirtualExecutors.newVirtualPerTaskExecutor` 启动虚拟线程构成 happens-before；actor 线程内遍历 `ArrayList` 期间无并发写，降级安全。
- **battle 内序列的原子性**：`BattleRuntimeContext` / `SightSystem` 的调用点全部在 battle actor 线程（`@BattleScope` 单虚拟线程，`TICK_INTERVAL_MS=50`），去掉 `AtomicLong` 不会产生重复 objGuid；`RobotSkillMemory` 同理。
- **未收口项**：`ServerManager` 的两个 `ConcurrentHashMap`、`GateGlobalActorRuntime` 等其余 63 条基线，以及 `SceneCfgSyncService` / `DamageService` 的 `AtomicBoolean` once-flag，SHALL 在 follow-up 如实登记为后续批次。

## Architecture Principles Compliance

- **A1**：进程级 / battle 内状态由唯一 owner 独占，跨线程只经并发队列投递不可变命令或快照。
- **A6**：沿用 C++ 单主线程与 battle 内计数语义，不引入 Java 自造的并发兜底。
- **A10**：新增命令类一文件一主体、无 lambda / 匿名类 / switch；不改动 DI 图构造对象数量。
- 执行点不变：`openspec/config.yaml`、`change-review.js` 维度、四个 agent 检查表、`check_all.py` 第 3 / 13 步与本批新增语义锁。
