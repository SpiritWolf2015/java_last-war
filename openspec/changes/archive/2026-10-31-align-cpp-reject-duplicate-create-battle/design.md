## Context

当前 `EnhancedBattleSessionManager.createBattleWithId`（`scene-server/.../EnhancedBattleSessionManager.java:66`）
对「battleId 已存在」分了三条路：

1. 类型不变 → `runtimeFactory.refreshExistingRuntime(...)`（`:77`）：在**运行中的战斗**上由 CS 连接线程
   重设 `battleInfo` / `mapId` / `navMap` / 消息处理器 / 出站回调，无任何同步——
   这是 `audit-battle-thread-ownership` 登记的越界写入路径 ①，也是三个 `volatile` 唯一必要的理由。
2. 类型变化（`requiresRuntimeReplacement`）→ `stop()` + `unregisterBattle()` + `createStartedRuntime()`（`:96-126`）：
   运行期整体换掉，战斗线程重建。
3. `EnterBattle` 先到 → `ensureBattleForEnter`（`BattleService.java:166`）或 `submitBattleMessage`（`:509-527`）
   **创建占位战斗**（默认 `mapId=1002`、类型 `MATCH`），随后真正的 `CreateBattle` 到达时正好落入路径 1 或 2。

也就是说：路径 3 是路径 1/2 的主要触发源，三者是一个自洽的 Java 自造闭环。

C++ 的对应事实：

- `SSBattleMgr_CSMsg.cpp:37-41`：`GetBattle(battleid) != NULL` → `ELOG(LOG_WARNNING, "...hase exist!")` + `return eEc_existBattle`；
  `CreateBattleResponse` 的构造与发送在函数尾部 `:210-213`，早退时被跳过 → **重复建战既不刷新也不回包**。
- `SSBattleMgr_CSMsg.cpp:46`：建战时就按 `battletype` 决定 `new CSSGuideBattle` 还是 `new CSSBattle`，此后类型不变。
- `SSBattleMgr_GCMsg.cpp:51-57`：`AskEnterBattle` 取不到战斗（或不属于该用户所属战斗）→ `return eEC_InvalidBattleID`，**不创建**。
- `BattleLogicThreadActor.cpp:54`：路由层对已存在的 battleId 直接 `Assert`（C++ 期望这不该发生）。

## Goals / Non-Goals

**Goals:**

- 让 battleId 语义与 C++ 一致：一次建战定终身，重复即拒绝。
- 消掉运行期重装配这条越界写入路径，使 `navMap` / `mapId` / `battleInfo` 的 `volatile` 退化为纯冗余。
- 删除三条 C++ 无对应物的自造路径（刷新、特化重建、占位建战）。

**Non-Goals:**

- **不删除任何 `volatile` 字段**（归后续 change，按 `audit-battle-thread-ownership` 的分类清单执行）。
- 不改动首次建战的正常链路与协议（`CreateBattle` / `CreateBattleResponse` 的消息 ID 与字段不变）。
- 不改动 `supportsGuideBattleSpecialization()` 及其在 `:1829` / `BattleSpawnSystem.java:304` 的既有用法。
- 不处理 `sessionRegistry` 的多线程读写问题（已登记为 `audit-battle-thread-ownership` 的后续议题）。

## Decisions

**决策 1：拒绝时返回既有 `BattleInfo`，而不是返回 null 或抛错。**
调用方 `BattleMessageService.handleCreateBattle` 需要用返回的战斗信息继续走后续赋值；
返回既有对象可以让上层用「是否新建」的判据跳过 deadline 重置、加玩家与回包，改动最小。
返回 null 会让现有调用点全都要判空，抛错则会打断消息处理循环（C++ 早退是静默的）。
所以需要给上层一个明确的「本次是重复建战」信号：在 `createBattleWithId` 上区分返回，
或让上层先用 `getBattleInfo(battleId)` 判存在——**选后者**，避免改方法签名。

**决策 2：连带删除 EnterBattle 占位建战，而不是保留它并让重复 CreateBattle 走「更新」。**
只删刷新、保留占位会让真正的 `CreateBattle` 被拒绝后，战斗永远停在默认 `mapId=1002` / `MATCH`，
功能回归更严重；保留占位 + 允许更新则等于把刷新路径换个名字留下来，A1/A6 问题都没解决。
C++ 的做法是「战斗不存在就报错」，照此删除是最彻底的对齐。

**决策 3：保留 `supportsGuideBattleSpecialization()`，只删 `requiresRuntimeReplacement`。**
前者是运行期的 guide 能力判据（`BattleSession.java:1829`、`BattleSpawnSystem.java:304` 在用），
与建战无关；后者只服务于「类型切换就重建」这条自造路径，随路径一并删除。

**决策 4：不在本 change 删 `volatile`。**
`audit-battle-thread-ownership` 的分类清单要求「先收口越界写入、再删冗余 volatile」。
本 change 完成收口，删除动作留给下一个 change，便于单独回归。

## Risks / Trade-offs

- **[风险] 占位建战曾用于兜底「CS 的 CreateBattle 未及时到达」，删除后该场景会直接失败**：
  → 缓解：C++ 无此兜底，说明协议上 CS 保证先下发 `CreateBattle`；
  全量日志检索未发现 `CreateBattle miss detected` / `Refreshed existing battle runtime` /
  `Recreating battle runtime` 三条 marker，疑似从未触发；删除后需在联调中确认 EnterBattle 不再先到。
- **[风险] 重复建战被拒后 CS 收不到响应**：与 C++ 行为一致（早退不发），但 Java 的 CS 侧若依赖该响应重试，
  会出现重试风暴。
  → 缓解：拒绝时记 warn（含 battleId / mapId）便于观察；联调确认 CS 侧行为。
- **[风险] 测试回归**：`BattleSessionRuntimeFactoryTest` 有 `refreshExistingRuntimeShouldRefreshBattleInfo`（`:64`）与
  `requiresRuntimeReplacement` 断言（`:182-185`），删除方法后这些用例必须一并删除/改写。
  → 缓解：tasks 中列为必改项。
- **[权衡] 行为变更对用户可见**：此前重复建战会「刷新」，现在「静默保留」。
  这是对齐 C++ 的必然结果，已在 proposal 标为 BREAKING。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「battleId 唯一性与重复建战语义」一件事；删除的每条路径都是它的直接后果 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 `duplicate-battle-creation` spec 承载语义；不改既有 spec 需求 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构变更（`GuideBattleSession` 不受影响） |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 无依赖方向变更 |
| 5 | 接口精简（ISP） | 触及 | 删除 `refreshExistingRuntime` / `requiresRuntimeReplacement` 两个不再需要的公开方法 |
| 6 | 跨层访问（LoD） | 触及 | 消掉「CS 连接线程直接改写运行中战斗状态」的跨层写入 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承/组合变更 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 触及 | 本 change 不向 `BattleSession` 加逻辑，反而消掉一条针对它的运行期重装配 |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | 不新建线程；重建路径删除后反而少一条战斗线程重建 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `eEc_existBattle` 与 `eEC_InvalidBattleID`；删除三条自造路径；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议与消息 ID 不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. 改 `EnhancedBattleSessionManager.createBattleWithId`：battleId 已存在 → warn + 返回既有 `BattleInfo`，删除刷新与重建分支。
2. 删 `BattleSessionRuntimeFactory.refreshExistingRuntime` 与 `requiresRuntimeReplacement`。
3. 删 `BattleService.ensureBattleForEnter` 的创建分支与 `submitBattleMessage` 的 placeholder 创建，改为拒绝 + warn。
4. 改 `BattleMessageService.handleCreateBattle`：命中既有战斗时跳过 deadline 重置、加玩家与 `CreateBattleResponse`。
5. 同步 `BattleSessionRuntimeFactoryTest` 的相应用例。
6. 定向回归 + 全模块 `mvn test`。
7. 归档前回写 `SceneServerAnalysis`（派 doc-syncer）。
8. 回滚：本 change 为纯 Java 行为变更，回退 commit 即可；无数据迁移。

## Open Questions

- `CreateBattleResponse` 在拒绝时是否要发 `rst=false`？C++ 是不发；若 CS 侧实现依赖响应做重试计数，
  需联调确认后决定（当前按 C++ 实现：不发）。
- 占位建战删除后，是否存在 CS 侧「先 EnterBattle 后 CreateBattle」的时序（联调确认）。
- `BattleEntryAppService.java:63` 依赖 `ensureBattleForEnter` 返回非空，删除创建分支后需改为拒绝流程，
  具体错误回包（`AskEnterBattle` 的错误码）需与客户端约定。
