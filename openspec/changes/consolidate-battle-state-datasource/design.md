# Design

## Context

动机见 `proposal.md`。当前形态（2026-12-10 实测）：

- 32 个 `battle/` 包下文件各自 `new HashMap/ArrayList/HashSet`；`UnitRegistry` 3 个 Map、`PlayerRegistry` 4 个 Map、`BattlePlayerRuntimeService.heroRuntimes`、`BattleRuntimeState`、`BattleRuntimeContext`、`RobotSkillMemory`、`DefaultSightRegistryCenter` 与各类 `*State` / `*Manager` 各持一份状态。
- `UnitRegistry.java:59` 的 `getUnitsMap()` 把可写 `Map<Long, GameUnit>` 交给 14 处生产调用点；`getUnit` 74 处、`getAllUnits` 26 处。写入侧 353 处实体 setter 调用分布在 21 个 `src/main` 文件，`GameUnitUtils` 有 112 个方法以 `GameUnit` 为参数。
- `GameUnit` 类型出现 1713 次 / 211 个 `src/main` 文件，其中 1054 行是参数/返回/字段类型；`GameUnit` 89 + `GameObject` 17 + `Hero` 47 + `NPC` 11 个字段构成 getter 上界。
- `BattleCapabilityBundle`（`InBattleService`，17 个能力域窄接口）是能力聚合者；`BattleContextModule` / `BattleSessionModule` 以 `@BattleScope` 逐个 `@Provides` L0 叶子对象。
- 10 个 `config/*ConfigManager`（XML 只读、进程级）却声明 `InBattleDao`；`scene-server/pom.xml:38-41` 显式 exclusion 掉 Caffeine 等可选持久化依赖。
- 归档 `2026-11-06-battle-scoped-message-routing` 的 Change 2 即为「内存状态仓储 / 收口变更入口（dao 层）」，`layer-class-mapping.md:33` 已登记「新增状态仓储 | Change 2 新建并实现 | `battle/world/`」。
- 约束：A10 一文件一主体且禁 lambda / 方法引用 / 匿名类 / 任何 switch；`check_hotswap_shape.py --all` 全量硬门禁；`check_thread_ownership_no_lock.py` 要求 battle 运行态普通 Map 零额外同步；`check_layer_hygiene.py` J1~J5 纯全量硬门禁；`check_di_contract_coverage.py` 的 `BUSINESS_SUFFIXES` 现为 `Service/Dao/Registry/Manager/Facade/Repository/Coordinator`。

## Goals / Non-Goals

**Goals:**

- 建立每场战斗唯一的数据源：唯一持有实体引用、唯一收口注册/注销、唯一对外给出只读视图。
- 业务侧只持主键，写入经以主键定位的具名更新函数，读取经按能力域分组的只读视图；编译期不可见实体状态写入能力。
- 保持「存引用、改完即生效、无需写回」的存储语义，且不引入淘汰、过期、锁或并发容器。
- 让上述边界成为可回归门禁（J6 / J7 + DI 构造点覆盖），并同步规则文档、config、工作流与 agent 检查表。

**Non-Goals:**

- 不改战斗语义、线格式、数值、tick 时序、command 通道与线程模型。
- 不重排 `BattleSession` 职责、不拆分 `BattleCapabilityBundle` 本身（其 `GameUnit#battleSession` 反向引用留后续 change，见 Risks）。
- 不把 XML 只读配置管理器移出 `InBattleDao`；`config/*ConfigManager` 契约归位按用户决定留后续 change。
- 不引入 Caffeine、持久化 DAO、Spring 容器注解、`getInstance()`、ThreadLocal 或跨战斗反查表。
- 不做全库 `GameUnit` 具体类型签名替换；只读视图只在数据源出口处引入。
- 不做热更 patch 兼容（P1/P6 结构变更按停服更新发布）。

## Decisions

### D1 · 具名表 + 门面，普通内存表存引用

`BattleDataSource` 门面（`InBattleDao`）只做路由、只读查询与注册/注销；各 `*Table`（`InBattleDao`）以普通 `HashMap<Long, 实体>` 持有同类实体引用，并提供具名 `updateXxx(long id, ...)` 方法。门面与表同为 `@BattleScope`，跨战斗不共享。

- 为什么存引用：service 改完即生效、无需 `save`；与 4.1.1 贫血 pojo 的 Lombok setter 契合；现有 `getUnit` / `getAllUnits` 本就返回引用，迁移面最小。
- 为什么不用 Caffeine：`CaffeineCacheService.get()` 在值是 String 时走 `objectMapper.readValue` 返回**新对象**，与「改完即生效」相反；构造即带 `maximumSize` / `expireAfterWrite` / `expireAfterAccess`，淘汰等于静默丢战斗状态；内部并发结构与《线程归属与零额外加锁规则》冲突；`scene-server` 还显式排除了该依赖。
- 否决 `Map<Class<?>, Map<Long, InBattlePojo>>` 单表分桶：需 unchecked cast、Dagger 注入点类型擦除、门禁难以判定层次。
- 否决全局 `Map<battleId, ...>`：`BattleRuntimeContext` 明确两场战斗 objguid 允许重复，全局表撞 A9 / `battle-layer-isolation-gate`。

### D2 · 写入经表类具名方法，不接受函数式参数

`UnitTable.updateVitals(long id, int hp, int mp, reason)` 这类「主键 + 内聚字段组」的具名方法承接全部写入；调用点改造形如 `unit.setX(v)` → `unitTable.updateX(id, v)`。

- 为什么不用 `update(id, unit -> ...)`：H2 全量硬门禁禁 lambda / 方法引用，H1 禁匿名类。
- 否决字段枚举 + 值形态：值类型擦除到 Object、枚举须与 pojo 字段同步、H3 禁 switch 后只能 if-else 分发。
- 否决具名变更命令类：按字段组收敛仍需 20~30 个类文件，命令模式离 DB 手感最远。
- 门面不放 update 方法，避免变成 100+ 方法的上帝类；表类单方法短，不撞 2000 / 200 有效行规模规范。

### D3 · 极小身份契约 + 按能力域分组的只读视图

`InBattleEntity` 角色接口（**非四层契约**）只声明 `long getId()`；主键字段统一命名 `id` 并由 Lombok `@Getter` 生成访问器，因此 pojo 源码零手写方法、4.1.1 门禁自然放行（`GameObject` 已有 `objectId` + `@Getter`，可保留既有字段并按适配器提供 `id` 语义，SHALL NOT 新增手写方法）。

业务 getter 分散到一组只读视图接口（如 `UnitVitalsView` / `UnitPositionView` / `UnitCombatView`，每个 5~15 个 getter），沿用 4.1「层间能力方法由角色子接口承载」与既有 19 个能力域窄接口的模式。

- 为什么不用单一 `InBattleEntity` 承载全部 getter：164 个 getter 直接撞 ISP，且 211 文件 / 1054 行签名替换远超分批粒度。
- 视图是接口视图不是快照拷贝：门面 `find` / `allOf` 返回视图接口，`@Setter` 对 service 编译期不可见；已取回的视图在更新后立即反映新值。
- 不做全库 `GameUnit` 签名替换，只在门面出口引入视图；`GameUnitUtils` 的 112 个方法按视图分组在后续批次渐进收敛。

### D4 · 实体之间只存主键

实体字段 SHALL NOT 以其它实体类型为类型；跨实体引用只存 `long` 主键，取值经门面按主键解析。`GameUnit.java:113` 的 `private GameUnit currentTarget` 是现存反例（同类里 `lockedTargetObjGuid` 已是 long 正确形态），由 J6 判据拦住回潮。

### D5 · 门禁落点：J6 / J7 与 DI 后缀

- `check_layer_hygiene.py` 增加 J6（实体类字段类型 ∈ 实体类型集合）与 J7（controller / service 层源码出现实体 setter 调用）。实体类型集合取「声明 `InBattleEntity` 的类」；setter 名集合由实体字段名按 Lombok 规则推导（Lombok 生成的 setter 在源码不可见，判据必须基于调用点与字段名，而非方法声明）。两者均为纯全量硬门禁，`--self-test` 各补一组真红。
- `check_di_contract_coverage.py` 的 `BUSINESS_SUFFIXES` 补 `Table`，使新增表类构造点被捕获并要求声明 `InBattleDao`；作用域按模块与包路径反推为战斗内。
- `LayerHygieneContractTest` 锁定 J6 / J7 接线；`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项同步。

**批 2 实施补记（用户决策 2026-12-10）**：接入身份契约前实测 J7 按 setter 名命中 231 处，其中 100 处是 `GameUnitUtils.setXxx` 静态工具误报；逐个给 15 个类注入数据源会牵动 139 处构造点。用户选择「精确化 + 能力域提供者注入」，故 J7 收敛为「身份契约直接声明者的字段名 + 声明为实体类型的接收者」，J6 收敛为 spec 文本的「声明身份契约的类」；`UnitTable` 由 `BattleContextModule` 提供、经 `BattleAssembler` 绑定 `BattleCapabilityBundle`，`UnitCapabilityProvider#getUnitTable` 与 `GameUnitUtils#getUnitTable` 提供取用途径，避开构造点改造。`GameUnitUtils.updateXxx` 在表未命中时回退直接写，保证实体接入数据源（批次 4 收口 `UnitRegistry`）之前行为逐字不变；该回退属渐进过渡，由 design 的后续批次登记，不视为 J7 违规。

### D6 · 配置管理器与能力聚合器保持不动

`config/*ConfigManager` 契约归位与 `GameUnit#battleSession` 反向引用都另开 change。后者在归档 `eliminate-pojo-service-backrefs` D2 已实测：438 处生产 + 693 处测试调用点、202 文件，ThreadLocal / 按 objGuid 归属表方案全量测试 176 失败，属显式化多批次改造，本 change 不承接。

### 新类落点对照（`BattleSession拆分开发规则.md` 4.1）

| 新文件 | 目录 | 契约 | 落点依据 |
|---|---|---|---|
| `InBattleEntity.java` | `battle/layer/` | 角色接口，非四层契约 | 与四个空标记契约同包，表达「能进数据源」的身份，不声明层次 |
| `BattleDataSource.java` | `battle/world/` | `InBattleDao` | dao 行「`battle/world/*Registry`、状态仓储」；门面只做状态访问 |
| `UnitTable.java`（及后续 `*Table.java`） | `battle/world/` | `InBattleDao` | 同上，具名内存表属 dao 层状态仓储 |
| `UnitVitalsView.java` 等只读视图 | `battle/world/` | 能力域窄接口（无层次契约） | 4.1 允许角色子接口承载能力方法，与既有 19 个窄接口同落点 |
| `UnitTableTest` / `BattleDataSourceTest` / `LayerHygieneJ6J7Test` | `scene-server/src/test/` | — | 单测不入四层契约（`src/test` 不受门禁扫描） |

每个 `.java` 恰好一个顶层类型，无 lambda / 匿名类 / 嵌套类型 / switch（A10）；新增表类 SHALL 声明 `InBattleDao` 以满足 J2/J3 与 DI 覆盖率。

## Architecture Principles Compliance

| # | 状态 | 说明 |
|---|---|---|
| 1 SRP | 满足 | 门面只做路由与只读查询，表类只做一类实体的状态访问与具名更新，视图只暴露读取 |
| 2 OCP | 满足 | 新增实体类型 = 新增表类 + 视图 + provider，不改门面既有方法体 |
| 3 LSP | 不涉及 | 不新增子类替换关系；`Hero` / `NPC` 继承体系不改 |
| 4 DIP | 满足 | service 依赖门面与只读视图接口，不依赖表类或实体具体类型 |
| 5 ISP | 满足 | 身份契约只声明 `getId()`；视图按能力域拆窄，不做万能接口（D3 否决单接口） |
| 6 LoD | 满足 | service 只持主键与视图，不经实体穿透到战斗根对象 |
| 7 CARP | 满足 | 组合注入而非继承 |
| 8 A1 | 满足 | `BattleSession` 不承接任何新逻辑，只保留既有装配 getter 与单行委托 |
| 9 A2 | 满足 | 门面与表由 `@BattleScope` 编译期图提供，无 `getInstance()` / 静态单例 / Spring 注解；XML 配置只在启动期读 |
| 10 A3 | 不涉及 | 不新增虚拟线程 / 异步任务，沿用 `BattleActorRuntime` 单虚拟线程 |
| 11 A4 | 不涉及 | 不触碰服务发现与配置兜底 |
| 12 A5 | 不涉及 | 不触碰消息路由归属 |
| 13 A6 | 满足 | 无 C++ 语义移植、无照抄死代码；刻意偏离见 proposal Impact |
| 14 A7 | 满足 | 主键沿用 `objGuid`（建筑=配置 `objIdx`、动态=战斗内序号）、`playerGuid`，不加 battleId 前缀；两场允许同值 |
| 15 A8 | 不涉及 | 不改线格式与序列化格式 |
| 16 A9 | 满足 | `cpp_lastwar` / `unity_lastwar` 保持只读；不新增跨战斗全局反查结构 |
| 17 A10 | 满足 | 新文件一文件一主体，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / switch（D2 否决函数式 update） |
| 18 A10 | 满足 | 新增接口与方法属日常结构变更，按停服更新发布，不走 patch；`HOTSWAP_PATCH_MODE` 下由结构 diff 审查阻断 |
| 19 A10 / 4.1.2 | 满足 | 新类声明恰好一个契约、后缀与层次一致、无 `static final` 常量混入、无 `transient`；J6/J7 作为新增判据接入同一硬门禁 |
| 20 A10 / 规模规范 | 满足 | 门面与表类均在 2000 有效行 / 200 有效行方法以内；`update` 方法短小，不新增基线 |

## Risks / Trade-offs

- [Lombok 生成的 setter 在源码不可见，J7 无法按方法声明判定] → 判据基于实体字段名推导 setter 名，扫描 controller/service 层的 `.setXxx(` 调用点；`--self-test` 真红覆盖「注入一处调用即失败」。
- [353 处写入调用点 + 114 处查询入口 + `GameUnitUtils` 112 个方法参数，批次量大] → 按内聚字段组逐批改造，每批独立定向回归与单独本地 commit；门面出口先只给只读视图，避免一次性全库签名替换。
- [只读视图接口数量偏多] → 按能力域分组（约 10 个），沿用既有窄接口模式，换取 ISP 与编译期不可见写入能力。
- [`GameUnit#battleSession` 仍是 pojo 持有 service 聚合实例] → 登记后续 change，本轮不动（D6）；归档已实测其显式化改造为多批次。
- [状态收口后旧 `getUnitsMap()` 可写视图删除会牵动测试 mock] → 门面 `allOf` 返回只读 Collection 视图，测试改 mock 视图接口；每批同步结构锁断言。
- [新增 `*Table` 后缀不被 DI 覆盖率门禁捕获] → D5 补 `BUSINESS_SUFFIXES` 与 S11 场景；未被捕获即门禁自测失败。
- [整表清空时机与 `BattleLifecycleCoordinator` 现有清理顺序不一致] → 门面提供显式清空入口，由既有生命周期协调器在原有清理点调用，不改 tick 时序。

## Migration Plan

按 4 批推进，每批独立跑定向测试与 `python scripts/ci/check_all.py`，单独本地 commit，change 保持活动直到全部批次完成才同步主 spec 并归档：

1. **骨架**：`InBattleEntity` + `BattleDataSource` 门面 + 首个 `UnitTable` + 首个只读视图 + J6/J7 判据与真红自测 + `BUSINESS_SUFFIXES` 补 `Table` + 规则文档 / config / 工作流 / agent 检查表 / 架构原则检查项同步；零存量调用点改动。
2. **变更入口收口与身份契约接入**（按用户决策调整）：J7 精确化到「身份契约直接声明者 + 实体类型接收者」（排除 `*Utils` 静态工具、非实体接收者与继承子类自有字段）；`UnitTable` 挂到 `BattleCapabilityBundle` / `UnitCapabilityProvider` 避免 139 处构造点改造；落 65 个具名更新入口并一次性改造 131 处实体实例写；最后 `GameUnit` 接入身份契约、`currentTarget` 改 long 主键使 J6/J7 生效。
3. **数据所有权收口**（按用户决策调整）：`UnitRegistry` 删除自有 `units` Map 并委托 `UnitTable`，使表成为本场唯一持有单位实体引用的存储；`getUnitsMap()` 改只读 Map 视图消除可写泄漏；补 `PlayerBindingTable` 与 `BattleIsolationContractTest`。实测 125 处查询入口中 65 处赋值需要 `GameUnit` 完整能力、15 处传给 `Map<Long, GameUnit>` 参数，故调用点改用能力域视图另开后续 change，不在本批降级 spec 语义。
4. **收口与验证**：删除 `getUnitsMap()` 可写视图泄漏、整表清空接入生命周期协调器、全量回归与门禁复核。

回滚：每批都是独立本地 commit（不 push），回滚到上一批 commit 即可；门面与表类为 `@BattleScope` 新对象，删除后既有 `UnitRegistry` / `PlayerRegistry` 路径未变，无运行期数据迁移。

## Open Questions

无。存储形态、update 形态、读写边界与批次范围已由用户逐项确认；`config/*ConfigManager` 契约归位明确留后续 change。
