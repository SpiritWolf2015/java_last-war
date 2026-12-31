# Proposal

## Why

里程碑 `milestone-j10-cross-scope-closure` 路径二（J10-2）：清理第 3 步
`thread_ownership_contract_scope_allowlist.txt` 的契约作用域错位基线。
22 条里 21 条为 `declared=battle measured=process`（`scope_of()` 按包路径判
process，类却声明 `InBattle*` 契约）。按规则 7，对齐契约声明并销项是唯一合规路径，
但改契约族会连锁影响第 14 步跨族引用与第 17 步异族 pojo 所有权。
本批先用内存模拟 + 门禁实证筛出可安全对齐的 5 个纯数据载体，销 5 条（22 → 17），
把「需先收口调用方」的 4 个类如实留后续子批。

## What Changes

- 5 个类由 `InBattlePojo` 改为 `ProcessPojo`：`TriBlockDir`、`GameObjectType`、
  `GameUnitType`、`GoodsType`、`InventoryItem`（enum / Lombok 纯 DTO）。
- 第 3 步契约作用域基线销 5 条（22 → 17）；
  `MessageHandlerManagerScopeContractTest` 的 22 条计数锁同步到 17。
- 第 14 步 `refs` 由 159 升至 162（全部为未登记的只读豁免目标），
  `targets=55 / allowlist=34 / violations=0`；
  第 17 步 X3/X1 保持零违规。
- 主 spec `thread-ownership-no-lock` 新增契约作用域对齐 Requirement 与 S6 Scenario。

## Capabilities

### Modified Capabilities

- `thread-ownership-no-lock`：新增「契约作用域对齐 SHALL 先经三道门禁实证」
  Requirement 与 S6 Scenario。

## Impact

- 代码：5 个生产类只改 import 与 `implements`；1 个语义锁计数断言同步。
- 门禁：第 3 步 `allowlist=17`，第 14 步 `violations=0`，
  其余 16 步计数零变化；不改任何判据脚本或基线口径（仅销项）。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-31）

- J10-2 第一子批：5 个纯数据载体契约族对齐 `scope_of()`，
  第 3 步契约作用域基线 22 → 17；`MessageHandlerManagerScopeContractTest`
  计数锁与 `BattleLayerContractTest` 三档清单同步，新增 ProcessPojo 形态锁。
- 全 18 步 exit=0（第 3 步 `allowlist=17`、第 14 步 `refs=162 / allowlist=34`）、
  全库测试 exit=0、`openspec validate --changes --strict` / `--specs` 通过（210 spec），
  5 个 `.proto` 与只读外部源码零改动。
- 4 个 X3 违规源与 `WorldPoint` / `PassiveSkillManager` 的收口路径见 design D4，
  SHALL 另开子批论证，未靠扩基线或改判据放行。
