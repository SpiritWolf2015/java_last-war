## Why

Java 侧为了让「手里只有一个 objGuid 的模块也能拿到所属战斗」，自建了 C++ 原件里不存在的进程级全局反查表
`UnitRegistry.UNIT_TO_SESSION`，并为了让它可用，又给 battle 内所有 ID（objguid / effectId）统一加上了
`battleId` 高位前缀。这两处都属于 Java 自造机制：C++ 的 `CSSGameObject` 是**构造时注入**
`CSSBattle* m_pcBattle` 并提供 `GetCurBattle()`（`SSGameObject.h:46/59/86`），单位表也是 per-battle 的
`CSSBattle::m_cGameObjectMap`（`SSBattle.h:48/206`），全局零反查。

已核实：`src/main` 中 52 处 `getSessionByUnitId(...)` 调用**全部**形如
`getSessionByUnitId(某个GameUnit.getObjectId())`，调用方本就持有 unit 对象，全局表并不解决真实问题，
反而带来三个代价：(1) 依赖 `registerUnit` 已发生，构造后注册前的窗口期反查返回 null；
(2) 对外下发的 objguid 必须再经 `clientVisibleObjGuid()` 剥高位（A7 的由来）；
(3) effectId 出口到处需要 `(int)(x & 0x7fffffffL)` 截断兜底。

本 change 把这两处自造机制退回 C++ 的原生形态，顺带修复 C++ 在 1000 图（静态 objIdx 100~111 与动态计数段
相交）会丢兵的缺陷。

## What Changes

- **BREAKING**（内部语义）：battle 内 objguid 由 `(battleId低31位<<32)|低位` 改为 **per-battle 递增序号**，
  起点取新增配置项 `MiniBattleObjNum`（默认 112，覆盖三张图最大 objIdx 111）；静态建筑仍按 C++
  直接用配置的 `objIdx` 作 objGUID。
- **BREAKING**（对外协议取值）：下发给客户端的动态单位 objguid 由大整数变为 113、114… 这类小整数
  （与 C++ 一致）；静态建筑下发值与内部值同为 objIdx，`clientVisibleObjGuid()` 退化为恒等并删除。
- effectId 由 `composeObjGuid(battleId, seq)` 改为 per-battle INT32 序号（对齐 C++ `++m_n32EffectID`），
  删除出口的 `(int)(…)` 截断与 `nanoTime` 兜底。
- `GameUnit` 及其子类构造注入 `BattleSession`，提供 `getSession()`；单位不再需要全局表即可反查所属战斗。
- 删除 `UNIT_TO_SESSION`、`BattleSession.getSessionByUnitId(...)`、`clearUnitToSessionBindings()`
  与 52 处调用点（改为 `unit.getSession()`）。
- 删除 `composeObjGuid`、`staticObjIdxOf`、`findAttachedBattleSession()` 等配套桥接。

## Capabilities

### New Capabilities
- `battle-unit-session-binding`：战斗单位如何持有所属 `BattleSession`（构造注入 + `getSession()`），
  以及禁止以进程级全局反查表替代该绑定的约束。
- `battle-object-id-allocation`：battle 内 objguid（动态单位 / 静态建筑）与效果实例 ID 的分配规则、
  per-battle 序号起点配置，以及这些 ID 对外下发时的取值形态。

### Modified Capabilities
（无。已确认 `openspec/specs/` 现有 60 个 spec 均未对 `UNIT_TO_SESSION`、`composeObjGuid`、
`clientVisibleObjGuid` 做过要求，无需 delta spec。）

## Impact

- **触及的架构原则**：
  - **A6（完整复刻 C++ 语义）**——本 change 是向 A6 收敛：去掉 C++ 没有的全局表与 ID 高位。
  - **A7（对外下发 GUID 与内部索引分离）**——改完后内部值即对外值，A7 评审检查项
    「对外下发的 GUID 是否已剥离 battleId 高位」将自然满足。需同步修订
    `openspec/architecture-principles.md` 第 162/214 行的表述，避免评审继续按旧形态检查。
  - **A2（进程级单例只由 Spring 容器持有）**——`UNIT_TO_SESSION` 是静态可变全局态（虽非 `getInstance`
    形态），删除后收敛。
  - **A8（协议格式按既有契约）**——objguid 取值变化不改字段宽度与消息结构，但取值形态变化，
    需联调冒烟确认客户端实体创建路径。
- **受影响代码**：`scene-server` 约 25 个文件（`gameobject/unit/*`、`battle/world/UnitRegistry.java`、
  `battle/manager/BattleRuntimeContext.java`、`battle/manager/BattleSession.java`、
  `battle/system/BattleSpawnSystem.java`、`battle/manager/BattleMapNpcManager.java`、
  `skill/*`、`effect/*`、`buff/*`、`damage/*`、`ai/*`、`passive/*`）+ 相关测试。
- **不受影响（已核实）**：单位查找全部走 `session.getUnit(guid)`（AI/robot 约 30 处）；上行消息经
  `battleId → session` 定位战斗（`handler/NotifyOBUserHandler.java:50`），不依赖 objguid 反查。
- **风险**：跨战斗 objguid 会重复（C++ 同款代价），日志与排查需自带 battleId；涉及 objguid 断言的
  测试需同步改写。
