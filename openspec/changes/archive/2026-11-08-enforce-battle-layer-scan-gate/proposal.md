## Why

`battle-layer-contract` 主 spec 与 `.codebuddy/rules/BattleSession拆分开发规则.md` §4.1 要求
「战斗内新增或重构触及的类 SHALL 实现且只实现一个层次契约接口」，但门禁
`BattleLayerContractTest` 靠四张**手写静态清单**（`CONTROLLER_CLASSES` 25 / `SERVICE_CLASSES` 164 /
`DAO_CLASSES` 6 / `POJO_CLASSES` 44，合计 239 项）承载：新增类若忘了登记，任何断言都不会发现。

全库实测已证实这不是纯防御风险，而是**当前已有漏网**：
- `BattleUnitMovementService`（`battle/move/BattleUnitMovementService.java:31`）显式
  `implements InBattleService, BattleMovementAccess`，却不在四清单中 → 完全绕过
  `everyTouchedClassDeclaresExactlyOneLayer` / `serviceDoesNotDependOnController` 等断言。
  它由 `battle-pojo-anemia` 5a/5b 迁出移动状态机时引入。
- 另 2 个 `RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 经 `extends ConditionNode`
  间接获得契约，同样未登记；二者是 package-private，按 `finish-battle-context-narrowing`
  design D16 / `complete-battle-layer-coverage` design:504 既有定稿「package-private 类不得放入
  跨包测试清单」处理。

根因是 `complete-battle-layer-coverage` 归档用反射 `isAssignableFrom` 口径判「已覆盖」，
与静态清单的「显式登记」口径不一致。本 change 用一条全库反射扫描断言把两者对齐，
堵住「新增类漏登记」。

## What Changes

- 在 `BattleLayerContractTest` 新增 1 条断言：全库扫描 `sceneserver` 包下所有类，
  **实现（含继承）任一 `InBattle*` 契约的 public 类 SHALL 全部登记在四清单中**
- 把漏网的 `BattleUnitMovementService` 补进 `SERVICE_CLASSES`
- 扫描口径按既有定稿排除：接口 / 注解（`isInterface()`，含 `BattleMessageHandler
  extends InBattleController`）、内部类（`$`）、非 public 类（package-private，design D16 依据）
- **保留现有 673 行结构与全部既有断言**（静态清单继续作为回归基线），生产代码零改动，
  不删清单、不改方法签名 / 语义 / 层次声明
- 新增 1 条 `battle-layer-scan-gate` capability 承载 delta spec

## Capabilities

### New Capabilities

- `battle-layer-scan-gate`：四层声明门禁的全库扫描约束——实现任一层次契约的 public 类 SHALL 被四层清单登记，扫描 SHALL 覆盖新增类与继承覆盖类，SHALL NOT 因清单未维护而静默漏检

### Modified Capabilities

（无。`battle-layer-contract` 三条 requirement 的行为语义零变更，本 change 只把既有要求的落地门禁从静态清单补强为「静态清单 + 全库扫描一致性」；按 `fix-battle-spec-purpose-sections` D1 先例，零语义变更不建 `## MODIFIED Requirements` delta，现有主 spec 不动。）

## Impact

- **触及文件**：`scene-server/src/test/java/.../battle/layer/BattleLayerContractTest.java`（唯一代码改动）；
  新增 `openspec/changes/enforce-battle-layer-scan-gate/` 四个 artifacts；归档后生成
  `openspec/specs/battle-layer-scan-gate/spec.md`
- **架构原则**：纯测试门禁增强，无生产代码改动。A1-A9 均不涉及（A6 无 C++ 语义变更、
  不引入死代码；A9 未读改外部源码）；SOLID 侧不改动任何类型设计。
- **扫描手段**：纯 JDK 目录遍历 `ClassLoader.getResources(...)` + `Class.forName(name, false, loader)`，
  **不新增任何依赖**；不引入进程级全局结构（仅测试内局部列表）。
- **纯 Java 测试重构，无 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  **不适用** `SceneServerAnalysis` 回写，归档 tasks 中注明。
- **行尾**：测试文件纯 CRLF，Edit 精确插入保持；新建 change 文档纯 LF。
- **验证**：`BattleLayerContractTest` 定向、模块全量、全模块 `mvn test`；
  `mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
  `openspec validate --changes --specs`（均先 export JDK 21）
- **依赖**：无；单独本地 commit、不 push。
