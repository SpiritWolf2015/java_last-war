# POJO 贫血化治理的 C++ 语义对齐结论与 Java 落点

> 2026-11-10 沉淀（openspec change `pojo-anemia-gap-audit`，8 个实施批次已勾选、待归档）。
> 本文只登记「本轮 Java POJO 贫血化治理过程中逐批核对过的 C++ 原件、对齐状态与 Java 新落点」，
> 以及按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5 必须保留的【待确认】偏差。
> 本轮绝大多数批次是 Java 侧**行为不变**的迁移 / 盘点误报纠正 / 自造死代码清理，
> **C++ 侧零语义变更**；唯一需后续 change 处理的是批 3b 阵营敌对判定的既有语义差异。
> 结论来源：change `design.md`（D4/D6/D7/D9/D10/D11/D12 与各批实施记录）、`tasks.md`、`proposal.md`、
> `specs/battle-pojo-anemia-gap-closure/spec.md`；Java 生产调用点经本轮只读 grep 复核。

## 1. 背景与范围

`pojo-anemia-gap-audit` 的立项目标是把散落在 `GameUnit` / `Hero` / `NPC` / `GameObjectCamp` /
`DefaultHatePolicy` 等 pojo 里的充血业务方法迁到 service（POJO 真正贫血），验收从「名字前缀」改为
「方法体特征」。8 个实施批次中，多数方法带 C++ 对齐注释，迁移时按 design D4「C++ 行号引用随迁移保留」，
并逐批做了一次 C++ 语义只读核对。按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1/2，
tasks 勾选后、归档前，把这些核对结论回写 `SceneServerAnalysis`。

**本文覆盖**：8 个批次逐条的 C++ 原型、对齐状态、Java 新落点、形态选择理由，以及【待确认】偏差与越界发现。
**本文不覆盖**：C++ 各模块的完整调用链与算法语义（见 `01`~`07` 主文档与既有 details）、
贫血化门禁（`BattleLayerContractTest`）的改造细节、各批的回归/静态校验数字（见 change `design.md` / `tasks.md`）。
**跨模块属性**：本文是横向治理专题，主要落点分布在 03（单位与伤害结算）、04（移动与寻路/碰撞）、
06（AI）、05（技能效果）之间；按写作约定「跨模块按主要落点模块归档并标注关联模块」，
登记在 `00-索引与写作约定.md` 新增的「10」章节，不占用既有 01~09 模块编号。

## 2. 结论摘要

1. 8 批里**只有批 3b 阵营判定存在 C++↔Java 语义差异**（奇偶分组 vs 不同即敌对），
   且该差异**未做对抗验证**，按规则 5 保留【待确认】，需另开 change 登记，**不得写成确定结论**。
2. 批 4 掉落/随机：实测 `cpp_lastwar/SceneServer` 全库**无**掉落金币/经验区间计算，
   Java `NPC.getDropGold/getDropExp/setDrop*Range` 属自造未接线死代码，已删除（非移植偏差、非漏移植）。
3. 批 5b NPC 状态：5 个方法按更严规则复核为值对象防御性拷贝 / 多字段 setter，属盘点误报，
   **零生产代码改动**；C++ 对齐注释原地保留。
4. 批 3a / 5c-1 / 7 是「无状态静态规则 service 全迁」，批 5c-2 / 6 是「去冗余时间源 / 重新判层」，
   均为**行为不变的贫血化重构**，C++ 对齐注释与逻辑逐句保留。
5. 批 6 `DefaultHatePolicy` 由 `InBattlePojo` 改判 `InBattleService`，属纠正架构归属（零逻辑改动），
   仇恨等级数值 1/2/3/4/6/7/8 对齐 C++ `CSSGameUnit::GetHateLevel` 主干类型优先级。
6. 本轮**没有任何 C++ 语义被修改、删除或新增**；所有 C++ 原件都是既有语义，Java 侧只换承载层。
   因此归档说明按 tasks 3.3 应注明「纯 Java 贫血化重构」；本轮文档回写是规则 1 的强制收尾动作，
   不是因为产生了新的 C++ 移植语义。

## 3. 关键类与职责

| 批次 | C++ 原型（类/函数） | Java 新落点（service） | 职责 |
|---|---|---|---|
| 3a 碰撞/Impact | `SSNPC::GetDefalutImpactGruopID`、`SSMoveObjectImpactType_ALL`、`IfPosImpact`、`IfCanImpact` | `battle/space/BattleUnitImpactService`（4 个静态纯判定） | 按单位自身对象类型/配置覆盖字段判定碰撞类型、碰撞组、能否碰撞 |
| 3b 阵营 | `CFunction::IfEnemy`、`CSSGameObject::IfEnemy`、`SSSkillEffect` 的 `IfEnemy` 取反 | `battle/space/CampRelationService`（4 个静态纯判定：按 camp / 按 unit 各 2） | 判定敌对 / 友方；`GameObjectCamp` 收敛为纯值枚举、`GameUnit` 删 2 个实例方法 |
| 4 掉落/随机 | **无对应实现** | 无（删除 `NPC` 4 字段 + 8 访问器 + 4 方法） | 死代码清理 |
| 5b NPC 状态 | `SetWMBornPos` / `GetWMBornPos` / `CSSAI_Soldier::SetOccupyPath` / `SetHoldNPCState` | 无（方法原地保留） | 值对象防御性拷贝 + 多字段 setter，盘点误报纠正 |
| 5c-1 道具槽 | `CSSHero::m_asGoodsRunTimeData[]`（`SSHero.cpp` 大量槽位逻辑） | `battle/goods/HeroGoodsSlotService`（6 静态重载 + 2 归一化 helper） | 道具槽写入 / 归一化 / `clearGoodsSlot` 委托 |
| 5c-2 Fury | `CSSHero::ChangeFuryState` 的 `m_tFuryMilsec = GetUTCMiliSecond()` | `Hero.setFuryState` 去冗余时间源；时间基准由 `BattleUnitBehaviorService.tryEnterFuryRunState(unit, currentTime)` 承担 | 狂暴状态刷新 |
| 6 仇恨 | `CSSGameUnit::GetHateLevel`（`eHateLevel_First/Second…` 主干类型优先级） | `battle/target/DefaultHatePolicy` 改判 `InBattleService`（57 行策略体原样保留） | 目标仇恨等级判定 |
| 7 收尾 | `IfSolider()` / `CSSAI_Soldier` / `CSSAI_Wild` 分派 | `battle/system/NpcAiKindService`（`resolveAiKind` / `isSoldier`）；攻速通知移到 `battle/combat/BattleUnitCombatService.addAttackSpeed/multiplyAttackSpeed` | NPC AI 类型分派、攻速变更通知 |

## 4. 核心函数与调用链

- **3a**：原 `GameUnit.getImpactType/getImpactGroupId/canCollideWith/ifCanImpact`（后者是 `getImpactType`
  在 pojo 内唯一调用方，为避免残留 POJO 跨对象协作一并迁出，相对 28 项清单 +1）→
  静态 `BattleUnitImpactService.xxx(unit, ...)`；生产 16 处调用点改静态直调
  （`NavigationService` / `BattleUnitMovementService` / `BattleSpaceService` / `EffectConfig` /
  `SkillConfig` / `GuideBattleEventRule`）。先按 access 窄接口实现过一次，因 `mock(GameUnit.class)`
  的能力入口返回 null 触发 7+ 测试类 NPE，最终改为静态规则 service 直调。
- **3b**：`GameObjectCamp.isEnemy/isAlly`（静态）+ `GameUnit.isEnemy/isAlly`（实例，读 `other.getCamp()`
  后委托静态）→ `CampRelationService.isEnemy/isAlly`；生产 39 处改静态直调，30 处 mock 桩改测试侧
  `markEnemies`；新增 `CampRelationServiceTest` 补齐迁移前缺失的直接分支覆盖。
- **5c-1**：`Hero.setGoodsSlot` 6 重载（5 薄转发 + 1 个 6 参数核心，含 `normalizeGoodsSpecialFlag` /
  `normalizeGoodsCount` 归一化与 `getBehaviorAccess().clearGoodsSlot(this, pos)` 跨对象协作）→
  `HeroGoodsSlotService` 静态重载；21 处调用点（3 生产 + 18 测试）改静态直调。
- **6**：`TargetSelectionService:108` 经 `HatePolicy` 接口调 `hatePolicy.getHateLevel(...)` 的调用链不变，
  仅 `DefaultHatePolicy` 实现的层次契约由 pojo 改为 service，判层后不再被 pojo 门禁扫描。
- **7**：`BattleUnitBehaviorService.resolveAiKind`（:407-408）委托 `NpcAiKindService.resolveAiKind`；
  生产调用点在 `AIController`（:125/:453）、`BattleAiFactory`（:37）、`BattleSession`（:3023）等；
  `BattleCombatAccess.addAttackSpeed/multiplyAttackSpeed/notifyAttackSpeedChanged` →
  `BattleUnitCombatService`（:729/:737/:785），`BattleSession`（:1702/:1707/:1732）单行委托。
- **7 C++ 分派语义**：`NpcAiKindService.resolveAiKind` 按 `GameObjectType`（BUILDING/SOLDIER/MONSTER）、
  `belongAltar`（>0 归 Soldier）、`npcCate`（3→BUILDING / 2→SOLDIER / 1→按祭坛归属 Soldier/Wild）
  分派；`isSoldier` = `resolveAiKind(unit) == SOLDIER`，对齐 C++ `IfSolider()` 与
  `CSSAI_Soldier` / `CSSAI_Wild` 的分派。

## 5. 算法语义 / 技术细节

- **3a 判定语义**：`getImpactType` 优先读 `impactTypeOverride`，否则 BUILDING→`ALL`
  （对齐 `SSMoveObjectImpactType_ALL`）、其余→`GROUP`；`getImpactGroupId` 按对象类型映射，
  对齐 `GetDefalutImpactGruopID` 主干；`ifCanImpact` 对齐 C++ `IfCanImpact`、碰撞入口对齐 `IfPosImpact`。
  四者均为「只读 unit 自身字段、不依赖本场上下文」的静态纯判定，故不需 access 间接层。
- **3b 判定语义（含差异）**：见第 8 节【待确认】。Java 侧 `isEnemy(camp1, camp2)` 为
  `null -> false` → `ALL_PEACE` 任一侧 → false → `ALL_ENEMY` 任一侧 → true（**不排除两侧同为 ALL_ENEMY**，
  该既有行为由 `CampRelationServiceTest` 锁住）→ 其余 `camp1 != camp2`；
  `isEnemy(unit, other)` 保留 `other == null -> false` 分支。
- **4 掉落**：`SSHero::ChangeExp` 是英雄升级经验、连杀奖励是 `c_n32EndXxxReward`，均非野怪掉落区间；
  `BattleSpawnSystem.onWildMonsterDead/onAltarBornSoldierDead` 只维护刷新状态与计数、不发放掉落。
  4 个 min/max 字段零外部引用（无配置注入、无反射），`ThreadLocalRandom` 回退仅被 `NPCTest` 使用。
- **5b 逐方法复核**：`getWmBornPos`/`getOccupyPath` 是 `new Position` 深拷贝 / 列表深拷贝 +
  `unmodifiableList`（同 `InventoryItem.clone`、`Vector3.add` 值对象原语）；`setWmBornPos`(6 行含 1 个
  null 兜底)/`setOccupyPath`(13 行)/`setHoldNpcState`(10 行含 1 个两态 if) 是多字段 setter；
  五者无时间/随机源、无 `synchronized`、读方法不写自身字段、控制流 ≤ 3。
- **5c-2 Fury**：`setFuryState(FURY_STATE_RUN)` 原写 `furyRunStartTimeMillis = System.currentTimeMillis()`，
  但 3 个生产调用点后 service 都紧接 `setFuryRunStartTimeMillis(...)`（:300 设 0 / :318 传
  `currentTime` / :340 设 0）立即覆盖；字段用于 `now - start < FURY_RUN_DURATION_MS` 超时判定，
  生产赋值来源是 service 传入的 `currentTime`。C++ `m_tFuryMilsec = GetUTCMiliSecond()` 记录狂暴起点
  的语义因此由 service 的 `currentTime` 承担，去掉 pojo 内时间源不改变生产行为。
- **6 仇恨**：`DefaultHatePolicy` 无字段（无状态策略对象），`getHateLevel` 57 行 / 14 个 if，
  含 `session.getUnit(atkGuid)` 跨对象查询；Java 以 1/2/3/4/6/7/8 对齐 C++ `eHateLevel_*` 主干类型优先级。

## 6. 为什么这样设计

- **统一选「无状态静态规则 service」**（3a/3b/5c-1）：这些判定只读入参、不依赖本场上下文，
  「经 unit 取本场 access」是不必要的间接层；且以 `mock(GameUnit.class)` 作参数的既有测试不必为
  能力入口补桩（3a 首次 access 形态即因此暴露 23 failures / 10 errors）。service 实现 `InBattleService`
  空标记契约、方法全静态，符合四层契约对新增类的要求，且**未把漏网制度化**（不重演 P1-5 被否掉的
  「按值对象原语放行」）。
- **批 4 选「删除死代码」而非「迁 service」**：生产零调用 + C++ 无对应 + 字段零引用，
  为一个没人调的方法新建 `battle/spawn` 目录/类属过度工程；按「禁止照抄无调用点的死代码」精神删除。
- **批 5b / 5c-2`setCurrentFuryValue` / 6 选「纠正误报 / 重新判层 / 去冗余」而非搬迁**：
  值对象原语与无状态策略规则本就合规或属 service 层，再搬一次收益低于成本，且会动大量调用点。
- **批 3b 的语义差异刻意不修**：本轮是贫血化重构，遵守行为不变；差异是否属移植偏差留【待确认】。

## 7. 优点 / 局限 / 坑点

- 优点：C++ 对齐注释随迁移保留（D4），下次核对可直接回看 service 头部注释；静态判定零状态、
  零上下文依赖，测试无需补桩；行为逐句迁移、production 语义不变。
- 局限：**3b 阵营差异未解决**（见第 8 节）；`details/10` 只登记结论，不含各批回归数字；
  批 4 的「C++ 无对应」是全库只读核对的负面结论，未做第二人复核。
- 坑点：① 「ALL_ENEMY 与所有阵营敌对」的迁移注释初版写「除了自己」与实现矛盾，已按规则 29
  修正为「实现不排除两侧同为 ALL_ENEMY」并由测试锁住；② 掉落删除时 `NPCTest.TestNPC` 的
  `deathProcessed/onDeath()/isDeathProcessed()/resetTestState()` 是既有零调用测试结构，
  与本组无直接依赖，未静默扩大删除面；③ `GameUnit.setAttackSpeed`、`NPC.isSoldier` 在
  5c-1 补门禁「跨对象协作」判定后登记为 KNOWN 缺口，批 7 才承接，勿误记为遗留未迁移。

## 8. Java 迁移提示（含【待确认】）

- 后续若继续贫血化，判定方法优先落无状态静态规则 service；C++ 对齐注释 SHALL 随迁移保留。
- 时间源 SHALL 由调用方（service 的 `currentTime` / 战斗时间）承担，SHALL NOT 放回 pojo getter/setter。
- 死代码删除 SHALL 先实证「生产零调用 + C++ 无对应 + 字段零引用」，SHALL NOT 为其新建 service。

### 8.1 【待确认】批 3b 阵营敌对判定的 C++↔Java 语义差异（规则 5）

**差异事实**：C++ `CFunction::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`）
与 `CSSGameObject::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.cpp:118`）
按「`0` 为和平、相同不敌对、`left % 2 == right % 2` 同奇偶分组不敌对」判定；
Java `CampRelationService` 按「`ALL_PEACE` 不敌对、`ALL_ENEMY` 与所有敌对、其余不同即敌对」判定。
例如 **C++ 的 `CAMP_1` 与 `CAMP_3` 不敌对（同为奇数），Java 判为敌对**。

**状态**：该差异是既有语义差异，**本轮未做对抗验证**，无法判定它是有意的 Java 侧简化还是移植偏差。
本轮为贫血化重构、遵守行为不变，**SHALL NOT 顺手修正**；按 `.codebuddy/rules/移植文档沉淀规则.md`
规则 5 显式留此【待确认】段落，**不得写成确定结论**。
**需另开 change 登记该偏差**并做对抗验证（补齐 camp 取值域、C++ 奇偶分组的实战可达性、
两侧在技能/视野/仇恨判定中的调用面），再决定是否对齐 C++。
同步登记于 `08-Java迁移代码对照表.md` §23.3 与 `03-C++单位与伤害结算.md` 附录。

## 9. 源码定位

C++ 根：`C:/lastWar/Server_2015021/cpp_lastwar/`（以下均为绝对路径，`CommonCPlus/` 仅为语义原型参照，
属常量工具头、非移植对象；`ThirdFunc/` 不在检索范围）。

- 3a：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/` 下
  `SSNPC::GetDefalutImpactGruopID`、`SSMoveObjectImpactType_ALL`、`IfPosImpact`、`IfCanImpact`。
- 3b：`C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`（`CFunction::IfEnemy`）、
  `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.cpp:118`（`CSSGameObject::IfEnemy`）、
  `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSSkillEffect.cpp:90-92`（`IfEnemy` 及取反表达敌方/友方）。
- 4：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/` 全库（无掉落金币/经验区间计算；
  `SSHero::ChangeExp` 为英雄升级经验、`c_n32EndXxxReward` 为连杀奖励）。
- 5b：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:357`（`SetWMBornPos`）、
  `SSAI_Soldier.cpp:20`（`CSSAI_Soldier::SetOccupyPath`）、`SSBattle_AskHandler.cpp:281`（`SetHoldNPCState`）、
  `SSAI_Wild.cpp:88`（`GetWMBornPos`）、`SSBattle_Func.cpp:139` 与 `SSBattle_Scene.cpp:456`（`SetOccupyPath` 调用）。
- 5c-1：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.cpp`（`CSSHero::m_asGoodsRunTimeData[]` 槽位逻辑）。
- 5c-2：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSHero.cpp:1368-1381`（`CSSHero::ChangeFuryState`）。
- 6：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameUnit.cpp:355`（`CSSGameUnit::GetHateLevel`）。
- 7：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/` 下 `IfSolider()`、`CSSAI_Soldier`、`CSSAI_Wild` 分派语义。

Java 根：`C:/lastWar/Server_2015021/java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`。
新增/改动 service：`battle/space/BattleUnitImpactService.java`、`battle/space/CampRelationService.java`、
`battle/goods/HeroGoodsSlotService.java`、`battle/system/NpcAiKindService.java`、
`battle/combat/BattleUnitCombatService.java`、`battle/target/DefaultHatePolicy.java`、
`battle/system/BattleUnitBehaviorService.java`。

## 10. 越界发现（本轮仅报告，未动手改）

1. **`design.md` 与代码状态不一致**：批 7 在 `design.md` / `proposal.md` / `tasks.md`（2.8）里仍记
   「仍开放 / 待归档」，但本轮只读复核确认 `NpcAiKindService.java` 与攻速通知迁移已落地、
   生产调用点齐全。属文档滞后、非代码缺陷（按「只增不改」未回改 change 文档，由主 agent 决定）。
2. **08 对照表既有重复章节**：`## 4. 移动与寻路` 至 `## 12. 配置二进制布局` 出现两次
   （§22.4 越界发现第 2 条已登记），本轮未处理，新增内容统一追加在文末 §23。
3. **08 对照表既有 §技能状态机条目**写「`GameUnit.setAttackSpeed/addAttackSpeed/multiplyAttackSpeed`
   已统一派发到 `SkillManager.onOwnerAttackSpeedChanged`」，与批 7「通知移到
   `BattleUnitCombatService.addAttackSpeed/multiplyAttackSpeed`」是不同层次的描述
   （前者是通知目标、后者是通知调用点归属），非冲突，未改动既有条目。
4. `AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留等
   change 内「仍开放」项，不属本轮 C++ 语义回写范围，未纳入本文。

## 11. 阵营敌对判定语义对齐：验证与修正结论（2026-11-11，change `verify-align-cpp-camp-semantics`）

> 本章为「只增」补充章节，承接 §8.1 的【待确认】销项（原文保留不删），结构按 `details/00-索引与写作约定.md` 固定结构组织。
> 结论来源：change `design.md`（阶段 A 对抗矩阵 / 阶段 B 门禁 / 阶段 C 实施 / 阶段 D 回归、D7）、`proposal.md`、`specs/camp-relation-semantics/spec.md`、`tasks.md`。
> 本轮为**纯 Java 阵营语义对齐修正**，C++ 侧零变更、只读核对；引用 C++ 一律绝对路径。

### 11.1 背景与范围（含 §8.1 销项声明）

批 3b（`pojo-anemia-gap-audit`）按「行为不变」逐句迁移阵营判定，把「C++ 奇偶分组不敌对 vs Java 不同即敌对」标为【待确认】。本 change 承接该开放项：只读全链路考古 + `-1/0/1..6` 全组合对抗矩阵判定差异是否在实际战斗暴露，结论「暴露、需修正」后按 A6 完整复刻 C++ 语义。本章不覆盖 §1~§10 既有内容。

**§8.1【待确认】销项（规则 5，原文保留不删）**：该差异已由 change `verify-align-cpp-camp-semantics` 用 `-1/0/1..6` 全组合对抗矩阵验证，**确认在实际战斗中暴露**；**已于 change `verify-align-cpp-camp-semantics` 修正**，修正后的 Java 落点见 11.3（`CampRelationService.isEnemy/isAlly` 逐句对齐 C++ 奇偶分组 + 野怪 camp `CAMP_3 → ALL_ENEMY`）；残余偏差按规则 5 留 11.8【待确认】，须另开 change。

### 11.2 结论摘要（已对抗验证，确定结论）

1. **差异确实暴露**：全组合共 **13 个差异组合**（见 11.4）；英雄 `CAMP_1/CAMP_2` 与野怪 `CAMP_3` 同时存在、经 39 处生产调用面判定 ⇒ 实际战斗暴露（阶段 B：需修正）。
2. **已修正**：判定语义逐句对齐 C++ 奇偶分组、`isAlly` 改为敌对取反（见 11.3）。
3. **camp 分配同步修正（用户拍板扩大范围，D7）**：普通野怪 `CAMP_3 → ALL_ENEMY`，6 处野怪标记同步（见 11.3）。
4. **回归全绿**：定向 12 类 163/0/0/0、模块全量 1094/0/0/0、全模块 `mvn test`、spotless / checkstyle / `git diff --check` / `openspec validate --strict` 全通过（见 11.6）。
5. **仍有残余偏差**：吸附条件等价、端到端联调环境，按规则 5 留【待确认】、须另开 change（见 11.8），**不写成已对齐**。

### 11.3 关键类与 Java 落点

| 职责 | 修正前 | 修正后 Java 落点 |
|---|---|---|
| 敌对判定 | 不同阵营即敌对 + `ALL_ENEMY` 全敌对 | `CampRelationService.isEnemy(GameObjectCamp,GameObjectCamp)`：取 `getCode()`，0 / 相同 / 同奇偶分组不敌对，其余敌对 |
| 友方判定 | 独立 `ALL_ENEMY` 特判 | `CampRelationService.isAlly(GameObjectCamp,GameObjectCamp)` = `!isEnemy(...)` |
| 单位级委托 | 读 `getCamp()` 后委托 | 不变（`isEnemy/isAlly(GameUnit,GameUnit)`） |
| 普通野怪 camp | `CAMP_3` | `ALL_ENEMY`（`BattleSpawnSystem.java:864`） |
| 野怪标记判断（6 处） | `camp == CAMP_3` | `camp == ALL_ENEMY`（清单见 11.4） |

`GameObjectCamp` 枚举常量与 `fromCode` 行为不变；`toGuideCamp`、英雄 `CAMP_1/CAMP_2` 分配不变。修正只落在 `battle/space/CampRelationService.java` 方法体，不新增生产类、不触碰 `BattleSession`（design D6）。

### 11.4 技术细节（验证链与差异边界）

- **13 个差异组合**：`(-1,-1)`、`(1,3)`、`(1,5)`、`(2,4)`、`(2,6)`、`(3,1)`、`(3,5)`、`(4,2)`、`(4,6)`、`(5,1)`、`(5,3)`、`(6,2)`、`(6,4)`（`isEnemy` 与 `isAlly` 各 13 个、集合相同）。
- **取模等价**：Java `%` 与 C++ 同为向零取模，`ALL_ENEMY(-1) % 2 == -1`，与 `1..6` 模值均不同 ⇒ 与所有普通阵营敌对；两侧同为 `ALL_ENEMY` 因「相同」不敌对。
- **关键边界**：`(1,3)` 英雄 vs 野怪 C++ 不敌对 / 现状敌对 / 对齐后不敌对；`(-1,-1)` C++ 不敌对（原 `CampRelationServiceTest` 锁的 true 已按 C++ 更新为 false、登记为有意行为变更）；`(0,0)` / `(1,1)` 恒不敌对；`null` 入参不敌对 / 不友方。
- **camp 分配证据（D7）**：C++ 普通野怪 `eGOCamp_AllEnemy(-1)`（`SSBattle_Scene.cpp:350`）；C++ 全 SceneServer 中 `eGOCamp_3` **仅出现在枚举定义**（`stdafx.h:234`）、无使用；吸附条件用 `CFunction::IfEnemy(怪物camp, 英雄camp)`（`SSAI_Hero.cpp:338`）而非 camp 常量。Java 6 处 `camp == CAMP_3` 是自造的野怪标记。
- **6 处野怪标记**：`RobotAbsorbAction.java:55`、`RobotAbsorbingCondition.java:48`、`RobotHasCpForAbsorbCondition.java:44`、`RobotMonsterTypeCondition.java:53`、`BattleSpecialActionAppService.java:47`、`BattleUnitEventBridgeService.java:306`；各处 `instanceof NPC` / `isDead()` / `getBelongAltar()` 条件保留，改动最小。
- **调用面**：`CampRelationService.isEnemy/isAlly` 全库 39 处生产调用面（27 文件，AI 选敌 / 视野 / 技能效果命中 / 机器人决策），均为只读判定、无签名变化。

### 11.5 设计原因（D7 范围扩大）

若严格按原 Non-Goals 只改判定规则、不改 camp 分配，则对齐后 `isEnemy(CAMP_1, CAMP_3)=不敌对`、`isEnemy(CAMP_2, CAMP_3)=敌对` ⇒ 两队英雄对野怪行为不对称，与 C++「野怪(-1) 与所有英雄敌对」净语义相反。按 apply 流程「实现揭示设计问题须暂停上报」，用户拍板扩大范围同步修 camp 分配（A6 正确性优先）。备选「按 `objectType == MONSTER` 重写 6 处」「6 处改 `CampRelationService.isEnemy(target, hero)` 完整对齐 `SSAI_Hero.cpp:338`」均因改动面 / 超出本 change 被否决，后者按 tasks 5.2 另开 change。

### 11.6 回归实证

- 测试夹具同步：7 处野怪夹具 `CAMP_3 → ALL_ENEMY`、`AIManagerTest` owner `CAMP_3 → CAMP_2`（保持「两阵营 NPC 互为敌对」意图）；均为行为变更配套、非生产缺陷。
- 定向 12 类 **163/0/0/0**（`BattleLayerContractTest` 15、`CampRelationServiceTest` 5、`TargetSelectionServiceTest`、`AIManagerTest`、`SightSystemTest`、`GoodsAbsorbTest`、`RobotHighFreqNodesSemanticTest` 等）；模块全量 `mvn -pl scene-server test` **1094/0/0/0**（批 7 基线 1092 + 2）；全模块 `mvn test` BUILD SUCCESS。
- 静态校验：`mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` / `openspec validate verify-align-cpp-camp-semantics --strict` 全通过；`openspec validate --changes --specs` 的 1 个 failed 为既有历史 change 的 Purpose placeholder，与本 change 无关、如实登记。

### 11.7 优点 / 局限 / 坑点

- 优点：判定语义与 C++ 逐句一致，消除 13 个组合的不确定；野怪与两队英雄对称敌对；`isAlly` 与敌对严格互补，不再有两套独立特判。
- 局限：吸附条件仍是阵营常量近似（见 11.8）；端到端联调未启动。
- 坑点：① `-1 % 2 = -1`（向零取模）是 `ALL_ENEMY` 与普通阵营恒敌对的根因，勿误写成「奇数阵营」；② 两侧同为 `ALL_ENEMY` 因「相同」不敌对，原「`ALL_ENEMY` 自反为敌对」断言须按 C++ 更新；③ 6 处野怪标记只是等价替换，勿误记为已与 `SSAI_Hero.cpp:338` 的 `IfEnemy` 等价。

### 11.8 【待确认 / 残余偏差】（规则 5，须另开 change，不得写成确定结论）

1. **吸附条件的完整敌对判定等价**：C++ 语义是 `CFunction::IfEnemy(怪物camp, 英雄camp)`（`SSAI_Hero.cpp:338`），Java 侧仍以「阵营常量标记（现为 `ALL_ENEMY`）」近似，未做完整敌对判定等价。按 change `tasks.md` 5.2 另开 change 登记，本轮**未写成「已对齐」**。质疑点：标记替换后是否覆盖 `IfEnemy` 的全部边界（含 `-1` 自反、同奇偶）尚无对抗验证。
2. **端到端联调环境**：真实 `robot-client` 联调因 Nacos `127.0.0.1:8848` 不可达未启动，当前以定向测试运行日志（surefire）作等价实证；如需端到端复现须先启动 Nacos。质疑点：单测 / 定向日志能否完全替代真实链路的选敌 / 视野 / 技能命中行为，未经联调确认。

### 11.9 源码定位（C++ 一律绝对路径，只读）

| 项 | 绝对路径 | 行号 |
|---|---|---|
| `EGameObjectCamp` 枚举（`AllEnemy=-1` / `AllPeace=0` / `1..6`） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/stdafx.h` | 228-238（`eGOCamp_3` :234，仅定义无使用） |
| `CFunction::IfEnemy` | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | 2935-2943 |
| `CSSGameObject::IfEnemy`（null→false，委托 `CFunction::IfEnemy`） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.cpp` | 111-119 |
| 敌方 / 友方取反表达 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSSkillEffect.cpp` | 90 / 92 |
| 普通野怪 `eGOCamp_AllEnemy(-1)` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | 350 |
| 吸附条件 `IfEnemy(怪物camp, 英雄camp)` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp` | 338 |

Java 根：`C:/lastWar/Server_2015021/java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`；本轮生产改动 9 个 Java 文件（`battle/space/CampRelationService.java`、`battle/system/BattleSpawnSystem.java`、`ai/robot/RobotAbsorbAction.java`、`ai/robot/RobotAbsorbingCondition.java`、`ai/robot/RobotHasCpForAbsorbCondition.java`、`ai/robot/RobotMonsterTypeCondition.java`、`battle/action/BattleSpecialActionAppService.java`、`battle/system/BattleUnitEventBridgeService.java` 等）+ 测试夹具；行号见 change `design.md` 阶段 C。

### 11.10 吸附条件敌对判定等价销项（2026-11-11，change `align-absorb-condition-if-enemy`，口径 A：保留野怪标记 + 追加 isEnemy）

> 本章为「只增」补充章节，承接 §11.8 第 1 条【待确认 / 残余偏差】的销项（§11.8 原文保留不删、§11.9 源码定位不重编号，故新小节编号顺延为 §11.10、追加在文末）。
> 结论来源：change `align-absorb-condition-if-enemy` 的 `proposal.md` / `design.md`（D1~D6）/ `tasks.md` / `specs/absorb-monster-target-check/spec.md`；C++ 原件经本轮只读全库核对（绝对路径）、Java 生产调用点经只读 grep 复核。
> 本轮为纯 Java 吸附条件两层判定对齐，C++ 侧零变更、只读核对；引用 C++ 一律绝对路径。

#### 11.10.1 背景与范围（含 §11.8 第 1 条销项声明）

§11.8 第 1 条把「吸附条件的完整敌对判定等价」登记为【待确认】：C++ 服务端 `AskAbsorbMonster` 的敌对校验是 `CFunction::IfEnemy(怪物camp, 英雄camp)`（`SSAI_Hero.cpp:338`），而 §11.4 的 6 处野怪标记只以 `camp == ALL_ENEMY` 近似、未做完整敌对判定。本 change 承接该开放项：第二轮 C++ 全库考古 + 7 例对抗测试后，按用户二次拍板的「口径 A：保留野怪标记 + 追加 isEnemy」修正。本章不覆盖 §1~§10 与 §11.1~§11.9 既有内容。

**§11.8 第 1 条【待确认】销项（规则 5，原文保留不删）**：该偏差已由 change `align-absorb-condition-if-enemy` 对抗验证并修正（见 11.10.4 / 11.10.5）；**§11.8 第 2 条（端到端联调环境：Nacos `127.0.0.1:8848` 不可达、真实 `robot-client` 未启动）仍为【待确认】、不销项**，本轮只销「吸附条件敌对判定等价」这一条（见 11.10.8）。

#### 11.10.2 结论摘要（已对抗验证，确定结论）

1. **C++ 是两层独立判定**：`IfWildNPC()`（野怪约束）+ `IfEnemy`（附加敌对校验），不是单一阵营判断。
2. **口径 A（严禁写成替换）**：Java **保留** `camp == GameObjectCamp.ALL_ENEMY` 野怪标记层（近似 `IfWildNPC()`，change `verify-align-cpp-camp-semantics` D7 裁决、本轮不改判定维度），在其后**追加** `CampRelationService.isEnemy(target, hero)` 完整复刻 `IfEnemy` 层；**野怪标记未被删除、未被 isEnemy 替换**。
3. **现有战斗配置下系统可观察行为不变**：`IfEnemy(ALL_ENEMY(-1), 英雄 1..6)` 因 `-1 % 2 == -1` 恒 true，追加层对真野怪恒真。
4. **可观察契约**：与英雄敌对却非野怪标记的 NPC（CAMP_2 / CAMP_4 / CAMP_6 敌方士兵）**仍被野怪标记层拒绝**，这是区分口径 A 与「仅以敌对判定替换野怪标记」的关键，由 3 个 Condition 的真实 `tick()` 端点锁住。
5. 规则 5 只销「吸附条件敌对判定等价」；联调环境仍【待确认】（见 11.10.8）。

#### 11.10.3 C++ 主链与两层语义

- **入口与判定链**：`CSSAI_Hero::AskAbsorbMonster`（`SSAI_Hero.cpp:318-393`）依次为 `IfPassitiveState()` → 锁定目标 `IfWildNPC()` + `!IsDead`（:327）→ `bIfCanControl`（:333）→ `CFunction::IfEnemy(怪物camp, 英雄camp)`（:338）→ 英雄等级（:343）→ 吸附格子索引（:348）→ 重复野怪类型（:353-359）→ CP（:361）。野怪类型与敌对关系是**两个独立判定**。
- **第一层是野怪约束、不是阵营**：`IfWildNPC()`（`SSNPC.h:56-60`）返回 `m_cpsNPCCfg->eNPCCate == eNPCCate_WideAnimal`，是 NPC 配置分类、**不是阵营判断**。Java 侧的等价维度本是 `npcCate == 1` 映射的 `GameObjectType.MONSTER`，但 D7 已裁决以 `camp == ALL_ENEMY` 标记等价近似，本 change 不扩大到重写判定维度。
- **第二层是附加敌对校验**：`CFunction::IfEnemy`（`FBAll_Const.h:2935-2943`）=「0 / 相同 / 同奇偶分组不敌对，其余敌对」；Java `CampRelationService.isEnemy` 已由 change `verify-align-cpp-camp-semantics` 逐句对齐。野怪出生阵营 `eGOCamp_AllEnemy(-1)`（`SSBattle_Scene.cpp:350`），因 `-1 % 2 == -1` 与 1..6 的模值均不同，`IfEnemy(ALL_ENEMY, 英雄)` 恒 true ⇒ C++ 该敌对校验对真野怪是**恒真冗余层**（但不等于可以省略，见 11.10.6）。
- **IfEnemy 只出现在服务端**：4 个 C++ 行为树条件只用 `IfWildNPC()` / `IfAbsorbing()`、没有 `IfEnemy`——`SSBTreeAct_Absorb.cpp:14`（`IfWildNPC()`）、`SSBTreeCon_MonsterType.cpp:20`（`IfWildNPC()` + `GetBelongAltar()`）、`SSBTreeCon_HasCpForAbsorb.cpp:17-20`（只取 `CSSNPC` + `GetCP`）、`SSBTreeCon_Absorbing.cpp:9`（`IfAbsorbing()`）；`IfEnemy` 只在 `AskAbsorbMonster`（`SSAI_Hero.cpp:338`）。本 change 取「5 处口径统一」而非只补服务端入口（design D2），故 Java 侧 5 处都追加。

#### 11.10.4 Java 落点（口径 A：保留野怪标记 + 追加 isEnemy）

5 处在既有 `instanceof NPC` / `isDead()` / `camp == ALL_ENEMY` / `getBelongAltar()` 之后**追加** `CampRelationService.isEnemy(target, hero)`，两层注释分别引用 `SSAI_Hero.cpp:327`（IfWildNPC）与 `:338`（IfEnemy），与 C++ 行号一一对应；`hero` 来源为 `unit instanceof Hero hero`、`RobotMonsterTypeCondition` 以 `unit` 作英雄、`BattleSpecialActionAppService` 的 `resolveHero(...)`。

| Java 落点（生产） | 两层判定 | 说明 |
|---|---|---|
| `ai/robot/RobotAbsorbAction.java:55-62` | `camp == ALL_ENEMY` → `!isEnemy` 拒绝 | 吸附 Action |
| `ai/robot/RobotAbsorbingCondition.java:48-53` | `camp == ALL_ENEMY` → `isEnemy ? SUCCESS : FAILURE` | Absorbing(80033) |
| `ai/robot/RobotHasCpForAbsorbCondition.java:44-51` | `instanceof NPC` + `!isDead` + `camp == ALL_ENEMY` → `!isEnemy` | HasCpForAbsorb(80044) |
| `ai/robot/RobotMonsterTypeCondition.java:53-60` | `camp == ALL_ENEMY` + `getBelongAltar() <= 0` → `!isEnemy` | MonsterType(80042) |
| `battle/action/BattleSpecialActionAppService.java:47-54` | `instanceof NPC` + `!isDead` + `camp == ALL_ENEMY` → `!isEnemy` | 特殊动作服务 |

**排除（保持不动）**：`battle/system/BattleUnitEventBridgeService.java:306` 的 `shouldCountLastHit` 是「camp 非 ALL_ENEMY / 非 ALL_PEACE」的反向排除，对应 `SSNPC.cpp:359` 的 LastHit 统计，**非吸附条件、无英雄单位**，不追加 `isEnemy`（design Non-Goals / tasks 2.1）。

#### 11.10.5 对抗测试与行为不变结论

- **对抗测试 7 例**：`scene-server/src/test/.../battle/space/AbsorbTargetEnemyCheckTest.java`——4 例纯语义锁住 `CFunction::IfEnemy` 边界（ALL_ENEMY 野怪 × CAMP_1..6 恒敌对、同奇偶不敌对、ALL_PEACE / 同阵营 / 两侧 ALL_ENEMY 自反不敌对、普通阵营奇偶分组）+ 3 例走 `Absorbing` / `HasCpForAbsorb` / `MonsterType` 的真实 `tick()` 端点，验证「野怪两层齐备放行 / CAMP_2、CAMP_4、CAMP_6 敌对但非野怪标记仍被拒」两层并列。
- **行为不变**：现有配置下（野怪 ALL_ENEMY(-1)、英雄 CAMP_1/CAMP_2）追加层恒 true，判定结果与对齐前**完全一致**；但相对「仅以敌对判定替换野怪标记」的口径，「敌对却非野怪标记的敌方士兵仍被拒」是可观察契约，已由 delta spec `absorb-monster-target-check`（requirement「SHALL 并列校验野怪标记与敌对关系」+ 5 个 scenario）与对抗测试固化。

#### 11.10.6 设计原因 / 优点 / 局限 / 坑点

- **为什么保留野怪标记**：若按「替换口径」把 `camp == ALL_ENEMY` 换成 `isEnemy(target, hero)`，会删掉「野怪」约束、放行与英雄敌对却非野怪的 NPC（CAMP_2/4/6 敌方士兵 / 祭坛兵），与 C++ `IfWildNPC() && IfEnemy` 净语义相反（design D2）。故口径 A 是完整复刻 C++ 语义（A6）的正确形态。
- **优点**：两层与 C++ 判定链逐层对应、注释引用 C++ 行号；`isEnemy` 经 `CampRelationService` 静态判定、不引入新上层依赖；现有行为零变化、未来防回退有 spec 契约与测试双锁。
- **局限**：判定维度仍是 `camp == ALL_ENEMY` 的近似（D7 裁决），未重写为 `objectType == MONSTER`；`bIfCanControl` / 等级 / 格子 / CP 等其它判定链 Java 无对应入口，不在本 change 范围。
- **坑点**：① **严禁**写成「已用 isEnemy 替换野怪标记 / 野怪标记被删除」；② 恒真冗余层不等于死代码，它是 C++ `IfEnemy` 层的完整复刻与未来防呆；③ `BattleUnitEventBridgeService.shouldCountLastHit` 是反向排除、不是第 6 处吸附条件，勿误加 `isEnemy`；④ 4 个行为树条件 C++ 侧本就无 `IfEnemy`，Java 5 处统一追加是口径统一决策，不是逐点照抄 C++ 调用点分布。

#### 11.10.7 源码定位（C++ 一律绝对路径，只读）

| 项 | 绝对路径 | 行号 |
|---|---|---|
| `CSSAI_Hero::AskAbsorbMonster` 判定链 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSAI_Hero.cpp` | 318-393（:327 IfWildNPC+IsDead、:333 bIfCanControl、:338 IfEnemy、:343 等级、:348 格子、:353-359 重复类型、:361 CP） |
| `IfWildNPC()` = `eNPCCate_WideAnimal` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.h` | 56-60 |
| `CFunction::IfEnemy`（0 / 相同 / 同奇偶不敌对） | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | 2935-2943（常量工具头，仅语义原型参照、非移植对象，检索时排除 CommonCPlus/ 噪声） |
| 野怪出生 `eGOCamp_AllEnemy(-1)` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp` | 350 |
| 4 个行为树条件（只用 IfWildNPC / IfAbsorbing） | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBTreeAct_Absorb.cpp` / `SSBTreeCon_MonsterType.cpp` / `SSBTreeCon_HasCpForAbsorb.cpp` / `SSBTreeCon_Absorbing.cpp` | 14 / 20 / 17-20 / 9 |
| 排除点对应 LastHit 统计 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSNPC.cpp` | 359 |

Java 根：`C:/lastWar/Server_2015021/java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`；本轮生产改动 5 个 Java 文件（见 11.10.4）+ 对抗测试 `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/space/AbsorbTargetEnemyCheckTest.java`。

#### 11.10.8 【待确认 / 残余偏差】（规则 5，不得写成确定结论、不得销项）

1. **端到端联调环境**：真实 `robot-client` 联调因 Nacos `127.0.0.1:8848` 不可达未启动，本轮以 `AbsorbTargetEnemyCheckTest` 等定向测试运行日志作等价实证；如需端到端复现须先启动 Nacos。质疑点：单测 / 定向日志能否完全替代真实链路的吸附目标选择行为，未经联调确认。该条即 §11.8 第 2 条，本轮**不销项**（只销第 1 条「吸附条件敌对判定等价」）。
