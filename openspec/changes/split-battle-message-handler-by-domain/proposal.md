## Why

`battle-scoped-message-routing`（`design.md:69/164`）把 33 个 public 方法整体迁入一个
`@BattleScope` 战斗级 `InBattleService` 类，并明确登记「本 change 不按职责拆分，**拆分留后续 change
以降低回归风险**」。该类现为 `VirtualThreadBattleMessageHandler`（646 行），实测 34 个方法中
22 个是 `handleXxx` 业务入口、11 个是 `EnterBattleResult` 访问器、1 个是构造器；
22 个方法体基本是「参数校验 + 单行委托」，业务逻辑已在 8 个 AppService 里。

SRP 痛点不是方法数量，而是**这一个类同时依赖全部 8 个委托目标**，且 25 个
`*MessageHandler` 都注入它、调用点共 93 处（生产 26 / 测试 67）、受 Dagger 编译期装配与
P1-4 四层门禁连带约束。逐方法委托矩阵已实测出 7 个天然能力域，具备按能力域拆分的条件。

整体一次拆完回归面过大，故本轮先**定稿可执行的拆分方案**（逐方法归属、新类落点、依赖矩阵、
装配/测试/门禁影响、分批计划），不改 Java 代码；change 保持活动，后续实施批次继续推进。

## What Changes

- 产出 `design.md` 的定稿方案：22 个 `handleXxx` → 7 个 `BattleXxxMessageService` 的归属表，
  落点包 / 命名 / 注入依赖 / 私有辅助方法 / `EnterBattleResult` 归属，以及 facade 删除决策
- 列出 Dagger（`BattleComponent` / `SpringBridgeModule` / `BattleMessageRoutingModule`）、
  25 个 handler、34 个定向测试、P1-4 门禁清单的逐项影响
- 给出 7 个能力域批 + 1 个收尾批的分批计划，每批独立回归 + 单独本地 commit
- 新增 1 条 `battle-message-service-segregation` capability 承载目标约束
- **不改任何 Java 代码 / 主 spec / 契约测试 / 生产行为**；本轮不归档，change 保持活动

## Capabilities

### New Capabilities

- `battle-message-service-segregation`：入站消息编排 service 的能力域拆分约束——每个 service SHALL 只承载一个委托目标能力域的方法、只依赖自己需要的 AppService，handler SHALL 注入对应 service，SHALL NOT 保留依赖全部委托目标的单一 facade

### Modified Capabilities

（无。既有 `battle-layer-contract` / `battle-layer-scan-gate` 等 requirement 语义零变更，
本轮只产出方案；按 `fix-battle-spec-purpose-sections` D1 先例，零语义变更不建
`## MODIFIED Requirements` delta，现有主 spec 不动。）

## Impact

- **触及文件**：仅新增 `openspec/changes/split-battle-message-handler-by-domain/` 四个 artifacts；
  Java 代码零改动
- **架构原则**：SRP（原则 1）为拆分依据，DIP / ISP（4/5）由「依赖窄化的 service」满足；
  A1（`BattleSession` 只做门禁与 facade）满足——拆分不动 `BattleSession`；
  A2 单例仍由 Spring 持有、A3 不新建虚拟线程、A4/A5 不涉及、A6 无 C++ 语义变更、
  A7/A8 不涉及、A9 未读改外部源码
- **验证**：纯方案文档，按 `fix-battle-spec-purpose-sections` 先例**不跑** JDK 21 / `mvn` /
  定向单测；只跑 `openspec validate --changes --specs` 与 tasks 勾选复核
- **change 生命周期**：按「大型重构分批节奏」保持活动，不归档、不同步主 spec，
  直到全部实施批次完成才统一同步并归档
- **依赖**：无；单独本地 commit、不 push
