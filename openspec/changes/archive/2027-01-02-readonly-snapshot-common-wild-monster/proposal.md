# Proposal

## Why

`milestone-j10-cross-scope-closure` 收官前，`BattleConfigLookupImpl` 簇还剩
`CommonWildMonsterConfigManager` 一条 `process-shared` 登记（2 refs）。
它只有 `non-final-class` + public `registerSpawn` / `registerDelay` 与
`public void applyToSession` 缺口；前两类可沿用 J10-12/13 的构造期快照形态，
`applyToSession` 是唯一障碍：它不是写入方法（只读查询 + 把配置应用到参数
`BattleLifecycleAccess`，不改自身任何字段），但被 `PUBLIC_VOID_RE` 词法保守判据
计入缺口。本批按 J10-1 已确立的「词法保守判据按是否改自身状态解释」口径，
把它改为返回应用配置条数的 `public int` 动作（启动日志可核对），
再完成只读快照化并销项（14 → 13）。

## What Changes

- `CommonWildMonsterConfigManager` 改 `final` 类、两张表改构造期一次赋值的
  `final` 不可变快照；构造期局部可变容器承接 XML / 回退默认装载，
  末尾逐层 `Map.copyOf` 归一化。
- public `registerSpawn` / `registerDelay` 降 `private` 并接收局部容器；
  `applyToSession` 改为返回应用条数的 `public int`，调用方无需改动
  （`BattleMapNpcManager` / `BattleSessionRuntimeFactory` / 单测按 Java 忽略返回值）。
- `cross_scope_dependency_allowlist.txt` 销 1 条（14 → 13）。
- 主 spec `cross-scope-di-immutability` 新增 S23 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「只读快照上的纯应用动作 SHALL 带结果而非 void」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 不抬高，基线只减不增；检查脚本一字不改。
- 代码：1 个配置管理器；`BattleConfigLookupImpl` 与全部调用面零改动。
- **BREAKING**：`final` 类与字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
