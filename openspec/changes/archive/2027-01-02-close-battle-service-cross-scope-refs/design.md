# Design（BattleService 编排入口收口）

## Context（实证）

J10-10 后第 14 步 `refs=172 targets=57 allowlist=20 violations=0`。
`BattleService`（`ProcessService`）的 6 条跨族引用：

| 持有者（InBattle） | 形态 | 调用面 |
|---|---|---|
| `BattlePhaseAppService` | field + ctor | `getPlayerBattleStats` / `markPlayerLoadComplete` / `selectHero` / `selectRunePage` / `trySelectHero` |
| `BattlePlayerStateMessageService` | field + ctor | 上述 5 个加 `handlePlayerDisconnection` / `finishBattleById` |
| `BattleCombatAppService` | field + ctor | 零使用（源码无 `battleService.` 调用） |

`ProcessSingletonModule` 已用 `@Provides @Singleton` 暴露 `BattleService`，
并已有 `BattlePhaseTickSink` 绑定到同一实例的范式。
内存模拟（两个持有者换窄接口 + 删死字段）：`refs=166 targets=56`，
只产 `STALE BattleService`，无新增违规。

## Decisions

### D1 一个窄接口承接 7 个编排入口

`BattleServiceAccess` 声明 7 个实际调用的方法，签名与 `BattleService` 逐字一致，
`BattleService` 追加 `implements`，`ProcessSingletonModule` 补
`provideBattleServiceAccess(BattleService)`（与 `BattlePhaseTickSink` 同一实例）。
不新造重复的编排接口，不改任何方法体。

### D2 零使用字段直接删除

`BattleCombatAppService` 的字段 `battleService` 无任何调用点，
SHALL 直接删除字段 / 构造参数 / 赋值，SHALL NOT 为它换一个窄接口类型保留空依赖；
`BattleCombatAppServiceTargetingTest` 的 1 处构造实参同步去掉。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 20 → 19，
销项后 `refs=166 targets=56 allowlist=19 violations=0`；
主 spec 新增 S20，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论与语义锁同步（实测）

- 销项后 17 处 `*ContractTest` 的「J10 计数 SHALL 保持 6」锁会因
  `BattleService|6|0|` 条目消失而真红；全部改为
  `assertFalse(scope.contains("BattleService|"))`，即「回添条目 SHALL FAIL」，
  锁强度不放宽。
- 删死字段后 `BattleCombatAppService` 出现连续三个空行触发
  Checkstyle `RegexpMultilineCheck` warning（硬门禁），清理后
  `checkstyle:check` exit=0。
- 全 19 步 exit=0（第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=402 compliant=310`、
  第 14 步 `refs=166 targets=56 allowlist=19 violations=0`）；
  全库 `mvnw.cmd -q test` exit=0；
  `openspec validate --changes --strict` / `--specs` 通过。
- 主 spec `cross-scope-di-immutability` 新增 S20，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖按调用面收窄、无死依赖残留、
同一 DI 实例、基线只减不增。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。
