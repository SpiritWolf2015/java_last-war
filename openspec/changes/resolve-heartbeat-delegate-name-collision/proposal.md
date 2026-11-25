## Why

`scene-server` 的 battle 心跳 tick 委托链上存在两个简单名同为 `HeartbeatTickDelegate` 的顶层类，分属不同包、职责不同：

- `battle/di/HeartbeatTickDelegate`：`LongConsumer` → `BattleSession.processHeartbeatTick(long)`，由 `BattleAssembler` 在装配期绑定到 `BattleTickDispatcher`。
- `battle/manager/HeartbeatTickDelegate`：`LongConsumer` → `BattleHeartbeatTickSystem.tick(long)`，由 `BattleSessionRuntimeFactory` 注入 `BattleSession`。

二者按 `.codebuddy/rules/Java代码格式规范.md` 规则 31 属「同名类导包歧义」高频错误形态；刚归档的 ss 知识库 `08` §31.2 / `details/01` §12.2 也只能以「勿混用」兜底。全库四维核查（import / 同包 / 全限定名字符串 / 反射）实证：**两者都活跃且串联在同一条 owner 线程 100ms 心跳链上**——`BattleActorRuntime` → `BattleTickDispatcher` → di 版 → `BattleSession.processHeartbeatTick` → manager 版 → `BattleHeartbeatTickSystem.tick` → `BattleService.advanceBattlePhase`，删任一个都会断链，因此不能按死代码删除，只能按职责改名。

## What Changes

- `battle/di/HeartbeatTickDelegate` SHALL 改名为 `SessionHeartbeatDelegate`（委托目标 = 本场 `BattleSession`）。
- `battle/manager/HeartbeatTickDelegate` SHALL 改名为 `BattlePhaseHeartbeatDelegate`（委托目标 = 本场 `BattleHeartbeatTickSystem` 阶段推进系统）。
- 两处生产调用点（`BattleAssembler.bindHeartbeatDelegate`、`BattleSessionRuntimeFactory.setHeartbeatTickDelegate`）SHALL 同步改用新类名；`setHeartbeatTickDelegate` 方法名与 `heartbeatTickDelegate` 字段名语义不变，SHALL NOT 改动。
- 两个新类的 Javadoc SHALL 写明职责、链路位置与改名来源；保持一文件一主体、无 lambda / 方法引用 / 匿名类（A10）。
- 委托链行为 SHALL NOT 改变：dispatcher → session → phase system → `advanceBattlePhase` 的串联顺序、100ms 节拍、状态写入与广播时序均不变。
- ss 知识库 `08` §31.2 / `details/01` §12.2 的同名类坑点登记 SHALL 按只增不改追加「2026-11-25 已改名」勘误，旧原文保留。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

（无）

> 纯 Java 命名治理，无 spec 级行为契约变更，按项目先例（归档 change `2026-11-21-cleanup-hotswap-shape-violations`）以 `.openspec.yaml` 的 `skip_specs: true` 声明。

## Impact

- **代码**：`scene-server` 4 个 Java 文件（2 个类重命名、2 处调用点）；无新增/删除方法、字段、接口，无结构性业务变更。
- **行为**：零行为变更，无协议、线格式、消息 ID、配置项、线程模型改动。
- **架构原则**：A10（JVM 热更友好）保持；改名后仍是具名顶层 `LongConsumer` 实现，不引入方法引用 / lambda / 匿名类。A1~A9 不触及。
- **C++ 语义**：**无 C++ 语义变更**（纯 Java 命名治理），按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不派 `doc-syncer`、不回写 C++ 服务器知识库；仅对既有 ss 知识库的同名类坑点追加改名勘误。
