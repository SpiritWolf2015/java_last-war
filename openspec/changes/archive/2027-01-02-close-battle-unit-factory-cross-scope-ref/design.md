# Design（BattleUnitFactory 上下文方法参数化）

## Context（实证）

J10-18 后第 14 步 `refs=135 targets=44 allowlist=6 violations=0`。
`BattleCapabilityBundle`（`InBattleService`，221 只读缺口）被
`BattleUnitFactory`（`ProcessService`）以字段 + 构造参数跨族持有 2 条引用：
- `createHero` 把 `battleContext` 传给 `BattleValueFactoryAccess.hero(..., BattleCombatAccess)`；
- `createNpc` 把 `battleContext` 传给 `BattleNpc` → `NPC` → `GameUnit` 构造链。

只读化不可行（运行态能力集合）；换窄接口不可行（`GameUnit` 声明
`InBattlePojo`，J5 禁止 Pojo 字段引用实现类声明 Service 契约的无契约窄接口）。
内存模拟（删 `BattleUnitFactory` 的 `battleContext` 字段 / 构造参数）：
`refs=133 targets=43`，只产 `STALE BattleCapabilityBundle`。

调用面实证：6 处生产 `createNpc` 均由
`effectChain.getUnitFactory().createNpc(...)` 发出，调用方持有
`BattleEffectChainAccess`（其实现 `BattleEffectChainAccessImpl` 已持有具体
`capabilityBundle` 字段）；1 处生产 `createHero` 为
`context.capabilityBundle().getUnitFactory().createHero(...)`。

## Decisions

### D1 运行时方法参数传递上下文

`BattleEffectChainAccess` 补 `BattleCapabilityBundle capabilityBundle()`
具名入口（方法返回类型不进 `cross_refs`，bundle 非 pojo 不触发 X1），
`BattleEffectChainAccessImpl` 返回既有字段。
`BattleUnitFactory` 改单参构造（仅 `BattleValueFactoryAccess`），
`createHero` 补 `BattleCombatAccess battleSession` 末参、
`createNpc` 补 `BattleCapabilityBundle battleContext` 末参；
实体构造链 `BattleNpc` / `NPC` / `GameUnit` 零改动。

### D2 调用点同步

6 处生产 `createNpc` 末尾追加 `effectChain.capabilityBundle()`，
1 处生产 `createHero` 末尾追加 `context.capabilityBundle()`，
4 处测试 `new BattleUnitFactory(bundle, ...)` 改单参，
`BattleUnitFactoryHeroContextTest` 2 处 `createHero` / 1 处 `createNpc`
追加 `bundle`。测试语义逐字保持（断言 `hero.getBattleSession()` / `npc.getBattleSession()` 同一实例）。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 6 → 5，
销项后 `refs=133 targets=43 allowlist=5 violations=0`；
主 spec 新增 S28，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论与语义锁同步（实测）

- 销项后第 14 步 `refs=133 targets=43 allowlist=5 violations=0`，与内存模拟一致；
  实体构造链 `BattleNpc` / `NPC` / `GameUnit` 零改动。
- 编译暴露 `BattleCapabilityBundle` 实现 `BattleEffectChainAccess` 需实现
  `capabilityBundle()`，补 `return this;`；6 处生产 `createNpc` 追加
  `effectChain.capabilityBundle()`、1 处 `createHero` 追加
  `context.capabilityBundle()`、7 处测试构造 / 调用点同步。
- Checkstyle 拦下工厂内连续空行，清理后 exit=0；
  `BattleContextViewContractTest` 方法数锁由 248 同步为 249（+1 具名入口）。
- 全 19 步 exit=0；全库测试 exit=0；`openspec validate` 通过。
- 主 spec `cross-scope-di-immutability` 归档后追加 S28，里程碑 tasks 同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向、实体构造链与 J5 语义锁不变、
运行时参数不进跨族字段引用、不改判据 / 不扩基线。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
