# Proposal

## Why

J10-16 后第 14 步基线剩 9 条。`BattleCapabilityBundle`（3 refs）与
`UnitCapabilityProvider`（4 refs）是战斗能力域的一对跨族引用：
`BattleUnitFactory` 的 `battleContext` 仍需传给 `BattleNpc` / `GameUnit` 构造链
（2 refs 暂留），`UnitCapabilityProvider` 只经 `BundleUnitContextAccess` 使用 bundle
的单位表 / 生命周期 / 出站能力（1 ref），而 `BattleCapabilityBundle` 与
`BattleEffectFactory` 经 `UnitCapabilityProviderAccess` 使用提供者（4 refs）。
本批按 J10 路径 C 换无契约窄接口，销 1 条并按 `STALE_COUNTS` 下调 1 条（9 → 8）。

## What Changes

- 新建无契约 `BundleUnitContextAccess extends BattleLifecycleAccess,
  BattleOutboundGateway`（补 `getUnitTable()`），`UnitCapabilityProvider`
  的 `bundle` 字段与 `bindBundle` 参数改该接口。
- 新建无契约 `UnitCapabilityProviderAccess`（提取提供者 10 个 public 方法），
  提供者 `implements`，持有者字段 / 构造参数 / 返回类型与调用点局部变量同步换型。
- `cross_scope_dependency_allowlist.txt` 销 `UnitCapabilityProvider` 1 条，
  `BattleCapabilityBundle` 按 `STALE_COUNTS` 由 3 下调到 2（9 → 8）。
- 主 spec `cross-scope-di-immutability` 新增 S26 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「能力域 bundle / provider SHALL 经无契约窄接口互访」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新接口、死字段删除与调用面换型；`readonly` 逻辑与方法体不变。
- **BREAKING**：`implements` 与字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
