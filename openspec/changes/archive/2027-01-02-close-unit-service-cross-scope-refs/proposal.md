# Proposal

## Why

J10-9 后第 14 步基线降到 23。剩余目标里 `BattleUnitCombatService` /
`BattleUnitMovementService` / `BattleUnitBehaviorService` 三个 Process service
被 3 个战斗内承载者以字段 / 构造参数跨族引用共 14 条，是单批可收口的最大簇。
三者已分别实现既有无契约窄接口 `BattleCombatAccess` / `BattleMovementAccess` /
`BattleUnitBehaviorAccess`（84 + 13 + 42 个方法的调用面），
但这些接口的 `@BattleScope` 绑定指向 `BattleUnitCapabilityGatewayImpl`，
直接换型会形成自我注入环。本批用「具名派生窄接口 + 绑定到 service 本体」形态，
在不改任何方法体、不扩基线的情况下一次销 3 条。

## What Changes

- 新建 `ProcessUnitCombatAccess` / `ProcessUnitMovementAccess` /
  `ProcessUnitBehaviorAccess` 三个无契约派生窄接口（`extends` 既有能力接口，
  仅战斗域补 2 个复活状态方法）。
- 三个 service `implements` 改派生窄接口；`BattleCapabilityModule` 补 3 个
  `@BattleScope` provider 绑定到 service 本体（不经过 gateway）。
- `BattleUnitCapabilityGatewayImpl` / `BattleUnitAccessFallbackService` /
  `BattlePartialCapabilityGatewayImpl` 的字段与构造参数改派生窄接口。
- `cross_scope_dependency_allowlist.txt` 销 3 条（23 → 20）。
- 主 spec `cross-scope-di-immutability` 新增 S19 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「已有能力窄接口的 DI 绑定 SHALL NOT 形成自我注入环」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：scene-server 生产代码与 3 个新窄接口；方法体与既有能力接口逐字不变。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
