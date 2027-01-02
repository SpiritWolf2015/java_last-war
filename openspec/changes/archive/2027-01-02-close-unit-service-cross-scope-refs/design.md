# Design（三个单位逻辑 service 具名派生窄接口收口）

## Context（实证）

J10-9 后第 14 步 `refs=186 targets=60 allowlist=23 violations=0`。
三个 service 的跨族引用集中在 3 个战斗内承载者：

| 目标 | 类别 | 基线 refs | 持有者 | 调用面 |
|---|---|---|---|---|
| `BattleUnitCombatService` | process-shared | 6 | `BattleUnitCapabilityGatewayImpl`、`BattleUnitAccessFallbackService`、`BattlePartialCapabilityGatewayImpl` | 经 `BattleCombatAccess`（46 个 public 方法） |
| `BattleUnitMovementService` | process-shared | 4 | 前两个承载者 | 经 `BattleMovementAccess`（13 个 public 方法） |
| `BattleUnitBehaviorService` | process-shared | 4 | 前两个承载者 | 经 `BattleUnitBehaviorAccess`（42 个 public 方法） |

`BattleCapabilityModule` 已把三个能力接口绑定到 `BattleUnitCapabilityGatewayImpl`：
若直接把 gateway 的构造参数换成能力接口，Dagger 会出现
「provider 需要 gateway → gateway 需要同一接口」的自我注入环。
`BattleUnitAccessFallbackService.getCombatAccess(unit)` 等方法的返回类型
本就是这三个能力接口，service 本体已 `implements` 它们。

内存模拟（3 个承载者字段 / 构造参数改派生窄接口）：`refs=172 targets=57`，
只产 3 条 `STALE`，无 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE`。

## Decisions

### D1 具名派生窄接口，零新方法

三个 `ProcessUnit*Access` 分别 `extends` 既有能力接口，一文件一主体、
无三族契约声明；仅 `ProcessUnitCombatAccess` 补
`beginReliving` / `endReliving` 两个方法——实测
`BattlePartialCapabilityGatewayImpl` 用到它们但不属 `BattleCombatAccess`
调用面，签名与 service 本体逐字一致，其余两个派生接口零新方法。service 的 `implements` 由能力接口改为派生接口，
因继承关系仍实现原能力接口，84 个 gateway 委托方法、fallback 的返回值语义
与 `BattlePartialCapabilityGatewayImpl` 的 2 个调用逐字不变。

### D2 绑定到 service 本体，不经过 gateway

`BattleCapabilityModule` 补 3 个 `@BattleScope` provider，参数为具体 service
（@BattleScope，由图构造）。既有 `provideCombatAccess` 等指向 gateway 的绑定保持原样，
战斗层仍由 gateway 承接；新 provider 只服务于 3 个承载者的字段 / 构造参数，
编译期图无环。

### D3 销项与口径

`cross_scope_dependency_allowlist.txt` 23 → 20，
`GameUnit|11|4|owner-thread-writable` 与其余 19 条保持原样。
销项后 `refs=172 targets=57 allowlist=20 violations=0`；
主 spec 新增 S19，里程碑 tasks 进度同步。

### D4 门禁口径

第 3 步 11 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 首轮编译暴露 `BattlePartialCapabilityGatewayImpl` 使用的
  `beginReliving` / `endReliving` 不在 `BattleCombatAccess` 内，
  按实际调用面在 `ProcessUnitCombatAccess` 补这 2 个签名后
  `test-compile` exit=0，编译期 DI 图无环（3 个新 provider 只依赖 service 本体）。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=11`、
  第 4 步 `points=401 compliant=310`、
  第 14 步 `refs=172 targets=57 allowlist=20 violations=0`；
  全库 `mvnw.cmd -q test` exit=0；`openspec validate --changes --strict`
  与 `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S19，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向、LSP 由接口继承保证、
不新增文件主体之外的方法、基线只减不增。不新增 Spring 注解、
不改消息 ID / 线格式、不动只读外部源码与 5 个 `.proto`。
