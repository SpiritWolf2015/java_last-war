# Design（小扇入跨族目标窄接口收口）

## Context（实证）

第 14 步当前 `refs=214 targets=71 allowlist=34 violations=0`，第 3 步
`declared=404 allowlist=12`；全 19 步 exit=0。对 34 条登记目标按扇入排序并核对调用面，
5 个目标只被单一持有者以字段 / 构造参数跨族引用，且持有者只用到少量方法：

| 目标 | 类别 | 基线 refs | 持有者（族） | 调用面 |
|---|---|---|---|---|
| `NavMapManager` | process-shared | 2 | `BattleMapNpcManager`（InBattle） | `getNavMap(Integer)` |
| `GateServerManager` | process-shared | 2 | `BattleMessageOutbound`（InBattle） | `getGateServer(int)` |
| `SceneFunctionSwitchManager` | process-shared | 2 | `BattleSpawnSystem`（InBattle） | `isMonsterEnabled/isAltarEnabled/isSolderEnabled` |
| `HeroAutoAttackService` | battle-owned | 1 | `AiBehaviorService`（Process，经 `BattleAiNodeDeps` getter） | `resolveNormalAttackSkillId` |
| `PlayerBindingTable` | battle-owned | 2 | `PlayerRegistry`（Process） | `allOf/unbind/bind/find/resolveByHero/setObserver/isObserver/setAiRobot/isAiRobot` |

内存模拟（把 6 个持有者的字段 / 构造参数类型替换为 5 个无契约窄接口后重跑
`cross_refs()` / `evaluate()`）：`refs=205 targets=66`，只产生 5 条 `STALE`，
无 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE` / `STALE_COUNTS`。

可达路径实证：
- `ProcessSingletonModule` 已用 `@Provides @Singleton` 暴露 `NavMapManager` /
  `GateServerManager` / `SceneFunctionSwitchManager`，同一模块补窄接口 provider
  不改变图的作用域层级；
- `BattleContextModule` 已有 `BattlePlayerLookup` 等 `@BattleScope` 窄接口绑定范式，
  `PlayerBindingTable` 由图构造且 `@BattleScope`，可补同类绑定；
- `BattleAiNodeDeps` 是 `@Getter` 的 `final` 只读承载者（J10-1 已只读化），
  `@Inject` 构造参数保持具体类不变、只把字段改成窄接口，Dagger binding 不变；
- 无契约窄接口不进 `family_of()`，因此 `cross_refs()` 既不把它当持有者，
  也不把它当跨族目标；`check_layer_hygiene.py` 的 J2 / J5 对 `*Access` / `*Lookup`
  后缀及非 Service/Controller 实现类均不命中。

## Decisions

### D1 每个目标一个无契约窄接口，只声明持有者实际调用的方法

`NavMapLookup`、`GateServerLookup`、`SceneFunctionSwitchLookup`、
`HeroAutoAttackAccess`、`PlayerBindingAccess` 各自一文件一主体（热更形态），
不声明任何 `Process*` / `InBattle*` / `TcpSession*` 契约，
由 5 个具名承载者 `implements`。接口方法签名与实现类逐字一致，
SHALL NOT 借机加宽 API 或改变语义（ISP / LoD）。

### D2 编译期图补齐绑定，持有者只换字段 / 构造参数类型

- `ProcessSingletonModule`：`provideNavMapLookup` / `provideGateServerLookup` /
  `provideSceneFunctionSwitchLookup`，参数取同名具体管理器（与既有 provider 同图节点）。
- `BattleContextModule`：`providePlayerBindingAccess(PlayerBindingTable)`，`@BattleScope`。
- `BattleAiNodeDeps` 字段与 `@Getter` 返回类型改 `HeroAutoAttackAccess`；
  `AiBehaviorService` 字段改 `HeroAutoAttackAccess`；`BattleMapNpcManager` /
  `BattleMessageOutbound` / `BattleSpawnSystem` / `PlayerRegistry` 的字段与
  `@Inject` 构造参数改对应窄接口，方法体逐字不变。
- 测试夹具直接 `new` 具体类传入，因具体类实现窄接口而无需改动。

### D3 销 5 条基线与口径

`cross_scope_dependency_allowlist.txt` 删除 5 行（34 → 29），
`GameUnit|11|4|owner-thread-writable` 与其它 28 条保持原样。
`evaluate()` 对已无跨族引用的条目报 `STALE`，销项后
`refs=205 targets=66 allowlist=29 violations=0`。
主 spec `cross-scope-di-immutability` 新增 S15（窄接口收口可回归）。

### D4 门禁口径

第 3 步 12 条、第 4 步 `points` / `compliant` 只增不减、第 13 步 8 条、
第 15 / 16 / 17 / 18 / 19 步计数零变化，全 19 步 exit=0；
全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 5 个新窄接口 + 5 处 `implements` + 4 个新 provider + 6 个持有者类型替换后，
  第 14 步先如实报 5 条 `STALE`，销项后 `refs=205 targets=66 allowlist=29 violations=0`；
  与内存模拟逐项一致，未出现 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=12`、第 4 步
  `points=393 compliant=310`、第 6 步 `changes=14`（P6 report 模式不阻断）、
  第 11 / 15 / 16 / 17 / 18 / 19 步零违规。
- Spotless 首轮对 5 个新接口与 `BattleContextModule` 报格式违规，
  `mvnw.cmd -q spotless:apply` 后 `test-compile` exit=0（Dagger 图完整），
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S15，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向且收窄到调用面、不改变线程归属、
窄接口一文件一主体、基线只减不增。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。
