## Why

当前 `BattlePlayerRuntimeService` 用 5 个以玩家 guid 为 key 的 `Map` 持有玩家英雄意图状态
（锁定目标 / 技能追击 / 按路径移动 / 自动攻击 / 站立攻击），`PlayerRegistry` 另持有一个锁定目标表。
这些状态只能通过 `BattleSession` 上的约 100 处委托方法对外暴露（`session.getLockedTarget()` 39 处、
`clearWantUseSkill` 19 处、`clearMoveByPath` 10 处等），是 `BattleSession` 表面方法膨胀的主要来源之一。

C++ 原件里这些状态**全部挂在 gameObject / AI 继承体系上，没有一个在 `CSSBattle` 里**：

| 状态 | C++ 归属 | 依据 |
|---|---|---|
| 锁定目标 | `CSSGameUnit` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp:326`、`SSBattle_AskHandler.cpp:199` |
| 自动攻击 | `CSSHero::m_bAutoAttack` / `CSSAI_Hero::m_ifAutoAttack` | `SSHero.h:245`、`SSAI_Hero.h:32` |
| 站立攻击 | `CSSAI_Hero::m_ifStandAttack` | `SSAI_Hero.h:43` |
| 按路径移动 | `CSSAI_HeroRobot::m_bIfMoveByPath` | `SSAI_HeroRobot.h:31` |
| 技能追击 | `CSSAI_Hero::m_pWantUseSkill` | `SSAI_Hero.cpp:15`、`:274`、`:587` |

因此 Java 侧这 5 个 Map 属于自造结构（A6），且 `HeroAutoAttackRuntime` / `HeroSkillChaseRuntime` /
`HeroMoveByPathRuntime` / `HeroStandAttackRuntime` 都自带 `playerGuid` 字段——这是「用 Map 模拟对象字段」
的典型形态：对象本该挂在单位或 AI 上，却被放进 Map，于是不得不自带 key。

附带收益：消灭 `PlayerRegistry.clearLockedTargetsReferencing` 这个 O(n) 反查清理，
并让 `BattleSession` 表面减少约 100 处委托方法。

## What Changes

- 玩家英雄意图状态（锁定目标 / 技能追击 / 按路径移动 / 自动攻击 / 站立攻击）SHALL 归属到战斗单位
  与其 AI 组件上，随单位生命周期创建与销毁，不再由 battle 级 service 以玩家 guid 为 key 集中持有。
- battle 级 service SHALL NOT 再持有以玩家 guid 为 key 的玩家意图状态表。
- 单位移除时清理他人锁定的行为保持不变，实现改为在当前存活单位范围内清理。
- 上述状态的可观测行为（取值时机、清理时机、线程归属）SHALL 保持不变。
- 同步更新受影响的单元测试。

## Impact

- 触及的架构原则与约束：**A1**（`BattleSession` 表面委托方法减少，仍只保留门禁与单行委托）、
  **A6**（对齐 C++ 状态归属，消除自造结构）、**DIP / ISP**（调用方依赖单位或 AI 组件，不再穿透到
  battle 根对象）、**LoD**（消除 `session.getPlayerRuntimeService().getXxx()` 一类跨层访问）。
- 需回写 `docs/cppToJava/battle/SceneServerAnalysis/`（本 change 涉及 C++ 语义归属，按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节适用）。
- 行为风险 R1：锁定目标的反查清理从 Map 反查改为遍历存活单位，调用点仅 1 处
  （`BattleWorldLifecycleService` 单位移除时），需回归验证。
- 行为风险 R2：`HeroAutoAttackRuntime` 现有 7 个字段，而 C++ 对应物 `m_bAutoAttack` 是 bool；
  本 change 只改变归属位置，不改变字段语义，字段是否向 C++ 收敛留待后续 change 评估。
- 无协议 / 线格式变更（A8 不涉及）；无 ID 分配变更（A7 不涉及）。

