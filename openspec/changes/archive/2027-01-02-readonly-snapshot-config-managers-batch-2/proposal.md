# Proposal

## Why

J10-12 已把 `GuideBornNpcConfigManager` / `GuideHurtBuildConfigManager` /
`MapObjConfigManager` 改造成构造期 `Map.copyOf` 只读快照并销 3 条基线（19 → 16）。
`BattleConfigLookupImpl` 仍以字段 / 构造参数跨族持有 7 个配置管理器。
本批沿用同一形态，处理第二批 2 个：
`AltarBornNpcConfigManager`（5 张表、5 个 public `register*`）与
`MapBaseConfigManager`（2 张有序 TreeMap、2 个 public `register*`），
达成发布后只读后按 `READONLY_TARGET_REGISTERED` 销 2 条基线（16 → 14）。

## What Changes

- 两个类改 `final` 类、字段改构造期一次赋值的 `final` 不可变快照；
  构造期以局部可变 `Map` 承接 XML / 回退默认装载，末尾经 `Map.copyOf` /
  `List.copyOf` 逐层防御性拷贝（不允许 `Collections.unmodifiable*` 只读视图）。
- 5 + 2 个 public `register*` 降为 `private` 并显式接收局部装载容器；
  `loadDefaults` / `loadXxxFromClasspathXml` / `loadFallbackDefaults` 同步，
  查询方法签名与行为逐字不变，无参 `@Inject` 构造入口不变。
- `MapBaseConfigManager` 原本依赖 `TreeMap` 的 pathId 升序语义，
  归一化后改由查询逻辑显式取最小 pathId / 按 pathId 排序，
  SHALL NOT 因 `Map.copyOf` 丢失有序性而改变 C++ 对齐结论。
- `cross_scope_dependency_allowlist.txt` 销 2 条（16 → 14）。
- 主 spec `cross-scope-di-immutability` 新增 S22 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「多表配置管理器 SHALL 逐层归一化且保持有序语义」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 不抬高，基线只减不增；检查脚本一字不改。
- 代码：2 个配置管理器；`BattleConfigLookupImpl`、门面、provider 与业务调用面零改动。
- **BREAKING**：`final` 类与字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
