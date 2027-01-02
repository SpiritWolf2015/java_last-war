# Design（下发型配置管理器最小只读查询面）

## Context（实证）

J10-15 后第 14 步 `refs=146 targets=49 allowlist=11 violations=0`。
剩余 `SkillConfigManager` 与 `UnitConfigManager` 的跨族引用：

| 目标 | 持有者（族） | 实际调用面 |
|---|---|---|
| `SkillConfigManager` | `UnitRegistry`（InBattle，field+ctor）、`SkillManager`（Process，field+ctor） | `getSkillConfig(int)` |
| `UnitConfigManager` | `BattleNotifyService`（InBattle，field+ctor） | `getHeroSkillList(int)` |

两者的 CS 消息下发装载（`loadXxxCfgList`）只在同族 Process handler 中使用，
不进窄接口，跨族持有者无需写权限。内存模拟（三处持有者换窄接口）：
`refs=142 targets=47`，只产 2 条 `STALE`，无 `REFS_INCREASE`。

## Decisions

### D1 最小只读查询面 + 编译期图绑定

`SkillConfigLookup` 与 `UnitConfigLookup` 各只声明 1 个实际调用方法，
无三族契约声明；两个管理器追加 `implements`，`ProcessSingletonModule`
补 `@Singleton` provider 绑定到具体管理器（与 J10-15 同源范式）。
持有者字段 / 构造参数改窄接口，方法体与测试构造点零改动
（传入具体实例自动向上转型）。

### D2 销项与口径

`cross_scope_dependency_allowlist.txt` 11 → 9，
销项后 `refs=142 targets=47 allowlist=9 violations=0`；
主 spec 新增 S25，里程碑 tasks 进度同步。

### D3 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D4 实施结论与语义锁同步（实测）

- 销项后第 14 步 `refs=142 targets=47 allowlist=9 violations=0`，
  `test-compile` exit=0（测试传具体管理器实例自动向上转型到窄接口）。
- 全库测试暴露 `BattleContextGraphAcyclicTest.l0UnitProviderDependsOnlyOnLeaves`
  源码锁仍断言 `UnitRegistry` 含 `SkillConfigManager`；改为断言
  `SkillConfigLookup` 且 `assertFalse` 不含具体类型（锁强度不放宽），
  复验 exit=0。
- 全 19 步 exit=0；`openspec validate --changes --strict` / `--specs` 通过。
- 主 spec `cross-scope-di-immutability` 新增 S25，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖按 ISP 收窄、下发型写入仍留在同族 handler、
不改线程归属 / 判据 / 基线增量。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。
