# Proposal

## Why

里程碑 `milestone-j10-cross-scope-closure` 的 J10-1 已把第 14 步基线由 45 降到 34，
J10-2~J10-5 则把第 3 步契约作用域基线由 22 降到 12。34 条登记目标中多数是
`process-shared` / `battle-owned` 存量，其跨族字段 / 构造参数引用仍是第 14 步
唯一较大的只减不增基线。按 J10 路径 C「消除字段 / 构造参数跨族引用后同步下调计数或销项」，
本批选取 5 个调用面很小、只被单一持有者跨族引用的目标，用无契约窄接口 + 编译期图绑定
收口，验证该形态在第 14 步只产生 `STALE` 销项、不新增跨族目标。

## What Changes

- 新建 5 个无契约窄接口（`*Lookup` / `*Access`），只声明持有者实际调用的方法。
- 5 个具名承载者 `implements` 对应窄接口；`ProcessSingletonModule`、
  `BattleContextModule` 各补 `@Provides` 绑定；`BattleAiNodeDeps` 的 `@Getter`
  字段与 `AiBehaviorService` 字段改用窄接口。
- 5 个持有者的字段 / 构造参数类型由跨族具体类改为窄接口，跨族引用自然消失；
  `cross_scope_dependency_allowlist.txt` 销 5 条（34 → 29）。
- 主 spec `cross-scope-di-immutability` 新增 S15 场景锁住回归形态。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「小扇入跨族目标 SHALL 经窄接口消除跨族引用并销项」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 只减不增，基线只减不增；
  `REFS_INCREASE` / `STALE_COUNTS` / `STALE` 判据一字不改。
- 代码：scene-server 生产代码与 5 个新窄接口；测试夹具因具体类实现窄接口无需改动。
- **BREAKING**：`implements` 变更属 P6 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
