# Proposal

## Why

J10-6 / J10-7 用无契约窄接口把第 14 步基线由 34 降到 26，
但第 3 步契约作用域基线仍停在 12 条。`PassiveSkillManager` 是其中唯一的
反向错位（`declared=process measured=battle`），也是第 14 步的 `process-shared`
登记目标（5 refs）。J10-5 曾实证「改契约会让 `PassiveSkillConfigManager`
触发 `REFS_INCREASE`」而留待后续子批；本批先补齐可达路径：
复用既有 `GameUnitQueryAccess` / `ProcessGameUnitQueryAccess` 两个窄接口，
删掉两条冗余跨族字段，再同批对齐契约并销两条基线、一条契约作用域基线。

## What Changes

- `PassiveSkillManager` 由 `ProcessService` 对齐 `InBattleService`；
  删除零使用的 `GameUnitQueryService` 字段与构造参数，
  `ProcessGameUnitQueryDao` 字段 / 构造参数改既有 `ProcessGameUnitQueryAccess`，
  配置管理器改经 `BattleConfigLookup` 局部取值、不再作为跨族字段持有。
- `AiBehaviorService` 的字段改用既有 `GameUnitQueryAccess`（`BattleAiNodeDeps`
  的具体字段与 getter 保持原形，供 15 个机器人节点沿用）；
  该窄接口补 2 个已被调用方使用的方法，不新造接口。
- `cross_scope_dependency_allowlist.txt` 销 2 条（26 → 24），
  `thread_ownership_contract_scope_allowlist.txt` 销 1 条（12 → 11），
  `MessageHandlerManagerScopeContractTest` 计数锁同步。
- 主 spec `cross-scope-di-immutability` 新增 S17 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「契约作用域对齐 SHALL 与第 14 步销项同批完成」
  Requirement 与 Scenario。

## Impact

- 门禁：第 3 / 14 步基线只减不增，`refs` / `targets` 不抬高；检查脚本一字不改。
- 代码：scene-server 生产代码、common 语义锁测试与 4 处测试构造点。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
