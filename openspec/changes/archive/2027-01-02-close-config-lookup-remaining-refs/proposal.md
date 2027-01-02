# Proposal

## Why

J10-15 把 `BattleConfigLookupImpl` 的 20 条跨族引用收敛为 1 个无契约
`ProcessConfigSource` 后，`SkillConfigManager` 与 `UnitConfigManager`
各剩 2 条来自 `UnitRegistry` / `SkillManager` / `BattleNotifyService`
的跨族引用。调用面实证：三者分别只用 `getSkillConfig(int)` 与
`getHeroSkillList(int)` 两个只读方法。本批按 J10 路径 C 建两个最小窄接口，
替换持有者字段 / 构造参数，销 2 条基线（11 → 9）。

## What Changes

- 新建无契约 `SkillConfigLookup`（1 方法）与 `UnitConfigLookup`（1 方法），
  由 `SkillConfigManager` / `UnitConfigManager` 分别 `implements`，
  `ProcessSingletonModule` 补 2 个 `@Singleton` provider。
- `UnitRegistry`、`SkillManager` 字段 / 构造参数改 `SkillConfigLookup`；
  `BattleNotifyService` 改 `UnitConfigLookup`；测试传具体实例自动向上转型，零改动。
- `cross_scope_dependency_allowlist.txt` 销 2 条（11 → 9）。
- 主 spec `cross-scope-di-immutability` 新增 S25 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「下发型配置管理器 SHALL 以最小只读查询面跨族共享」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新接口、2 个 module provider、5 个持有者 / 实现类的局部换型。
- **BREAKING**：`implements` 与字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
