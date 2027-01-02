# Proposal

## Why

里程碑 `milestone-j10-cross-scope-closure` 的 J10-6~J10-11 已把第 14 步基线
从 34 降到 19。剩余 19 条里，`BattleConfigLookupImpl` 以字段 / 构造参数跨族
持有的 10 个进程级配置管理器占 20 条 `refs`、10 条登记目标，是最大的存量簇。
这些管理器当前是「无参构造自装载 → public `register*` 写入 `final HashMap`」
形态，与 J10「跨契约族共享目标 SHALL 发布后只读、进程级只读快照 SHALL
经 `Map.copyOf` 构造期防御性拷贝」的正向要求不一致。

本批按 J10 路径 A 的目标只读化，把其中 3 个调用面最干净的
（`GuideBornNpcConfigManager`、`GuideHurtBuildConfigManager`、
`MapObjConfigManager`）改造成**构造期装载、发布后只读的快照**：
`BattleConfigLookupImpl` 及其 10 个 getter、`BattleCapabilityBundle` 门面、
`ProcessSingletonModule` provider 与全部业务调用面零改动，
达成只读后按 `READONLY_TARGET_REGISTERED` 销 3 条基线（19 → 16）。

## What Changes

- 三个类改 `public final class`，集合字段改为构造期一次赋值的 `final` 字段；
  构造期以局部可变 `Map` 承接 XML / 回退默认装载，末尾经 `Map.copyOf`
  （嵌套层逐层归一化）生成不可变快照。
- public `register*` 降为 `private` 并显式接收局部装载容器，
  `loadDefaults` / `loadFromClasspathXml` / `loadFallbackDefaults` 同步；
  查询方法签名与行为逐字不变，无参 `@Inject` 构造入口不变。
- `MapObjConfigManagerTest` 反射 `map.clear()` + 重新 `loadDefaults` 的
  历史状态重置改为「快照不可变」真红断言，锁强度不放宽。
- `cross_scope_dependency_allowlist.txt` 销 3 条（19 → 16）。
- 主 spec `cross-scope-di-immutability` 新增 S21 场景。

## Capabilities

### Modified Capabilities

- `cross-scope-di-immutability`：新增「进程级配置管理器 SHALL 构造期装载为只读快照」
  Requirement 与 Scenario。

## Impact

- 门禁：第 14 步 `refs` / `targets` 不抬高，基线只减不增；检查脚本一字不改。
- 代码：3 个配置管理器与 1 个语义锁测试；`BattleConfigLookupImpl` 与调用面零改动。
- **BREAKING**：`final` 类与字段形态变化属 P6 结构变更，发布 SHALL 走停服更新。
- 文档：纯 Java 架构收口，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写；5 个 `.proto` 与只读外部源码零改动。
