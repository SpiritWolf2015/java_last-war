# Design（视野通知与会话管理器双向跨族引用收口）

## Context（实证）

J10-6 后第 14 步 `refs=205 targets=66 allowlist=29 violations=0`，第 3 步
`declared=404 allowlist=12`，全 19 步 exit=0。三个目标的跨族引用形态：

| 目标 | 类别 | 基线 refs | 持有者（族） | 调用面 |
|---|---|---|---|---|
| `EnhancedBattleSessionManager` | process-shared | 4 | `BattleMessageOutbound`（InBattle）、`MoveRejectStateSyncService`（InBattle） | 各 1 个方法：`queryUserNetSnapshot` / `broadcastToBattle` |
| `SightNotifyService` | process-shared | 1 | `SightSystem`（InBattle） | 23 个通知入口（含 `SightContext` 转发） |
| `SightSystem` | battle-owned | 2 | `SightNotifyService`（Process） | 2 个绑定子对象补发入口 |

`SightNotifyService` 与 `SightSystem` 互为跨族引用，且 `SightSystem` 通过装配期
`bindSightNotifyService` 后置绑定避免构造图成环；`SightNotifyService` 的
`@Inject` 构造参数含 `SightSystem`，后者由 `@BattleScope` 图构造。
内存模拟（4 个持有者改窄接口类型）：`refs=198 targets=63`，只产 3 条 `STALE`，
无 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE` / `STALE_COUNTS`。

可达路径实证：
- `ProcessSingletonModule` 已有 `provideEnhancedBattleSessionManager(seed)`，
  同模块补两个 `@Singleton` 窄接口 provider 不改变作用域层级；
- `BattleCapabilityModule` 已有「窄接口 → 本场 service」的 `@BattleScope` 绑定范式；
  `SightNotifyTargetAccess` 的 provider 只依赖 `SightSystem`，而 `SightSystem`
  的 `@Inject` 构造器不依赖 `SightNotifyService`（后置绑定），不形成 Dagger 环；
- `SightContext.getSightNotifyService()` 的 8 个 SightObject 调用点只用
  `sendXxxAppear/Disappear` 系列方法，全部落在 `SightNotifyAccess` 的 23 个入口内。

## Decisions

### D1 四个无契约窄接口，按调用面切分

`UserNetSnapshotLookup`（1 方法）与 `BattleBroadcastAccess`（1 方法）按 ISP 各自承接
一个持有者；`SightNotifyAccess` 覆盖 `SightNotifyService` 全部 23 个通知入口，
`SightNotifyTargetAccess` 覆盖 2 个补发入口。四个接口均一文件一主体、
不声明任何三族契约，方法签名与实现类逐字一致。

### D2 编译期图与装配期绑定同步换型

- `ProcessSingletonModule`：`provideUserNetSnapshotLookup` / `provideBattleBroadcastAccess`。
- `BattleCapabilityModule`：`provideSightNotifyAccess` / `provideSightNotifyTargetAccess`。
- `SightSystem` 的字段、`bindSightNotifyService` 参数与 `getSightNotifyService` 返回类型
  改 `SightNotifyAccess`；`SightContext.getSightNotifyService()` 同步；
  `BattleGraphInitializer` 传入具体 `SightNotifyService` 实例的装配点无需改动。
- `SightNotifyService` 的字段与 `@Inject` 构造参数改 `SightNotifyTargetAccess`；
  两个场景服持有者的字段 / 构造参数改对应窄接口，方法体逐字不变。

### D3 销 3 条基线

`cross_scope_dependency_allowlist.txt` 29 → 26，
`GameUnit|11|4|owner-thread-writable` 与其余 25 条保持原样。
销项后 `refs=198 targets=63 allowlist=26 violations=0`；
主 spec `cross-scope-di-immutability` 新增 S16。

### D4 门禁口径

第 3 步 12 条、第 13 步 8 条、第 15 / 16 / 17 / 18 / 19 步计数零变化，
全 19 步 exit=0；全库 `mvnw.cmd -q test` exit=0；
`openspec validate --changes --strict` / `--specs` 通过。

### D5 实施结论（实测）

- 4 个新窄接口 + 3 处 `implements` + 4 个 provider + 6 处类型替换后，
  第 14 步先如实报 3 条 `STALE`，销项后 `refs=198 targets=63 allowlist=26 violations=0`，
  与内存模拟一致；`mvnw.cmd -q test-compile` exit=0 证明
  `SightNotifyTargetAccess` provider 与后置绑定未形成 Dagger 环。
- 全 19 步 exit=0：第 3 步 `declared=404 allowlist=12`、
  第 4 步 `points=397 compliant=310`、第 15 / 16 / 17 / 18 / 19 步零违规。
- Spotless 首轮对 4 个新接口与 2 个 module 报格式违规，
  `mvnw.cmd -q spotless:apply` 后复验通过；全库 `mvnw.cmd -q test` exit=0；
  `openspec validate --changes --strict` / `--specs` 通过（211 spec）。
- 主 spec `cross-scope-di-immutability` 新增 S16，里程碑 tasks 进度同步。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖单向且不改线程归属、窄接口按调用面隔离、
编译期图无环、基线只减不增。不新增 Spring 注解、不改消息 ID / 线格式、
不动只读外部源码与 5 个 `.proto`。
