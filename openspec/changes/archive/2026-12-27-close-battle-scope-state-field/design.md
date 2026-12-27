# Design

## Context

M1-3b 后 X2 基线 29 条（X2 7 条 / X3 22 条）。7 处字段实证：

| 字段 | 宿主 | 注入形态 |
|---|---|---|
| `BattleRuntimeState runtimeState` ×5 | 4 个 `@BattleScope` service + 1 个 coordinator | 4 处 `@Inject` 构造器，1 处 `BattleGraphInitializer.bindDependencies` 后置 bind |
| `BattleSeed seed` | `BattleHeartbeatTickSystem` | `@Inject` 构造器，`BattleSeed` 由 `@BindsInstance` 绑定 |
| `NavMapSnapshot snapshot` | `NavMapManager`（`ProcessService`） | 无参构造期一次性加载，装配点 `SceneRuntimeConfiguration.navMapManager()` |

`BattleContextModule.provideRuntimeState()` 用 `@Provides @BattleScope` 构造 pojo，
`BattleComponent.runtimeState()` 暴露给图外装配；`BattleGraphInitializer` 持 `runtimeState`
并用 `runtimeState.setBattleInfo(seed.getBattleInfo())` 在装配期发布战斗元数据。

## Decisions

### D1 战斗级运行态由 @BattleScope dao 独占

- `BattleRuntimeStateDao`（`battle/world`，`InBattleDao`，`@BattleScope` + `@Inject` 构造
  `BattleRuntimeState`）持有 pojo，提供具名 `query*` / `update*` 入口；
  方法名避开 `GLOBAL_LOOKUP_NAMES` 的 `currentbattle` 关键字（用 `queryBattleTimeMillis`）。
- `BattleSeedDao`（`battle/world`，`InBattleDao`，`@BattleScope` + `@Inject` 构造
  `BattleSeed`）持有 seed，`queryBattleInfo()` 返回本场战斗元数据。
- 两个 dao 由编译期 Dagger 图自动解析（图里已有 `BattleRuntimeState` / `BattleSeed` binding），
  SHALL NOT 由 `new` 产生、SHALL NOT 手写装配；`BattleContextModule` 与 `BattleComponent` 不动。
- 5 个上层类的字段与构造参数改为 dao 类型，使用点改为具名入口；
  `BattleLifecycleCoordinator.bindDependencies` 参数改 dao，`BattleGraphInitializer`
  加 `BattleRuntimeStateDao` 图入参并传给 bind 链；装配期 `runtimeState` 字段与
  `setBattleInfo` 发布动作保留在装配类（X2 只检 controller / service）。
- dao 的 public 方法返回同族 `BattleInfo` pojo，按 M1-2 D1 属合法同族数据源形态。

### D2 导航快照由 dao 具名入口发布不可变容器

- `NavMapSnapshotFactoryDao.queryByMapId(Map)` 内部构造 `NavMapSnapshot`（dao 拥有 pojo）
  并返回其 `ImmutableMap<Integer, GridNavMap>`；返回类型非 pojo，不触发 X1。
- `NavMapManager` 字段改为 `ImmutableMap<Integer, GridNavMap> byMapId`，
  查询与日志直接用 `byMapId.get(id)` / `byMapId.size()`；启动期一次性发布、运行期只读，
  与 4.1.3 J10 `readonly-snapshot` 和 M1-2 `UserNetSnapshot` 同构。
- `NavMapSnapshot` / `NavMapSnapshotService` 保留（后者仍有 `BattleLayerContractTest` 引用）。
- SHALL NOT 新增 ProcessDao 的 `new` 构造边（第 18 步基线只减不增）。

### D3 语义锁与基线

- `BattlePhaseContextAccessOwnershipContractTest.s2` 的心跳链断言由
  `seed.getBattleInfo()` 同步为 `seedDao.queryBattleInfo()`，保留真红能力。
- X2 基线条目销零，基线 29 → 22 条；第 17 步仍为只减不增基线形态（X3 存量留 M1-4~M1-6）。

### D4 Risks / Trade-offs

- @Inject 构造器参数变化由 Dagger 编译期校验；改动 SHALL NOT 触碰 `BattleComponent` /
  `BattleContextModule` 的图接口，避免扩大装配面。
- 不可变快照形态 SHALL NOT 被解读为「换字段类型绕过」：pojo 实例完全由 dao 构造与持有，
  service 只拿到 J10 认可的 `ImmutableMap` 只读快照。
- 新增 dao 为 @BattleScope 图对象，SHALL NOT 由 `new` 产生。

## Architecture Principles Compliance

1. A2 依赖方向：service 经 dao 具名入口读写，dao 独占 pojo，满足。
2. A4 单一职责：状态 dao 与快照 dao 各自独立成类（一文件一主体）。
3. A6 / A10：不引入函数式参数；Java 侧禁 lambda / 匿名类 / switch。
4. A1 / A3：不动 owner 线程与异步；@BattleScope 实例仍由图构造。
5. 检查项一至二十五按 `openspec/architecture-principles.md` 走查。
