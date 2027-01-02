# Proposal

## Why

J10-18 后第 14 步基线剩 6 条。`BattleCapabilityBundle`（2 refs）来自
`BattleUnitFactory`（ProcessService）的 `BattleCapabilityBundle battleContext`
字段与构造参数；该字段被 `createHero` / `createNpc` 传给实体构造链，
既不是只读目标（221 缺口），也不能换成无契约窄接口（`GameUnit` 声明
`InBattlePojo`，J5 禁止 Pojo 持有由 Service 实现类完成的窄接口）。

实证调用面：全部 6 处 `createNpc` 与 2 处 `createHero` 都在战斗内持有
能力域集合（`effectChain.capabilityBundle()` / `context.capabilityBundle()` /
测试 `bundle`），因此把战斗上下文从**构造注入字段**改为**创建方法运行时参数**
即可消除跨族字段 / 构造参数引用，销 1 条基线（6 → 5）。

## What Changes

- `BattleEffectChainAccess` 补 `BattleCapabilityBundle capabilityBundle()`
  具名入口，`BattleEffectChainAccessImpl` 实现（返回既有字段）。
- `BattleUnitFactory` 删 `battleContext` 字段 / 构造参数，只保留
  `BattleValueFactoryAccess`；`createHero` 补 `BattleCombatAccess battleSession`
  末参、`createNpc` 补 `BattleCapabilityBundle battleContext` 末参。
- 6 处生产 `createNpc`、1 处生产 `createHero`、6 处测试构造 / 调用点同步。
- `cross_scope_dependency_allowlist.txt` 销 1 条（6 → 5）。
- 主 spec `cross-scope-di-immutability` 新增 S28 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「实体构造链上下文 SHALL 经运行时方法参数传递」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；检查脚本一字不改。
- 代码：1 个接口补入口、1 个工厂方法参数化与 8 个调用点；实体构造链零改动。
- **BREAKING**：工厂方法签名变更属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
