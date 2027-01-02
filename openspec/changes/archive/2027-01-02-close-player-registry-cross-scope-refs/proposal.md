# Proposal

## Why

J10-8 后第 14 步基线降到 24。`PlayerRegistry`（`ProcessDao`）被 3 个战斗内
持有者跨族引用共 5 条，但它已实现既有无契约窄接口 `BattlePlayerLookup`，
且 `BattleContextModule` 已有该接口绑定；只剩 `RobotAiSystem` 用到的
AI 机器人标记读写不在这个「只读」接口内。本批按 J10 路径 C 复用既有窄接口、
为剩下的调用面补一个专用窄接口，把 5 条跨族引用一并消除并销项。

## What Changes

- 新建 `PlayerAiRobotAccess extends BattlePlayerLookup`（2 个 AI 标记方法），
  由 `PlayerRegistry` 实现，`BattleContextModule` 补 `@BattleScope` provider。
- `BattlePlayerRuntimeService` 的字段 / 后置绑定参数 / `getPlayerRegistry()` 返回值，
  `BattleSession` 门面返回值，`BattleWorldLifecycleService` 的字段 / 构造参数
  改用 `BattlePlayerLookup`；`RobotAiSystem` 的字段 / 构造参数改 `PlayerAiRobotAccess`。
- `cross_scope_dependency_allowlist.txt` 销 1 条（24 → 23）。
- 主 spec `cross-scope-di-immutability` 新增 S18 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「多持有者目标 SHALL 按调用面复用 / 拆分窄接口」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：scene-server 生产代码与 1 个新窄接口；84 处
  `getPlayerRegistry().getPlayerToHeroObjGuidMap()` 调用点因接口已声明该方法无需改动。
- **BREAKING**：`implements` 与门面返回类型变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
