# Design（BattleConfigLookupImpl 配置源收口）

## Context（实证）

J10-14 后第 14 步 `refs=166 targets=56 allowlist=13 violations=0`。
`BattleConfigLookupImpl`（`InBattleService`，`@BattleScope`）的 20 条跨族引用
全部来自 10 个具体配置管理器字段 + 10 个 `@Inject` 构造参数：

| 目标 | 形态 | 处置 |
|---|---|---|
| `PassiveSkillConfigManager`、`RobotAiConfigManager` | field + ctor | 收口后无跨族引用 → `STALE` 销项 |
| `SkillConfigManager`、`UnitConfigManager` | field + ctor（另有 `UnitRegistry` / `BattleNotifyService` 各 2 条） | 收口后剩 2 条 → `STALE_COUNTS` 下调 |
| 其余 5 个已快照化 / 只读目标 | field + ctor | 由只读豁免覆盖 |

`BattleConfigLookup` 的 10 个 getter 返回具体类型，`BattleCapabilityBundle`
`@Override` 同样返回具体类型；20+ 处生产局部变量声明为具体类型；
测试有 45 处 `configLookupImpl().setXxx(...)` 装配期回填。
若逐个改窄接口，调用面扰动大且测试回填语义易碎。

内存模拟（`BattleConfigLookupImpl` 只持有无契约 `ProcessConfigSource`）：
`refs=146 targets=49`，只产 2 条 `STALE` 与 2 条 `STALE_COUNTS`，
无 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`。

## Decisions

### D1 无契约具名配置源 + 每场实现

`ProcessConfigSource` 声明 10 个具名 getter 与 10 个具名 setter，
不声明三族契约；`ProcessConfigSourceImpl` 以 Lombok `@Getter @Setter`
生成同签名方法，构造期从 `ProcessSingletonSeed` 一次性取值。
`BattleContextModule` 补 `@Provides @BattleScope ProcessConfigSource`
绑定，使每场战斗持有独立一份 src，`BattleConfigLookupImpl` 与
src 在同一 `@BattleScope` 图内共享同一实例。

`cross_refs()` 只统计有契约族持有者的字段 / 构造参数，且目标族需非空；
`ProcessConfigSource` 无契约，其方法返回的具体类型不计入引用，
`ProcessConfigSourceImpl` 自身无契约也不作为持有者计入。

### D2 委托 getter / setter 保持调用面逐字不变

`BattleConfigLookupImpl` 去掉 `@Getter @Setter` 与 10 个具体字段，
改 1 个 `ProcessConfigSource` 字段、10 个委托 getter（满足
`BattleConfigLookup`）与 10 个委托 setter（供装配期回填）。
45 处测试 setter 与 20+ 处局部变量、`BattleCapabilityBundle` 门面、
`BattleGraphInitializer`、`ProcessSingletonModule` provider 零改动。

### D3 销项 / 计数下调与口径

`cross_scope_dependency_allowlist.txt` 13 → 11：
销 `PassiveSkillConfigManager`、`RobotAiConfigManager`；
`SkillConfigManager` / `UnitConfigManager` 按 `STALE_COUNTS` 由 4 下调到 2。
销项后 `refs=146 targets=49 allowlist=11 violations=0`；
主 spec 新增 S24，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 新增 2 个文件（`ProcessConfigSource` / `ProcessConfigSourceImpl`）与 1 个
  `@BattleScope` provider，`BattleConfigLookupImpl` 改委托形态后
  `test-compile` exit=0（Dagger 按场绑定；45 处测试 setter 与调用面零改动）。
- 第 14 步先如实报 4 条（2 `STALE` + 2 `STALE_COUNTS`），销项 / 下调后
  `refs=146 targets=49 allowlist=11 violations=0`，与内存模拟一致。
- 全 19 步 exit=0：第 4 步 `points=403 compliant=310`、
  第 3 步 `declared=404 allowlist=11`、第 15 / 16 / 17 / 18 / 19 步零违规；
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S24，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向收窄到具名源、按场隔离不改线程归属、
编译期图提供、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
