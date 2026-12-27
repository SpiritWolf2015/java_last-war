# Design（里程碑 B / M2-3 图装配链论证）

## Context（实证）

第 18 步 DI 单轨基线剩 195 条，其中 central-server / scene-server 的 `assembly` 共 80 条：

| 文件 | 条数 |
|---|---|
| `CentralRuntimeBootstrap` | 41 |
| `SceneConfigManagerConfiguration` | 14 |
| `SceneRuntimeConfiguration` | 5 |
| `SceneServiceConfiguration` | 5 |
| `CentralServiceConfiguration` | 4 |
| `SceneRuntimeBootstrap` | 4 |
| `SceneMiscConfiguration` | 4 |
| `CentralProcessGraphEntry` | 1 |
| `BattleAiFactory` / `GridNavMapFactory` | 各 1 |

80 条中 46 条无参构造、34 条有参构造；仅 5 个被构造类已有 `@Inject`。

图装配链现状（seed 过渡态）：
- `CentralProcessGraphEntry.initializeGraph()` 把 4 个启动壳构造的对象打包成
  `CentralProcessSingletonSeed`，经 `@BindsInstance` 进 `DaggerCentralRootComponent`；
  `CentralSingletonModule` 的 5 个 `@Provides` 只是 `seed.getXxx()` 转发。
- scene 侧同构：`SceneRuntimeBootstrap` 用 6 个 `Scene*Configuration` 显式工厂构造
  45 个进程级对象，`SceneGraphEntryConfiguration.processGraphEntry(...)` 的 20 个参数
  进入 `ProcessGraphEntry`，再打包成 `ProcessSingletonSeed`（18 字段），
  `ProcessSingletonModule` 的 20 个 `@Provides` 逐条转发。
- `ProcessSingletonModule` 类注释已写明「批次 8 各模块接入图后，可逐步把字段改为由图的
  `@Inject` 构造直接提供」——里程碑 B 正是这批退场。

## Decisions

### D1 目标态形态：seed 转发 → `@Inject` 构造

`check_di_single_track.py` 按 `(源文件, 被构造类型)` 检出 `new <Type>(` 词法，
`@Provides` 方法体内手写 `new` 仍会被检出，因此销项 SHALL 从源码删除这些构造：
给被构造类加 `@Inject` 构造器 + `@Singleton`，删除 seed 字段与转发 `@Provides`，
启动壳 / 图入口改从编译期图根组件 provision 方法取实例。
SHALL NOT 靠扩 `NAMED_ASSEMBLY_FACTORIES`（M2-2 S13 明确只减不增）绕过。

### D2 依赖解析边界

`@Inject` 构造器的参数 SHALL 在图内可解析：
- 图内其它 `@Inject` 契约类 → 自动解析；
- `JdbcTemplate` / `ConfigPayloadCodec` / `int`、`String` 配置值 / 角色专属
  `ServerConnectionManager` 等运行期值 → 由 `@BindsInstance` seed 字段或
  `@Provides` 提供（这些类型不声明三族契约，不进第 18 步判定面）。

### D3 分批（按依赖复杂度递增）

| 子批 | 范围 |
|---|---|
| M2-3a | `SceneConfigManagerConfiguration` 14 个配置管理器（11 无参 + 3 个仅依赖 `ConfigPayloadCodec`），验证 Dagger 图消化 `@Inject` 构造的可行性 |
| M2-3b | scene 其余 20 条（含 `SceneRuntimeBootstrap` 4 条、2 个动态工厂） |
| M2-3c | central 46 条（`CentralRuntimeBootstrap` 41 + `CentralServiceConfiguration` 4 + `CentralProcessGraphEntry` 1） |

### D4 风险与语义锁

- Dagger 图只校验可达 binding；`@Inject` 类的依赖缺失会在编译期报错，
  SHALL 按 `BattleGraphInitializer` 后置 bind 先例解环，SHALL NOT 用 setter 绕行。
- `check_di_contract_coverage.py` 第 4 步、`DiContractCoverageContractTest`、
  `SceneConstructorInjectionTest` 等计数 / 形态断言 SHALL 同步。
- 显式工厂类删除方法后，`SceneRuntimeBootstrap` / `CentralRuntimeBootstrap` 的调用点
  SHALL 改为从图根组件 provision 方法取，保持启动顺序不变。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足；不新增 Spring 注解、不新增业务单例、不改消息 ID / 线格式、
不动只读外部源码。检查项按 `openspec/architecture-principles.md` 走查。
