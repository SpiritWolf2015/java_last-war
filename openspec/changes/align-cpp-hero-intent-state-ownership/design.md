## Context

`BattleSession` 现有约 250 个公开方法、2322 行，其中约 106 个是单行委托。实测全库 `session.*` 调用
849 处，按语义分三桶：取其它 service 句柄 201 处（26.4%）、经 session 委托调用其它 service 193 处
（25.4%）、读写 session 自身状态 366 处（48.2%）。第三桶中最大的一组是「玩家英雄意图状态」约 100 处
（`getLockedTarget` 31 + `setLockedTarget` 8 + `clearWantUseSkill` 19 + `clearMoveByPath` 10 +
`clearAutoAttack` 9 + `clearStandAttack` 6 + 对应的 get/set）。

这组状态的当前持有者是 `battle/world/BattlePlayerRuntimeService`（4 个 Map）与
`battle/world/PlayerRegistry`（`playerLockedTargetObjGuid`），全部以玩家 guid 为 key。
C++ 原件把它们挂在 `CSSGameUnit` / `CSSHero` / `CSSAI_Hero` / `CSSAI_HeroRobot` 上。

## Goal / Non-Goal

- Goal：把这组状态的权威位置改为单位与其 AI 组件，消除 battle 级的按玩家 guid 索引的意图状态表。
- Non-Goal：不引入 DI 框架（另开 change）；不改变 `BattleSession` 的装配方式；
  不重构 `GameUnit` / `AIController` 自身的体积问题。

## Decisions

### D1 · 锁定目标归 `GameUnit`，不归 `Hero`

C++ 的 `GetLockedTargetGUID()` / `ClearLockedTargetGUID()` 声明在 `CSSGameUnit`（所有单位类型都可调用，
见 `SSAI_Hero.cpp:326` 与 `SSBattle_AskHandler.cpp:199`）。Java 的 `GameUnit` 是 `Hero` 与其它单位类型的
共同基类，因此落点是 `GameUnit`，不是 `Hero`。

### D2 · 自动攻击 / 站立攻击 / 技能追击归新增的 `HeroAiController`

**初版判定有误，已修正。** 初版认为落点是既有的 `AIController`，实测两条反证：

1. `AIController` 只给 NPC 创建（`BattleWorldLifecycleService`：
   `if (unit.isNPC() && unit.getAiController() == null)`），英雄拿不到它；
   且 Java 没有任何 `extends AIController` 的子类，即 Java 缺 `CSSAI_Hero` 这一层。
2. C++ 真身在 `CSSAI_Hero`：`m_ifAutoAttack`（`SSAI_Hero.h:32`，cpp 侧 15+ 使用点）、
   `m_ifStandAttack`（`SSAI_Hero.h:43`，14 处）、`m_pWantUseSkill`（`SSAI_Hero.cpp:15`）。
   而 `CSSHero::m_bAutoAttack`（`SSHero.h:245`）与它的 `GetAutoAttack()` / `SetAutoAttack()`
   **全库零调用点**，属死代码，按 A6 不得作为「挂在 Hero 上」的依据。

因此本 change 新增 `ai/HeroAiController`（移植 C++ `CSSAI_Hero`），挂在 `Hero` 上，
承接自动普攻与站立普攻运行态；技能追击（1.4）随后归位到同一组件。
这不是自造结构，而是补上 Java 侧缺失的 C++ 层级。

### D3 · 按路径移动与机器人行为树归新增的 `HeroRobotAiController`

**初版判定有误，已修正。** 初版只说「机器人 AI 专用状态」，未定位到具体类。实测 C++：
`class CSSAI_HeroRobot : public CSSAI_Hero`（`SSAI_HeroRobot.h:26`）**同时**持有
`m_pBTreeRoot`（行为树根节点，`:30`）与 `m_bIfMoveByPath`（`:31`）及
`m_un8ChoosedPath` / `m_un16PathIndex` / `m_bIfPathForward`（`:33`/`:34`/`:35`）。

因此 Java 侧新增 `ai/HeroRobotAiController extends HeroAiController`，承接这两组状态。
同时把 `RobotAiSystem` 的 `playerRobotBehaviorTrees` / `playerRobotLastTickMillis`
两个 battle 级 Map 一并归位（它们同样是因缺失 `CSSAI_HeroRobot` 层而产生的自造结构）。

`RobotAiSystem` 只保留 `playerIsAiRobot` 一个玩家级标记（对应 C++ `IfAI()`），
行为树心跳改为遍历存活单位并驱动各自的机器人 AI 组件。

### D4 · 单位移除时的锁定清理改为遍历存活单位

`PlayerRegistry.clearLockedTargetsReferencing(objGuid)` 目前遍历 `playerLockedTargetObjGuid` 做反查，
唯一调用点是 `BattleWorldLifecycleService` 单位移除处。状态搬走后改为在 `UnitRegistry` 的存活单位范围内
清理指向该 objGuid 的锁定。调用点数量与清理时机不变，仅查找方式变化。

### D5 · 门禁保留在 `BattleSession` 表面，不下沉

`BattleSession` 上有 28 个方法带 `gateHelper.guardVoid(...)` 门禁包装（含本 change 涉及的大部分入口）。
按 A1，门禁属 `BattleSession` 职责白名单（线程边界），本 change **不下沉门禁**；
状态搬走后这些方法仍保留在 `BattleSession`，形态为「门禁 + 单行委托」。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及。`BattlePlayerRuntimeService` 去掉 4 个意图 Map 后只剩单位运行态与玩家映射；`BattleSession` 表面减少约 100 处委托。 |
| 2 | OCP | 不涉及。无新增扩展点。 |
| 3 | LSP | 不涉及。无新增子类。 |
| 4 | DIP | 触及并改善。调用方依赖 `GameUnit` / `AIController` 这类领域对象，不再穿透到 battle 根对象取状态。 |
| 5 | ISP | 触及并改善。`BattleSession` 表面方法减少；单位与 AI 各自只暴露自己那一份意图。 |
| 6 | LoD | 触及并改善。消除 `session.getPlayerRuntimeService().getXxx(playerGuid)` 一类跨层链。 |
| 7 | CARP | 不涉及。无继承层次变化。 |
| 8 | A1 `BattleSession` 只加门禁与单行委托 | 满足。本 change 只在状态搬走后保留「门禁 + 单行委托」，不新增业务分支。 |
| 9 | A2 禁止 `getInstance()` / 手写单例 | 不涉及。 |
| 10 | A3 `VirtualExecutors` | 不涉及。无新增异步。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 完整复刻 C++ 且不照抄死代码 | 满足。五类状态均有 C++ 调用点依据（见 proposal 表格）；本 change 是纠正 Java 侧自造结构，不是新增。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。objguid / effectId 分配不变。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。只读取 `cpp_lastwar`，无写入。 |

## 落点（按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 锁定目标字段 | `gameobject/unit/GameUnit.java` | C++ `CSSGameUnit`；属「运行态与数据模型」，但 C++ 原件在单位基类上，故落 gameobject 体系而非 `battle/model` |
| 自动攻击 / 站立攻击 / 技能追击字段 | `ai/HeroAiController.java`（新增，挂在 `Hero` 上） | C++ `CSSAI_Hero`；Java 此前无该层，`AIController` 只服务 NPC |
| 按路径移动字段 | robot AI 运行态（`ai/robot/`） | C++ `CSSAI_HeroRobot` |
| `BattlePlayerRuntimeService` 瘦身 | `battle/world/` | 属「非 tick 的业务服务 / 运行态」，原目录不变 |
| 锁定清理 | `battle/world/UnitRegistry.java` 或 `battle/world/BattleWorldLifecycleService.java` | 属「非 tick 的业务服务」 |

## Risks

- **R1** 锁定清理由 Map 反查改为遍历存活单位：调用点 1 处，需确认单位移除时序（先清理他人锁定再摘除单位）。
- **R2** `HeroAutoAttackRuntime` 字段数（7）多于 C++ 对应物（bool）：本 change 只搬位置不改语义，
  语义收敛另开 change。
- **R3** 机器人 AI 行为树节点（21 处 `getLockedTarget` 调用点）同时持有 `unit` 与 `playerGuid`，
  改造后统一走 `unit`，需逐个确认 `unit` 非空。

