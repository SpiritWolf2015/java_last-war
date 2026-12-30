# Design（两个连接器装配边按 S14 子图化）

## Context（实证）

剩余 20 条中 assembly 8 条，按第八批 `wire-connection-manager-di-single-track`
与第十一批 `wire-central-business-di-single-track` 已验证的形态
（`@Component.Builder` + `@BindsInstance` + `@Inject` 有参构造 + 配置类 provision 转发）
逐条核对，先收口 2 条角色专属 / 启动期值构造边：

| 构造边 | 构造参数 | 判定 |
|---|---|---|
| `GateServerConfiguration\|GateServerConnector` | `@Named("gateConnectionManager") ServerConnectionManager` | 构造已带 `@Named`，补 `@Inject` 即可由子图绑定 |
| `SceneRuntimeBootstrap\|SceneCfgSyncService` | `@Named("sceneConnectionManager")` 连接管理器、`SceneNettyServer`、2 个 `int`、2 个 `String` 启动期值 | 同类运行期值 SHALL 以 `@Named` 对称限定 |

两者都是「按服务器角色 / 启动配置值构造的进程级对象」，主 spec S14 明确
「运行期值（数据源、配置值、角色专属连接管理器）SHALL 经 `@BindsInstance` 提供」，
第七批修订 S19 时已把这类排除在 `RUNTIME_OWNER_CREATIONS` 之外，
SHALL NOT 混入有限具名例外集合。

## Decisions

### D1 Gate 连接器子图

- 新建 `GateConnectorComponent`（`@Singleton @Component`）：`@Component.Builder`
  以 `@BindsInstance` 绑定 `@Named(GateConnectionManagerConfig.BEAN_NAME)`
  `ServerConnectionManager` 与 `ServiceDiscovery`，provision
  `GateServerConnector`，静态 `create(connectionManager, serviceDiscovery)`
  供显式工厂转发。
- `GateServerConnector` 继承的 `NacosAwareConnector` 有
  `@Inject protected ServiceDiscovery serviceDiscovery`，Dagger 对 `@Inject`
  构造的类会做成员注入，实测缺 binding 时报 `[Dagger/MissingBinding]`；
  因此子图 SHALL 绑定同一 `ServiceDiscovery` 实例。`GateRuntimeBootstrap`
  在调用工厂前已由 `configureClients(config)` 设置该客户端，后续
  `GateServerConnector.configure(...)` 仍以同一实例覆盖，语义逐字不变。
- `GateServerConnector` 既有 `(ServerConnectionManager)` 构造器补 `@Inject`，
  `@Named` 限定符与构造逻辑逐字不变。
- `GateServerConfiguration.gateServerConnector(...)` 增加 `ServiceDiscovery`
  参数并改为 `GateConnectorComponent.create(...).gateServerConnector()`；
  `GateRuntimeBootstrap` 调用点传入同一服务发现客户端，
  `configure(...)` 调用链与配置值来源零改动。

### D2 配置同步服务子图与限定符对称

- `SceneCfgSyncService` 的 6 参构造补 `@Inject`，并为两个 `int` / 两个 `String`
  加 `@Named("sceneServerId")` / `@Named("sceneBindHost")` /
  `@Named("sceneServerPort")` / `@Named("sceneServerPassword")`，
  与第十一批 `MatchAiFillWaitConfig` 的两个 `@Named` int 同形态。
  `SceneCfgSyncServiceTest` 直接 `new` 的调用点签名不变（注解不改签名）。
- 新建 `SceneCfgSyncComponent`：`@Component.Builder` 以 6 个 `@BindsInstance`
  方法对称绑定上述限定符 + Netty 服务器窄接口，
  provision `SceneCfgSyncService`，静态 `create(...)` 收口 6 个启动期值来源。
- **窄接口约束**：第 4 步 `classify()` 对本工程具体类且无作用域契约的
  `binds@` 锚点报 `no-layer-contract`（`SceneNettyServer` 实测命中）。
  本批按 A2 / DIP 抽 `SceneNettyServerAccess`（仅
  `MessageHandlerManager getHandlerManager()`），`SceneNettyServer` 实现它，
  `SceneCfgSyncService` 的字段与构造参数、子图 Builder 绑定均改用该接口；
  接口类型在第 4 步走 `is_interface()` 豁免，SHALL NOT 给具体类补契约声明
  （会新增契约作用域错位）或把文件加进 `di_contract_allowlist.txt`。
  `SceneCfgSyncServiceTest` 直接 `new` 的调用点签名不变。
- `SceneRuntimeBootstrap.start()` 里的 `new SceneCfgSyncService(...)` 改为
  `SceneCfgSyncComponent.create(...).sceneCfgSyncService()`；
  `ssid` / `host` / `port` / `password` 仍由同一 `ServerConfig` 快照读取，
  默认值与构造顺序不变。

### D3 门禁口径

- 第 4 步：新增 `inject@GateServerConnector` / `inject@SceneCfgSyncService`
  两个构造点均为 `ProcessService` / process 合规；6 个 `binds@` 锚点走
  接口 / 原语 / 外部类型豁免（实测 `points=351 compliant=292 exempt=59
  violations=0`），`di_contract_allowlist.txt` 仍为空。
- 第 18 步：hits 与 allowlist 同降 2 条（20 → 18），无 `UNDECLARED_DI_NEW` /
  `STALE`；`RUNTIME_OWNER_CREATIONS`（22）/ `NAMED_ASSEMBLY_FACTORIES`（4）
  与具名真红、S19 计数锁零改动。
- `mvnw.cmd -pl scene-server,gate-server -am test-compile` 由 Dagger 注解处理器
  校验两个子图的绑定与 `@Inject` 构造器可解析。

### D4 后续路径

剩余 18 条全在 scene：assembly 6 条（scene 显式工厂的有参构造边）需按本批形态
逐个子图化或论证时序约束；`GameUnitQueryService` 6 条静态兜底与
`BattleUnitMovementService|AStarPathFinder` 互相牵连，需一并做调用链迁移；
`RobotBtUtil` 2 条、`DamageEffect|DamageService`、`GoodsSlotTable|HeroGoodsSlotService`
与 D 类跨族 2 条按既有子批形态收口，SHALL NOT 靠扩有限具名例外绕过。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：子图只承担构造、限定符对称、基线只减不增、
新文件一主体且仅含 `@Component.Builder` 精确例外。不新增 Spring 注解、
不新增业务单例、不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
新增构造器注解与图组件属 P1 / P6 结构变更，发布走停服更新，不作 hotfix patch。
