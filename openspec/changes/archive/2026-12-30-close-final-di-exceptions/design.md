# Design（剩余 4 条运行期兜底归位编译期图）

## Context（实证）

第二十三批收口后第 18 步实测 `scanned=1500 hits=4 allowlist=4 violations=0`：

| 构造边 | 被构造类型契约 | 现状 |
|---|---|---|
| `ai/robot/RobotBtUtil.java new UnitConfigManager` | `ProcessDao` | 无 session 时 `new` 一份空配置 |
| `ai/robot/RobotBtUtil.java new SkillConfigManager` | `ProcessDao` | 无 session 时 `new` 一份空配置 |
| `battle/system/SightSystem.java new SightNotifyService` | `ProcessService` | `@Inject` 构造里 `new SightNotifyService(outbound, this)` |
| `battle/world/BattlePlayerRuntimeService.java new PlayerRegistry` | `ProcessDao` | `@Inject` 构造里 `new PlayerRegistry(table)` |

1. **配置调用点分布**：`RobotBtUtil.unitConfigOf` / `skillConfigOf` 共 21 处，
   分布在 14 个生产文件（`ai/robot/` 行为树节点与 `RobotInAttackRangeConditionFallbackRange`）。
   其中 10 个节点构造已收 `BattleAiNodeDeps deps`，4 个只有 `String name` / `int[] params`
   （`RobotHasCpToBuyItemCondition`、`RobotHasItemToBuyCondition`、`RobotHaveSkillByTypeCondition`、
   `RobotSkillTypeCheckCondition`），创建点都在 `RobotAiConfigManager.createCondition(cfg, deps)`，
   deps 已在该方法上可用。实验：把两个 `new` 兜底直接改为 `null`，
   `mvnw.cmd -q -pl scene-server -am test -DskipTests=false` exit=0，
   证明没有测试依赖「无 session 时 new 一份空配置」这条路径；但节点直接对返回值调
   getter，生产路径 SHALL NOT 以「简单回落 `null`」替代可达配置，因此按
   第二十三批 D3/D4 形态先建实例可达路径（夹具不接图、两者都不可达时才返回 null）。
2. **第 14 步计数封版**：`cross_scope_dependency_allowlist.txt` 实测
   `UnitConfigManager|4`、`SkillConfigManager|4`、`PlayerRegistry|5`、
   `SightNotifyService|1`、`SightSystem|2`、`BattleAiNodeDeps|1`，均为只减不增登记。
   `cross_refs()` 只按**字段与构造参数**统计跨族引用（`field` / `ctor` 各计一条），
   方法参数、后置 bind、无契约接口的字段都不进判据。因此新增
   `UnitConfigManager` / `SkillConfigManager` / `PlayerRegistry` 的字段或 `@Inject`
   构造参数会立刻报 `REFS_INCREASE`，SHALL NOT 靠抬高基线放行。
3. **无契约窄接口是唯一合规通道**：`BattleConfigLookup` 是纯接口（10 个配置 getter），
   实现者 `BattleConfigLookupImpl` 由 `BattleContextModule.provideConfigLookup` 以
   `@BattleScope` 提供，其 10 个字段已经是进程级配置单例，与 `BattleSession` 取到的是
   同一批实例（design 第三批结论）。`collect_infos()` 只收录声明三族契约的类型，
   `BattleConfigLookup` 不在 `cross_refs` 的 target 集合，字段与构造参数均不新增计数。
4. **两条 battle 内构造边必须避开图环**：`SightNotifyService` 构造需要 `SightSystem`，
   `SightSystem` 又要 `SightNotifyService`；`PlayerRegistry` 构造需要 `PlayerBindingTable`
   （`@BattleScope` 图节点），而 `BattleContextModule` 的两个 provider 目前都从
   `BattlePlayerRuntimeService.getPlayerRegistry()` 取实例。
   `BattleGraphInitializer` 已有 6 处后置 bind 先例（`bindCombatService` /
   `bindAccessFallback` / `bindDamageService` 等），且自身不声明三族契约，
   其构造参数不进第 14 步判据，是解环与承载者接线的合规位置。
5. `check_di_contract_coverage.py` 对 `@Inject` 构造点按**契约族**推作用域：
   `PlayerRegistry`（`ProcessDao`）与 `SightNotifyService`（`ProcessService`）都判 process，
   与其 `implements` 一致，补 `@Inject @BattleScope` 不会报 `scope-mismatch`；
   `BattlePlayerRuntimeService` / `SightSystem` 的 `@Inject` 构造参数形态变化不改锚点类型。

## Decisions

### D1 `PlayerRegistry` 由图构造，后置 bind 保持跨族计数

`PlayerRegistry` 的 `(PlayerBindingTable table)` 构造补 `@Inject @BattleScope`；
`BattlePlayerRuntimeService` 保留 `playerRegistry` 字段（改为非 `final`）与
`getPlayerRegistry()`，新增 `bindPlayerRegistry(...)`，构造里不再 `new`；
`BattleContextModule.providePlayerRegistry` 改为直接接收并返回图内 `PlayerRegistry`，
`providePlayerLookup` 同步改用图内实例。`BattleGraphInitializer` 的 `@Inject` 构造
加 `PlayerRegistry` 参数并在构造体 bind。
`PlayerRegistry|5` 的 5 条引用（`BattlePlayerRuntimeService` 1 条字段、
`RobotAiSystem` 2 条、`BattleWorldLifecycleService` 2 条）零变化。

### D2 `SightNotifyService` 由图构造，`SightSystem` 后置 bind 解环

`SightNotifyService` 的 `(BattleOutboundGateway, SightSystem)` 构造补
`@Inject @BattleScope`，`sightSystem` 字段保持；`SightSystem` 的
`sightNotifyService` 字段改非 `final` 并新增 `bindSightNotifyService(...)`，
构造里不再 `new`。`BattleGraphInitializer` 的 `@Inject` 构造加 `SightNotifyService`
参数并调用 `graphSightSystem.bindSightNotifyService(...)`。图内依赖方向为
`SightNotifyService → SightSystem`（单向），`SightSystem` 不反向依赖
`SightNotifyService` 的构造，Dagger 无环。`SightNotifyService|1` 与
`SightSystem|2` 计数零变化。

### D3 行为树节点配置经 `BattleAiNodeDeps` 下传 `BattleConfigLookup`

`BattleAiNodeDeps` 新增 `BattleConfigLookup configLookup` 字段与 `@Inject` 构造参数
（Lombok `@Getter` 生成 `getConfigLookup()`）。14 个节点/工具各自持有
`BattleConfigLookup` 字段（静态工具 `RobotInAttackRangeConditionFallbackRange` 与
`RobotHasSelfAltarCondition.isAltarBuilding` 改由方法参数接收），把 21 处
`RobotBtUtil.unitConfigOf(unit)` / `skillConfigOf(unit)` 改为传入本场
`configLookup` 的二参形式。

**实施订正**：初版 D3 曾计划删掉 `RobotBtUtil` 两个方法、让节点直接调用
`configLookup.getXxxConfig()`；实测那样会丢掉「优先取 unit 所属 session」的既有
语义，且 21 处调用点里有静态工具与静态方法无法读实例字段。故保留两个方法，
改为 `unitConfigOf(GameUnit, BattleConfigLookup)` /
`skillConfigOf(GameUnit, BattleConfigLookup)`，内部
`configLookupOf(unit, fallback)` 仍 `session != null ? session : fallback`，
两个 `new` 兜底退场。因 `fallback` 是本场 L0 承载者持有的进程级单例，
与历史在 session 非空时逐字等价，无 session 时由图内承载者提供真实配置而非空壳。

### D4 4 个无 deps 节点与测试夹具同步收口

`RobotAiConfigManager.createCondition` 给 4 个节点创建点补 `deps` 参数；
4 个节点构造补 `BattleAiNodeDeps deps` 并存 `configLookup`；
`RobotNodeDeps.create()` 补第 10 个构造参数（夹具不接编译期图，传 `null`），
5 处测试构造改为经该夹具取 deps。Context 实验已实证「无 session 且无 fallback
时返回 null」不触发任何测试失败：这些节点在到达配置访问前均有 session 非空保护，
或调用方已判空。测试代码不进第 18 步 `java_files()`（`src/main/java` 限定）与
`check_di_contract_coverage.py --enforce-no-new` 判定面。

### D5 基线销项与形态守恒

4 条 `runtime-owner` 基线全部销项（4 → 0），`RUNTIME_OWNER_CREATIONS` 保持
22 条、`NAMED_ASSEMBLY_FACTORIES` 保持 4 条、`DiSingleTrackContractTest` 的
S13 / S19 计数锁与 `--self-test` 具名真红零改动。此后 `evaluate()` 在
空基线下即纯全量硬门禁，由 M2-6 承接脚本形态与执行点同步。

### D6 实施结论（实测）

- 第 18 步 `scanned=1500 hits=0 allowlist=0 violations=0`，销掉的 4 条全为
  `runtime-owner`；`RUNTIME_OWNER_CREATIONS`（22 条）与
  `NAMED_ASSEMBLY_FACTORIES`（4 条）零变化，S13 / S19 计数锁与 `--self-test`
  具名真红未改。
- 第 14 步 `refs=159 targets=55 allowlist=45 violations=0`（计数零变化）；
  第 4 步 `points=356 compliant=294 exempt=62 violations=0`；
  第 3 步 16 条 / 第 13 步 8 条 / 第 15、16、17 步全绿，全 18 步 exit=0。
- 第 6 步结构 diff 报 24 处 P1（字段 / 方法签名 / 构造器形态），report 模式不阻断；
  按 3.2 本次发布 SHALL 走停服更新，不作 hotfix patch。
- Checkstyle 首轮 5 条行宽违规（4 个生产文件 + 1 个测试文件）已按 120 行宽折行清零。
- 语义锁同步：`BattleContextGraphAcyclicTest.playerLookupBindsToServiceOwnedRegistry`
  原断言锁定「provider 收 `BattlePlayerRuntimeService`」，随 D1 的图构造形态
  改为锁定「provider 收 `PlayerRegistry`」并新增 `bindPlayerRegistry` 形态断言；
  运行时 `assertSame(...getPlayerRegistry(), ...getPlayerRegistry())` 保持原样通过。
- 全库 `mvnw.cmd -q test` exit=0（0 失败 / 0 错误），
  5 个 `.proto` 与只读外部源码零改动。
  一次与 `check_all.py` 并发跑 Maven 导致 `common` 出现 36 个
  `NoClassDefFoundError`（target 竞态），独占重跑后归零，非代码缺陷。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖沿编译期图单向、后置 bind 不新增跨族字段、
配置访问收口到本场承载者、不新增文件主体。不新增 Spring 注解、不新增业务单例、
不改 `BattleSession`、不改消息 ID / 线格式、不动只读外部源码；
构造器与字段形态变化属 P1 / P6 结构变更，发布 SHALL 走停服更新，不作 hotfix patch。
