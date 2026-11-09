## Context

P2-6 是四层架构候选里最后一组「命名 / 注释措辞残留」。实测把残留归为三类，本轮按用户选择**只做第一类（注释措辞收敛）**，另两类显式登记为剩余候选，不扩大范围。

### 三类残留的实测归类

| 类 | 内容 | 本轮处置 |
|---|---|---|
| A · 注释归属错误 | `BattleUnitMovementService:819`「必须与 `BattleContextView.isDynamicBlockedAt` 的碰撞规则一致」 | **修**。实测 `BattleContextView` 及 13 个能力域窄接口均无 `isDynamicBlockedAt` 声明；移动阶段判定是本 service 私有 `isDynamicBlockedAt(GameUnit, double, double, BattleContextView)`（:740，由 :645 调用），寻路阶段障碍生成（:810-830）须与它规则一致。另 `BattleSession:969` 有同名 public 方法委托 `BattleSpaceService`，属战斗空间查询链，不是本注释所指 |
| B · 中文「上下文」措辞 | `BattleContextView.java:4`「战斗单位上下文」、`BattleContextViewContractTest.java:22`「战斗上下文能力域契约」 | **修**。改名后 `View` = 全能力视图，中文描述 SHALL 同步 |
| C · 测试类名 | 7 个 `VirtualThreadBattleMessageHandler*Test` | **不改**。全库引用只剩归档 change 文档（历史快照），`@DisplayName` 均不含旧名；改名需逐个定新名且 `GoodsAbsorbTest` 跨 2 个 service，登记为剩余候选 |

### 边界：全库「上下文」措辞不可一刀切

全库 Java 注释里有 34 行「上下文」/ 23 文件，多数是**同形异义的合理语义**，SHALL NOT 批量替换：

- 框架 / 通道语义：`BattleSession`「无 Spring 上下文的场景」、`BattleMessageHandler`「Netty 通道上下文」；
- 领域语义：`Skill`「源技能上下文」、`SkillEffect`「技能上下文（普攻/技能）影响被动触发类型」；
- 真正的上下文类：`BattleRuntimeContext` / `BattleThreadContext` / `BattleMessageContext` / `BattleActorRuntime` 的「上下文绑定的执行器」；
- 描述「单位持有的战斗级引用」：`GameUnit`（4 行）、`BattleUnitFactory`（2 行）、`BattleEffectFactory`、`UnitRegistry`、`BattleSpawnSystemDependencyTest`（3 行）、`GameUnitTest`（2 行）、`BattleSession:2579` —— 这些是概念描述而非 `BattleContextView` 的类型名，按 rename change Non-Goals「自然语言措辞而非类型名」的口径保留。

## Decisions

### D1 · 三处精确改法

1. `BattleUnitMovementService:819` → 「这里必须与本类私有 `isDynamicBlockedAt(...)` 的碰撞规则一致（Group/All/NoImpact），否则寻路与移动阶段会分叉。」——指向真实承载判定逻辑的方法，去掉错误的类型限定名。
2. `BattleContextView.java:4` → 「战斗单位能力视图：运行时动态对象经 GameUnit.getSession() 持有的一组能力契约。」
3. `BattleContextViewContractTest.java:22` → 「战斗能力视图契约的结构守卫。」

`@DisplayName("BattleContextView 能力域契约")` 含的是类型名而非中文「上下文」，保留。

### D2 · 零语义变更，不建 MODIFIED delta

按 `fix-battle-spec-purpose-sections` 先例，主 spec requirement 无新增 / 修改 / 删除，不建 `## MODIFIED Requirements`（会覆盖主 spec 丢细节）；delta spec 只承载新增的可校验约束（新 capability `battle-naming-consistency`）。

### D3 · delta spec 不编码类名

`config.yaml` 的 specs 规则要求「不编码类名或框架选择，除非类名本身就是 requirement」。ADDED requirement 用「类型改名」「注释中的类型归属」「不存在的成员」等通用表述，SHALL NOT 写具体类名 / 方法名。

### D4 · 行尾与编码

3 个目标文件实测纯 CRLF（951/951、16/16、120/120），按 CRLF 精确替换；新建 change artifacts 纯 LF / UTF-8 无 BOM。改完 `git diff --check` 与 `spotless:check` 兜底。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP / OCP | 只改注释，不动职责与依赖 |
| A1-A9 | 不改线程模型、不引入全局结构、不改层次契约、不放宽既有断言、不新增依赖 |
| 规则 29 | 改代码同步改注释——本次正是补历史上改名时遗留的注释不一致 |

## Risks / Trade-offs

- 注释中的「本类私有 isDynamicBlockedAt(...)」用省略号指代重载签名，比旧注释弱一点类型精度，但指向真实方法、不再虚构接口成员，符合规则 29「注释 SHALL NOT 描述 A、代码做 B」。
- 7 个测试类名与全库其它「上下文」措辞保留，会在未来全库 grep 时继续出现；已在 tasks / 归档说明登记为剩余候选，不静默放过。

## Non-Goals

不改任何代码逻辑 / 方法签名 / 字段名 / 类名、不改 7 个测试类名、不动其它合理「上下文」语义、不回改已归档 change 文档、不改任何主 spec requirement 文本、不做 P1-4 扫描驱动重构 / 清单收敛试点等其它候选。
