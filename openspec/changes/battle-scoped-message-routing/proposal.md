## Why

「某一个 BattleSession 内」的代码目前没有按层次组织：整体 Java 项目走 controller + service + dao + pojo 分层，但移植 C++ 战斗逻辑时把原件形态照搬了过来——`GameUnit` 是 3746 行 / 281 方法的充血上帝类，`VirtualThreadBattleMessageProcessor` 一个 404 行类里塞了 25+ `case` 的分发 switch、约 20 个 protobuf 反序列化和 6 个回包，`BattleMessageParser` 另有两个只覆盖 3~4 个 msgId 的腐化 switch，消息处理器是 Spring 进程级单例、靠 `playerId` 反查战斗状态。可读性差，且每新增一个协议要改三处、未注册消息被静默丢弃（OCP / A5 违反）。

本次整体目标是**把战斗内代码架构严格重构成 controller / service / dao / pojo 四层组织**：以四个层次契约接口划清边界，按层次单一依赖，逐层收敛。Dagger 编译期 per-battle 对象图已在 `2026-11-05-refactor-battle-object-graph-composition` 与 `2026-11-06-refine-battle-context-contracts` 归档后就绪，具备了在 `@BattleScope` 内建立「每场战斗一份」入口层与层次契约的条件。本 change 是第一阶段（controller / 消息入口层），后续 Change 2 做 dao（内存状态仓储）、Change 3 做 pojo（`GameObject` 继承体系贫血化），逐阶段独立验证。

## What Changes

- 新增四个层次契约标记接口 `InBattleController` / `InBattleService` / `InBattleDao` / `InBattlePojo`（当前为空接口，渐进填充）；战斗内类按所属层次 `implements` 对应接口，重构过程中触及的类逐一补齐。
- 新增 `battle-layer-contract` 能力：层次声明可判定、层间依赖单向（controller → service → dao → pojo）、契约不引入跨战斗共享状态。
- 新增 per-battle 消息路由：基于 `BattleComponent`（`@BattleScope`）的 Dagger 编译期注册表，按 `(peer, msgId)` 唯一绑定；**不复用** `common` 的 Spring 注解扫描注册表。
- 三个 switch 全部收敛：25+ 个 `case` 全迁为独立 handler，并同步把 `BattleMessageParser` 两处 switch 收敛为统一入站解析契约。
- **本 change 做干净，不留过渡态**：`VirtualThreadBattleMessageHandler`（617 行 / 8 个 `@Autowired` / 33 个 public 方法）从 Spring 进程级单例改为战斗级组件，消除按 `playerId` 反查战斗状态的路径；委托目标的依赖分两类——进程级单例经 `SpringBridgeModule` 注入，战斗级 service 由 `@BattleScope` 提供。
- **按 battleType 差异化 handler 集合**：`GUIDE1` 等引导战拥有独立 handler 表，与通用表分离。
- 未注册 msgId 与重复注册 SHALL 显式失败并给出可定位信息，SHALL NOT 静默丢弃。
- 反序列化、分发、回包各自独立；`BattleSession` 只保留门禁与单行委托（A1）。
- **BREAKING**（内部 API）：`BattleMessageProcessor` 回调、`BattleSeed` 的 `battleMessageProcessor` 字段、`VirtualThreadBattleMessageHandler` 的作用域与装配方式均调整；不改变任何客户端 / 服务器协议。
- 不改变战斗语义、数值、协议、线格式、ID 分配与 C++ 对齐结论。

## Capabilities

### New Capabilities

- `battle-message-routing`：每场战斗作用域内的消息分发契约——按 `(peer, msgId)` 唯一归属、编译期冲突检测、未注册 fail-fast、处理器与路由状态不跨战斗共享、按战斗类型选择差异化处理器集合。
- `battle-layer-contract`：战斗内四层组织契约——类显式声明所属层次、层间依赖单向、层次契约接口不引入跨战斗共享状态。

### Modified Capabilities

（无。既有 `message-peer-routing` / `gc-message-registration` 约束的是**进程级** Spring 注册表（Gate / Central 侧 `SimpleMessageHandler` 登记），battle 内路由不改变其任何 requirement；两者作用域不同，故不列 modified。design 中说明二者如何共同满足 A5。）

## Impact

- **四层词汇与既有规则文档冲突，需同步修订**：`.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节的落点是 `model / world / system / service / facade`，没有 controller / dao / pojo。本 change 引入四层契约后，SHALL 同步修订该规则文档，给出「四层 → 现有目录」映射，并挂到既有执行点（`openspec/config.yaml` 的 design rules、`.codebuddy/workflows/change-review.js`、`.codebuddy/agents/architecture-reviewer.md`），否则评审仍按旧词汇判违规。
- **触及的原则与约束**：**A1**（战斗根对象只保留门禁 + 单行委托）、**A2**（进程级单例仍只由 Spring 持有；战斗级实例由 `@BattleScope` 持有；不引入 `getInstance()` 桥接）、**A5**（`(namespace, msgId)` 唯一归属、歧义 / 缺失显式失败）、**A6**（纯 Java 架构重构，无 C++ 语义变更）、**SRP / OCP / DIP / ISP / LoD**（四层职责划分、扩展靠新增绑定 / 新增表、依赖由对象图注入、消除 playerId 反查）。不触及 A3（不新建虚拟线程）、A4（Nacos）、A7（ID 分配）、A8（线格式）、A9（外部源码只读）。
- **有意说明：存在两套消息注册表，但不是偏离 A2 / A5**。`common` 的 `MessageHandlerManager` 是进程级、按 `(peer, msgId)` 索引、由 Spring 扫描填充；本 change 新增的是 per-battle、按 battleId 隔离、由 Dagger 编译期 multibinding 填充。两者作用域与生命周期不同，不构成「两套单例入口」，也不构成归属歧义——同一条消息先由进程级入口按 battleId 定位战斗，再由该战斗的路由表按 msgId 定位处理器，归属仍唯一。
- **改动面**：`battle/handler/VirtualThreadBattleMessageHandler.java`（617 行 / 8 `@Autowired` / 33 public 方法）、`battle/processor/VirtualThreadBattleMessageProcessor.java`（404 行）、`util/BattleMessageParser.java`、`service/BattleMessageRoutingService.java`、`battle/manager/BattleSession.java`、`battle/di/`（`BattleComponent` / `BattleSessionModule` / `BattleSeed` / `SpringBridgeModule`）、`battle/manager/BattleSessionRuntimeFactory.java`、`battle/layer/`（新增 4 接口）、`battle/processor/handler/`（新增 25+ 类）及对应定向测试。`BattleType` 有 FREE / ROOM / MATCH / GUIDE1 / GUIDE2 五种，当前仅 `GUIDE1` 特化。
- **依赖**：Dagger 2 注解处理器已在 `scene-server/pom.xml` 的 `annotationProcessorPaths` 登记（见已归档对象图 change），本 change 不新增第三方依赖。
- **测试**：沿用既有 `VirtualThreadBattleMessageHandler*Test` / `VirtualThreadBattleMessageProcessor*Test` / `BattleDiSmokeTest` / `AnnotationProcessorOrderTest` 等；tasks 给出 `mvn -pl scene-server -Dtest=... test`，并注明先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`。
- **后续 change（本 change 不含）**：Change 2 内存状态仓储 / 收口变更入口（dao 层，不引持久化 DAO）；Change 3 `GameObject` → `GameUnit` → `Hero` / `NPC` 继承体系改为纯贫血 POJO（pojo 层）。分阶段推进，每阶段独立验证。
- **文档**：按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，本 change 为纯重构、不涉及 C++ 语义，不适用 `SceneServerAnalysis` 回写，归档说明中注明。
