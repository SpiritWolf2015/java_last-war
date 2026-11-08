## Context

`BattleLayerContractTest`（673 行、13 条断言）用四张静态清单承载四层门禁：
`CONTROLLER_CLASSES` 25 / `SERVICE_CLASSES` 164 / `DAO_CLASSES` 6 / `POJO_CLASSES` 44，合计 **239 项**。

全库实测（`files_with_matches` / python 逐文件，未切片）：

| 项 | 实测值 |
|---|---|
| `sceneserver` 下 `.java` 顶层类型 | 374 个文件 |
| 顶层类型声明（含内部类） | 366 class / 56 enum / 51 interface / 5 @interface / 19 record |
| 显式 `implements InBattle*` 的类 | 156 个在清单 + **1 个不在清单** |
| 清单中在源码找不到同名文件 | 0（无失效项） |
| `extends` 父类在清单、子类不在清单 | 2 个（均 package-private） |
| `target/classes` 下 `.class` 文件 | 2654 个 |
| 接口 `extends InBattle*` | 仅 `BattleMessageHandler extends InBattleController` |

**漏网实测（3 个类）**：

| 类 | 获得契约方式 | 可见性 | 处置 |
|---|---|---|---|
| `BattleUnitMovementService`（`battle/move/:31`） | 显式 `implements InBattleService` | public | 补进 `SERVICE_CLASSES` |
| `RobotAlwaysCondition`（`ai/robot/:12`） | `extends ConditionNode` 间接 | package-private | 按 D2 自动豁免，design 显式登记 |
| `RobotHasLockedTargetCondition`（`ai/robot/:11`） | `extends ConditionNode` 间接 | package-private | 同上 |

`RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 是 `complete-battle-layer-coverage`
design D16 定稿的「经 `BehaviorNode` 继承已被 `isAssignableFrom` 判为覆盖」类，
且 design:504 明确「package-private 类不得放入跨包测试清单」——测试类位于 `battle.layer` 包，
跨包无法 import 这两个 `final class`。

**根对象不误报核实**：`BattleSession implements BattleUnitLookup, BattlePlayerLookup, ...`、
`SightContext` 为 final class 无 implements，均不含 `InBattle*`；全库除 `BattleMessageHandler`
外无其它接口 `extends InBattle*`，故根对象 / 聚合契约不会被 `isAssignableFrom` 判为已声明层次。

## Goals / Non-Goals

**Goals**：新增 1 条全库扫描断言，使「实现任一 `InBattle*` 契约的 public 类」与四清单一致；
补 1 个漏网类；现有 13 条断言与 673 行结构保持不变；零生产代码改动。

**Non-Goals**：不删 / 不重写四张静态清单（继续作为回归基线）；不把清单降级为排除表
（那是「扫描驱动重构」候选，不在本轮）；不改任何层次声明、方法签名、语义、协议、数值、
C++ 结论；不改现有主 spec；不新增任何 Maven 依赖；不引入进程级全局结构或反查表。

## Decisions

### D1 · 扫描手段：纯 JDK 目录遍历，不引新依赖

`ClassLoader.getResources("com/gzc/just/play/last/war/sceneserver")` 取类路径根（surefire 下为
`scene-server/target/classes` 目录，`file:` 协议），递归收集 `.class`，按相对路径还原全限定名，
`Class.forName(name, false, loader)` 加载（`initialize=false`，不触发静态初始化）。
不引入 ClassGraph / reflections / Guava；`spring-context` 虽在 common 依赖里，但
`PathMatchingResourcePatternResolver` 的 `classpath*:` 在 surefire 隔离类加载器下不如目录遍历稳定。
非 `file:` 协议的根与加载失败的类 SHALL 计入 `unloadable` 并断言其为空，SHALL NOT 静默跳过。

### D2 · 判定与豁免口径（与既有定稿对齐）

- 判定：`CONTRACTS.stream().filter(c -> c.isAssignableFrom(cls)).count() > 0`
  —— 与 coverage 归档的反射口径一致，**含继承覆盖**，能同时抓到显式 implements 与间接继承。
- 排除 `cls.isInterface()`：接口与注解不登记层次契约。这同时排除唯一
  `extends InBattleController` 的 `BattleMessageHandler`，避免把 22 个 handler 接口实现误报为漏网
  （它们本身已在 `CONTROLLER_CLASSES` 中，且新增 handler 仍会被扫描到）。
- 排除名字含 `$` 的内部类 / 匿名类。
- 排除 `!Modifier.isPublic(cls.getModifiers())`：**package-private 类按 design D16 / design:504
  既有定稿不纳入跨包测试清单**，故不要求登记；两个 Robot 条件类在 design 中显式登记，不静默放过。
- enum / record / abstract class 不排除：清单中已有 enum 实现 `InBattlePojo`，应保持可扫描。

### D3 · 只加单向断言，不反向校验清单

断言方向为「扫描到的已声明契约 public 类 ⊆ 四清单并集」。反向（清单 ⊆ 扫描结果）无需另加：
清单项是 `Xxx.class` 编译期字面量，类被删除会直接编译失败；且既有
`everyTouchedClassDeclaresExactlyOneLayer` 已逐个用 `isAssignableFrom` 复核清单项。
这样保持最小改动面，不与既有 13 条断言重复。

### D4 · 补登记 `BattleUnitMovementService` 一处

`SERVICE_CLASSES` 增 1 项 + 1 条 import（按 `battle.move` 包，ASCII 升序插入，`spotless:apply` 兜底归位）。
两个 package-private 类不补（跨包不可 import，且按 D2 豁免），在 design 表与 tasks 中显式登记。

### D5 · 行尾 / 格式

实测测试文件纯 CRLF（673/673），新建 change 文档纯 LF。用 Edit 精确插入（新增 import、清单项、
扫描方法、断言方法）；Edit 对纯 CRLF 文件保持 CRLF。新增 import 由 `mvn spotless:apply` 按增量
门禁归位（上一轮实测：`BattleC...` 类改名会因 ASCII 序变化被 `spotless:check` 拦下），
改完 `git diff --check` / `spotless:check` 兜底。注释中文、日志英文规则不变。

## Risks / Trade-offs

- **[扫描是否会把根对象 / 聚合契约误报]** → 已核实 `BattleSession` / `SightContext` 不含 `InBattle*`，
  全库仅 `BattleMessageHandler` 一个接口 extends 契约且按 D2 排除；首次定向测试会实证复核。
- **[package-private 豁免会不会放过真漏网]** → 按 design D16 既有定稿，package-private 本就不登记；
  且 `unloadable` 断言保证加载失败不被吞掉。若未来出现 public 漏网类，断言立即失败。
- **[新增 capability 是否偏重]** → spec-driven schema 要求 change 有合规 delta spec；
  相比「无 requirement 的占位 delta」（`validate --strict` 判格式失败）或假 MODIFIED delta，
  新增 1 条可校验约束成本最低，且固化「门禁须全库扫描」的教训（同 `fix-battle-spec-purpose-sections` D2）。
- **[不删静态清单是否半吊子]** → 本轮用户选「最小闭环」，静态清单保留作回归基线；
  「扫描驱动重构」已在候选梳理中登记为独立后续方向，不在本轮扩大范围。

## Migration Plan

1. 建四个 artifacts（本轮）。
2. 在 `BattleLayerContractTest` 插入 import、清单项、扫描辅助方法与 1 条断言；`spotless:apply` 归位。
3. 先 export JDK 21；跑定向 `BattleLayerContractTest`、模块全量、全模块 `mvn test`。
4. `mvn spotless:check` / `mvn checkstyle:check` / `git diff --check` /
   `openspec validate --changes --specs`；行尾复核。
5. 全部 tasks 勾选后同步新增 capability 主 spec 并归档；归档说明注明「无 C++ 语义变更，
   不同步 SceneServerAnalysis」；单独本地 commit（不 push）。

不做灰度；纯测试文件改动，可用本地 `git revert` 回滚。

## Open Questions

无。扫描边界、豁免口径、漏网清单、根对象不误报、行尾与依赖均已实测定稿，无待确认项。

## Architecture Principles Compliance

逐条对照 `openspec/architecture-principles.md`（items 1-16）：

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP | 不涉及：无职责拆分，仅测试内新增一个扫描辅助方法 |
| 2 | OCP | 不涉及：无扩展点变化 |
| 3 | LSP | 不涉及：无继承关系变化 |
| 4 | DIP | 不涉及：生产依赖方向不变 |
| 5 | ISP | 不涉及：契约接口零改动 |
| 6 | LoD | 不涉及：无调用链变化 |
| 7 | CARP | 不涉及：无组合关系变化 |
| 8 (A1) | `BattleSession` 只做门禁与 facade | 不涉及：`BattleSession` 零改动 |
| 9 (A2) | 进程级单例只由 Spring 持有 | 满足：扫描结果仅为测试内局部列表，不引入进程级单例 |
| 10 (A3) | 异步走 VirtualExecutors | 不涉及：无线程代码 |
| 11 (A4) | Nacos 唯一服务发现 | 不涉及 |
| 12 (A5) | 路由按 `(namespace, msgId)` 唯一归属 | 不涉及 |
| 13 (A6) | 完整复刻 C++ 语义、不留死代码 | 不涉及 C++ 语义；纯测试改动不引入死代码 |
| 14 (A7) | 对外 GUID 与内部索引分离 | 不涉及 |
| 15 (A8) | 线格式冻结 | 不涉及 |
| 16 (A9) | 外部源码只读 | 遵守：未读改 `cpp_lastwar` / `unity_lastwar` |

补充：四层契约接口（空标记）零改动，`BattleLayerContractTest` 既有 13 条断言零改动，
层次依赖 controller → service → dao → pojo 方向不变。
