# Proposal

## Why

J10-10 后第 14 步基线降到 20。`BattleService` 的 6 条跨族引用来自
`BattlePhaseAppService`、`BattlePlayerStateMessageService`、`BattleCombatAppService`
三个战斗内 service；实测第三个持有者的字段是零使用死字段，
另两个持有者只用到 7 个编排入口。本批按 J10 路径 C 用一个无契约窄接口
承接这 7 个方法、删掉死字段，一次销 1 条基线（20 → 19）。

## What Changes

- 新建 `BattleServiceAccess`（7 个方法），由 `BattleService` 实现，
  `ProcessSingletonModule` 补 `@Singleton` provider。
- `BattlePhaseAppService` / `BattlePlayerStateMessageService` 的字段与构造参数
  改窄接口；`BattleCombatAppService` 删零使用的 `BattleService` 字段 / 构造参数
  与赋值，同步 1 处测试构造点。
- `cross_scope_dependency_allowlist.txt` 销 1 条（20 → 19）。
- 主 spec `cross-scope-di-immutability` 新增 S20 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「零使用跨族字段 SHALL 直接删除而非换型」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：scene-server 生产代码、1 个新窄接口与 1 处测试构造点。
- **BREAKING**：`implements` 与构造参数变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
