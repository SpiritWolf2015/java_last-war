## Why

`split-battle-unit-context` → `refine-battle-context-contracts` → `battle-pojo-anemia` →
`finish-battle-context-narrowing` 系列把 `BattleUnitContext` 从 87 个自有方法的胖接口收窄为
「12 个能力域窄接口的空聚合契约」，如今只作为全能力视图被少数永久保留点引用，自身零方法声明、零状态。
`finish-battle-context-narrowing/design.md:385-388` 与
`complete-battle-layer-coverage/design.md:560` 两处把「是否改名 `BattleContextView`」明确登记为
「更后续候选，不在本 change 实施」：该类型并不持有上下文状态，叫 Context 会误导为可写运行态容器，
改名 View 才与「只读能力视图 / 全能力提供方」的实际职责一致。

`complete-battle-layer-coverage` 已于 `44af9bcf` 归档、四层契约覆盖面闭环，声明补齐这条线走到头，
命名层候选具备兑现条件。本 change 兑现该登记，把聚合契约及其全部引用收敛为 `BattleContextView`。

## What Changes

- 接口 `BattleUnitContext` 改名 `BattleContextView`（文件名、类型名、类级 Javadoc）
- 15 个生产 main 文件与 1 个契约测试的 import / 类型引用 / 方法参数 / 局部变量 / implements 列表 /
  Javadoc 与注释文本同步收敛；契约测试类 `BattleUnitContextContractTest` 同步改名
  `BattleContextViewContractTest`
- 2 个活主 spec（`battle-object-graph-composition`、`battle-context-residual-closure`）中引用旧名的
  Purpose 与 requirement 正文同步替换
- 不改任何方法签名、继承关系、字段、线程模型、协议、数值与 C++ 结论；不改归档 change 文档（历史快照）
- 全库 `scene-server/src` 旧名归零；新增 1 条命名一致性约束承载 delta spec

## Capabilities

### New Capabilities

- `battle-context-naming-consistency`：战斗内类型改名的文档同步约束——活主 spec 的类型引用 SHALL 同步新名、SHALL NOT 残留旧名，代码侧旧名归零；叙述「旧名 → 新名」的 change 文档与已归档文档按历史快照保留

### Modified Capabilities

（无。2 个主 spec 仅做类型名同步，requirement / scenario 的行为语义零变更，不建 `## MODIFIED Requirements` delta。按 `fix-battle-spec-purpose-sections` D1 先例，MODIFIED 需重述完整 requirement 块，对零语义变更既不适用，也会引入归档覆盖主 spec 丢细节的风险；2 个主 spec 由 tasks 直接改文件。）

## Impact

- **触及文件**：`scene-server/src/main/java/.../battle/world/BattleUnitContext.java`（重命名）、
  `battle/manager/BattleSession.java`、`gameobject/unit/{GameUnit,Hero,NPC}.java`、
  `gameobject/factory/BattleUnitFactory.java`、`skill/SkillEffect.java`、`sight/api/SightContext.java`、
  `battle/move/BattleUnitMovementService.java`、`battle/combat/BattleUnitCombatService.java`、
  `ai/robot/RobotBtUtil.java`、`battle/system/SightSystem.java`、
  `battle/world/{UnitRegistry,BattleMovementAccess,BattleCombatAccess}.java`（注释文本）；
  `scene-server/src/test/.../battle/world/BattleUnitContextContractTest.java`（重命名）；
  `openspec/specs/battle-object-graph-composition/spec.md` 与
  `openspec/specs/battle-context-residual-closure/spec.md`
- **架构原则**：纯命名收敛。A1（`BattleSession` 只同步 implements 列表与 Javadoc，不新增职责）满足；
  A2 / A3 / A4 / A5 / A7 / A8 不涉及；A6 无 C++ 语义变更、不引入死代码；A9 未读改外部源码。
  SOLID 侧仅 DIP / ISP 的「依赖窄接口」形态保持不变，无类型设计改动。
- **纯 Java 命名重构，无 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  **不适用** `SceneServerAnalysis` 回写，归档 tasks 中注明。
- **行尾**：Java 文件纯 CRLF、2 个主 spec 纯 LF，Edit 精确替换各自保持，不整文件转换。
- **验证**：`BattleContextViewContractTest` + `BattleLayerContractTest` 定向、模块全量、
  全模块 `mvn test`；`mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
  `openspec validate --changes --specs`（均先 export JDK 21）
- **依赖**：无代码依赖；单独本地 commit、不 push。
