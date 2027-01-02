# Proposal

## Why

J10-20 后第 14 步基线剩 4 条（含合法 `GameUnit`）。`BattleInfo`（1 条）
被 `BattleSessionRegistry`（ProcessService）以 `HashMap<Long, BattleInfo>`
跨族持有；该注册表只做注册 / 解绑 / 查找与 `IN_PROGRESS` 统计，
`BattleInfo` 本身不在第 3 步契约作用域基线中。
本批按 J10 路径 C 用无契约只读视图 `BattleInfoView` 承接注册表字段，
`BattleInfo` 追加 `implements`，统计改用视图的 `getBattleStatus()`，
销 1 条基线（4 → 3）。

## What Changes

- 新建无契约 `BattleInfoView`（`BattleState getBattleStatus()`），
  由 `BattleInfo` `implements`。
- `BattleSessionRegistry` 的 `battleInfos` 改 `HashMap<Long, BattleInfoView>`，
  `getBattleInfo` / `getUserBattleInfo` / `getAllBattleInfos` 返回视图，
  `getActiveBattleCount` 改读 `info.getBattleStatus()`；
  删除不再需要的 `BattleInfoAccess` 字段与构造参数，同步 5 处测试构造点。
- `cross_scope_dependency_allowlist.txt` 销 1 条（4 → 3）。
- 主 spec `cross-scope-di-immutability` 新增 S30 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「进程级注册表 SHALL 经无契约状态视图持有战斗信息」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：1 个新接口、2 个类与 5 处测试构造点；生产查询调用面零改动。
- **BREAKING**：`implements` 与构造参数变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
