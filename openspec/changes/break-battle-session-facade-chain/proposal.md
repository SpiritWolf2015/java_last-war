# Proposal

## Why

`BattleSession` 经前序 change（`decouple-battle-context-implementations` / `shrink-battle-session-facade` /
`migrate-residual-battle-business`）分层后仍为 **2571 物理行 / 1697 有效行 / 290 public 方法**，
且 `implements BattleContextView`——一个展开 209 方法的聚合契约。2026-12-04 全库实测
（见 `docs/topics/` 断链实测报告）确认根因不在实现类分层，而在**装配层**：
`BattleAssembler` 仍把 `BattleResidualCapabilityFacade`（99 个单行委托、持有
`BattleContextView session`）当作万能能力源，注入约 15 个 service/system 的 49 处构造实参，
形成 `BattleSession → facade → service` 的万能适配器链。本 change 断开这条链，让 `BattleSession`
回到用户裁定的目标态：**DI 对象图根 + 生命周期 + 线程边界 + 装配**，不再是 209 方法的万能能力出口。

## What Changes

- **第 1 层（前置·拆纯出口）**：拆出不依赖任何 service 的底层出站承载者，解除
  `SightSystem` / `BattleNotifyService` / `BattleNotifyGatewayImpl` 之间的构造顺序环；
  修正报告中「16 方法纯实现」的偏差（实测 `BattleOutboundGateway` 20 方法、高层方法依赖 sight）。
- **第 2 层（直接替换）**：已有真实实现的窄接口注入点从 facade 切到对应承载者
  （`BattleConfigLookupImpl` / `BattleMessageGatewayImpl` / `BattleNotifyGatewayImpl`）。
- **第 3 层（补承载者）**：为 5 个「仅 facade 实现」的 GAP 窄接口各建一个具名承载者，
  每个只实现一个 `InBattle*` 契约、按目录落点满足 J1~J4。
- **第 4 层（拆聚合契约）**：单位侧运行时对象从 `BattleUnitContext` 收窄为实际需要的窄接口；
  `BattleSession` 去掉 `implements BattleContextView`；删除 `BattleContextView` / `BattleUnitContext`。
- **第 5 层（删门面）**：删除 `BattleResidualCapabilityFacade`（99 委托）与相关源码锁；
  收敛 `BattleSession` 的聚合契约方法为薄委托或直接释放。
- **BREAKING（仅内部结构）**：删除聚合契约与门面类、改写若干构造器签名与 DI 装配注入源；
  **不改变**任何战斗语义、协议字段、线格式、数值、线程模型与 C++ 对齐结论。
- 报告文件 `docs/topics/` 断链实测报告按 docs-information-architecture 规范化
  （NN- 前缀命名、`status/owner/token/updated` front matter、登记 `00-索引.md`）。

## Capabilities

### New Capabilities
- `battle-session-capability-chain-decoupling`：装配层以具名能力承载者为能力源、
  聚合契约退场、编译期零环、断链不改战斗行为的可回归契约。

### Modified Capabilities
- `battle-context-residual-closure`：聚合契约 `BattleContextView` / `BattleUnitContext` 被删除后，
  其「聚合契约只被架构上必须的全能力视图引用」与「契约测试锁定聚合契约继承的全部窄接口」两条
  requirement 失去适用对象，演进为「聚合契约退场、能力由具名承载者提供、源码锁改锁承载者」。
  （`battle-context-implementation-segregation` 的 3 条 requirement 在断链后仍成立——编译期无环、
  行为不变、运行时对象不依赖聚合契约——故不改。）

## Impact

- 仅 `scene-server`；主落点 `battle/di/`（`BattleAssembler` / `BattleContextModule`）、
  `battle/world/`（窄接口与承载者）、`battle/manager/BattleSession.java`、
  `battle/system/` 与 `gameobject/unit/` 的消费点、`src/test` 的契约源码锁。
- 触及 A1（`BattleSession` 角色边界）、A2（编译期 DI 图单一入口、零环）、A10（一文件一主体）、
  DIP / ISP / SRP；不触及 A3~A9，不改变线程模型与消息合约。
- 有意偏离：无。不引入 `getInstance()`、容器反查、Spring 注解、裸虚拟线程、跨战斗全局反查表。
- 纯 Java 结构重构，**不涉及 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节
  不同步对应服务器知识库，归档说明中注明。
- 门禁：编译期 0 环、四层契约、线程零额外加锁、热更形态 H1/H2/H3、规模门禁、CRLF、源码锁真红、
  `check_all.py` 12 步。分 5 层逐批本地 commit（不 push），全部完成并验证后才同步主 spec 并归档。
