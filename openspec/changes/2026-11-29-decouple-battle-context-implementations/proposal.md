# 先解环再搬实现：拆分战斗上下文窄接口的实现归属

## Why

`BattleSession` 目前 3047 行 / 69 字段 / 326 方法，实现 14 个能力域窄接口
（`battle/world/`），并额外暴露 236 个未标 `@Override` 的 facade 方法。上一轮
`refactor-battle-object-graph-composition`（2026-11-05）只把装配职责搬进编译期 Dagger 图，
其 design 明确把「不拆分 `BattleSession`（当时 2322 行）自身的体积」列为 Non-Goal，
因此门面方法只增不减，`battle-pojo-anemia` 等后续批次反而让它从 2523 涨到 3007 行。

把窄接口实现从 `BattleSession` 搬走，是让它回到「线程边界 + 装配 + facade」角色的唯一
路径。但直接搬会重新引入 2026-11-05 消掉的循环依赖，本轮实测证据：

- **30 个战斗级 service 的构造器以窄接口为参数**（`BattleSpawnSystem` 8 个、
  `BattleMapNpcManager` 6 个、`BattleEffectChainService` 与 `BattleGoodsRuleUtils` 各 3 个 …），
  详见 design D1；
- `BattleSession` 的 `@Override` 方法抽查 45 个，**全部是薄转发**到
  `BattleUnitCombatService` / `BattleUnitMovementService` 等 service；
- `BattleContextView` 是 `extends` 13 个窄接口的聚合契约，`GameUnit` / `Hero` / `NPC` /
  `BattleUnitFactory` / `BattleNpc` / `SightContext` 等 7 个运行时动态对象持有它。

于是「窄接口实现 → service → 该 service 构造依赖的窄接口 → 实现」构成环；聚合契约还需要
一个同时实现 13 个接口的对象，而运行时对象 / 工厂又依赖它，构成第二个环源。Dagger 是编译期
DI，环会直接让构建失败。因此 SHALL 先解决依赖结构并验证图为 DAG，再搬实现，SHALL NOT
反过来。

## What Changes

- 建立一组在依赖图上**无反向依赖**的战斗能力承载结构，使 14 个窄接口的实现不再落在
  同一个「被所有 service 反向依赖」的根对象上；编译期图 SHALL 保持 DAG。
- 收窄聚合契约对运行时动态对象的暴露面，使它们只依赖实际用到的能力。
- 在图无环之后，分阶段把 `BattleSession` 的方法体迁移为单行委托，并同步处理
  `GuideBattleSession` 继承链；期间对外签名、线程门禁与全部窄接口能力 SHALL 逐字保持。
- 建立可回归的验收：编译期 0 环、`BattleSession` 仍通过全量定向回归、运行时对象图
  跨战斗隔离断言不回退。
- 不改变任何战斗语义、协议、线格式、数值与 C++ 对齐结论。

## Capabilities

### New Capabilities
- `battle-context-implementation-segregation`：战斗上下文窄接口实现在编译期 DI 图中按无环
  结构拆分的可回归能力，含聚合契约收窄、facade 行为保持与线程门禁不扩散。

### Modified Capabilities
（无。纯结构重构，不改现有 requirement 描述的可观察行为。）

## Impact

- 主要落在 `scene-server` 的 `battle/world/`（窄接口与聚合契约）、`battle/di/`
  （绑定与装配）、`battle/manager/BattleSession.java` 与 `GuideBattleSession.java`，
  以及约 30 个以窄接口为构造参数的 service 与 7 个运行时动态对象。
- 触及架构原则：A1（`BattleSession` 角色边界）、A2（编译期 DI 图单一入口）、
  DIP / ISP / SRP / LoD；A10 仅要求新增文件一文件一主体、无 lambda / 匿名类 / switch。
  不触及 A3-A9，不改变线程模型与消息合约。
- 有意偏离：无。不引入 `getInstance()`、容器反查、Spring 容器注解、裸虚拟线程，
  不新建跨战斗全局反查表。
- 纯 Java 结构重构，**不涉及 C++ 语义变更**，按 `.codebuddy/rules/移植文档沉淀规则.md`
  第 4 节不同步对应服务器知识库，归档说明中注明。
- 本 change 保持 ACTIVE，按阶段分批本地 commit；每批独立跑定向回归与全套
  `python scripts/ci/check_all.py`，全部阶段完成并验证后才归档并同步 delta spec。
