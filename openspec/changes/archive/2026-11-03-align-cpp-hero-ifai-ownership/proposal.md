## Why

已归档的 change `align-cpp-hero-intent-state-ownership` 把锁定目标 / 自动普攻 / 站立普攻 /
追击施法 / 按路径移动 / 机器人行为树六类状态归位到单位与 AI 组件后，
`RobotAiSystem` 里还剩一个按玩家 guid 索引的 Map：`playerIsAiRobot`。

它是同一份真值的**重复副本**：

- `BattleUserInfo.isAI`（`battle/model/BattleUserInfo.java:43`）已经是权威的玩家级来源，
  由 `EnhancedBattleSessionManager:176` 从 `userInfo.getIsAI()` 写入，
  且 `battle.addBattleUser(userInfo)` 在此之前已把该用户放进 `BattleInfo`；
- `RobotAiSystem.playerIsAiRobot` 再存一份，两处真值可能不一致。

C++ 侧 `IfAI` 是 `CSSHero` 的字段：`bool m_bIfAI;`（`SSHero.h:636`）、`bool IfAI()`（`:639`）、
`void SetIfAI(bool)`（`:643`），并且是**构造时传入**的（`SSHero.cpp:29/31` 的 `bool IfAI` 形参）。
也就是说 C++ 同时存在「建战时的玩家级来源」与「英雄上的 `IfAI()` 字段」，
与 Java 现在的局面同构——差别只是 Java 把玩家级那份复制进了 `RobotAiSystem`。

## What Changes

- `RobotAiSystem` SHALL NOT 再持有任何按玩家 guid 索引的 Map。
- 玩家级标记 SHALL 移入 `PlayerRegistry`（与既有的 `playerIsObserver` 同类：
  玩家级属性，英雄创建前就要有值，且 OB 玩家没有英雄）。
- 英雄级判定 SHALL 由英雄自身的 AI 组件类型表达（对齐 C++ `CSSHero::IfAI()`），
  SHALL NOT 由 battle 级 service 按玩家 guid 反查后判定。
- `setPlayerIsAi` 的语义 SHALL 变为「标记 / 取消该英雄由 AI 驱动」，
  英雄不存在时 SHALL 延迟到英雄注册阶段生效（行为与改造前一致）。
- `ensureRobotBehaviorTreeForHeroIfNeeded` 的触发条件 SHALL 读 `BattleUserInfo.isAI`，
  SHALL NOT 依赖 battle 级 Map（否则会以「英雄级判定」触发自身，形成死锁）。
- 上述能力的可观测行为 SHALL 保持不变。

## Impact

- 触及的架构原则与约束：**A1**（`BattleSession` 只保留门禁与单行委托）、
  **DIP / LoD**（判定不再穿透到 battle 级索引）、**A6**（对齐 C++ `CSSHero::IfAI()` 的落点）。
- 涉及 C++ 语义归属，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节需回写 SceneServerAnalysis。
- 无协议 / 线格式变更（A8 不涉及）；无 ID 分配变更（A7 不涉及）；无新增异步（A3 不涉及）。
- 风险：存在「玩家已标记 AI 但英雄尚未创建」的窗口期。
  本 change 用「英雄注册阶段读 `BattleUserInfo.isAI` 补触发」覆盖该窗口，
  与 C++ 在英雄构造时传入 `IfAI` 的效果一致。
