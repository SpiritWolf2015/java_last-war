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
- 不改 `GameObjectCamp` 枚举常量与 `fromCode` 行为；不改 camp 分配逻辑（`BattleService` / `BattleSpawnSystem` / 配置表）。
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

**无原则偏离**：行为变更是有意的 C++ 语义对齐（A6），非回归；A4 / A5 / A9 为绝对红线，均不放宽。
