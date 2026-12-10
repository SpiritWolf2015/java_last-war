# Proposal

## Why

`GameUnit`（`InBattlePojo`）持有 16 个能力域句柄字段，`UnitMovementState`（`InBattlePojo`）持有 1 个 `MoveHolder` 字段；这些字段的运行时实例都是 `BattleCapabilityBundle` / `SkillEffect` 等 `InBattleService` 实现，构成 pojo → service 的反向引用，与 `battle-layer-contract`「层次间依赖 SHALL 单向」以及 `openspec/architecture-principles.md` 的 DIP 要求相悖。既有门禁 `BattleLayerContractTest.isUpperLayer` 只按「是否声明空标记契约」判定层次，并对 `BattleCapabilityBundle` 显式豁免，导致这类隐性反向依赖长期可被检出却未被拦截。本轮按用户 review 结论彻底消除反向引用，并补齐可回归的门禁判据。

## What Changes

- **BREAKING**：删除 `GameUnit` 的 16 个能力域句柄字段与构造器中的 `BattleCapabilityBundle` 参数；`Hero` / `NPC` / `BattleNpc` 构造链与 `BattleUnitFactory` 同步去除战斗上下文透传。
- **BREAKING**：删除 `UnitMovementState.moveHolder` 字段，把 FORCE 位移持有者回调迁到 battle 级的 service 层状态仓储。
- **BREAKING**：新建 battle 级 `UnitCapabilityProvider`（`InBattleService`）与按 battle owner 虚拟线程隔离的 `BattleCapabilityContext`；`GameUnitUtils` 的 15 个能力域 typed getter 及相关入口**签名逐字不变**，内部改由该提供者取用。全库 438 处生产调用点与 693 处测试调用点无需改动，standalone 单位回退语义保持不变。
- 删除 `BattleLayerContractTest.isUpperLayer` 中对 `BattleCapabilityBundle` 的显式豁免；新增「解析窄接口背后实现类契约层次」的门禁判据，使 pojo / dao 对 service / controller 的隐性反向依赖可被静态检出并阻断。
- 同步执行点：`check_all.py` 接线、`openspec/config.yaml` 的 context / design / tasks rules、`.codebuddy/workflows/change-review.js` 评审维度、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项。
- 修改 `battle-session-real-slimming`、`battle-unit-session-binding`、`battle-layer-contract` 三份既有 spec 的对应 Requirement，撤销「单位对象图按能力域拆分」「单位构造时保存 BattleSession」这两个与单向依赖冲突的终态约束。
- 修订 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 / 4.1.2 与相关结构锁测试，使规范、门禁、代码三者一致。

> **交付边界（实测后确定）**：全库实测「彻底消除」需改动 1131 处调用点（生产 438 / 测试 693）与 202 个文件，且测试用 Mockito 桩给**每单位**指定不同能力域，无法由单一 battle 级上下文替代；单轮一次性替换会产生 176 个失败。因此本 change 按项目惯例分批：本轮交付**门禁判据 + 执行点 + 规范同步 + 只减不增的临时基线**（新增同类写法即被阻断），代码层的字段消除与调用点显式化留后续批次逐批销项基线至 0 后再归档。

## Capabilities

### New Capabilities
- `hidden-layer-dependency-gate`: 静态门禁 SHALL 解析层间窄接口背后实现类的契约层次，把 pojo / dao 对 service / controller 的隐性反向依赖纳入可回归阻断，而不是只按空标记契约判定。

### Modified Capabilities
- `battle-session-real-slimming`: 撤销「单位对象图 SHALL 按能力域拆分」Requirement 中「`GameUnit` 声明多个 `private final` 窄接口字段并由 `BattleUnitFactory` 注入 `BattleCapabilityBundle`」的终态，改为能力域由 battle 级 service 提供者持有。
- `battle-unit-session-binding`: 撤销「`GameUnit` SHALL 在构造时接收 `BattleSession` 并在实例上保存该引用」的绑定要求，改为由 service 侧解析；保留「SHALL NOT 以全局反查表解析单位所属战斗」的约束。
- `battle-layer-contract`: 「层次间依赖 SHALL 单向」补上「经无契约窄接口间接引用上层实现类亦属反向依赖」的判定口径与对应 Scenario。

## Impact

- 代码：`scene-server` 约 104 个生产文件、81 个测试文件；`BattleAssembler` 装配链、`BattleUnitFactory`、`GameUnitUtils`、`UnitMovementState`、`BattleUnitCapabilityGatewayImpl` 等核心类；`scripts/ci/check_layer_hygiene.py` 与 `BattleLayerContractTest` 门禁。
- 契约与规范：4 份 delta spec、`openspec/architecture-principles.md`、`.codebuddy/rules/BattleSession拆分开发规则.md`、`openspec/config.yaml`、`.codebuddy/workflows/change-review.js`、4 个 agent 定义。
- 架构原则：A1（职责边界不得下沉）、A10（热更友好结构）、DIP 与 ISP 的取舍。本轮**刻意偏离** C++ 对齐语义 `CSSGameObject::m_pcBattle`（单位持有本场战斗指针），Reason：`battle-layer-contract` 的单向依赖是项目级硬约束，而 `battle-unit-session-binding` 的 C++ 对齐形态在 Java 四层契约下无法与 pojo 层共存；C++ 的线程模型与零锁约束不受影响，跨线程仍只经 command 通道。
- 按 `.codebuddy/rules/移植文档沉淀规则.md`：本轮为 Java 结构与门禁整改，C++ 语义未变更，不回写服务器知识库。
- 发布形态：涉及字段删除、`implements` 与构造器签名变更，属 P1 / P6 结构变更，按停服更新发布，不走热更 patch。
