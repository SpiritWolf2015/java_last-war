# Design

## Context

动机见 `proposal.md` § Why，行为契约见 `specs/camp-relation-semantics/spec.md`。当前状态与约束：

- C++ 与 Java 的阵营**枚举值完全一致**（`ALL_ENEMY=-1` / `ALL_PEACE=0` / `1..6`），差异只在**判定算法**：C++ `CFunction::IfEnemy`（`C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h:2935`）为「0 / 相同 / 同奇偶不敌对」，Java `CampRelationService.isEnemy/isAlly` 为「ALL_PEACE 不敌对、ALL_ENEMY 全敌对、其余不同即敌对」。
- C++ 侧 `IfEnemy` 有 20+ 处调用（AI / 视野 / 技能 / 机器人条件）与 `CSSGameObject::IfEnemy`（`SSGameObject.cpp:111`）；Java 侧 `CampRelationService.isEnemy` 有 38 处生产调用面。
- `GetHeroCampByGrp`（`SSBattle.cpp:1554`）直接把 grpID 转为 `EGameObjectCamp`；Java 英雄用 `CAMP_1/CAMP_2`（`BattleService:1025`）、野怪/祭坛用 `CAMP_3` 与 `ALL_ENEMY`（`BattleSpawnSystem:864/925`）。**差异是否在实际战斗中暴露尚未验证**。
- 外部源 `cpp_lastwar` / `unity_lastwar` 只读（A9），引用一律用绝对路径；协议 / 线格式按既有契约（A8）不变。

## Goals / Non-Goals

**Goals:**

- 用只读考古 + 全组合对抗用例，判定 C++ ↔ Java 阵营判定差异是否在实际战斗中暴露，并给出确定结论或偏差登记。
- 在结论为「需修正」时，把敌对 / 友方判定对齐 C++ 奇偶分组规则，覆盖 `-1/0/1..6` 全组合、`ALL_ENEMY` 自反、`ALL_PEACE` 边界与 null 兜底。
- 补齐对抗测试并回归受影响调用面；按规则 5 销除 `SceneServerAnalysis` 三处【待确认】。

**Non-Goals:**

- 不修改 `cpp_lastwar` / `unity_lastwar`（只读核对）。
- 不改协议、线格式、序列化格式；不改线程模型、单例、Nacos 发现、消息路由。
- 不改 `GameObjectCamp` 枚举常量与 `fromCode` 行为；不改英雄 / 引导战 / 配置表的 camp 分配；**普通野怪的 camp 分配按 D7 修正**（范围经用户拍板扩大）。
- 不新增生产类，不新增跨战斗全局结构，不触碰 `BattleSession`。
- 不在本 change 内处理「差异不暴露」之外的其它移植偏差。

## Decisions

### D1 · 验证方法：只读全链路考古 + 全组合对抗矩阵

先核对 C++ 侧 `EGameObjectCamp` 定义、全部 `IfEnemy` 调用点、camp 实际赋值链路（`GetHeroCampByGrp` / `AddHero` / `AddNPC` / `eGOCamp_AllEnemy` 野怪），再核对 Java 侧 camp 赋值来源，最后构造 `-1/0/1..6` 两两组合（含 null）的对照矩阵，逐项比对 C++ `IfEnemy` 与 Java `CampRelationService` 的结果，判定哪些组合在真实战斗中出现。

- 备选「只跑现有测试推断」：否决，现有测试未覆盖同奇偶组合，无法证明差异是否暴露。
- 备选「联调抓包对比」：作为验证的补充手段（机器人链路），不作为唯一依据，避免依赖运行时环境。

### D2 · 对齐口径：完整复刻 C++ `IfEnemy` 奇偶分组

修正后的判定 SHALL 逐句对齐 C++：`0 / 相同 / 同奇偶 → 不敌对`，其余 `true`；`-1` 按 C++ 负数取模（`-1 % 2 = -1`）参与奇偶判定；两侧同为 `ALL_ENEMY(-1)` 因「相同」而不敌对。

- 备选「保留 Java 现状、只登记差异」：用户已明确选择修正（A6 正确性优先），不采用。
- 备选「改 camp 分配规避同奇偶组合」：会改动更多战斗行为且偏离 C++ 枚举语义，否决。
- `isAlly` 以敌对结果取反（对齐 `SSSkillEffect.cpp:92` 的表达）为准，不保留 Java 现状的独立 `ALL_ENEMY` 特判。

### D3 · 验证结论是修正的前置门禁

验证阶段产出结论后按分支推进：

- 结论为「差异在实际战斗暴露 / 与 C++ 语义不一致需修正」→ 实施 D2 的行为变更、补齐测试与回归。
- 结论为「差异不暴露且无害」→ 按最小改动原则只登记确定结论、销除【待确认】，**不实施行为变更**；此时本 change 的 delta spec 中描述对齐后行为的 requirement 与修正任务 SHALL 一并撤销或另开 change 处理，避免留下与代码不符的 spec（不为凑验证而发明需求）。

该分支是决策而非待定问题：用户已选定「验证 + 修正」，分支仅防止无依据的行为改动。

### D4 · 测试与回归策略

- `CampRelationServiceTest` 补 `-1/0/1..6` 全组合对抗用例（含 null、`ALL_ENEMY` 自反、`CAMP_1` vs `CAMP_3`），以及单位级委托用例。
- 现有锁住「`ALL_ENEMY` 自反为 true」的断言按 C++ 语义更新，并在 design / 提交说明中登记为有意行为变更。
- 回归：D6 `mvn -pl scene-server -am clean test-compile`、定向（门禁 + 选敌 / 视野 / 技能 / 机器人相关）、模块全量、全模块 `mvn test`、spotless / checkstyle / `git diff --check` / `openspec validate`；必要时用 robot-client 链路联调。

### D5 · 文档回写与【待确认】销项

按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 1/2/5：验证结论与修正落点回写 `SceneServerAnalysis`（`details/10` §8.1、`08-Java迁移代码对照表.md` §23.2、`03-C++单位与伤害结算.md` 附录），三处【待确认】按对抗验证结果转为确定结论或偏差登记；**未对抗验证的行为不得写成确定结论**，若仍有残余偏差 SHALL 另开 change 登记。

### D6 · 不新增类，落点不变

修正只改 `scene-server/.../battle/space/CampRelationService.java` 的 `isEnemy` / `isAlly` 方法体（4 个重载），不新增生产类。该类已位于 `battle/space`、`implements InBattleService`，符合 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.1 的 service 层落点；恰好实现一个层次契约，依赖单向为 service → pojo（`GameObjectCamp` / `GameUnit` 只读访问器），不反向依赖、不跨层穿透，`BattleSession` 不受影响。

## Risks / Trade-offs

- [行为变更面广：38 处调用面涉及选敌、视野、技能命中、机器人 AI] → 全量回归 + 定向测试 + 必要时 robot-client 联调，并在验证结论中显式登记影响范围。
- [C++ 负数取模 `-1 % 2 = -1` 与 Java 语义需确认] → 对抗矩阵覆盖 `-1` 与全部 `1..6` 组合，逐项实证，不靠推断。
- [现有 `CampRelationServiceTest` 的 `ALL_ENEMY` 自反断言会失败] → 按 C++ 语义更新断言并登记为有意行为变更，不放宽测试。
- [验证结论可能为「差异不暴露」] → D3 前置门禁，按最小改动只登记结论，撤销 delta spec 的行为变更部分，避免过度工程。
- [【待确认】转结论受规则 5 约束] → 未对抗验证的内容保持【待确认】或另开 change，不写成确定结论。
- [只读外部源] → 全程只 Read / Grep `cpp_lastwar`，绝对路径引用，不写入（A9）。

## Migration Plan

1. **阶段 A 验证**（只读，不改 Java）：C++ camp 全链路考古 + Java camp 赋值核对 + 全组合对抗矩阵，产出结论。
2. **阶段 B 结论门禁**：按 D3 判定是否实施行为变更。
3. **阶段 C 修正**：按 D2 改 `CampRelationService` 判定逻辑，更新 `CampRelationServiceTest` 断言与对抗用例。
4. **阶段 D 回归**：按 D4 三级回归与静态校验。
5. **阶段 E 文档回写**：按 D5 销除三处【待确认】。
6. **阶段 F 归档**：`openspec validate` 通过后同步主 spec、补新主 spec Purpose、归档 change。
7. **回滚**：行为变更以独立本地 commit 隔离、不 push，可用 `git revert` 回滚；只读验证阶段无代码改动。

## Architecture Principles Compliance

对照 `openspec/architecture-principles.md` 检查清单 1-16 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP：类/方法只做一件事 | Touched / Satisfied：`CampRelationService` 仍只承担阵营关系判定，修正限于判定逻辑本身，不新增职责。 |
| 2 | OCP：扩展而非修改 | Touched / 说明：本次是**修正既有错误语义**（对齐 C++），属对方法体的有意修改；不新增扩展点、不引入可插拔策略，未新增 OCP 违规。 |
| 3 | LSP：子类可替换父类 | N/A：无继承 / 子类变化。 |
| 4 | DIP：依赖接口而非实现 | N/A：无新增依赖；现有方法只读 `GameObjectCamp` 值对象与 `GameUnit.getCamp()`。 |
| 5 | ISP：接口精简 | N/A：不新增 / 修改接口。 |
| 6 | LoD：无跨层访问 | Satisfied：`CampRelationService`（service 层）仅经 `GameUnit.getCamp()` 读值，不跨层穿透、不访问其它业务对象内部。 |
| 7 | CARP：继承合理 / 组合替代 | N/A：无继承或组合结构变化。 |
| 8 | A1：`BattleSession` 只做门禁与单行委托 | N/A：不触碰 `BattleSession`。 |
| 9 | A2：无 `static INSTANCE` / `getInstance()` | N/A：`CampRelationService` 是无状态静态规则 service（非进程级单例），不新增单例。 |
| 10 | A3：异步走 `VirtualExecutors` | N/A：不引入异步 / 虚拟线程。 |
| 11 | A4：Nacos 无本地兜底 | N/A：不涉及服务发现 / 配置缺失处理。 |
| 12 | A5：路由唯一归属 | N/A：不涉及消息路由。 |
| 13 | A6：完整复刻 C++ 语义、不照抄死代码 | **核心触及 / Satisfied**：本 change 的目标即把判定语义完整对齐 `CFunction::IfEnemy`；C++ 调用点已全库核对（20+ 处 + `CSSGameObject::IfEnemy`），不照抄无调用点代码。 |
| 14 | A7：battle 内 ID / GUID 对齐 | N/A：不涉及 ID、GUID、objIdx。 |
| 15 | A8：线格式 / 序列化按既有契约 | N/A（明确不触及）：不改协议、线格式、序列化；判定为纯内存逻辑。 |
| 16 | A9：外部源码只读 | **触及 / Satisfied**：全程只 Read / Grep `cpp_lastwar`，引用绝对路径，不写入 C++ / Unity。 |

**新类落点规则**（`BattleSession拆分开发规则.md` §4.1）：本 change **不新增生产类**；`CampRelationService` 已在 `battle/space` 且 `implements InBattleService`，属 service 层，恰好实现一个层次契约，依赖单向 controller → service → dao → pojo，符合落点与四层契约要求。`BattleSession` 无改动。

### D7 · 范围扩大：同步修正 camp 分配偏差（2026-11-11 用户拍板）

apply 阶段只读考古新增证据：

- C++ 全 `SceneServer` 中 `eGOCamp_3` **仅出现在枚举定义**（`stdafx.h:234`），无 `eGOCamp_3` / `GetCampID()==3` 使用；普通野怪用 `eGOCamp_AllEnemy(-1)`（`SSBattle_Scene.cpp:350`），吸附条件用 `CFunction::IfEnemy(怪物camp, 英雄camp)`（`SSAI_Hero.cpp:338`）而非 camp 常量。
- Java 6 处「对齐 C++：NPC 怪物属于 CAMP_3 阵营」注释是**自造的野怪标记**，C++ 无对应语义。
- 若只改判定规则（原 Non-Goals），对齐后 `isEnemy(CAMP_1, CAMP_3)=不敌对` 与 `isEnemy(CAMP_2, CAMP_3)=敌对` 不对称，与 C++「野怪与所有英雄敌对」相反。

**决策**：普通野怪 camp 由 `CAMP_3` 改为 `ALL_ENEMY`（`BattleSpawnSystem.java:864`），6 处野怪标记判断同步由 `CAMP_3` 改为 `ALL_ENEMY`；保留各处 `instanceof NPC` / `isDead()` / `getBelongAltar()` 等既有条件，改动保持最小。
- 备选「按 `objectType == MONSTER` 重写 6 处」：语义更直接但改动面更大且需逐一核对，否决。
- 备选「把 6 处改为 `CampRelationService.isEnemy(target, hero)` 完整对齐 `SSAI_Hero.cpp:338`」：吸附条件属独立移植偏差，超出本 change，按 5.2 另开 change 登记。
- `toGuideCamp` / `fromCode` / 英雄 CAMP_1/CAMP_2 分配保持不变（引导战配置 campId 仍可产生 CAMP_3，属于不同来源，不影响普通野怪）。

**残余偏差登记**：吸附条件的 C++ 语义是 `IfEnemy` 敌对判定而非阵营常量标记，本 change 只做等价标记替换；该差异按 tasks 5.2 另开 change，不静默放过。

**无原则偏离**：行为变更是有意的 C++ 语义对齐（A6），非回归；A4 / A5 / A9 为绝对红线，均不放宽。

## 验证记录（阶段 A：只读考古与对抗矩阵，2026-11-11）

### 1.1 C++ 定义与调用点证据清单（全库，不切片）

| 项 | 绝对路径 | 行号 | 语义 |
|---|---|---|---|
| `EGameObjectCamp` 枚举 | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/stdafx.h` | 228-238 | `AllEnemy=-1` / `AllPeace=0` / `1..6` |
| `CFunction::IfEnemy` | `C:/lastWar/Server_2015021/cpp_lastwar/CommonCPlus/Include/FBAll_Const.h` | 2935-2943 | `0/相同/同奇偶不敌对`，否则 `true` |
| `CSSGameObject::IfEnemy` | `C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSGameObject.cpp` | 111-119 | null → false；否则委托 `CFunction::IfEnemy(GetCampID(), ...)` |
| `IfEnemy` 全库调用 | `cpp_lastwar/SceneServer/` + `cpp_lastwar/Robot/` | 共 34 处 | `CFunction::IfEnemy` 直接调用 12 处（`SSAI_Hero.cpp:338/579/796`、`SSArea.cpp:96`、`SSBattle_AskHandler.cpp:272`、`SSBattle_Scene.cpp:229/253/281`、`SSGameObject.cpp:118`、`SSSkill.cpp:145`、`SSSkillEffect.cpp:90/92` 等），其余为 `CSSGameObject::IfEnemy` 实例调用（AI/机器人条件） |
| 友方表达 | `SSSkillEffect.cpp` | 90 / 92 | `IfEnemy(...)` 与 `FALSE == IfEnemy(...)`（取反） |

### 1.2 两边 camp 赋值链路对照（逐项有源码行号）

| 实体 | C++ camp 来源 | Java camp 来源 |
|---|---|---|
| 英雄 | `(EGameObjectCamp)m_asBattleUserInfo[i].un16GrpID`（`SSBattle.cpp:345`），传入 `AddHero`（`:378/:383`）；`GetHeroCampByGrp` 直接强转（`SSBattle.cpp:1554-1557`） | `teamId==2 → CAMP_2`、否则 `CAMP_1`（`BattleService.java:1022-1026`，注释「对齐 C++」） |
| 野怪 | `eGOCamp_AllEnemy(-1)`（`SSBattle_Scene.cpp:350`） | **`CAMP_3`**（`BattleSpawnSystem.java:851-870` `spawnWildMonsterNpc` → `createNpc` 第 4 参 `CAMP_3`，注释「对齐 C++ 的 eGOCamp_3」；随后 `setObjectType(MONSTER)`） |
| 引导战野怪 | 配置 `campId`（`SSBattle_Scene.cpp:447`） | `toGuideCamp`：`campId==-1 → ALL_ENEMY`，否则 `fromCode`（`BattleSpawnSystem.java:923-928`） |
| 静态 NPC / 祭坛兵 | 配置 `rsObjCfg.n32CampID`（`SSBattle_Scene.cpp:34-35`）、配置 `campId`（`:447`） | 配置读入（`GameObjectCamp.fromCode`，默认 `ALL_PEACE`） |
| OB / 和平 | `eGOCamp_AllPeace(0)` | `ALL_PEACE`（`NotifyOBUserHandler.java:88`） |

**Java 战斗中确定同时存在的 camp 取值**：`CAMP_1(1)` / `CAMP_2(2)`（英雄）、`CAMP_3(3)`（野怪/召唤 NPC）、`ALL_ENEMY(-1)`（引导野怪）、`ALL_PEACE(0)`（OB）。

### 1.3 全组合对抗矩阵（`-1/0/1..6` 8×8，含 null / `ALL_ENEMY` 自反）

判定函数（C++ / Java 取模均为向零：`-1 % 2 = -1`，矩阵用 `n - int(n/2)*2` 精确模拟，不依赖 Python 的 `%`）：

- C++ `IfEnemy`：`0/相同/同奇偶 → false`，否则 `true`
- Java 现状 `isEnemy`：`null → false`；`ALL_PEACE(0) → false`；`ALL_ENEMY(-1) → true`；其余 `l != r`
- 对齐后 `isEnemy`：与 C++ 逐项一致（已复算 64/64 组合，`all(...) == True`）

**现状 vs C++ 差异组合共 13 个**（`isEnemy` 与 `isAlly` 各 13 个，集合相同）：

`(-1,-1)`、`(1,3)`、`(1,5)`、`(2,4)`、`(2,6)`、`(3,1)`、`(3,5)`、`(4,2)`、`(4,6)`、`(5,1)`、`(5,3)`、`(6,2)`、`(6,4)`

关键边界复算：

| 组合 | C++ | Java 现状 | 对齐后 |
|---|---|---|---|
| `(1,3)` 英雄 vs 野怪 | 不敌对 | 敌对 | 不敌对 |
| `(2,3)` 英雄 vs 野怪 | 敌对 | 敌对 | 敌对 |
| `(1,2)` 两队英雄 | 敌对 | 敌对 | 敌对 |
| `(-1,-1)` | 不敌对 | 敌对 | 不敌对 |
| `(-1,1)` | 敌对 | 敌对 | 敌对 |
| `(0,0)` / `(1,1)` | 不敌对 | 不敌对 | 不敌对 |

**结论（差异暴露判定）**：差异在实际战斗中**确实暴露**——Java 英雄 `CAMP_1` 与野怪 `CAMP_3` 同时存在且经 `CampRelationService.isEnemy` 判定（38 处生产调用面含选敌 / 视野 / 技能命中 / 机器人条件），C++ 对 `(1,3)` 判不敌对、Java 现状判敌对。按 A6 与用户「实施修正」指令，第 2 组应走「需修正」分支。

### 【实现揭示的设计冲突】需用户决策（阶段 B 暂停点）

实测同时发现：**camp 分配本身也存在 C++ ↔ Java 差异**——C++ 普通野怪用 `eGOCamp_AllEnemy(-1)`（`SSBattle_Scene.cpp:350`），Java 普通野怪用 `CAMP_3`（`BattleSpawnSystem.java:864`，且 `RobotAbsorbAction:55` / `RobotAbsorbingCondition:48` / `RobotHasCpForAbsorbCondition:44` / `RobotMonsterTypeCondition:53` / `BattleSpecialActionAppService:47` / `BattleUnitEventBridgeService:306` 以 `camp == CAMP_3` 判定可吸附野怪）。

若严格按本 change 的 `Non-Goals`（不改 camp 分配）只把判定规则改为 C++ 奇偶分组，则对齐后：

- `isEnemy(CAMP_1, CAMP_3)` = **不敌对**、`isEnemy(CAMP_2, CAMP_3)` = **敌对** → 两队英雄对野怪行为不对称；
- 与 C++「野怪（-1）与所有英雄敌对」的净语义相反，可能使野怪选敌 / 视野 / 技能命中不可用。

该冲突超出原 spec/tasks 范围，按 apply 流程暂停上报；**用户已拍板「扩大范围，同时修 camp 分配」**，落地见 D7、proposal § 范围扩大依据、spec 新增 requirement 与 tasks 3.4/3.5。阶段 B 结论为「需修正」，继续阶段 C。

## 阶段 B 结论门禁记录（2026-11-11）

- 对抗验证结论：差异在实际战斗中**暴露**（`(CAMP_1, CAMP_3)` 等 13 个组合；Java 英雄 CAMP_1 / 野怪 CAMP_3 同时存在且经 38 处调用面判定）。
- 用户明确指令「应用该变更实施修正」，并对「camp 分配与判定语义耦合」拍板「扩大范围，同时修 camp 分配」。
- 分支判定：**需修正**（保留第 3~4 组，并按 D7 扩大到 camp 分配与 6 处野怪标记）；不撤销 delta spec 的行为变更 requirement；`openspec validate --strict` 在 artifacts 更新后复验。
- 2.1 已勾选，继续阶段 C。

## 阶段 C 实施记录（2026-11-11）

### 3.1 / 3.2 / 3.6 判定语义与测试

- `CampRelationService.isEnemy(GameObjectCamp, GameObjectCamp)` 改为逐句对齐 C++ `IfEnemy`：取 `getCode()` 后
  「`0` / 相同 / 同奇偶分组 → 不敌对，其余敌对」；Java `%` 与 C++ 同为向零取模，`ALL_ENEMY(-1) % 2 == -1`，
  与 `1..6` 模值均不同，故与所有普通阵营敌对；两侧同为 `ALL_ENEMY` 因「相同」不敌对。
- `isAlly(GameObjectCamp, GameObjectCamp)` 改为 `!isEnemy(...)`（对齐 `SSSkillEffect.cpp:92` 取反表达），
  null 入参保持不友方；单位级 `isEnemy/isAlly(GameUnit, GameUnit)` 委托不变。
- 类级与两个方法的 Javadoc 同步更新（规则 29），登记为有意行为变更。
- `CampRelationServiceTest` 重写为 5 个 @Test：`-1/0/1..6` 全组合逐项对齐 C++ `IfEnemy`、
  `isAlly` 与敌对取反一致、关键边界（同奇偶 / `ALL_ENEMY` 自反 / `ALL_PEACE` / null）、
  野怪（ALL_ENEMY）与 `CAMP_1`/`CAMP_2` 英雄对称敌对、单位级委托；
  原「`ALL_ENEMY` 自反为 true」断言按 C++ 语义更新为 false 并在注释登记为有意行为变更。
- 定向：`CampRelationServiceTest` **5 / 0 / 0 / 0**、`BattleLayerContractTest` **15 / 0 / 0 / 0**；
  D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**。

### 3.4 / 3.5 camp 分配修正（范围扩大，D7）

- `BattleSpawnSystem.java:864` 普通野怪 camp `CAMP_3` → `ALL_ENEMY`，注释改为对齐
  `SSBattle_Scene.cpp:350` 的 `eGOCamp_AllEnemy = -1`。
- 6 处野怪标记判断由 `GameObjectCamp.CAMP_3` → `GameObjectCamp.ALL_ENEMY`，注释同步为
  「对齐 C++：野怪为 eGOCamp_AllEnemy(-1)」；各处 `instanceof NPC` / `isDead()` / `getBelongAltar()` 条件保留：
  `RobotAbsorbAction.java:55`、`RobotAbsorbingCondition.java:48`、`RobotHasCpForAbsorbCondition.java:44`、
  `RobotMonsterTypeCondition.java:53`、`BattleSpecialActionAppService.java:47`、
  `BattleUnitEventBridgeService.java:306`。
- 复核：全库 `grep -rn "GameObjectCamp.CAMP_3" scene-server/src/main/java` **零命中**；
  `toGuideCamp` / `fromCode` / 英雄 `CAMP_1/CAMP_2` 分配保持不变。
- 9 个改动 Java 文件均保持纯 CRLF / UTF-8 无 BOM。

### 3.3 全库调用面复核（39 处 / 27 文件，以实测为准）

`grep -rnE "CampRelationService\.(isEnemy|isAlly)\(" scene-server/src/main/java` 命中 **39 处**（change 文档此前记「约 38 处」，以本次全库实测 39 为准），分布：

- AI 选敌 / 机器人条件（18 文件）：`AIController`、`RobotAcquireTargetAction`、`RobotAutoAttackingCondition`、
  `RobotEnemyHeroAttackFriendHeroCondition`、`RobotEnemyHeroHPLowerCondition`、
  `RobotEnemyTargetHpLowerThanHitCondition`、`RobotFriendHeroHurtedCondition`、`RobotHasEnemyHeroCondition`、
  `RobotHasLockedTargetCondition`、`RobotHasSelfAltarCondition`、`RobotHasTargetCondition`、
  `RobotHeroNumLowerCondition`、`RobotNoEnemyCondition`、`RobotNoEnemyHeroCondition`、
  `RobotPrepareSkillCondition`、`RobotUseSkillAction`
- 战斗 / 视野 / 技能（9 文件）：`BattleCombatAppService`、`HeroAutoAttackSupport`、`BattleSpawnSystem`、
  `BattleUnitTickSystem`、`SightSystem`、`TargetSelectionService`、`EffectConfig`、`SkillConfig`、
  `GameUnitSightAdapter`、`SkillEffect`
- 调用面均为只读判定，无签名变化；受影响环节为选敌、视野可见性、技能 / 效果命中、机器人决策与通知下发，
  已由第 4 组定向与全量回归覆盖。

## 阶段 D 回归记录（2026-11-11，apply 阶段）

### 测试夹具同步（行为变更的配套）

首次定向暴露 6 个失败、模块全量 7 个失败，实证定位全部为**测试夹具仍用 `CAMP_3` 构造野怪**（生产已按 D7 改为 `ALL_ENEMY`），非生产逻辑缺陷：

- `RobotBuyItemAbsorbPrepareSkillTest.java:192`、`RobotHighFreqNodesSemanticTest.java:436/472/771/774`、
  `GoodsAbsorbTest.java:575`、`BattleUnitEventBridgeServiceTest.java:220` 共 7 处野怪夹具 `CAMP_3 → ALL_ENEMY`。
- `AIManagerTest.java:23` owner 由 `CAMP_3` 改为 `CAMP_2`：原用例以 `CAMP_3 owner` / `CAMP_1 enemy` 期望敌对，
  对齐 C++ 后同奇偶不敌对；改为 `CAMP_2`（偶数）后不同奇偶敌对，保持「两个阵营 NPC 互为敌对」的测试意图。
- 其余 13 处测试侧 `CAMP_3` 为枚举 `fromCode` / 视野按阵营 / `CampRelationServiceTest` 同奇偶边界用例，
  与野怪夹具无关，保持不变（全库复核不切片）。

### 4.1 三级回归（重跑全绿）

- D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**。
- 定向 12 类 **163 / 0 / 0 / 0**：`BattleLayerContractTest`(15)、`CampRelationServiceTest`(5)、
  `TargetSelectionServiceTest`、`AIControllerNpcStrategyTest`、`AIManagerTest`、`SightNewWatcherSnapshotTest`、
  `RobotHighFreqNodesSemanticTest`、`GoodsAbsorbTest`、`RobotBuyItemAbsorbPrepareSkillTest`、
  `BattleUnitEventBridgeServiceTest`、`BattleMapNpcManagerTest`、`SightSystemTest`。
- 模块全量 `mvn -pl scene-server test` **1094 / 0 / 0 / 0**（批 7 基线 1092 + `CampRelationServiceTest` 3→5 两个用例）。
- 全模块 `mvn test` **BUILD SUCCESS**。

### 4.2 静态校验

`mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` 全通过；
`openspec validate verify-align-cpp-camp-semantics --strict` valid；
`openspec validate --changes --specs` **107 passed / 1 failed**（既有历史 change
`fix-hero-auto-attack-and-relive` 的 Purpose placeholder，与本 change 无关，如实登记、不因此放宽）。
9 个改动 + 5 个测试夹具 Java 文件均保持纯 CRLF，4 个 change artifacts 保持纯 LF，无临时脚本残留。

### 4.3 联调实证（按需判定 + 环境限制如实登记）

- 探测 `127.0.0.1:8848`：**Nacos 不可达（TimeoutError）**。项目约束 A4 规定服务发现只认 Nacos、无本地兜底，
  因此 `all-in-one` + `robot-client` 真实链路联调在当前环境无法启动。
- 按 tasks 4.3「按需」判定：不启动真实联调，改用**定向测试运行日志（surefire reports）作为等价实证**——
  `AIManagerTest`（选敌 / 追击）、`SightNewWatcherSnapshotTest` / `SightSystemTest`（视野）、
  `GoodsAbsorbTest` / `RobotHighFreqNodesSemanticTest` / `RobotBuyItemAbsorbPrepareSkillTest`（吸附 / 机器人决策）、
  `TargetSelectionServiceTest`（选敌）共 163 个用例全绿，覆盖 39 处生产调用面的关键路径；
  与对抗矩阵结论一致：野怪 `ALL_ENEMY` 与 `CAMP_1` / `CAMP_2` 英雄均敌对、同奇偶组合不敌对。
- 该判定为「环境受限下的等价实证」，非静默缩小范围；如需端到端 robot-client 联调，须先启动 Nacos 后补做，
  记录在本段供后续 change 或运维复现。

## 阶段 E 文档回写与收尾记录（2026-11-11）

### 5.1 SceneServerAnalysis 回写（规则 1/2/5）

派 `doc-syncer`（不改 Java / 不 commit / 不归档）回写，主 agent 复核：

- `details/10-POJO贫血化治理-C++语义对齐结论与Java落点.md` 追加 §11「阵营敌对判定语义对齐：验证与修正结论」
  （销项声明、13 个差异组合、关键类落点、回归、优缺点、§11.8 残余偏差、§11.9 C++ 绝对路径表）；§8.1 原文未动。
- `08-Java迁移代码对照表.md` 新增 §23.4：销项 §23.2 + 对齐项状态表（判定语义 / `isAlly` / camp 分配 / 6 处野怪标记）+
  残余偏差；§23.1 / §23.2 原文未动。
- `03-C++单位与伤害结算.md` 附录末尾追加销项小节；`details/00-索引与写作约定.md` 在 10 章节追加 1 条登记。
- 三处【待确认】原文完整保留（只增），按对抗验证结论转为确定结论：差异已确认暴露、已于本 change 修正、
  修正后 Java 落点明确；**残余偏差**（吸附条件 `IfEnemy` 等价、Nacos 联调未启）显式留【待确认/残余偏差】
  段落（共 7 处提及），注明按 5.2 另开 change，未写成「已对齐」。
- 主 agent 复核：4 个文档只增 0 删；行尾按各文件保持（03 / 00 纯 CRLF、08 / 10 纯 LF）；UTF-8 无 BOM；
  修正 3 个文档末尾多余空行（`git diff --check` 由报错转 OK）；`01/02/04/05/06/07` 判定已覆盖或无本轮落点，未动。

### 5.2 残余偏差另开 change（规则 5）

新建 `openspec/changes/align-absorb-condition-if-enemy/`（spec-driven，`skip_specs: true`）：
`proposal.md` 写明 C++ `SSAI_Hero.cpp:338` 用 `IfEnemy(怪物camp, 英雄camp)` 判定吸附、Java 以阵营常量标记近似的偏差；
`design.md`（D1 只登记不修正 + 16 项合规表）、`tasks.md`（偏差复核与后续修正任务）。
`openspec validate align-absorb-condition-if-enemy --strict` valid（零 delta 被 `skip_specs` 接受）；
`openspec validate --changes` 13 passed / 1 failed（既有历史 change，无新增 failed）。该 change 保持活动、不归档。

### 6.1 / 6.2 收尾

- 17/17 tracked tasks 全部勾选；proposal / spec / design / tasks 的验证结论同步（含范围扩大 D7、阶段 B/C/D/E 记录）。
- `openspec validate verify-align-cpp-camp-semantics --strict` valid；`--changes --specs` 107 passed / 1 failed
  （既有历史 change `fix-hero-auto-attack-and-relive` 的 Purpose placeholder，与本 change 无关）。
- Java 改动 14 个文件纯 CRLF、change artifacts 纯 LF、文档按各自行尾保持、无临时脚本残留。
- 单独本地 commit（不 push），hash 见 `git log -1`；归档留 Workflow follow-up（需用户触发）。
