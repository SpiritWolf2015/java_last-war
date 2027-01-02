# Design（能力域 bundle / provider 跨族收口）

## Context（实证）

J10-16 后第 14 步 `refs=142 targets=47 allowlist=9 violations=0`。
两条目标的引用明细：

| 目标 | 持有者 | 实际调用面 |
|---|---|---|
| `BattleCapabilityBundle` | `BattleUnitFactory`（field+ctor，传给 `BattleNpc` / `GameUnit` 构造链，暂留 2 条）；`UnitCapabilityProvider`（field，`bindBundle` 装配期） | `getUnitTable()` + `BattleLifecycleAccess` / `BattleOutboundGateway` |
| `UnitCapabilityProvider` | `BattleCapabilityBundle`（field+ctor）；`BattleEffectFactory`（field+ctor） | 10 个 public 方法 |

内存模拟（两处换无契约窄接口）：`refs=137 targets=46`，产
`STALE_COUNTS BattleCapabilityBundle 3→2` 与 `STALE UnitCapabilityProvider`，
无 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`。

## Decisions

### D1 保留真实使用的构造链

实证 `BattleUnitFactory.battleContext` 被 `createHero` / `createNpc` 传给
`BattleValueFactoryAccess.hero` 与 `BattleNpc` → `NPC` → `GameUnit` 构造链，
非死字段；SHALL NOT 误删或为该链引入跨族窄接口而破坏实体构造契约，
2 条引用按 `STALE_COUNTS` 同步下调后保留待实体构造链专门子批。

### D2 两个无契约窄接口

`BundleUnitContextAccess extends BattleLifecycleAccess, BattleOutboundGateway`
补 `UnitTable getUnitTable()`，`UnitCapabilityProvider` 的 `bundle` 字段与
`bindBundle` 参数改该接口；其 `getLifecycle` / `getOutbound` 返回类型仍兼容
（窄接口继承两者），`BattleGraphInitializer` 传入具体 bundle 自动向上转型。

`UnitCapabilityProviderAccess` 提取提供者的 10 个 public 方法，
提供者追加 `implements`；`BattleCapabilityBundle` / `BattleEffectFactory`
的字段、构造参数、getter 返回类型与全部调用点局部变量声明同步换型，
方法体逐字不变，所有 `new UnitCapabilityProvider(...)` 构造点保持具体类型。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 9 → 8（销 `UnitCapabilityProvider`，
`BattleCapabilityBundle` 下调 3→2），
销项后 `refs=137 targets=46 allowlist=8 violations=0`；
主 spec 新增 S26，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论与语义锁同步（实测）

- 首轮实证纠正：`BattleUnitFactory.battleContext` 实际传给
  `BattleValueFactoryAccess.hero` 与 `BattleNpc` → `NPC` → `GameUnit` 构造链，
  非死字段；恢复后按 `STALE_COUNTS` 将 `BattleCapabilityBundle` 由 3 下调到 2，
  销 `UnitCapabilityProvider` 1 条，第 14 步
  `refs=137 targets=46 allowlist=8 violations=0`。
- 编译暴露 3 处测试仍引用具体 `UnitCapabilityProvider`（`new` / `.class`），
  补回具体类 import 后 `test-compile` exit=0；Dagger 补
  `BattleCapabilityModule.provideUnitCapabilityProviderAccess` 绑定。
- 全库测试暴露 3 处语义锁断言 `BattleCapabilityBundle.class.getInterfaces().length`
  为 17（16 窄接口 + InBattleService）；新增 `BundleUnitContextAccess` 后
  同步为 18，锁强度不放宽，复验 exit=0。
- 全 19 步 exit=0，`openspec validate --changes --strict` / `--specs` 通过。
- 主 spec `cross-scope-di-immutability` 新增 S26，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖按调用面收窄、无死字段残留、
同场运行态归属不变、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
