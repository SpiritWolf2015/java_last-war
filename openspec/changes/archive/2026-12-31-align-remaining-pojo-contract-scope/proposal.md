# Proposal

## Why

J10-3 已把第 17 步 32 处异族调用收口到 `Process*QueryDao` 具名入口，并实证
「临时把剩余 3 个待对齐类改 `ProcessPojo` 后第 17 步零违规」。
按里程碑 `milestone-j10-cross-scope-closure` 路径二与规则 7，本批正式把
`GameObject`、`GameObjectCamp`、`AttributeType` 的契约声明对齐 `scope_of()`
判定的 process 作用域，销第 3 步错位基线 3 条（16 → 13）。

## What Changes

- 3 个类由 `InBattlePojo` 改为 `ProcessPojo`，只改 import 与 `implements`；
  `GameObject` 是 `GameUnit` / `Hero` / `NPC` 的父类，贫血形态不变。
- 第 3 步 `thread_ownership_contract_scope_allowlist.txt` 销 3 条（16 → 13，
  其中 2 条原带 `adapter: 3.2` 标记，销项时一并移除标记）；
  `MessageHandlerManagerScopeContractTest` 计数锁 16 → 13。
- `BattleLayerContractTest` 的 B 档清单移除 2 个已对齐类（7 → 5）、
  `alignedProcessPojoClassesShallBeClean` 扩到 8 个、
  `batchD1GameObjectShallBeCleanAndUnregistered` 改为锁定 `ProcessPojo` 形态。
- 主 spec `thread-ownership-no-lock` 新增 S7 Requirement 与 Scenario。

## Capabilities

### Modified Capabilities

- `thread-ownership-no-lock`：新增「可达路径就绪后 SHALL 对齐契约族并销项」
  Requirement 与 S7 Scenario。

## Impact

- 门禁：第 3 步 `allowlist=13`；第 14 步 `refs=171 / targets=57 /
  allowlist=34 / violations=0`（增量全部为只读豁免目标）；
  第 15 / 17 步零违规，其余 16 步计数零变化。
- 代码：3 个生产类 + 1 个语义锁；不改判据脚本或基线口径（仅销项）。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新，
  不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-31）

- J10-4：3 个类契约族对齐 `scope_of()`，第 3 步基线 16 → 13；
  计数锁、B 档清单、D1 形态锁与 `alignedProcessPojoClassesShallBeClean`
  （扩到 8 个）同步，锁强度不放宽。
- 全 18 步 exit=0（第 3 步 `allowlist=13`、第 14 步 `refs=171 / targets=57 /
  allowlist=34`）、全库测试 exit=0、
  `openspec validate --changes --strict` / `--specs` 通过（210 spec），
  5 个 `.proto` 与只读外部源码零改动。
- 剩余 13 条的收口难点见 design D4，SHALL 按后续子批逐条实证。
