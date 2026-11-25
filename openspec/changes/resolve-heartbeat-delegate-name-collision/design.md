## Context

归档 change `2026-11-25-align-cpp-battle-thread-ownership` 的收尾复核登记了一个越界发现：`scene-server` 全库存在两个同名 `HeartbeatTickDelegate`。本 change 对该发现做闭环处理。

2026-11-25 全库实证（Java 生产，`scene-server/src/main/java`）：

| 环节 | 落点 | 职责 |
|---|---|---|
| 触发 | `BattleActorRuntime.java:170` `tickDispatcher.dispatchHeartbeatTick(nowMillis)` | owner 线程累计到 100ms 触发一次 |
| 分发 | `BattleTickDispatcher.java:78` `heartbeatDelegate.accept(nowMillis)` | 调用装配期绑定的 `LongConsumer` |
| 一级委托 | `battle/di/HeartbeatTickDelegate.accept` → `session.processHeartbeatTick(nowMillis)` | 由 `BattleAssembler.java:193` 绑定 |
| 二级转接 | `BattleSession.java:2340-2341` `processHeartbeatTick` → `heartbeatTickDelegate.accept` | 单行委托 |
| 二级委托 | `battle/manager/HeartbeatTickDelegate.accept` → `system.tick(nowMillis)` | 由 `BattleSessionRuntimeFactory.java:192-193` 注入 |
| 阶段判定 | `BattleHeartbeatTickSystem.tick` → `BattleService.advanceBattlePhase` | 判定逻辑逐句保留 |

全库 `HeartbeatTickDelegate` 仅 8 处引用：2 个类定义（各含类名与构造器名）、`BattleAssembler:193` 与 `BattleSessionRuntimeFactory:193` 两处 `new`，以及 `BattleSession:1297` 的 `setHeartbeatTickDelegate` 方法名与 `BattleSession:216` 的 `heartbeatTickDelegate` 字段名（二者不是类名，语义不变）。测试零引用。两者均为「替代方法引用、符合 JVM 热更一文件一主体规范」的具名顶层 `LongConsumer` 适配器。

## Goals / Non-Goals

**Goals:**

- 消除两个不同职责的 `LongConsumer` 适配器共用同一简单名，使导包无需全限定名辨析。
- 保持 owner 线程 100ms 心跳委托链的行为、顺序与时序完全不变。
- 让两个类名各自体现委托目标，降低后续维护误读。

**Non-Goals:**

- 不删除任一个 delegate（两者都活跃，删任一个都会断链）。
- 不合并链路 / 不引入方法引用或 lambda（`BattleAssembler` 装配期拿不到 `battleService`，合并需调整装配顺序，回归风险高）。
- 不改 `BattleSession.setHeartbeatTickDelegate` 方法名与 `heartbeatTickDelegate` 字段名。
- 不改 `BattleTickDispatcher` / `BattleSessionRuntimeFactory` 的装配顺序、协议、线格式、配置与线程模型。
- 不改归档 change / 历史文档里的旧类名原文（按只增不改，仅追加勘误）。

## Decisions

**决策 1：不删类、不合并链路，改为按职责改名。**
理由：四维核查确认两类都活跃且串联在同一条链上，属不同环节（dispatcher → session、session → phase system），不是重复实现也不是死代码；按 `.codebuddy/rules/Java代码格式规范.md` 规则 31，跨包同名类四维核查有活跃使用即 SHALL NOT 删除。合并链路需要在装配期取得进程级 `battleService`，改动面与回归风险显著更大，且超出「解决同名」的目标范围。改名是达成目标的最小改动。

**决策 2：命名按「委托目标」区分。**
`battle/di` 版 → `SessionHeartbeatDelegate`（委托到本场 `BattleSession`）；`battle/manager` 版 → `BattlePhaseHeartbeatDelegate`（委托到本场阶段推进系统 `BattleHeartbeatTickSystem`）。两个新名互不同名、均为 UpperCamelCase、无拼音 / 无意义缩写（规则 17/21），且一眼可判链路位置。

**决策 3：保留 `setHeartbeatTickDelegate` 方法名与 `heartbeatTickDelegate` 字段名。**
它们描述的是「注入心跳阶段推进入口」这一职责，类型为 `LongConsumer`，与具体实现类解耦；改名后语义仍准确，SHALL NOT 为了「名字整齐」连带改动，避免扩大回归面。

**决策 4：知识库按只增不改追加勘误。**
`08` §31.2 / `details/01` §12.2 的「同名类辨析（坑点，导包须按全限定名）」是 2026-11-25 改名前的历史登记，按 ss 知识库只增不改惯例保留原文，另追加一条「已改名」勘误指明生效口径。归档 change 产物与审计报告里的旧类名同样按历史留档保留。本 change **无 C++ 语义变更**，按 `移植文档沉淀规则.md` 第 4 节不派 `doc-syncer`、不回写 C++ 服务器知识库。

## Risks / Trade-offs

- **[改名漏改会编译失败]** → 缓解：全库 Grep 旧类名 + `mvn -pl scene-server -am compile -DskipTests` + 全量回归兜底；两者都是编译期强类型引用，漏改无法静默通过。
- **[历史文档仍写旧类名]** → 缓解：只增不改追加勘误，明确「生效口径以勘误为准」，不删改旧原文。
- **[行为回归]** → 缓解：两个类的方法体都是单行委托、未改一行逻辑；串联链与 100ms 节拍不变；跑定向 + scene 全量 + 全量回归。
- **[权衡] 保留一个偏泛的方法名 `setHeartbeatTickDelegate`** → 该名字描述职责而非类型，语义准确，改动它只会扩大 diff，不改。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 两个类各只做一层委托，改名后职责边界更清晰 |
| 2 | 扩展而非修改（OCP） | 不触及 | 无扩展点变更 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构 |
| 4 | 依赖接口/抽象（DIP） | 触及 | 仍依赖 `LongConsumer` 抽象，未引入具体类型耦合 |
| 5 | 接口精简（ISP） | 不触及 | 仍只实现 `LongConsumer` 单一方法接口 |
| 6 | 跨层访问（LoD） | 不触及 | 委托关系不变 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承 / 组合变更 |
| 8 | `BattleSession` 只做门禁 + 单行委托（A1） | 不触及 | `processHeartbeatTick` 仍是单行委托 |
| 9 | 无 `static INSTANCE` / `getInstance()`（A2） | 不触及 | 不涉及单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | 不新起线程 |
| 11 | 不为服务发现/配置缺失加兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 不触及 | 纯 Java 命名治理，无 C++ 语义变更 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | — |
| 16 | 只读外部源码（A9） | 不触及 | 未读写 C++ / Unity 原件 |
| 17 | 一文件一主体 / 禁 lambda（A10） | 触及 | 两个新文件各恰好一个顶层类型，无 lambda / 方法引用 / 匿名类 / enum-switch |
| 18 | 四层契约（4.1 / 4.2） | 不触及 | 未新增层次契约实现，依赖方向不变 |

## Migration Plan

无数据迁移、无协议迁移、无配置迁移；改名是编译期强类型引用，全库同步改完即完成。回滚方式为整 change revert。归档不产生主 spec（`skip_specs: true`）。
