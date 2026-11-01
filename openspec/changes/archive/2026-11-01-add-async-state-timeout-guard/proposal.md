## Why

上一轮 `align-cpp-battle-state-progression` 补齐了 `Wait → Async → Play` 三态推进：
下发/登记后置 `Async`，SS 回 `CreateBattleResponse` 后置 `Play`，失败则回滚。
这条链依赖一个前提：**SS 一定会回包**。若 SS 进程崩溃、连接断开、或回包丢失，
玩家会**永久停在 `Async`**——既不能匹配（`userRemoveTeam` 等入口要求 `Match+Wait`），
也不会被任何清理路径处理。

C++ 侧**没有这个兜底**（本轮核实）：

- `m_ifAsync` 只在 `OnCreate` 里被置 false（`CentralServer/CSBattleMgr/CSBattle.cpp:225`），**从未置 true**；
  `IfAsync()` 唯一用途是统计（`CSBattleMgr_RCMsg.cpp:26`）。
- CS 侧只有 `m_BattleTimer`（`CSKernel_MainThread.cpp:50`，用于 ping / profile 上报），
  **没有任何 Async 超时扫描**。

因此本 change 属于**刻意补齐 C++ 缺失**（不是照抄），按正确性优先执行。

顺带修一个上一轮的落地缺陷：`markPlayersAsync(battleId)` 当时被放在 `sendCreateBattleToScene` 内部，
而战斗此时**尚未登记进 `battleMap`**（登记发生在 `registerBattleSnapshot` 之后）⇒ 该方法实际是空转。
本 change 把推进点移到登记之后。

## What Changes

- `Battle` 新增 `asyncSinceMillis`（进入异步态的时刻，null = 未在异步态）。
- `BattleManager.markPlayersAsync` 在推进玩家状态的同时写入该时刻。
- 新增定时兜底：超过阈值仍处 `Async` 的战斗 → 回滚玩家到大厅 + 销毁战斗 + warn。
- 阈值走配置项 `lastwar.battle.async-timeout-millis`（默认 30 秒）。
- 修推进点顺序：把 `markPlayersAsync` 移到战斗登记之后。

## Capabilities

### New Capabilities

- `async-state-timeout-guard`：玩家停留在「异步中」超过阈值时，系统 SHALL 自动回滚其状态并清理对应战斗。

### Modified Capabilities

- 无。

## Impact

- **架构原则 A3**：定时任务走 `VirtualExecutors`（复用 `BattleManager` 既有的
  `central-battle-manager` 调度器），不裸起线程。
- **架构原则 A6**：本能力在 C++ 无对应物，属刻意补齐，已写明理由。
- **受影响文件**：`central-server/.../battle/model/Battle.java`、`battle/BattleManager.java`、
  `service/MatchmakingService.java`（推进点移位）；新增 `BattleManagerAsyncTimeoutTest`。
- **行为变更**：`Async` 态最长保留阈值时间（默认 30 秒），超时后玩家回大厅、战斗被销毁。
- **不涉及 C++ 语义复刻**（C++ 无此能力），归档时按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  注明「无 C++ 对应物」，但仍需在 `SceneServerAnalysis` 登记该刻意补齐。
