# Proposal

## Why

里程碑 B / M2-5 第二十四个子批。第二十三批把单轨基线由 10 条销至 4 条，
`migrate-game-unit-query-fixtures` design D5 明确剩余 4 条为 `RobotBtUtil` 2 条、
`SightSystem|SightNotifyService`、`BattlePlayerRuntimeService|PlayerRegistry`，
可复用「夹具先行 / 实例可达」思路。本批逐条按编译期图与具名承载者收口这 4 条
`runtime-owner` 存量，使第 18 步 `hits=0 / allowlist=0`，为 M2-6 的纯全量硬门禁铺路。

## What Changes

- `PlayerRegistry` 补 `@Inject @BattleScope`，由编译期图构造；
  `BattlePlayerRuntimeService` 经后置 bind 拿到同一实例，`BattleContextModule`
  的 provider 改为直接透传图内实例。
- `SightNotifyService` 补 `@Inject @BattleScope`，`SightSystem` 的字段改为
  后置 bind，由 `BattleGraphInitializer` 在图构造期接线，消除 `new` 与图环。
- `BattleAiNodeDeps` 注入 `BattleConfigLookup`（无契约窄接口），14 个行为树
  节点/工具改由本场配置查询承载者取 `UnitConfigManager` / `SkillConfigManager`，
  `RobotBtUtil` 两个手写 `new` 兜底退场；不持有 deps 的 4 个节点补齐 deps 参数。
- 单轨基线 4 → 0；`RUNTIME_OWNER_CREATIONS`（22 条）与
  `NAMED_ASSEMBLY_FACTORIES`（4 条）零变化；第 14 步跨族引用计数零变化。
- 主 spec 新增「剩余 4 条运行期兜底 SHALL 归位编译期图」Requirement 与 S39 Scenario。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增剩余 4 条收口 Requirement 与 S39 Scenario。

## Impact

- 代码：约 25 个生产文件、少量测试夹具；5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 18 步 `hits=0 / allowlist=0`；第 14 步 `refs` 与 45 条基线零变化；
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步保持绿。
- 架构：触及 A2（依赖方向）、A4（单一职责）、A5（开闭）、A10（一文件一主体）。
- **BREAKING**：构造器签名与字段形态变化属 P1 / P6 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第二十四个子批：剩余 4 条 `runtime-owner` 构造边归位 `@BattleScope` 编译期图，
  行为树节点配置改由 `BattleAiNodeDeps` 下传的 `BattleConfigLookup` 承载，
  单轨基线 4 → 0；`RUNTIME_OWNER_CREATIONS` / `NAMED_ASSEMBLY_FACTORIES`
  与第 14 步跨族引用计数零变化。
- 全 18 步 exit=0（第 18 步 `hits=0 / allowlist=0`）、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 实施中的两处订正见 design D3 / D6：保留 `RobotBtUtil` 二参入口以维持
  session 优先语义；`BattleContextGraphAcyclicTest` 语义锁随 provider 形态同步。
