# Design（战斗消息服务装配边逐工厂子图化）

## Context（实证）

第十七批用 `@Component.Builder` + `@BindsInstance` 收口 2 条连接器装配边后，
剩余 18 条中 assembly 5 条。逐条核对 `SceneServiceConfiguration` 的 4 条与
`SceneRuntimeConfiguration` 的 1 条，先收口依赖形态最干净、方法参数已覆盖
全部构造依赖的 2 条：

| 构造边 | 构造参数 | 参数契约 |
|---|---|---|
| `SceneServiceConfiguration\|BattleMessageService` | `EnhancedBattleSessionManager`、`GateServerManager`、`BattlePhaseDurationConfig`、`ServerConnectionManager` | 四者均声明 `Process*` 契约 |
| `SceneServiceConfiguration\|BattleMessageRoutingService` | `BattleMessageParser`、`BattleMessageService` | 两者均声明 `ProcessService` |

`SceneRuntimeBootstrap.start()` 按固定顺序调用这两个工厂方法并传入
`start()` 内构造的进程级对象；这些对象是装配期运行期值，主 spec S14 明确
SHALL 经 `@BindsInstance` 提供。两个被构造类都保留「无参构造 + 有参构造」
双形态，有参构造的类注释原写「SHALL NOT 由 Dagger 图构造」，属早期装配形态，
本批按单轨目标态订正。

## Decisions

### D1 逐工厂方法建独立子图

- 新建 `BattleMessageServiceComponent`：Builder 以 4 个 `@BindsInstance`
  绑定上述运行期依赖，provision `BattleMessageService`；
  静态 `create(...)` 接收与原工厂方法完全相同的 4 个参数。
- 新建 `BattleMessageRoutingServiceComponent`：Builder 绑定
  `BattleMessageParser` 与 `BattleMessageService`，provision
  `BattleMessageRoutingService`；静态 `create(...)` 参数同原方法。
- 两个被构造类的有参构造补 `@Inject`，无参构造与字段形态逐字不变；
  `SceneServiceConfiguration` 的 4 个 / 2 个参数方法签名零改动，
  只把 `new` 换成 `create(...).xxx()`，`SceneRuntimeBootstrap` 调用链零改动。

`@Singleton @Component` 下每个 `create(...)` 只 provision 一次，与原
「每次工厂调用 `new` 一份」语义一致；`BattleMessageRoutingServiceComponent`
绑定的是同一次装配产生的 `BattleMessageService` 实例，SHALL NOT 由图另造第二套。
不采用「一个组件绑定全部 5 个工厂方法参数」的形态：Dagger 要求
`@BindsInstance` 方法在 `build()` 前全部调用，逐工厂独立子图才是最小表达。

### D2 第 4 步锚点形态

6 个 `binds@` 锚点全部是声明 `Process*` 契约的本工程类，
`classify()` 按契约族判 process 合规，SHALL NOT 触发第十七批实证过的
`no-layer-contract`（该批因此抽了 `SceneNettyServerAccess` 窄接口）。
实测 `points=351 compliant=292 exempt=59 violations=0`，
`di_contract_allowlist.txt` 仍为空；两个 `inject@` 锚点替换原 `new@` 锚点，
构造点总数守恒。

### D3 门禁口径

- 第 18 步：hits 与 allowlist 同降 2 条（18 → 16），无 `UNDECLARED_DI_NEW` /
  `STALE`；`RUNTIME_OWNER_CREATIONS`（22）/ `NAMED_ASSEMBLY_FACTORIES`（4）
  与具名真红、S19 计数锁零改动。
- 编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 的 Dagger 注解处理器
  校验两个子图的绑定与 `@Inject` 构造器可解析。

### D4 后续路径

剩余 16 条：`SceneServiceConfiguration` 2 条（`BattleEntryAppService` /
`BattleService`）与 `SceneRuntimeConfiguration` 1 条的参数含无契约具体类
（`BattleReconnectAssembler` / `BattleHeroTypeAssigner` /
`BattleSessionRuntimeFactory`），SHALL 先按第十七批 D2 抽窄接口或论证
`@BindsInstance` 的合规形态；`GameUnitQueryService` 6 条静态兜底与
`BattleUnitMovementService|AStarPathFinder` 需一并做调用链迁移；
`RobotBtUtil` 2 条、`DamageEffect|DamageService`、
`GoodsSlotTable|HeroGoodsSlotService`、D 类跨族 2 条按既有子批形态收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：子图只承担构造、工厂签名稳定、基线只减不增、
新文件一主体且仅含 `@Component.Builder` 精确例外。不新增 Spring 注解、
不新增业务单例、不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
新增构造器注解与图组件属 P1 / P6 结构变更，发布走停服更新，不作 hotfix patch。
