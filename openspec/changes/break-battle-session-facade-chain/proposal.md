# Proposal

## Why

`BattleSession` 经前序 change（`decouple-battle-context-implementations` / `shrink-battle-session-facade` /
`migrate-residual-battle-business`）分层后仍为 **2571 物理行 / 1697 有效行 / 290 public 方法**，
且 `implements BattleContextView`——一个展开 209 方法的聚合契约。2026-12-04 全库实测
（见 `docs/topics/38-BattleSession断链重构实测报告.md`）确认根因在装配层：`BattleAssembler` 仍把
`BattleResidualCapabilityFacade`（99 个单行委托、持有 `BattleContextView session`）当作万能能力源，
注入约 15 个 service/system 的 49 处构造实参，形成 `BattleSession → facade → service` 万能适配器链。

立项后两轮 L1 前置实测依次证伪了 v1（「出站消费点可统一收窄为 2-getter」）与 v2（「5 个 GAP
承载者逐字迁移方法体 → 删契约壳」）：`BattleSession` 的 209 方法被单字段句柄、线程门禁、子类多态、
`bindBattleContext(this)` 与具体类型调用共同锁定为业务入口，在「行为逐字不变」约束下删除或迁出
不可达（见 design v3 Context / D6）。2026-12-04 用户裁定「A：收缩目标连续做完声明层断链」：
本 change 断开**声明层 / 注入源层**的链，让 `BattleSession` 不再是能力接口的实现者与注入源；
方法数量瘦身作为独立实证结论留档，另开 change 处理。

## What Changes

- **L1 承载者**：新建 `BattleUnitCapabilitySource`（`implements BattleUnitContext, BattleGuideAccess,
  InBattleController`），早构造、只依赖根对象、15 个窄接口全部方法逐字委托回 `BattleSession`，
  天然打破构造环（与门面同构），无需解环句柄 / GAP 承载者。
- **L2 换注入源**：`BattleAssembler` 把 24 处 facade 注入点与窄接口 session 能力源实参统一换为
  capabilitySource；`unitFactory` 与 `addEffect` 的 `bindBattleContext` 注入源同步换源；
  构造参数类型逐字不变、编译期 DAG 零环。
- **L3 脱身 + 删门面**：`BattleSession` 去掉 `implements BattleContextView` 与冗余 `@Override`；
  删除 `BattleContextView`（冗余聚合层）与 `BattleResidualCapabilityFacade`（99 委托）；
  **`BattleSession` 的 209 个 public 方法逐字保留**（D6 交付边界）。
- **L4 源码锁**：15 个源码锁改锁终态并真红验证。
- **BREAKING（仅内部结构）**：删除聚合契约与门面类、改写装配注入源；
  **不改变**任何战斗语义、协议字段、线格式、数值、线程门禁、子类覆写与 C++ 对齐结论。
- 报告文件按 docs-information-architecture 规范化（已完成）。

## Capabilities

### New Capabilities
- `battle-session-capability-chain-decoupling`：装配层以单一能力发布承载者为注入源、
  冗余聚合层退场、`BattleSession` 声明层脱身、编译期零环、断链不改战斗行为的可回归契约；
  含「方法体瘦身不可达、方法数不减为合法终态」的边界声明。

### Modified Capabilities
- `battle-context-residual-closure`：聚合契约 `BattleContextView` 被删除、`BattleUnitContext`
  保留并重新定位为单位能力源句柄接口后，「聚合契约只被架构上必须的全能力视图引用」与
  「契约测试锁定聚合契约继承的全部窄接口」两条 requirement 演进为「聚合契约退场、
  能力由 capabilitySource 提供、源码锁改锁终态」。
  （`battle-context-implementation-segregation` 的 3 条 requirement 断链后仍成立，故不改。）

## Impact

- 仅 `scene-server`；主落点 `battle/di/BattleAssembler.java`、`battle/world/`（新承载者 +
  删除门面 / 聚合契约）、`battle/manager/BattleSession.java`、`src/test` 的契约源码锁。
- 触及 A1（`BattleSession` 角色边界）、A2（编译期 DI 图单一入口、零环）、A10（一文件一主体）、
  DIP / ISP / SRP；不触及 A3~A9，不改变线程模型与消息合约。
- 有意偏离：无。不引入 `getInstance()`、容器反查、Spring 注解、裸虚拟线程、跨战斗全局反查表。
- 纯 Java 结构重构，**不涉及 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  不同步对应服务器知识库，归档说明中注明。
- 门禁：编译期 0 环、四层契约、线程零额外加锁、热更形态 H1/H2/H3、规模门禁、CRLF、源码锁真红、
  `check_all.py` 12 步。分 4 批逐批本地 commit（不 push），全部完成并验证后才同步主 spec 并归档。
