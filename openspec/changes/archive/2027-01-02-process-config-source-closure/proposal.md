# Proposal

## Why

J10-14 后第 14 步基线剩 13 条。`BattleConfigLookupImpl` 仍以 10 个字段 +
10 个构造参数跨族持有 10 个进程级配置管理器，共 20 条 `refs`，是收官前
最大的存量簇；其中 5 个已只读快照化（由只读豁免覆盖），另 4 个
（`PassiveSkillConfigManager` / `RobotAiConfigManager` / `SkillConfigManager` /
`UnitConfigManager`）仍有 CS 消息下发装载，属运行态写入，不能只读化。

这些管理器同时被 `BattleConfigLookup` 接口、`BattleCapabilityBundle` 门面、
20+ 处局部变量与 45 处测试 setter 使用，逐个换窄接口会大范围扰动调用面。
本批按 J10 路径 C 用「无契约配置源」收口：`BattleConfigLookupImpl`
只持有 1 个 `ProcessConfigSource`（每场一份），10 个 getter / setter 委托，
`BattleConfigLookup` 接口签名与全部调用面零改动，20 条跨族引用一次消除。

## What Changes

- 新建无契约 `ProcessConfigSource` 接口（10 个具名 getter + 10 个 setter）
  与 `@BattleScope` 的 `ProcessConfigSourceImpl`（由 `BattleContextModule`
  从 `ProcessSingletonSeed` 构造），由编译期图按场提供同一实例。
- `BattleConfigLookupImpl` 去掉 Lombok `@Getter @Setter` 与 10 个具体字段，
  改 1 个 `ProcessConfigSource` 字段 + 10 个委托 getter + 10 个委托 setter；
  装配期回填语义（45 处测试 setter）保持逐字等价。
- `cross_scope_dependency_allowlist.txt` 销 2 条并按 `STALE_COUNTS`
  同步下调 2 条计数（13 → 11）。
- 主 spec `cross-scope-di-immutability` 新增 S24 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「配置源 SHALL 由无契约窄源承接且按场隔离」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新文件、1 个 module provider、1 个 impl 改造；调用面与测试零改动。
- **BREAKING**：字段形态 / 构造参数变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
