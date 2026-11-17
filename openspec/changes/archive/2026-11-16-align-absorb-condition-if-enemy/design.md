# Design

## Context

动机与偏差证据见 `proposal.md` § Why 与 `verify-align-cpp-camp-semantics/design.md` § D7 / 阶段 A 验证记录。
本 change 承接残余偏差登记，经用户拍板把口径由「只登记、修正另开 change」更新为「验证 + 修正一次做完」；
apply 阶段经第二轮 C++ 全库考古，用户再次拍板修正口径为「保留野怪标记 + 追加敌对校验」（口径 A）。

实测结论（1.1 / 1.2，全库不切片）：

- C++ `AskAbsorbMonster`（`SSAI_Hero.cpp:318-393`）：`IfPassitiveState` → 锁定目标 `IfWildNPC()` +
  `!IsDead`（:327）→ `bIfCanControl`（:333）→ **`CFunction::IfEnemy(m_pcAbsorbNPC->GetCampID(),
  m_pcHeroGU->GetCampID())`（:338）→ 等级 → 格子索引 → 重复野怪类型 → CP。野怪类型与敌对关系是
  两个独立判定。
- `IfWildNPC()` 定义于 `SSNPC.h:56-60`，为 `m_cpsNPCCfg->eNPCCate == eNPCCate_WideAnimal`（NPC 配置分类），
  **不是阵营**；`SSGameUnit.h:79-82` 基类默认 false。Java 侧等价维度是 `npcCate == 1` 映射的
  `GameObjectType.MONSTER`（`UnitConfigManager.java:560`），但 change `verify-align-cpp-camp-semantics`
  D7 已裁决以 `camp == ALL_ENEMY` 标记等价近似（本 change 不扩大到重写判定维度）。
- C++ 4 个行为树条件只用 `IfWildNPC()` / `IfAbsorbing()`：`SSBTreeAct_Absorb.cpp:14`、
  `SSBTreeCon_MonsterType.cpp:20`、`SSBTreeCon_HasCpForAbsorb.cpp:17-20`、
  `SSBTreeCon_Absorbing.cpp:9`；`IfEnemy` 仅出现在服务端 `AskAbsorbMonster`（`SSAI_Hero.cpp:338`）。
- `CFunction::IfEnemy`（`FBAll_Const.h:2935-2943`）：`0 / 相同 / 同奇偶不敌对，其余敌对`；Java
  `CampRelationService.isEnemy` 已逐句对齐（change `verify-align-cpp-camp-semantics`）。
  `IfEnemy(ALL_ENEMY(-1), 英雄 1..6)` 恒 true（`-1 % 2 = -1` 与 `0/1` 均不同），故 C++ 敌对校验
  对真野怪为**恒真冗余层**。
- Java 侧 6 处 `GameObjectCamp.ALL_ENEMY` 标记：5 处吸附 / 野怪条件 +
  `BattleUnitEventBridgeService.shouldCountLastHit`（:306，反向排除，对应 `SSNPC.cpp:359` 的 LastHit
  统计，非吸附条件、无英雄单位）。
- 5 处吸附判断**全部能取得英雄单位**：`tick(GameUnit unit, ...)` 中 `unit instanceof Hero hero`
  （`RobotAbsorbAction` / `RobotAbsorbingCondition` / `RobotHasCpForAbsorbCondition`）、
  `RobotMonsterTypeCondition` 以 `unit` 作英雄、`BattleSpecialActionAppService` 以
  `Hero hero = resolveHero(...)`。
- 等价性：现有 camp 分配下（野怪 `ALL_ENEMY(-1)`、英雄 `CAMP_1/CAMP_2`），追加的 `isEnemy` 恒 true，
  判定结果与对齐前**完全一致**；该结论由 `CampRelationServiceTest` 全组合矩阵与现有吸附夹具回归保证。
- 门禁 `pojoDoesNotDependOnUpperLayers` / `assertNoUpperLayerTypes` 检查构造参数类型，与本次改动无关。
- C++ 绝对路径根：`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/`
  （`SSAI_Hero.cpp`、`SSNPC.h/.cpp`、`SSGameUnit.h`、`SSBTree*.cpp`、`SSBattle_Scene.cpp`）与
  `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h`；全部只读（A9）。

## Goals / Non-Goals

**Goals:** 5 处吸附 / 野怪条件在既有野怪标记之后追加 `CampRelationService.isEnemy(target, hero)`；
补对抗测试与三级回归；同步 delta spec；销除 SceneServerAnalysis 三处【待确认/残余偏差】。

**Non-Goals:** 不把野怪标记替换成敌对判定（会放行敌方士兵）；不改
`BattleUnitEventBridgeService.shouldCountLastHit`（非吸附条件、无英雄单位）；不按
`objectType == MONSTER` 重写判定维度（D7 已裁决）；不改 `bIfCanControl` / 等级 / 格子 / CP 等
其它判定链（Java 无对应入口）；不处理其它移植偏差。

## Decisions

### D1 · 口径更新为「验证 + 修正一次做完」（用户拍板）

原 artifacts「只登记、不修正」与 tasks 2.1 的待办 checkbox 存在口径冲突。经 AskUserQuestion，用户选择
「更新 artifacts，一次做完」：取消 `skip_specs: true`、补 delta spec、实施修正与对抗测试。
备选「按原意只登记归档、修正另开 change」未采用。

### D2 · 修正口径 A：保留野怪标记 + 追加 IfEnemy（用户二次拍板）

apply 阶段第二轮考古发现，若按 artifacts 字面把 `camp == ALL_ENEMY` **替换**成
`isEnemy(target, hero)`，会删掉「野怪」约束、放行与英雄敌对却非野怪的 NPC（CAMP_2/4/6 敌方士兵），
与 C++ `IfWildNPC() && IfEnemy` 相反。经 AskUserQuestion，用户选择口径 A：

- 5 处在既有 `instanceof NPC && !isDead && camp == ALL_ENEMY`（及 `getBelongAltar()`）之后**追加**
  `CampRelationService.isEnemy(target, hero)`，完整复刻 C++ 两层；
- 每层注释分别引用 `SSAI_Hero.cpp:327`（IfWildNPC）与 `:338`（IfEnemy），与 C++ 行号一一对应；
- 备选「只补服务端入口 `absorbMonster`」（最忠实 C++ 调用点分布）未采用：用户取 5 处口径统一；
- 备选「精确复刻 IfWildNPC 分类（objectType == MONSTER）」未采用：`verify-align-cpp-camp-semantics`
  D7 已以改动面大否决同类方案，且本 change 不重写判定维度；
- 备选「按 artifacts 字面直接替换」否决：会引入「可吸附敌方士兵」回归（见上）。

### D3 · 现有配置行为不变，但把两层约束固化为 spec 契约

追加的 `isEnemy` 对野怪恒 true，故相对 HEAD（单层野怪标记）**系统可观察行为不变**。
但「非野怪的敌对 NPC 仍被拒绝」是区分口径 A 与替换口径的可观察场景，delta spec
`absorb-monster-target-check` 的 requirement / scenario 将其固化，防止未来回退。
因此保留上一轮已建立的 delta spec 框架（不恢复 `skip_specs: true`、不删除 specs/），
把 requirement 由「SHALL NOT 以阵营常量标记近似」改写为「SHALL 并列校验两层」；
这与口径 A 选项描述里的「keep skip_specs」判断不同，按更严谨的契约固化处理，如实登记。

### D4 · 文档回写（规则 1/2/5）

按 `.codebuddy/rules/移植文档沉淀规则.md` 把三处【待确认/残余偏差】按本次对抗验证结论销项，
补对齐后 Java 落点（野怪标记 + `CampRelationService.isEnemy` 两层）与 C++ 绝对路径证据。
doc-syncer 不改 Java、不 commit、不归档。

### D5 · spec 同步

`absorb-monster-target-check` capability（ADDED requirement + 5 个 scenario）描述两层并列契约，
归档时同步主 spec；`battle-pojo-anemia` / `camp-relation-semantics` 既有 requirement 不改。

### D6 · 验证记录（阶段 1 只读考古）

1.1 / 1.2 全库 grep 不切片（用 `grep -E`），逐项附 C++ / Java 绝对路径与行号，结论见 § Context。
C++ 侧 `IfEnemy` 调用点、`IfWildNPC` 定义与 4 个行为树条件、Java 侧 6 处 `ALL_ENEMY` 标记与
5 处英雄变量作用域均逐项核实；`BattleUnitEventBridgeService.shouldCountLastHit` 明确排除。
### D7 · 阶段 2 实施记录

- 5 处吸附 / 野怪条件均在既有 `instanceof NPC && !isDead && camp == ALL_ENEMY`（及 `getBelongAltar()`）之后**追加** `CampRelationService.isEnemy(target, hero)`；两层注释分别引用 `SSAI_Hero.cpp:327`（IfWildNPC）与 `:338`（IfEnemy）。`BattleUnitEventBridgeService.shouldCountLastHit` 保持不动。
- 全库 `grep -rnE "GameObjectCamp.ALL_ENEMY|CampRelationService.isEnemy"` 实证：5 处两层齐备、1 处（:306 反向排除）无 isEnemy；其余 `ALL_ENEMY` 命中（BattleSpawnSystem 出生分配、CampRelationService 注释、SightSystem、枚举定义）均非吸附条件。
- 对抗测试三处：`AbsorbTargetEnemyCheckTest`（7 例，`isEnemy` 奇偶 / ALL_PEACE / 自反边界 + 3 个 Condition（`RobotAbsorbingCondition` / `RobotHasCpForAbsorbCondition` / `RobotMonsterTypeCondition`）真实 `tick()` 端点「野怪放行 / 敌对非野怪（CAMP_2/4/6）被拒」）、`RobotHighFreqNodesSemanticTest.absorbingShouldKeepWildMarkAndRejectHostileNonWildNpc`（复用其 `TestSession` 夹具，同一分水岭）、`CampRelationServiceTest.allEnemyWildMonsterShouldBeEnemyToEveryHeroCamp`（ALL_ENEMY × CAMP_1..6 恒敌对 + 自反 / ALL_PEACE 边界）。服务端入口 `BattleSpecialActionAppService` 由既有 `GoodsAbsorbTest.absorbMonsterShouldConsumeLockedMonster`（野怪放行）回归 + 全库两层齐备实证覆盖。
- 后两处新增 @Test 的写入时间早于本轮 doc-syncer 启动（mtime 实证，非 doc-syncer 越界），内容与本 change 口径一致且经模块全量 / 全模块 / spotless 校验通过，保留并如实登记改动面。

### D8 · 阶段 3 回归与静态校验

- D6 `mvn -pl scene-server -am clean test-compile`：首次因 `clean` 后 `common/target/classes` 内部类 `.class` 未重生成（`NoSuchFileException`）失败；改为先 `mvn -pl common clean install -DskipTests`、再 `mvn -pl scene-server -am test-compile` 后通过（`D6_EXIT=0`）。属构建产物时序，非代码缺陷，如实登记。
- 定向 6 类：86 / 0 / 0 / 0（含 `AbsorbTargetEnemyCheckTest` 7 例）；首次定向测试在 JUnit 发现阶段因编译产物中间状态报 `NoClassDefFoundError: BattleContextView`，产物齐全后重跑即全绿。
- 模块全量 `mvn -pl scene-server test`：1102 / 0 / 0 / 0，`BUILD SUCCESS`。
- 全模块 `mvn test`：`BUILD SUCCESS`（各模块汇总均 0 failures / 0 errors）。
- `mvn spotless:check` 通过（`SPOTLESS_EXIT=0`）；`mvn checkstyle:check` `CHECKSTYLE_EXIT=0`（warning 级别不阻断）。改动文件仍有 `JavadocStyle` warning——中文句号 `。` 与 Checkstyle 要求英文句点的全项目固有冲突，存量文件同样命中，本 change 不改中文句号以遵守 `Java注释与日志语言规则.md`；新增测试文件的 `JavadocVariable`（2 个常量）已补 Javadoc 消除，补后定向 7 / 0 / 0 / 0 与 spotless 复验通过。
- `openspec validate align-absorb-condition-if-enemy --strict`：valid；`openspec validate --changes --specs`：109 passed / 1 failed，唯一 failed 为历史 change `fix-hero-auto-attack-and-relive` 的 overview Purpose placeholder（既有，不改他人 change）。
- 端到端 `robot-client` 联调仍受 Nacos `127.0.0.1:8848` 不可达限制，按规则 5 保留【待确认】，以定向 surefire 运行日志作等价实证。

### D9 · 阶段 4 文档回写

按规则派 `doc-syncer` 回写 `details/10`（追加销项小节）、`details/00` 索引、`08` 对照表、`03` 主文档附录；只增不改、保留原【待确认】原文，仅销项「吸附条件敌对判定」一条，联调环境【待确认】保留。行尾按各文件实测（03 / details-00 = CRLF，08 / details-10 = LF）分别构造；主 agent 复核后提交。

## Risks / Trade-offs

- [口径回退成「仅敌对判定」] → delta spec 的「非野怪敌对 NPC 被拒」scenario + 对抗测试锁住。
- [5 处调用点遗漏或英雄变量取错] → 全库 grep 不切片、逐文件确认 `hero` / `unit` 作用域；D6 + 定向回归。
- [追加校验被误认为死代码] → 注释与 D2 说明其为 C++ `IfEnemy` 层的完整复刻与未来防呆。
- [doc-syncer 越界] → 规则 2 约束只写文档。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | Satisfied：只改条件判断，不新增职责。 |
| 2 | OCP | N/A：不新增扩展点。 |
| 3 | LSP | N/A：无继承变化。 |
| 4 | DIP | Satisfied：依赖 `CampRelationService` 静态判定，不引入新上层依赖。 |
| 5 | ISP | N/A：无接口变化。 |
| 6 | LoD | Satisfied：敌对判定经 service，不自行实现奇偶规则。 |
| 7 | CARP | N/A。 |
| 8 | A1 `BattleSession` | N/A：不触碰。 |
| 9 | A2 单例 | N/A：不新增 `getInstance()`。 |
| 10 | A3 异步 | N/A。 |
| 11 | A4 Nacos | N/A。 |
| 12 | A5 路由 | N/A。 |
| 13 | A6 完整复刻 C++ 语义 | **核心触及 / Satisfied**：把 `IfWildNPC()` + `IfEnemy` 两层完整复刻，且不引入「放行敌方士兵」偏差。 |
| 14 | A7 GUID | N/A。 |
| 15 | A8 线格式 | N/A：不触及。 |
| 16 | A9 外部源码只读 | 触及 / Satisfied：只 Read / Grep `cpp_lastwar`，绝对路径引用。 |

**无原则偏离**；A4 / A5 / A9 绝对红线均不放宽。不新增类，不触碰 `BattleSession`。
