# Spec Delta

## ADDED Requirements

### Requirement: 门禁 SHALL 识别 Guava 不可变集合与常见可变集合实现

静态门禁 SHALL NOT 因类型名前缀导致集合字段漏判：集合字段识别 SHALL 覆盖 `ImmutableList` / `ImmutableSet` / `ImmutableMap` 等 Guava 不可变集合与 `ArrayList` / `HashMap` / `HashSet` 等常见可变实现；不可变初始化识别 SHALL 覆盖 `ImmutableList.copyOf` / `ImmutableList.of` / `ImmutableMap.copyOf` 等构造期防御性拷贝。

#### Scenario: S11 Guava 不可变集合字段 SHALL 被判为发布后只读

- **WHEN** 一个进程级只读快照类型以 `ImmutableList<Boolean>` 声明字段，并在构造期经 `ImmutableList.copyOf` 归一化防御性拷贝
- **THEN** 门禁 SHALL 把该字段计入集合字段、SHALL NOT 报 `mutable-collection-field`，且该类型 SHALL 被判为发布后只读

#### Scenario: S12 可变集合实现字段 SHALL 被拦截且真红锁定

- **WHEN** 一个进程级只读快照类型把字段声明为 `ArrayList<Boolean>` 且类内无不可变初始化，或把集合识别正则改回只认裸 `List<` 的旧形态
- **THEN** 前者 SHALL 报 `mutable-collection-field` 并给出字段名，后者 SHALL 令 `--self-test` 的具名真红 FAIL；恢复后 GREEN
