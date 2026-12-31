# Proposal

## Why

J10-2 design D4 记录：把 `GameObject` / `GameObjectCamp` / `AttributeType` /
`AStarPathResult` 对齐 `scope_of()` 之前，第 17 步 X1~X3 纯全量硬门禁会报
8 文件 32 处异族调用（31 处 X3 + 1 处 X1）。用户要求先收口这 32 处异族调用，
为下一批契约对齐铺路。项目已有 `Process*QueryDao`「跨族 pojo 访问的 dao 具名入口」
的既定模式（`ProcessAStarPathResultQueryDao`、`ProcessPositionQueryDao` 等），
本批沿用该模式把上层调用全部收口到 dao 静态方法。

## What Changes

- 新建 3 个查询 dao 与 1 个创建 dao：`ProcessGameObjectQueryDao`、
  `ProcessGameObjectCampQueryDao`、`ProcessAttributeTypeQueryDao`、
  `ProcessAStarPathResultWriteDao`；`ProcessAStarPathResultQueryDao` 补 `isSuccess`。
- 8 个 service/dao 文件的 31 处 X3 调用改为 dao 具名入口；
  `AStarPathFinder` 的 7 处工厂调用改由 `ProcessAStarPathResultWriteDao.create`，
  `BattleValueFactoryDao.aStarPathResult` 退场。
- **X1 的同步收口**：dao 返回异族 pojo 的违规与「工厂 dao 所属契约族」绑定，
  单独把工厂迁到 Process 族会在当前 `InBattlePojo` 形态下新造 X1；
  因此 `AStarPathResult` 同期对齐 `ProcessPojo` 并销第 3 步 1 条基线（17 → 16），
  语义锁计数锁同步。其余 3 个类保持原契约族，留下一批对齐。
- 主 spec `cross-family-pojo-access-gate` 新增 S21 Requirement 与 Scenario。

## Capabilities

### Modified Capabilities

- `cross-family-pojo-access-gate`：新增「契约对齐前 SHALL 先按 dao 具名入口预收口」
  Requirement 与 S21 Scenario。

## Impact

- 门禁：第 17 步 `violations=0`；第 3 步 `allowlist=16`；
  第 14 步 `refs` / `targets` 与 34 条基线零变化；其余 16 步计数零变化。
- 代码：4 个新 dao + 10 个生产文件 + 1 个语义锁；不改判据脚本。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-31）

- J10-3：31 处 X3 收口到 4 个新 dao 的具名入口，1 处 X1 由工厂 dao 与
  `AStarPathResult` 同族切换消除；第 3 步基线 17 → 16，语义锁计数锁同步。
- 可达性实证：临时把剩余 3 个待对齐类改 `ProcessPojo` 后第 17 步
  `scanned=1504 violations=0`，随后逐字回退，下一批可直接对齐。
- 全 18 步 exit=0、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过（210 spec），
  5 个 `.proto` 与只读外部源码零改动。
