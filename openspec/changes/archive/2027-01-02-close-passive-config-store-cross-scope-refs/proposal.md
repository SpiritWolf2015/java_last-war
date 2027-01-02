# Proposal

## Why

J10-21 后第 14 步基线只剩 3 条：`GameUnit|11|4|owner-thread-writable`
（合法登记）与最后 2 条 `PassiveSkillConfigManager` 持有的
`PassiveEffectConfig` / `PassiveSkillConfig`（各 1 条）。
这两个 pojo 同时登记在第 3 步契约作用域基线，SHALL 改其契约声明；
管理器对它们的访问是规整的 copy-on-write（复制整张 Map → 改副本 → 替换字段）。
本批参照 J10-15 的 `ProcessConfigSource` 形态，用无契约配置表存储
`PassiveSkillConfigStore` 承接两张 Map，消除最后 2 条跨族字段引用
（3 → 1），使第 14 步基线收敛到只剩 `owner-thread-writable` 合法登记。

## What Changes

- 新建无契约 `PassiveSkillConfigStore` 接口（4 个具名访问方法）与
  `PassiveSkillConfigStoreImpl`（无三族契约的装配期存储对象），
  `ProcessSingletonModule` 补 `@Singleton` provider。
- `PassiveSkillConfigManager` 删两个 `Map` 字段，改持 `PassiveSkillConfigStore`；
  两处构造同步（无参构造默认 `new PassiveSkillConfigStoreImpl()`），
  全部 copy-on-write 访问改 `store.configs()` / `store.replaceConfigs(...)` 等具名入口。
- 8 处测试构造点追加 `new PassiveSkillConfigStoreImpl()` 实参。
- `cross_scope_dependency_allowlist.txt` 销 2 条（3 → 1）。
- 主 spec `cross-scope-di-immutability` 新增 S31 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「在册 pojo 的 copy-on-write 容器 SHALL 经无契约存储承接」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新文件、1 个 module provider、1 个管理器与 8 处测试构造点。
- **BREAKING**：字段形态与构造参数变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
