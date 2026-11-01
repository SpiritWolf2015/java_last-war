## Context

C++ 三态推进（`CentralServer/CSBattleMgr/`）：

1. `CCSBattle::Start()`（`CSBattle.cpp:120-127`）：构造 `OrderCreateBattle` **之前**逐玩家
   `Assert(type != Free && state == Wait)` → `ChangeState(Async)` → `ChangeBattleID(BattleID)` → `SynUser_IsOnSS()`。
2. `OnMsgFromSS_CreateBattleResponse`（`CSBattleMgr_SSMsg.cpp:52-66`）：`rst()` 为真 → `pBattle->OnCreate()`
   （`CSBattle.cpp:223-232`：逐玩家 `Assert(state == Async)` → `ChangeState(Play)`）；
   为假 → `Abort()` + `m_cAllBattleMap.erase` + `delete`。
3. `BattleState` 枚举与语义：`CSUser.h:16-24`（Free / Wait / Async / Play）。

Java 现状：`BattleType` / `BattleState` / `UserBattleInfo.changeState|changeBattleId` 都已移植到位，
但**主源码零 `Async`/`Play` 写入点**——唯一生产写入点是 `MatchTeam.java:158` 的 `(Match, Wait)`。
`CreateBattleResponseHandler` 目前只打日志，注释里明确预留了「失败回滚」的位置。

## Goals / Non-Goals

**Goals:**

- 补齐 `Wait → Async → Play` 推进。
- 补齐建战失败（发送失败 / SS 回 rst=false）的回滚。

**Non-Goals:**

- 不实现 `SynUser_IsOnSS()` 的 Gate 广播（C++ 的 `SynUser_IsOnSS` 属于用户同步域，另议）。
- 不改动匹配域的 `MatchTeam` 状态写入。
- 不为房间战 / 引导战预设推进（当前无对应建战入口）。
- 不引入重试：SS 回失败即回滚，由玩家再次匹配（对齐 C++ `Abort`）。

## Decisions

**决策 1：推进与回滚都收在 `BattleManager`。**
`BattleManager` 已持有 `userService` 与 `battleMap`，是战斗生命周期归属方；
`MatchmakingService` 与 `CreateBattleResponseHandler` 只做单行委托，避免状态机逻辑散落。

**决策 2：C++ 的 Assert 在 Java 降级为 warn。**
C++ 用 `Assert` 会在异常输入下直接崩；Java 应记 warn 并继续（缺依赖/异常态不该让建战流程中断）。
推进仍会执行——对齐 C++ 的「断言通过后推进」语义，只是不崩。

**决策 3：发送失败也要回滚（C++ 无直接对应，但必须加）。**
C++ 的 `Start()` 是先置 Async 再发，发送是同步 `PostMsgToSS`，没有「发送失败」分支；
Java 的 `trySendMsg`/定向发送有失败返回，若不回滚玩家会永久卡在 Async。这是 Java 侧必须补的缺口。

**决策 4：SS 回失败时销毁 CS 侧战斗（对齐 `Abort` + erase + delete）。**
否则 CS 会持有一个 SS 上并不存在的战斗，后续对账会把它判为孤儿——这正是上一轮治理的场景。

## Risks / Trade-offs

- **[风险] 状态推进后，`MatchMgr` 等既有校验的行为改变**：
  这正是修复目标（C++ 就是靠 Async/Play 让 `UserRemoveTeam` 门禁失效）；
  但需回归所有依赖 `BattleState` 的分支——由全模块 `mvn test` 兜底。
- **[风险] 回包先于/晚于本地推进的时序**（SS 极快回包时 handler 可能先执行）：
  → 缓解：`Play` 推进不强制要求前置为 Async（C++ 是 Assert，Java 降级为 debug 日志），
  避免出现「状态倒退」。
- **[权衡] 不做重试**：与 C++ 一致（失败即 Abort），重试属独立议题。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「建战期间玩家状态推进与回滚」 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增推进方法，handler 由日志桩扩展为委托 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 依赖既有 `UserStatusService` |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 触及 | handler 只委托，状态机收在 `BattleManager` |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | 本 change 在 central-server |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `CSBattle.cpp:120-127` / `:223-232` / `CSBattleMgr_SSMsg.cpp:52-66`；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变（复用已有 8300 回包） |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `BattleManager` 新增 `markPlayersAsync` / `markPlayersInBattle` / `rollbackPlayersToWait`。
2. `MatchmakingService.sendCreateBattleToScene`：发送前 Async、失败回滚。
3. `CreateBattleResponseHandler`：按 `rst` 推进 Play 或回滚 + 销毁。
4. 新增测试；全模块回归。
5. 回写 `SceneServerAnalysis`；归档。
6. 回滚：回退 commit 即可；无数据迁移。

## Open Questions

- 是否要同步实现 `SynUser_IsOnSS()` 的 Gate 广播（C++ `CSBattle.cpp:128`）？当前不实现。
- AI 补位玩家是否需要状态推进？`registerSceneBattle` 只登记真人，当前按战斗内玩家列表处理；
  若将来 AI 也进 `Battle.players`，需确认是否跳过。
- 房间战 / 引导战入口接入时，是否复用同一套推进？
