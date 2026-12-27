# Design

## Context

M1-3 后 X2 基线 13 文件 / 19 处，全部为类级字段持有本族 pojo。逐条分类：

| 类别 | 数量 | 明细 |
|---|---|---|
| enum 类型字段（词法误报） | 3 | `NPCBehavior#currentState`(AIState)、`BattleLifecycleState#battleState`(SessionLifecycleState)、`BattleMessageRouter#battleType`(SceneBattleType) |
| 同包同名非契约类（词法误报） | 2 | `RobotClientProperties#loginServer` / `#gateServer`（robotclient.ServerConfig） |
| 零生产引用行为类 | 7 | `NPCBehavior`(2)、`GoodsUseSystem`(1)、`MoveManager`(4) |
| @BattleScope 图注入运行态 | 7 | `BattleRuntimeState` 5、`BattleSeed` 1、`NavMapSnapshot` 1 |

3 个行为类全库无 `new Xxx(`、无生产调用点；`NPCBehaviorListener` 仅被
`NPCBehavior` 引用，`MoveManager` 仅被 `MoveManagerTest` 引用，
`AIDecisionBenchmark` 里的 `NPCBehavior` 是其自身内部 enum，与生产类无关。

`BattleRuntimeState` 由 `BattleContextModule.provideRuntimeState()` 的
`@Provides @BattleScope` 构造，`BattleGraphInitializer` 持有并经
`bindDependencies(...)` 传给 `BattleLifecycleCoordinator`；`BattleSeed` 由
`@BindsInstance` 绑定；`NavMapManager` 由 `SceneRuntimeConfiguration` 装配期 new。
三者收口需同时改图入参、bind 链与多个 service 构造参数，属独立论证面。

## Decisions

### D1 X2 类级字段按 FQN 解析并豁免 enum

`analyze()` 的字段判据增加两项精确化：
- 从 `by_name` 拿到 pojo 源文件路径并解析其 `package`，宿主文件须 `import <pojo_fqn>;`
  或与 pojo 同包才计入；同包存在同名但无契约的类时 SHALL NOT 误判。
- pojo 源文件声明为 `enum` 时豁免（与 4.2.1 P3 / 4.2.2 T3 的「非 enum」口径一致）。

`new` 本族 pojo、状态变更调用、X1 / X3 判据一字不改；写入类违规仍由具名真红锁定。

### D2 零生产引用行为类按 A9 删除

删除 `NPCBehavior` / `GoodsUseSystem` / `MoveManager` 与 `MoveManagerTest`。
`NPCBehaviorListener` / `MoveListener` / `GoodsManager` 保留（不静默扩范围）。
`thread_ownership_contract_scope_allowlist.txt` 的 2 条 `adapter` 条目按
规则 7 的 STALE 销项同步删除。

### D3 剩余 7 处留 M1-3c

@BattleScope 图注入运行态收口需先论证 `BattleGraphInitializer` / `BattleSessionModule`
/ `BattleComponent` 的图入参形态与 `NavMapManager` 装配点，SHALL NOT 在词法门禁
批次里顺手改核心图装配；里程碑 D3 追加 `close-battle-scope-state-field`。

### D4 Risks / Trade-offs

- 词法静态检测是保守的；FQN 解析按 import / 同包，非完整 Java 解析器，
  误报 SHALL 补例外并同步脚本，SHALL NOT 放宽门禁。
- 删除生产类会减少测试覆盖，但 3 个类零生产调用点，按 A9 死代码清理处理。
- 剩余 7 处 SHALL NOT 靠改契约声明、移包或换字段类型绕过（规则 4.2.3 作用域约束、
  J9）；唯一合规路径是 dao 具名入口承载。

## Architecture Principles Compliance

1. A2 依赖方向：剩余状态交由 M1-3c 收口到 dao 具名入口，本批不动业务逻辑。
2. A4 / A9：按职责分类、删除零调用点死代码，满足。
3. A6 / A10：判据为 Python 静态脚本；Java 侧无新增一文件多主体 / lambda / switch。
4. 检查项一至二十五按 `openspec/architecture-principles.md` 走查，口径由具名真红锁定。
