# Design（PlayerRegistry 多持有者窄接口收口）

## Context（实证）

J10-8 后第 14 步 `refs=191 targets=61 allowlist=24 violations=0`，第 3 步
`declared=404 allowlist=11`。`PlayerRegistry` 的 5 条跨族引用：

| 持有者 | 形态 | 调用面 |
|---|---|---|
| `BattlePlayerRuntimeService` | field + ctor 后置绑定 | `getPlayerRegistry()` 转发 |
| `BattleWorldLifecycleService` | field + ctor | `getPlayerToHeroObjGuidMap()` |
| `RobotAiSystem` | field + ctor | `getPlayerHeroObjGuid` / `resolvePlayerGuidByHeroObjGuid` / `isAiRobot` / `setAiRobot` |

`BattlePlayerLookup` 已由 `PlayerRegistry` 实现、`BattleContextModule.providePlayerLookup`
已绑定，覆盖前两个持有者与 84 处 `getPlayerRegistry().getPlayerToHeroObjGuidMap()` 调用。
第三个持有者需要 AI 标记读写，SHALL NOT 把写方法塞进「只读」窄接口。

内存模拟（3 个持有者按调用面换窄接口）：`refs=186 targets=60`，只产
`STALE PlayerRegistry`，无 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE`。

## Decisions

### D1 复用只读窄接口 + 按调用面补一个专用窄接口

`PlayerAiRobotAccess extends BattlePlayerLookup`，只补
`isAiRobot` / `setAiRobot` 两个方法；由 `PlayerRegistry` 实现，
`BattleContextModule` 补 `@BattleScope` provider
（与既有 `providePlayerLookup` 同一实例）。`BattlePlayerLookup` 的只读语义
与 Javadoc 中「写入能力不在本接口内」的约定保持不变；
三个持有者、门面与后置绑定参数统一用 `PlayerAiRobotAccess`，
使 84 处 `getPlayerToHeroObjGuidMap()` 调用与 `RobotAiSystemTest` 的
构造实参都能直接编译（源码零改动）。

### D2 门面返回类型同步换型

`BattlePlayerRuntimeService.getPlayerRegistry()` 与 `BattleSession.getPlayerRegistry()`
返回类型改 `BattlePlayerLookup`；84 处调用只使用接口已声明的
`getPlayerToHeroObjGuidMap()`，源码逐字不变。
`BattleGraphInitializer` 传入具体 `PlayerRegistry` 实例的后置绑定点无需改动。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 24 → 23，
销项后 `refs=186 targets=60 allowlist=23 violations=0`；
主 spec 新增 S18，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 首轮编译暴露 `RobotAiSystemTest` 把 `session.getPlayerRegistry()` 传给
  `PlayerAiRobotAccess` 参数时的向下转型问题；把 `PlayerAiRobotAccess` 改为
  `extends BattlePlayerLookup`（只补 2 个 AI 标记方法）、三个持有者与门面统一
  用该接口后 `test-compile` exit=0，84 处调用点与测试构造点源码零改动。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=398 compliant=310`、
  第 14 步 `refs=186 targets=60 allowlist=23 violations=0`；
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S18，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：按 ISP 划分调用面、只读与写入能力不混用、
编译期图绑定同一实例、基线只减不增。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
