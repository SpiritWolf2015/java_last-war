# Design（剩余 3 条 scene 装配边逐工厂子图化）

## Context（实证）

第十八批收口 2 条消息服务装配边后，剩余 16 条中 assembly 3 条，全部在
`SceneServiceConfiguration` / `SceneRuntimeConfiguration`。逐条核对构造参数
在第 4 步 `classify()` 中的形态：

| 构造边 | 参数 | 第 4 步锚点形态 |
|---|---|---|
| `SceneRuntimeConfiguration\|EnhancedBattleSessionManager` | `BattleSessionRegistry`、`BattleSessionRuntimeFactory`、`UserNetRegistry`、`GateServerManager` | 3 个 `Process*` 契约 + 1 个 `Factory` 装配类豁免 |
| `SceneServiceConfiguration\|BattleService` | `BattlePhaseDurationConfig`、`HeroBirthConfigManager`、`EnhancedBattleSessionManager`、`GateServerManager`、`BattleHeroTypeAssigner`、`UnitConfigManager` | 5 个 `Process*` 契约 + `BattleHeroTypeAssigner` 无契约且非装配类 |
| `SceneServiceConfiguration\|BattleEntryAppService` | `BattleService`、`BattlePhaseDurationConfig`、`EnhancedBattleSessionManager`、`BattleReconnectAssembler` | 3 个 `Process*` 契约 + 1 个 `Assembler` 装配类豁免 |

`ASSEMBLY_NAME_MARKERS` 含 `Factory` / `Assembler`，`is_assembly()` 对
`BattleSessionRuntimeFactory` 与 `BattleReconnectAssembler` 直接豁免；
`BattleHeroTypeAssigner` 不匹配任何 marker，是本批唯一需处理的无契约具体类。

## Decisions

### D1 唯一无契约参数抽窄接口

按第十七批 `SceneNettyServerAccess` 先例与 A2 / DIP，抽
`BattleHeroTypeAssignAccess`（仅 `int[] assign(long, List<BattleUserInfo>, Integer)`，
即 `BattleService` 实际调用的三参重载），`BattleHeroTypeAssigner` 实现它，
`BattleService` 的字段与构造参数改按窄接口依赖。接口锚点在第 4 步走
`is_interface()` 豁免，SHALL NOT 给 `battle/entry/` 下的具体类补 `Process*`
契约（`scope_of()` 判 battle，会新增契约作用域错位并触发
`CONTRACT_SCOPE_CHANGED`），也 SHALL NOT 加 `di_contract_allowlist.txt`。

`BattleHeroTypeAssignerWiringTest` 的 `getConstructor(...)` 反射断言 SHALL
同步把第 5 个参数改为 `BattleHeroTypeAssignAccess.class`（实测不改会报
`NoSuchMethodException`）；工厂方法的 `getMethod(...)` 断言仍用具体类，
因方法签名零改动。其余 `assertSame` / 反射设值测试断言的是字段**值**
为同一分配器实例，传入具体类实例在窄接口下仍成立。

### D2 三个逐工厂子图

- 新建 `EnhancedBattleSessionManagerComponent` / `BattleServiceComponent` /
  `BattleEntryAppServiceComponent`，各以 `@Component.Builder` 的
  `@BindsInstance` 绑定原工厂方法的全部参数，provision 对应类型；
  静态 `create(...)` 参数与原方法签名逐字对齐。
- 三个被构造类的有参构造补 `@Inject`，注释按单轨目标态订正为
  「由编译期子图经 `@BindsInstance` 绑定的运行期依赖构造注入」；
  `BattleService` / `BattleEntryAppService` 的无参兼容构造不变。
- `SceneRuntimeConfiguration` 1 个、`SceneServiceConfiguration` 2 个工厂方法
  改 `create(...).xxx()` 转发，方法签名零改动，`SceneRuntimeBootstrap`
  调用链与注入顺序零改动。`BattleEntryAppServiceComponent` 绑定的是同一次
  装配产生的 `BattleService`，SHALL NOT 由图另造第二套。

沿用第十八批 D1 的判定：Dagger 要求 `@BindsInstance` 方法在 `build()` 前
全部调用，逐工厂独立子图是最小表达，SHALL NOT 合并大组件。

### D3 门禁口径

- 第 4 步：`points=354 compliant=292 exempt=62 allowlisted=0 violations=0`
  （新增 3 个豁免锚点：1 个接口 + 2 个装配类），
  `di_contract_allowlist.txt` 仍为空。
- 第 18 步：hits 与 allowlist 同降 3 条（16 → 13），assembly 分类清零，
  无 `UNDECLARED_DI_NEW` / `STALE`；`RUNTIME_OWNER_CREATIONS`（22）/
  `NAMED_ASSEMBLY_FACTORIES`（4）与具名真红、S19 计数锁零改动。
- 编译期图由 `mvnw.cmd -pl scene-server -am test-compile` 的 Dagger
  注解处理器校验三个子图的绑定与 `@Inject` 构造器可解析。

### D4 后续路径

剩余 13 条全部为 runtime-owner：`GameUnitQueryService` 6 条静态兜底与
`BattleUnitMovementService|AStarPathFinder` 互相牵连，需一并做调用链迁移；
`RobotBtUtil` 2 条需先改行为树节点配置表获取链；
`DamageEffect|DamageService` 需经访问回退服务逐级下传；
`GoodsSlotTable|HeroGoodsSlotService`、`SightSystem|SightNotifyService`、
`BattlePlayerRuntimeService|PlayerRegistry` 等跨族边按 J10 只读化或
不新增跨族字段的形态收口。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：窄接口依赖、子图只承担构造、基线只减不增、
新文件一主体且仅含 `@Component.Builder` 精确例外。不新增 Spring 注解、
不新增业务单例、不改 BattleSession、不改消息 ID / 线格式、不动只读外部源码；
新增构造器注解与图组件属 P1 / P6 结构变更，发布走停服更新，不作 hotfix patch。
