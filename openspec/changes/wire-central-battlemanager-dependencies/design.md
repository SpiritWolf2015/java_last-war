# Design：BattleManager 依赖接线（登记态）

## 定位

本 change 由 `enforce-di-contract-coverage` 实证盘点派生，按 `移植文档沉淀规则.md` 规则 5
「发现既往 change 记为完成但实际有缺口的，SHALL 另开 change 登记，不静默放过」建立。
2026-11-26 用户裁定「实施依赖接线 change」+「一个 change 分批次全做完」，本 change 进入实施，
分批次 1（缺口二次实证）/ 2（command 收口）/ 3（显式注入与定向测试）/ 4（全量回归与收尾）推进。
`skip_specs: true`：不改变任何 spec 契约。

## 实证证据（2026-11-26）

- 全库 `setBattleManager` / 字段注入零命中；`MatchmakingService`、
  `FinishBattleHandler`、`CreateBattleResponseHandler`、`BattleReconciliationService`
  的 `battleManager` 恒 null，各自靠 `!= null` / `== null` 空保护短路。
- `CentralHandlerConfiguration` 注释声称由 bootstrap 显式注入依赖，但
  `CentralRuntimeBootstrap.java:230-251` 只给 5 个非 battle handler 调了 `configure(...)`。
- 批次 1 二次实证新增越界发现：`SyncAllBattleInfoHandler -> BattleReconciliationService ->
  BattleManager` 整链零注入，是第三个「连接虚拟线程 → `BattleManager` 写入」入口，SHALL 与
  两个 battle handler 一同收口（已纳入 D1）。
- 运行日志 `logs/central-server*.log`：`BattleManager destroyed` 有命中，
  `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` / `Async state timeout` /
  `Cleaning up expired battle` 全部 0 命中。
- 唯一真实写入方 `BattleCleanupTask` 经 `CentralProcessGraphEntry.registerPeriodicTask`
  跑在全局 actor 单线程；`close()` 里 `shutdownGraph()` 先于 `battleManager.destroy()`。

## 决策

**D1 · 先收口，再接线**。接线会重新引入「连接虚拟线程 → `BattleManager`」的写入路径。
SHALL 先把三个 `@MessageHandler`（`FinishBattleHandler` / `CreateBattleResponseHandler` /
批次 1 新发现的 `SyncAllBattleInfoHandler`）的写入封装为具名顶层 `Runnable` 实现类，
经既有 `ActorCommandSink.accept(...)` → `RunnableCommand` → `globalActor.submit(...)`
投递到全局 actor 串行执行；`RunnableCommand` 已是 `ProcessGlobalCommand` 的具名适配层，
等效满足「具名顶层 `ProcessGlobalCommand`」语义。下行响应 SHALL 在 command 内发送以保持协议时序。
SHALL NOT 用 lambda / 方法引用（A10 H2）。`ActorCommandSink` 由 `CentralProcessGraphEntry`
持有并暴露，再由 `CentralRuntimeBootstrap` 在 `initializeGraph()` 之后显式 `configure(...)` 注入。

**D2 · 不恢复并发容器**。`enforce-di-contract-coverage` 已把 4 个 `ConcurrentHashMap`
降级为 `HashMap`、`AtomicLong` 降级为 `long`。接线后若确有跨线程边界，SHALL 走
command 通道收口，SHALL NOT 直接恢复并发容器兜底（对齐
`战斗内线程安全与零额外加锁规则.md` §10.4）。

**D3 · 显式注入，不用容器反查**。优先构造器 / `configure(...)` 显式注入，
SHALL NOT 用 `getInstance()` / 反射字段注入 / 运行时容器按类型反查（A2）。

**D4 · 单独真机验证**。激活的是从未跑过的建战 / 结算 / 回滚 / 超时兜底流程，
属重大行为变更，SHALL 单独跑 robot-client 全流程联调并抓运行日志实证，
SHALL NOT 与契约治理混在同一批次或同一提交。

## Risks

- 激活后可能暴露结算 / 回滚逻辑的历史缺陷（此前被 null 短路掩盖），需按真机日志逐条排查。
- 消息处理由同步改异步后，下行响应时序与现有单测断言可能需同步调整。
- `BattleManager` 集合已降级为 `HashMap`，接线 SHALL 严格保证单 actor 线程写，
  否则有 `ConcurrentModificationException` 风险。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 待实施时核对：接线只改装配与命令封装，SHALL NOT 往 `BattleManager` 加业务算法。 |
| 2 | OCP | 待实施时核对：新增具名 command 类，不改 `SimpleMessageHandler` 契约。 |
| 3 | LSP | 不适用，无继承体系新增。 |
| 4 | DIP | 满足：依赖窄回调与具名 command，SHALL NOT 传全局 actor 本体给业务 Manager。 |
| 5 | ISP | 满足：command 只实现 `ProcessGlobalCommand` 单一抽象方法。 |
| 6 | LoD | 满足：handler 只与 sink / command 交互。 |
| 7 | CARP | 满足：组合复用，无继承。 |
| 8 | A1 BattleSession 边界 | 不涉及，改动限于 central-server。 |
| 9 | A2 单例 / 无 Spring | 满足：SHALL NOT 引入 `getInstance()` / 容器反查 / Spring 注解。 |
| 10 | A3 虚拟线程 | 满足：不新起线程，复用既有全局 actor。 |
| 11 | A4 无静默降级 | 满足：三个 handler 与 `BattleReconciliationService.resolveOwnerSsid` 的 null 短路已删除，由真实接线取代；`MatchmakingService` 侧保留既有 `!= null` 保护，因其 `createBattle` 上游匹配链路在本 change 内不可达（见「越界登记」），删除保护无运行时收益且会破坏存量测试，SHALL NOT 写成「已激活」。 |
| 12 | A5 路由唯一归属 | 不涉及路由表改动。 |
| 13 | A6 完整移植 / 无死代码 | 不涉及 C++ 语义；接线后 SHALL 复核 `createRoom` 等零调用点方法是否属死代码。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足，本 change 不写 `cpp_lastwar` / `unity_lastwar`。 |
| 17 | A10 一文件一主体 / 禁 lambda | 满足：新增 command 各自独立文件，SHALL NOT 用 lambda / 匿名类 / enum-switch。 |
| 18 | A10 P1/P5/P6 结构变更 | 登记：接线涉及新增字段与方法（P1），SHALL 按停服更新发布，SHALL NOT 走热更 patch。 |

## DI 契约覆盖率门禁配套（批次 2 实证订正）

`MatchmakingService.java` 是 `CentralProcessSingletonSeed` 的 seed 字段与
`CentralSingletonModule` 的 `@Provides` 返回类型，属进程级 DI 构造点，且原登记为
`di_contract_allowlist.txt` 的 `no-layer-contract` 存量豁免。`check_di_contract_coverage.py`
对相对 `origin/main` 有变更的 Java 文件零放行 allowlist，因此本 change 一旦给它补
`configure(...)`，就 SHALL 同步补 `implements ProcessService`（作用域 process 与构造点匹配），
并按脚本的 `STALE` 规则从 allowlist 销项 1 行。该动作是「构造点变合规后的正向销项」，
SHALL NOT 理解为「新增放行条目」或「改判据」；`check_di_contract_coverage.py` 与
`BattleManager` 的契约声明 / 集合类型保持零改动。

## 越界登记（不在本 change 范围）

- `MatchmakingService` 的 `battleIdGenerator` / `matchMgr` / `userStatusService` /
  `centralServerConnector` / `sceneServerRegistry` / `mapLogicCfgManager` /
  `heroOwnershipService` 仍为零注入，`onBattleMatched` 回调未注册、`processMatching` 队列为空，
  因此 `createBattle` 上游链路在生产里不可达。本 change 只补齐 `BattleManager` 依赖与
  command 收口，SHALL NOT 声称「建战全链路已激活」；全链路激活 SHALL 另开 change。
- `BattleManager.battleIdGenerator` 仍为 null（`createBattle` 无生产调用点），按 tasks 约束
  本 change 不改 `BattleManager`；与发号器共享实例同属全链路激活范围。

## 无 C++ 语义变更声明

接线是修 Java 侧装配缺口，不涉及 C++ 语义移植；按 `移植文档沉淀规则.md` 第 4 节
「SHALL 在归档说明里注明无 C++ 语义变更，不同步对应服务器知识库」执行。
