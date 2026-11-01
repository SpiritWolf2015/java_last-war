## Context

上一轮落地的三态推进（change `align-cpp-battle-state-progression`）
依赖「SS 一定会回 `CreateBattleResponse`」这一前提。若不回，玩家永久停在 `Async`：

- `MatchMgr.userRemoveTeam`（`MatchMgr.java:155`）要求 `Match + Wait` ⇒ Async/Play 玩家无法退出队列；
- 孤儿对账只处理「CS 有、SS 没报」的战斗，而此时 CS 侧战斗仍在，不会被判为孤儿；
- 没有任何定时路径清理。

C++ 侧同样没有兜底（本轮核实）：`m_ifAsync` 只在 `OnCreate` 置 false
（`CentralServer/CSBattleMgr/CSBattle.cpp:225`）、从未置 true，`IfAsync()` 仅用于统计
（`CSBattleMgr_RCMsg.cpp:26`）；CS 侧定时器只有 `m_BattleTimer`（`CSKernel_MainThread.cpp:50`，
ping / profile 上报）。⇒ C++ 存在同一缺口，本 change 是**刻意补齐**而非复刻。

另修一个落地缺陷：`markPlayersAsync(battleId)` 被放在 `MatchmakingService.sendCreateBattleToScene` 内，
而战斗此时尚未进入 `battleMap`（登记在 `registerBattleSnapshot` 之后）⇒ 按 battleId 查不到，方法空转。

## Goals / Non-Goals

**Goals:**

- 让 `Async` 态有上界：超时即回滚 + 清理。
- 修推进点顺序，使推进真正生效。

**Non-Goals:**

- 不做重试（对齐 C++ `Abort` 语义：失败即回大厅，由玩家再次发起）。
- 不处理 SS 重连后补发确认的场景（若将来需要，另议）。
- 不改变 `Play` 态的生命周期（`Play` 由 `FinishBattle` 结束）。

## Decisions

**决策 1：时间戳挂在 `Battle`，而不是另建 Map。**
`Battle` 已是战斗生命周期的归属对象，加一个 `asyncSinceMillis` 字段即可；
另建 `Map<Long, Long>` 会引入第二份需要同步清理的状态。

**决策 2：复用 `BattleManager` 既有的 `central-battle-manager` 调度器。**
`BattleManager.init()` 已用 `VirtualExecutors.newVirtualScheduledExecutor` 建了清理任务；
再建一个调度器是浪费，也违反「统一创建并命名」。新任务注册到同一 scheduler，随 `@PreDestroy` 一起取消。

**决策 3：阈值可配、有默认值，且注入值非法时回退默认。**
单测里 `new BattleManager()` 不会走 `@Value` 注入 ⇒ 字段必须自带默认值；
配置成 0 / 负数时应视为「未配置」。

**决策 4：推进点移到战斗登记之后。**
C++ 的 `Start()` 里推进是因为战斗对象已存在；Java 的战斗对象在 `registerBattleSnapshot` 才进表，
所以在登记之后推进才真正生效。Async 窗口语义不变（仍是从「已下发、等确认」到「收到回包」）。

## Risks / Trade-offs

- **[风险] 阈值过小会误杀正常建战**（SS 慢但未失败）：
  → 缓解：默认 30 秒，远高于正常建战往返；超时前不动，超时后才回滚并 warn。
- **[风险] 定时任务与回包并发**（扫描与 `markPlayersInBattle` 同时发生）：
  → 缓解：`rollbackExpiredAsyncBattles` 只在 `asyncSinceMillis != null` 时处理，
  而 `markPlayersInBattle` 不清该字段；若已推进到 `Play` 又被扫描回滚，需要一起清字段——
  **已处理**：`markPlayersInBattle` 里把 `asyncSinceMillis` 置 null（进入 Play 不再是异步态）。
- **[权衡] 与 C++ 行为不一致**：C++ 无此兜底，Java 更健壮；差异已登记。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「Async 态超时兜底」（含一处必要的推进点顺序修正） |
| 2 | 扩展而非修改（OCP） | 触及 | 新增能力，不改既有推进/回滚语义 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | — |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 不触及 | — |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | central-server，不触碰 `BattleSession` |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 触及 | 兜底任务注册到既有 `VirtualExecutors` 调度器，随 `@PreDestroy` 取消 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | C++ 无此能力，属刻意补齐；已核实 `m_ifAsync` 未置 true、`IfAsync()` 仅统计、无超时扫描 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `Battle` 加 `asyncSinceMillis`；`markPlayersAsync` 写入、`markPlayersInBattle` 清空。
2. `BattleManager` 加阈值字段 + 定时任务 + `rollbackExpiredAsyncBattles()`；`@PreDestroy` 取消。
3. `MatchmakingService` 把推进点移到登记之后。
4. 新增测试；全模块回归。
5. 回写 `SceneServerAnalysis`（登记为刻意补齐）；归档。
6. 回滚：回退 commit 即可；无数据迁移。

## Open Questions

- 实际建战往返耗时分布未知，30 秒默认值是否需要按联调数据调整？
- SS 若支持「重连后补发确认」，是否需要把超时后的战斗保留更久以便恢复？当前按「回大厅重来」处理。
