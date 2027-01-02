# Proposal

## Why

J10-19 后第 14 步基线剩 5 条。`Position`（`InBattlePojo`，第 3 步
`declared=battle measured=process` 基线在册）被 `AltarBornNpcConfigManager`
（ProcessDao）以路径点列表跨族持有一条引用。直接改 `Position.java`
（`final` 化或改 `ProcessPojo`）会触发第 3 步 `CONTRACT_SCOPE_CHANGED`
或第 17 步 91 处 X1/X3 连锁，成本极高。

本批用「无契约坐标只读视图」隔离跨族持有：`AltarBornNpcConfigManager`
内部以 `PositionView` 快照存路径点，`getPathPoints` / `registerConfig`
边界处还原为 `Position`，`Position.java` 与全部调用点零改动，销 1 条基线（5 → 4）。

## What Changes

- 新建无契约 `PositionView`（`getX/getY/getZ`）与 `final`
  `PositionSnapshot`（构造期从 `Position` 复制坐标，提供 `toPosition()`）。
- `AltarBornNpcConfigManager` 的 `pathByMapAndWay` 字段 / 局部装载容器
  改 `Map<Integer, Map<Integer, List<PositionView>>>`，`registerPath`
  写入 `PositionSnapshot`；`getPathPoints` 与 `registerConfig` 边界还原
  `Position`，查询签名与行为逐字不变。
- `cross_scope_dependency_allowlist.txt` 销 1 条（5 → 4）。
- 主 spec `cross-scope-di-immutability` 新增 S29 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「第 3 步在册 pojo SHALL 经无契约视图跨族持有」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新文件与 1 个配置管理器局部换型；`Position.java` 零改动。
- **BREAKING**：字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
