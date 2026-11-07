## Context

`battle-scoped-message-routing`（归档于 `2026-11-06`）建立 `battle/layer/` 四个空标记接口与主规格
`battle-layer-contract`，并落地 controller 层（`BattleMessageRouter` / `BattleMessageOutbound` /
`BattleMessageHandler` 及其 23 个 handler）、1 个 service（`VirtualThreadBattleMessageHandler`）与
`BattleSeed`（pojo）。其 `design.md` 第 89-94 行的映射表把补齐列为后续：

| 层 | 本 change 已落地 | 后续 change 覆盖 |
|---|---|---|
| controller | router / outbound / 23 handler | — |
| service | `VirtualThreadBattleMessageHandler` | 各 `*AppService` / `*Service` / `*System`（Change 2 及后续） |
| dao | 本 change 不触及 | `UnitRegistry` / `PlayerRegistry` / 状态仓储（Change 2） |
| pojo | `BattleSeed` | `BattleInfo` / `BattleUserInfo` / `GameObject` 继承体系（Change 3） |

现状实测：`battle/` 包 134 个生产类中，仅 5 个文件直接 `implements` 层次契约、23 个 handler 间接
继承；`InBattleDao` 零实现类。本 change 承接 **Change 2**（dao + service 声明补齐），Change 3 的
pojo 贫血化不在范围内。

## Goals / Non-Goals

**Goals**

- dao / service 两层实现类的层次声明可被反射静态判定，且恰好一个层次契约
- 层间依赖单向（controller → service → dao → pojo）对这两层有可执行校验
- 边界个案显式定稿，避免四层契约被误读为「全库类扫描」

**Non-Goals**

- 不改 pojo 层（`battle/model/`、`gameobject/`）、不贫血化 `GameObject` 继承体系
- 不拆分 `VirtualThreadBattleMessageHandler` 的 33 个方法
- 不新建状态仓储、不新建类、不删除类、不改任何方法签名、字段、注解与作用域
- 不改战斗语义、协议、数值、线程模型、Dagger 装配拓扑与 C++ 对齐结论

## Decisions

### D1 · 层归属判定准则

按归档 `design.md` 第 89-94 行的**类名规则**定层，不按 Spring 注解或作用域二次筛选：
`*AppService` / `*Service` / `*System` → service；`battle/world/*Registry` 状态仓储 → dao。

理由：四层契约是**层次声明**而非作用域约束。设计文档明确把 `*AppService` 列入 service 层，而它们
多为进程级 `@Service` 单例；主规格「两场战斗的同层类实例互不影响」scenario 的前提是「两场战斗各自
创建同层类实例」，进程级单例不满足该前提，不存在冲突。若按作用域二次筛选，会把 design 明确列出的
类排除，反而制造过渡态。

### D2 · `BattleSpaceService` 归 service，不归 dao

`layer-class-mapping.md` 把它列在 dao 段（且落点误写为 `battle/world/`，实际在 `battle/space/`）。
本 change 按归档 `design.md` 第 92 行的 `*Service` 规则定稿为 **service**：该类做静态/动态阻挡判定、
ResetPos 与可落点搜索，是空间计算服务而非纯状态索引；其字段 `UnitRegistry`（dao）恰好形成
service → dao 的单向依赖正面样例。差异在此登记，后续以本 change 的 design 为准。

### D3 · 不新建状态仓储

`layer-class-mapping.md` 写「新增状态仓储（Change 2 新建并实现）」。全库核实 `UnitRegistry` /
`PlayerRegistry` 已覆盖当前战斗状态访问需求，不存在有调用点却缺失的仓储；按项目「不照抄 / 不留
零调用点代码」原则**不新建**，只给既有仓储补声明。

### D4 · 依赖单向由反射静态检查固化

`BattleLayerContractTest` 对纳入类检查字段、构造参数、方法参数与返回类型：service 层 SHALL NOT
引用 controller 层类型，dao 层 SHALL NOT 引用 controller / service 层类型。

基线核实（全库 grep，未切片）：37 个候选中无 `battle.processor` import；`BattleEntryAppService`
引用 `VirtualThreadBattleMessageHandler.EnterBattleResult` 属 service → service 同层（该类已实现
`InBattleService`）；`BattleService:1119` 仅为 Javadoc 的 `{@code ...}` 引用，非代码依赖。
`UnitRegistry` / `PlayerRegistry` 的字段与方法签名只涉及非四层类型与 pojo 候选，无上层依赖。

### D5 · 纯声明补齐

只加 `implements InBattleDao` / `implements InBattleService` 与对应 import；契约接口保持空标记、
不加方法。37 个候选实测全部已有类级 Javadoc 且说明职责；追加的是空标记接口，不改变类的职责描述
与任何字段 / 方法语义，按 `Java代码格式规范.md` 规则 29 不改写既有 Javadoc，避免 37 处无业务
价值的额外 diff。
`UnitRegistry implements BattleUnitLookup`、`PlayerRegistry implements BattlePlayerLookup`，追加
层次契约后实现两个接口但**恰好一个层次契约**，与主规格「只声明一层」一致。

## 类清单定稿（37 个）

落点均为既有包，按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4.1 节：
service ≈ `battle/system/*Service` + `*AppService` + `battle/world/*Service`，dao ≈ `battle/world/*Registry`。
本轮无新类，所有改动为「在既有类声明处追加标记接口」。

**dao 层 · `InBattleDao`（2）**

| 包 | 类 |
|---|---|
| `battle/world` | `UnitRegistry`、`PlayerRegistry` |

**service 层 · `InBattleService`（35）**

| 包 | 类 |
|---|---|
| `battle/action` | `BattleSpecialActionAppService` |
| `battle/combat` | `BattleCombatAppService` |
| `battle/effect` | `BattleEffectChainService` |
| `battle/entry` | `BattleEntryAppService` |
| `battle/finish` | `BattleFinishRulesService` |
| `battle/goods` | `BattleGoodsRuleService`、`BattleGoodsService` |
| `battle/move` | `BattleMovementAppService`、`BattlePathCacheService`、`MoveRejectStateSyncService`、`NavigationService` |
| `battle/phase` | `BattlePhaseAppService` |
| `battle/recovery` | `BattleRecoveryAppService` |
| `battle/service` | `BattleService`、`BattleSyncAllBattleInfoService` |
| `battle/space` | `BattleSpaceService` |
| `battle/system` | `ActionStateSyncSystem`、`BattleEffectTickSystem`、`BattleGuideEventService`、`BattleHurtRuleService`、`BattleNotifyService`、`BattlePassiveTickSystem`、`BattleRobotAiTickSystem`、`BattleSightTickSystem`、`BattleSpawnSystem`、`BattleUnitEventBridgeService`、`BattleUnitTickSystem`、`MovementSyncSystem`、`RobotAiSystem`、`SightSystem`、`SkillStateSyncSystem` |
| `battle/target` | `TargetSelectionService` |
| `battle/world` | `BattlePlayerMembershipService`、`BattlePlayerRuntimeService`、`BattleWorldLifecycleService` |

**边界个案 · 本轮不纳入**

- `battle/layer/` 四个契约接口自身（不是实现类）
- 已落地类：`battle/processor/`（controller）、`battle/handler/VirtualThreadBattleMessageHandler`
  （service）、`battle/di/BattleSeed`（pojo）——本轮零改动
- `battle/world/` 下能力域窄接口与聚合契约（`BattleUnitLookup` / `BattlePlayerLookup` /
  `BattleUnitSpaceLookup` / `BattleConfigLookup` / `BattleEffectChainAccess` / `BattleGuideAccess` /
  `BattleIdentityAccess` / `BattleLifecycleAccess` / `BattleMessageGateway` / `BattleNotifyGateway` /
  `BattleOutboundGateway` / `BattlePlayerIntentLookup` / `BattleUnitContext`）：均为接口而非实现类，
  属 `refine-battle-context-contracts` 系列产物，留后续
- `battle/world/HeroRuntime`：运行态对象，非 Service / System / Registry，留后续
- `battle/model/`（7 个）与 `gameobject/`（11 个）：pojo 层，Change 3
- `battle/manager/BattleSessionRegistry` / `UserNetRegistry`：进程级全局会话 / 连接注册表（真全局）
- `battle/manager/BattleSession` / `GuideBattleSession` / `BattleActorRuntime`：战斗根对象与线程运行时，
  按既有边界个案不单独声明
- `battle/di/` 装配元数据、`battle/config/` 进程级配置、顶层 `service/` / `util/` 进程级消息入口：
  按 `layer-class-mapping.md` 边界个案不纳入

## Architecture Principles Compliance

对照 `openspec/architecture-principles.md` 代码评审检查清单 1-16 逐条核对：

| # | 检查项 | 触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 是（改善） | 层次声明使职责归属可判定；不新增职责、不改类体逻辑 |
| 2 | 扩展而非修改（OCP） | 是（改善） | 通过实现标记接口扩展，不修改既有契约接口与类体 |
| 3 | 子类可安全替换（LSP） | 否 | 无继承体系改动；标记接口无方法，不破坏替换语义 |
| 4 | 依赖抽象（DIP） | 是 | 依赖单向由静态检查固化；未引入对具体实现的反向依赖 |
| 5 | 接口精简（ISP） | 是（改善） | 四个契约保持空标记，不强迫实现用不到的方法 |
| 6 | 不跨层访问（LoD） | 是 | 新增 service / dao 层不引用上层的反射断言 |
| 7 | 组合优于继承（CARP） | 否 | 用接口实现而非继承复用，无新增继承关系 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 否 | `BattleSession` 零改动 |
| 9 | 无 `getInstance()` / 手写单例（A2） | 否 | 不新增单例、不新增桥接入口 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 否 | 不新建虚拟线程 |
| 11 | 无 Nacos 静态兜底（A4） | 否 | 服务发现不涉及 |
| 12 | 路由唯一归属（A5） | 否 | 消息路由不涉及 |
| 13 | 完整复刻 C++ 语义（A6） | 是（按例外） | 纯 Java 重构，无 C++ 语义变更；按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写，归档说明中注明 |
| 14 | battle 内 ID 对齐 C++（A7） | 否 | objguid / 效果 ID 不涉及 |
| 15 | 线格式一致（A8） | 否 | 协议与序列化不涉及 |
| 16 | 外部源码只读（A9） | 否 | 本轮不读取 `cpp_lastwar` / `unity_lastwar` |

## Risks

- **大文件行尾**：`SightSystem`（2700+ 行）、`BattleSpawnSystem`、`BattleService` 等为纯 CRLF，
  `BattlePlayerMembershipService` 为纯 LF；实测 37 个候选无混合行尾。用 Edit 逐文件改类声明一行，
  提交前用 `git diff --stat` 与 `git diff --check` 复核无整文件重写与行尾噪音。
- **双声明**：37 个候选均无间接实现层次契约（仅 2 个 Registry 实现非层次的 Lookup 接口），
  追加后由契约测试断言「恰好一个」。
- **语义张力**：进程级单例被标为 service 层，见 D1；主规格场景以「两场战斗各自创建实例」为前提，
  不适用单例类。
- **文档差异**：`BattleSpaceService` 的层归属与 `layer-class-mapping.md` 不一致，见 D2，已登记。

## Migration

无需迁移。纯声明补齐，编译期与运行期行为不变；契约接口仍为空标记，无新方法需实现。

## Open Questions

全部定稿，无待确认项：D1 层归属准则、D2 `BattleSpaceService` 归属、D3 不新建仓储、
D4 依赖单向校验范围、D5 纯声明边界均已在 Context / Decisions 中给出结论。
