## Context

`BattleUnitContext` 的现状（`complete-battle-layer-coverage` 归档后，`44af9bcf`）：

- 定义：`battle/world/BattleUnitContext.java`，`extends` 12 个能力域窄接口，自身零方法声明，
  由 `BattleSession` 唯一实现；是「全能力视图」而非持有状态的上下文对象。
- 命名候选来源：`finish-battle-context-narrowing/design.md:385-388` 在全部收窄完成后提出
  「10 个永久保留文件是否仍有必要保留 `BattleUnitContext` 名字，还是可改名为 `BattleContextView`
  之类？属命名层，登记为更后续候选」；`complete-battle-layer-coverage/design.md:560` 再次登记
  「改名 `BattleContextView` 仍登记为更后续候选，不在此处理」。
- 全库实测（`files_with_matches` 全量、未切片）：`scene-server/src` 下含旧名 **16 个文件**
  （15 main + 1 test）；`openspec/specs/` 活主 spec **2 个**；归档 change 文档 10+ 个（历史快照）。

### 逐文件清单（本轮全部收敛，旧名归零）

| 文件（`scene-server/src/...` 相对路径） | 引用形态 | 处理 |
|---|---|---|
| `main/.../battle/world/BattleUnitContext.java` | 接口本体（文件名 / 类型名 / 类级 Javadoc） | `git mv` → `BattleContextView.java`，全部替换 |
| `main/.../battle/manager/BattleSession.java` | import / implements 列表 / 3 处字段 Javadoc | 替换 |
| `main/.../gameobject/unit/GameUnit.java` | import / 字段 / getSession 返回 / 局部变量 / 构造参数 / 1 处 Javadoc | 替换 |
| `main/.../gameobject/unit/Hero.java` | import / 构造参数 | 替换 |
| `main/.../gameobject/unit/NPC.java` | import / 构造参数 | 替换 |
| `main/.../gameobject/factory/BattleUnitFactory.java` | import / 字段 / 构造参数 / `{@link}` | 替换 |
| `main/.../skill/SkillEffect.java` | import / 字段 / 方法参数 / 返回 / 局部变量 | 替换 |
| `main/.../sight/api/SightContext.java` | import / 字段 / 构造参数 / getSession 返回 / 1 处注释 | 替换 |
| `main/.../battle/move/BattleUnitMovementService.java` | import / 大量局部变量与私有方法参数 / 1 处注释 | 替换 |
| `main/.../battle/combat/BattleUnitCombatService.java` | import / 4 处局部变量 | 替换 |
| `main/.../ai/robot/RobotBtUtil.java` | import / `sessionOf` 返回类型 | 替换 |
| `main/.../battle/system/SightSystem.java` | import / 构造参数 | 替换 |
| `main/.../battle/world/UnitRegistry.java` | 1 处 Javadoc 文本 | 替换 |
| `main/.../battle/world/BattleMovementAccess.java` | 1 处 Javadoc 文本 | 替换 |
| `main/.../battle/world/BattleCombatAccess.java` | 1 处 Javadoc 文本 | 替换 |
| `test/.../battle/world/BattleUnitContextContractTest.java` | 类名 / `@DisplayName` / 3 处 `.class` / 2 处方法引用 | `git mv` → `BattleContextViewContractTest.java`，全部替换 |
| `openspec/specs/battle-object-graph-composition/spec.md` | 4 处（2 条 requirement 正文 + 2 条 scenario） | 替换 |
| `openspec/specs/battle-context-residual-closure/spec.md` | 1 处（Purpose） | 替换 |

## Goals / Non-Goals

**Goals**：兑现两处 design 登记的改名候选；`scene-server/src` 与 2 个活主 spec 旧名归零；
测试类、Javadoc、注释文本同步；零行为变更、全量回归通过。

**Non-Goals**：不改方法签名、继承关系、字段、线程模型、协议、数值、C++ 结论；
不回改已归档 change 文档；不顺手修正既有注释的措辞——`BattleUnitMovementService:819` 把
`isDynamicBlockedAt` 归到契约名下、接口与测试类 Javadoc 中「战斗单位上下文 / 战斗上下文」等中文描述
仍沿用历史命名，均属自然语言措辞而非类型名，机械替换后一并登记为后续候选，不在本轮扩大范围；
不新建类、不改四层契约接口、不改 `BattleLayerContractTest` 清单。

## Decisions

### D1 · 目标名 `BattleContextView`，纯命名层

两处 design 已把该名字作为候选登记，本轮直接兑现。选择依据是语义：该类型不持有运行态状态，
只把 12 个窄接口聚合成一份「全能力视图」供 `getSession()` / `sessionOf` 等永久保留点对外提供；
`View` 比 `Context` 更贴近「只读能力集合」，能消解「Context 里能写状态」的误读。
不改 extends 列表、不改任何方法。

### D2 · 零语义变更不建 MODIFIED delta，主 spec 由 tasks 直接改

照 `fix-battle-spec-purpose-sections` D1 先例：`## MODIFIED Requirements` 必须重述完整
requirement 块，归档同步时会覆盖主 spec，对「只换类型名」的零语义变更既不适用，
又有「部分内容导致归档丢细节」的风险。且 `battle-context-residual-closure/spec.md` 的旧名
只出现在 `## Purpose`（不由 delta 承载，见该 change D1），更无法用 MODIFIED 表达。
故 2 个主 spec 由 tasks 直接逐文件改，归档阶段只同步新增 capability 的主 spec，不触碰这 2 个文件。
`config.yaml` 的 `specs` 规则「不要编码类名」也支持不把类名同步写成 requirement 变更。

### D3 · 测试类同步改名

`BattleUnitContextContractTest` 类名与 `@DisplayName` 含旧名，若保留会让「代码侧旧名归零」不成立。
同步 `git mv` 为 `BattleContextViewContractTest`，并把 3 处 `BattleUnitContext.class`、
2 处 `BattleUnitContextContractTest::signature` 方法引用一并替换。测试逻辑、断言数、用例名不变。

### D4 · 归档 change 文档保持历史原样

10+ 个归档 change 的 design / tasks / proposal 记录了当时收窄过程的残留数与决策，
是历史快照。`全库归零` 的口径限定为「活代码 + 活主 spec」，SHALL NOT 为归零批量改写归档文档。
本 change 的 design 登记该命名层候选已兑现，供后续追溯。

### D5 · 行尾 / import / 注释口径

实测：Java 文件纯 CRLF（`BattleUnitContext.java` 15/15、`BattleSession.java` 3007/3007）、
2 个主 spec 纯 LF（CR=0）；新建 change 文档纯 LF。用 Edit 精确替换（`replace_all` 每文件一次），
Edit 对纯 CRLF / 纯 LF 文件各自保持原行尾，不整文件转换。
import 只换类名、不动分组；但 `BattleContextView`（`BattleC...`）与旧名 `BattleUnitContext`
（`BattleU...`）ASCII 序不同，改名后 import 位置前移——首次定向测试被 `spotless:check` 拦下即暴露了
「ASCII 排序位置不变」这一误判。按项目增量门禁跑 `mvn spotless:apply` 自动归位：实测 18 文件、
diff 仍 74 增 / 74 删、行尾保持纯 CRLF。注释中文、日志英文的规则不变。
改完 `git diff --check` 与 `spotless:check` 兜底。

### D6 · 双向依赖 / 反射 / 字符串核查（改前实测）

- 无 `Class.forName("...BattleUnitContext")`，无 `getSimpleName()` 等按类名字符串比较；
  `SceneServerHandlerRegistryTest` 的 `Class.forName` 断言不针对该类型（全库 grep 未命中该文件）。
- 测试里 3 处 `BattleUnitContext.class` 是编译期强引用，改名后编译器强制同步，无反射遗漏。
- `BattleLayerContractTest` 的四层清单不含该类型（接口不纳入层次声明），零改动。
- 12 个 `extends` 窄接口、3 个父契约均按 `Class` 对象引用，不受类型改名影响。
- 全库 `BattleUnitContext` 命中中，生产 / 测试 / 活 spec 清单已由 `files_with_matches` 全量取齐
  （不用 content 切片下结论，避免 `feedback_grep_no_slice` 类误判）。

## Risks / Trade-offs

- **[新增 1 条命名一致性 capability 是否偏重]** → spec-driven schema 要求 change 有合规 delta spec；
  相比「无 requirement 的占位 delta」（`validate --strict` 会判格式失败）或 2 个假 MODIFIED delta，
  新增 1 条可 grep 校验的约束成本最低，且固化「改名须同步活主 spec、归档文档留历史」的教训
  （同 `fix-battle-spec-purpose-sections` D2 的取舍）。
- **[机械替换到注释里的 `BattleContextView.isDynamicBlockedAt`]** → 该处既有描述本就不精确
  （`isDynamicBlockedAt` 实为 `BattleUnitMovementService` 私有方法），本轮按「只改名」机械替换，
  并在 Non-Goals 登记为后续候选，不顺手改语义。
- **[主 spec 被直接改而非经归档同步]** → D2 已论证；tasks 明列 2 个文件、逐文件可核查，
  归档只同步新增 capability，不覆盖这 2 个文件。

## Migration Plan

1. 建四个 artifacts（本轮）。
2. `git mv` 两个文件；对 16 个 Java 文件 + 2 个主 spec 做 `replace_all` 精确替换，逐文件 grep 复核归零。
3. 先 export JDK 21；跑定向 `BattleContextViewContractTest,BattleLayerContractTest`、
   模块全量 `mvn -pl scene-server test`、全模块 `mvn test`。
4. `mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
   `openspec validate --changes --specs`；行尾复核。
5. 全部 tasks 勾选后同步新增 capability 主 spec 并归档；归档说明注明「无 C++ 语义变更，
   不同步 SceneServerAnalysis」；单独本地 commit（不 push）。

不做灰度；纯文本与标识符替换，可用本地 `git revert` 回滚。

## Open Questions

无。目标名、逐文件清单、行尾、反射风险、delta 策略均已实测定稿，无待确认项。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md`（items 1-16）：

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP | 不涉及：无职责拆分，仅改类型名 |
| 2 | OCP | 不涉及：无扩展点变化 |
| 3 | LSP | 满足：`extends` 列表与唯一实现类不变，子类型关系零改动 |
| 4 | DIP | 满足：调用方仍依赖窄接口 / 聚合契约，抽象层级不变 |
| 5 | ISP | 满足：12 个能力域窄接口与聚合视图形态不变 |
| 6 | LoD | 不涉及：无调用链变化 |
| 7 | CARP | 不涉及：无组合关系变化 |
| 8 (A1) | `BattleSession` 只做门禁与 facade | 满足：仅同步 implements 列表与 3 处字段 Javadoc，不新增职责 / 业务逻辑 |
| 9 (A2) | 进程级单例只由 Spring 持有 | 不涉及：无单例变化 |
| 10 (A3) | 异步走 VirtualExecutors | 不涉及：无线程代码变化 |
| 11 (A4) | Nacos 唯一服务发现 | 不涉及 |
| 12 (A5) | 路由按 `(namespace, msgId)` 唯一归属 | 不涉及 |
| 13 (A6) | 完整复刻 C++ 语义、不留死代码 | 不涉及 C++ 语义；纯改名不引入死代码，旧名归零 |
| 14 (A7) | 对外 GUID 与内部索引分离 | 不涉及 |
| 15 (A8) | 线格式冻结 | 不涉及 |
| 16 (A9) | 外部源码只读 | 遵守：未读改 `cpp_lastwar` / `unity_lastwar` |

补充：战斗内四层契约（`battle/layer`）零改动，`BattleLayerContractTest` 清单零改动，
依赖方向 controller → service → dao → pojo 不变。
