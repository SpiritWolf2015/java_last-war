# Proposal

## Why

J10-6 用 5 个无契约窄接口把第 14 步基线由 34 降到 29，验证「持有者只依赖窄接口 →
`cross_refs()` 不再计入跨族引用 → `STALE` 销项」这一路径可回归。剩余 29 条里，
`EnhancedBattleSessionManager`、`SightNotifyService`、`SightSystem` 三个目标
都是「单一 / 双向持有者、调用面窄」的同类存量：
`SightNotifyService` 与 `SightSystem` 互为跨族引用，
`EnhancedBattleSessionManager` 的两个持有者各只用 1 个方法。
本批按同一形态继续销项，保持判据与其它 18 步门禁零改动。

## What Changes

- 新建 `UserNetSnapshotLookup` / `BattleBroadcastAccess` / `SightNotifyAccess` /
  `SightNotifyTargetAccess` 四个无契约窄接口；前两个由 `EnhancedBattleSessionManager`
  承接，后两个分别由 `SightNotifyService`、`SightSystem` 承接。
- `ProcessSingletonModule` 补两个 `@Singleton` provider，
  `BattleCapabilityModule` 补两个 `@BattleScope` provider；
  `SightContext` 与 `SightSystem.getSightNotifyService()` 返回窄接口。
- 5 个持有者的字段 / 构造参数 / 装配期绑定参数改用窄接口，
  销 3 条第 14 步基线（29 → 26）。
- 主 spec `cross-scope-di-immutability` 新增 S16 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「双向跨族引用 SHALL 由成对窄接口收口」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：scene-server 生产代码与 4 个新窄接口；测试因具体类实现窄接口无需改动。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
