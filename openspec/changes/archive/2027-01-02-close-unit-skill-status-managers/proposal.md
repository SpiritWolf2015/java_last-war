# Proposal

## Why

J10-17 后第 14 步基线剩 8 条。`SkillManager` 与 `StatusEffectManager`
是 `UnitRegistry` 的 `Map<Long, ...>` 字段与 getter 持有的两条 `process-shared`
跨族引用（各 1 条）。两者是每单位一份的运行态管理器
（31 / 21 个 public 方法），不属只读快照；按 J10 路径 C，
用无契约全调用面窄接口替换持有者字段 / 接口返回类型与调用点声明，
销 2 条基线（8 → 6）。

## What Changes

- 新建无契约 `UnitSkillManagerAccess`（31 方法）与
  `UnitStatusEffectAccess`（21 方法），分别由 `SkillManager` /
  `StatusEffectManager` `implements`。
- `UnitRegistry` 的两张 Map 与 getter、`BattleUnitLookup` 等接口返回类型，
  以及生产 / 测试调用点局部变量声明同步换型；
  `new SkillManager(...)` / `new StatusEffectManager(...)` 与契约测试中的具体类引用保留。
- `cross_scope_dependency_allowlist.txt` 销 2 条（8 → 6）。
- 主 spec `cross-scope-di-immutability` 新增 S27 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「每单位运行态管理器 SHALL 经无契约全调用面窄接口跨族共享」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：2 个新接口与 43 个文件的类型声明换型，方法体与构造点不变。
- **BREAKING**：`implements` 与返回类型变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
