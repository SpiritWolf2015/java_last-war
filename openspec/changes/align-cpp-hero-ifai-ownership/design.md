## Context

`RobotAiSystem` 当前持有三个按玩家 guid 索引的 Map：

| Map | 状态 | 本 change 处置 |
|---|---|---|
| `playerRobotBehaviorTrees` | 行为树 | 已在前一轮归位到 `HeroRobotAiController` |
| `playerRobotLastTickMillis` | 心跳节流时间戳 | 已在前一轮归位到 `HeroRobotAiController` |
| `playerIsAiRobot` | 是否 AI 机器人 | **本 change 归位** |

前一轮的归位方式是「状态随单位存储」；本轮的 `playerIsAiRobot` 不能直接照搬，
因为存在一个窗口期：

- `EnhancedBattleSessionManager:176` 在**玩家加入战斗时**调用 `session.setPlayerIsAi(...)`；
- 英雄单位要到**战斗开始后**才由 `BattleService` 创建（`BattleService` 约 1016 行附近）。

如果英雄级判定（`hero.getHeroAi() instanceof HeroRobotAiController`）
同时又是 `ensureRobotBehaviorTreeForHeroIfNeeded` 的触发条件，就会形成死锁：
没有触发 → 不升级 AI 组件 → 判定永远为 false。

### D0 · C++ 本身就是「玩家级真值 + 英雄级字段」两层，Java 两层不是自造

实证（`grep -n` 全库，排除 `CommonCPlus/` / `ThirdFunc/`）：

| 层 | C++ | 行号 |
|---|---|---|
| 玩家级真值 | `SSBattleUserInfo.ifAI` | `SSBattle.h:88` |
| 传入英雄构造 | `SSBattle.cpp:356` → `:358-359` → `AddHero:1487` → `new CSSHero:1500` | 见左 |
| 英雄级字段 | `bool m_bIfAI` / `bool IfAI()` / `void SetIfAI(bool)` | `SSHero.h:636/639/643` |

`IfAI` 全库 49 处命中、11 个文件，非死代码。其真实语义是
「AI 英雄吞掉外部指令」：`SSHero.h:589/595/601/607/613/619/628` 七处 ask handler 一律
`if (IfAI()) return eNormal;`；且运行期可切换——掉线 30 秒托管 `SetIfAI(TRUE)+ResetAI()`
（`SSBattle.cpp:481-489`、`:702-708`）、重连交还 `SetIfAI(FALSE)+ResetAI()`
（`SSBattle_MsgPoster.cpp:311-314`）。

因此 Java 保留「玩家级标记 + 英雄级判定」两层与 C++ **同构**，
本 change 消除的只是「把玩家级属性放进一个 *system*」这一错位。

## Goal / Non-Goal

- Goal：去掉 `playerIsAiRobot`，让玩家级真值回到 `BattleUserInfo.isAI`，
  英雄级判定由英雄自身表达（对齐 C++ `CSSHero::IfAI()`）。
- Non-Goal：不改英雄创建流程（不在 `BattleService` 里传 `IfAI` 形参）；
  不改 `BattleUserInfo.isAI` 的写入方。

## Decisions

### D1 · 玩家级标记移入 `PlayerRegistry`，与 `playerIsObserver` 同类（初版判定已修正）

**初版设想**：玩家级真值取 `BattleUserInfo.isAI`，完全不要 Map。实测不可行——
单测里 `BattleSession` 并未把用户放进 `BattleInfo`，`getUserBattleInfo` 返回 null，
会导致已标记 AI 的机器人拿不到行为树。

**修正后**：`isAI` 与 `playerIsObserver` 同属**玩家级属性**——在英雄创建之前就已确定，
且 OB 玩家根本没有英雄，无法挂在单位上。因此它应放在 `PlayerRegistry`（玩家级属性的既有
归位），而不是留在 `RobotAiSystem`（一个驱动行为树的 *system*）。

这样既消除了「system 持有玩家属性」这一错位，又不引入新的真值源：
`RobotAiSystem` 不再有任何 Map，只负责驱动。

### D2 · 英雄级判定由 AI 组件类型表达（对齐 C++ `CSSHero::IfAI()`）

在 `Hero` 上增加 `isAiControlled()`，实现为 `getHeroAi() instanceof HeroRobotAiController`。
这与 C++ `IfAI()` 是英雄字段同构，且不需要新增可变状态——
「是否由 AI 驱动」等价于「AI 组件是不是机器人那一种」。

### D3 · 触发条件与判定条件分离，避免死锁

`ensureRobotBehaviorTreeForHeroIfNeeded`（英雄注册阶段调用）的触发条件 SHALL 读 D1 的玩家级标记；
`isPlayerAi` 的对外判定 SHALL 为「英雄级 OR 玩家级」。
若触发条件也用英雄级判定，就会形成死锁：没有触发 → 不升级 AI 组件 → 判定永远为 false。

「OR」而非「只取英雄级」是必要的：`RobotBuyItemAbsorbPrepareSkillTest` 等测试在
`registerUnit` 之前就调用 `setPlayerIsAi`，英雄级判定此时尚未生效，
只取英雄级会让这些用例的机器人失去行为树。

### D4 · `setPlayerIsAi` 语义改为「标记 / 取消该英雄由 AI 驱动」

- `true`：写玩家级标记；英雄已注册时立即升级为 `HeroRobotAiController` 并建树；
  英雄尚未注册的，由英雄注册阶段按 D3 补触发。
- `false`：清玩家级标记，并把 AI 组件降级回基类 `HeroAiController`
  （丢弃机器人专属状态：行为树 / 按路径移动运行态）。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及。`RobotAiSystem` 不再持有玩家属性副本，只剩行为树驱动职责。 |
| 2 | OCP | 不涉及。 |
| 3 | LSP | 涉及并满足。`HeroRobotAiController extends HeroAiController`，`instanceof` 判定合法。 |
| 4 | DIP | 触及。判定依赖英雄自身而非 battle 级索引。 |
| 5 | ISP | 不涉及。 |
| 6 | LoD | 触及。消除「拿玩家 guid 去 battle 级 Map 反查属性」的跨层访问。 |
| 7 | CARP | 涉及并满足。用继承表达「机器人 AI 是一种英雄 AI」，非复用性继承。 |
| 8 | A1 `BattleSession` 只加门禁与单行委托 | 满足。`isPlayerAi` 为单行委托；不新增业务分支。 |
| 9 | A2 禁止 `getInstance()` / 手写单例 | 不涉及。 |
| 10 | A3 `VirtualExecutors` | 不涉及。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 完整复刻 C++ 且不照抄死代码 | 满足。`IfAI` 在 C++ 有 8 处使用（`SSHero.h:589/595/601/607/613/619/628` 等），非死代码。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。只读取 `cpp_lastwar`。 |

## 落点（按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| `isAiControlled()` | `gameobject/unit/Hero.java` | C++ `CSSHero::IfAI()` 是英雄字段 |
| AI 组件升级 / 降级 | `gameobject/unit/Hero.java` | 同上；`ensureRobotAi()` 已有，新增降级入口 |
| 行为树驱动与触发 | `battle/system/RobotAiSystem.java` | 属「非 tick 的业务服务」 |

## Risks

- **R1** 窗口期：玩家标记 AI 后到英雄创建前，`isPlayerAi` 走 D1 回退路径；
  英雄创建后由注册阶段补触发升级。需回归验证机器人英雄仍能拿到行为树。
- **R2** 单测里 `session.setPlayerIsAi(true)` 若发生在英雄创建之前，
  升级不会立即生效；需确认各测试的实际调用顺序，必要时调整测试装配。
- **R3** `false` 分支降级会丢弃机器人专属状态（行为树 / 按路径移动）；
  这与旧行为（移除 Map 条目即丢弃）一致，但需确认无调用方依赖降级后的残留。
