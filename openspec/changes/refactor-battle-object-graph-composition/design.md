## Context

装配现状：`BattleSession` 用字段初始化器 `new XxxService(this)` 装配约 25 个战斗级 service，
另有 10 个进程级配置单例由 `BattleSessionRuntimeFactory` 通过 setter 覆盖（每个字段都有一个
`new XxxConfigManager()` 兜底默认值，属于 A2 违例）。

依赖图实测（36 节点 / 约 90 边）：现状 224 个环全部经过 `BattleSession`；
移除指向 `BattleSession` 的边后为 DAG。因此本 change 的核心不是「解环」，
而是「把 `this` 换成显式依赖」，环会随之消失。

## Goal / Non-Goal

- Goal：战斗对象图由编译期校验的装配替代战斗根对象的字段初始化装配；运行时动态对象由战斗级工厂创建。
- Non-Goal：不拆分 `GameUnit`（3723 行）/ `SightSystem`（2860 行）/ `BattleSession`（2322 行）自身的体积；
  不迁移进程级单例到新容器（仍由 Spring 持有）；不改变战斗的线程模型。

## Decisions

### D1 · 进程级单例留 Spring，经显式桥接进战斗图

`SpringBridgeModule` 一次性接收 Spring 容器里的进程级单例，逐条暴露给战斗图。
需要桥接的对象（10 个配置管理器 + `NavigationService` + `EnhancedBattleSessionManager` +
`BattleFinishProtectConfig`）全部已核实为 `@Component` / `@Service` / `@Configuration`。
战斗 service 需要它们时走正常构造器注入。

由此带来的附加收益：`BattleSession` 上那 10 个 `new XxxConfigManager()` 兜底字段与对应 setter
将一并消失——配置改为构造期必填，缺失即装配失败，不再静默使用未加载的配置实例。

### D2 · 战斗图的每场入参用图实例绑定传入

`BattleSession` 现有 3 个构造参数（`battleId` / `battleName` / `miniBattleObjNum`）与 3 个回调接口
（`BattleMessageProcessor` / `BattleOutbound` / `BattleUnicastOutbound`）改为图实例绑定，
由 `BattleSessionRuntimeFactory` 在每场战斗创建时传入。

### D3 · 五个「回调战斗根对象」的类改为依赖抽取出的战斗级对象

有 5 个类不是取状态而是真的要回调战斗根对象：

| 类 | 回调内容 | 处置 |
|---|---|---|
| `BattleThreadGateHelper` | `shouldEnqueueToBattleThread` 等 3 个方法引用 | 抽取战斗级线程上下文对象，helper 与战斗根对象都依赖它 |
| `BattleActorRuntime` | 驱动 tick | 抽取 tick 分发对象（持有各 phase 系统），actor 与战斗根对象都依赖它 |
| `BattleLifecycleCoordinator` | 生命周期回调 | 抽取战斗生命周期状态对象 |
| `BattleMovementAppService` | 持有整个 `BattleSession` | 改注入线程上下文 + 玩家运行态 + `NavigationService` |
| `BattleEffectChainFacade` | `shouldEnqueueToBattleThread` | 同 `BattleThreadGateHelper` |

这 3 个新对象是本 change 唯一必须新增的结构，且都有现成雏形（`BattleInbox`、`BattleActorRuntime`、
`BattleThreadGateHelper` 本身）。

### D4 · 运行时动态对象走战斗级工厂，不用构造器注入

`GameUnit` / `AIController` / `Skill` / 各 effect / `BuffInstance` / `PassiveSkillInstance` 在运行时
带运行时参数（caster、target、坐标、配置）创建，构造器注入不适用。采用按领域划分的战斗级工厂：
单位工厂、AI 工厂、技能工厂、效果工厂。工厂本身在图内、依赖由构造器注入，
对外暴露带运行时参数的创建方法。

### D5 · 运行时对象持有的战斗级引用收窄为窄接口

C++ `CSSGameUnit` 构造器本身就带 `CSSBattle *pBattle`（`SSGameUnit.h:57`），所以单位持有战斗级引用
是 C++ 原生的，不应消除；要收窄的是**类型**——从具体战斗根类收成「单位实际需要的那组能力」的窄接口。
按目录统计，运行时对象需要的战斗能力集中在通知、空间查询、被动、单位表四类。

### D6 · 测试侧提供统一入口

现有 203 处 `new BattleSession(battleId, name)` 收口到一个测试侧入口，
避免每个测试文件各自拼装对象图。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。装配职责从战斗根对象剥离，它只剩消息路由、门禁、生命周期编排。 |
| 2 | OCP | 触及并改善。新增战斗级 service 不改装配代码，只加绑定。 |
| 3 | LSP | 不涉及。 |
| 4 | DIP | 触及并改善。构造器注入替代「`new` 具体类 + 持有整个根对象」；运行时对象依赖窄接口。 |
| 5 | ISP | 触及并改善。运行时对象不再被迫看到整个战斗根对象的 250 个方法。 |
| 6 | LoD | 触及并改善。消除 `session.getXxx().getYyy()` 跨层链。 |
| 7 | CARP | 不涉及。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。装配代码全部移出；保留门禁与单行委托。 |
| 9 | A2 禁止 `getInstance()` / 手写单例 | 满足且改善。10 个 `new XxxConfigManager()` 兜底消失；进程级单例仍只由 Spring 持有；不引入 `getInstance()` 桥接。 |
| 10 | A3 `VirtualExecutors` | 不涉及。线程模型不变，`BattleActorRuntime` 的长期虚拟线程按既有例外保留。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯重构）。单位持有战斗级引用这一形态与 C++ `SSGameUnit.h:57` 一致，予以保留。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。只读 `cpp_lastwar` 作为形态依据，无写入。 |

## 落点（按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 战斗图装配（根组件 / 子组件 / 桥接模块） | `scene-server/.../battle/di/` | 新增装配层，不属 model / world / system / service，单独成包以便整体替换 |
| 战斗级线程上下文 / tick 分发 / 生命周期状态 | `battle/manager/` | 属「线程边界」与「phase 编排」，白名单内 |
| 运行时对象工厂（单位 / AI / 技能 / 效果） | `gameobject/factory/`、`ai/`、`skill/`、`effect/` | 跟随被创建对象的领域归属 |
| 运行时对象持有的窄接口 | `battle/world/` 或 `gameobject/api/` | 属「运行态与数据模型」的对外契约 |
| `BattleSessionRuntimeFactory` | `battle/manager/` | 退化为持有图工厂的薄壳，目录不变 |

## Risks

- **R1** 注解处理器：`scene-server/pom.xml` 已显式声明 `annotationProcessorPaths` 且当前只含 Lombok，
  新增处理器 SHALL 显式登记。已核实 battle / sight / gameobject 仅 1 个 model 用 Lombok 构造器，顺序冲突风险低。
- **R2** 回调类改造：D3 的 5 个类改错会导致门禁失效或 tick 停摆，需逐个跑 `BattleActorRuntimeTest` /
  `BattleLifecycleCoordinatorTest` 验证。
- **R3** 203 处测试改造：收口入口设计不当会让测试可读性下降，需保证单场战斗的构造仍是单行。
- **R4** 分阶段推进：每完成一批 service 的构造器改造即跑定向测试，禁止一次性全量改造后统一验证。

