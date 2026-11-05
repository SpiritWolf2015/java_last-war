## Context

现状（2026-11-05 全量复核）：按「调用次数」统计，`getPlayerRegistry()` / `getUnitRegistry()` 合计
**70 次 / 17 个文件**（按「含调用的行数」为 62 行，差异来自单行内多次调用）。其中 service / 运行时对象
经 `session.` / `ctx.` / `s.` 前缀取句柄 **45 行**；`getUnitsMap()` 调用 **18 处**
（`BattleUnitLookup` 并未暴露该方法，收敛时须逐个改为 `getUnit` / `getAllUnits`）。

| 文件 | getPlayerRegistry | getUnitRegistry | 合计 |
|---|---|---|---|
| `battle/system/SightSystem.java` | 14 | 12 | 26 |
| `sight/object/GameUnitSightAdapter.java` | 4 | 4 | 8 |
| `battle/manager/BattleSession.java` | 6 | 1 | 7 |
| `sight/api/SightContext.java` | 2 | 2 | 4 |
| `sight/object/VirtualSightObject.java` | 4 | 0 | 4 |
| `battle/di/BattleAssembler.java` | 3 | 0 | 3 |
| `ai/robot/RobotSkillNotCdCondition.java` | 0 | 2 | 2 |
| `battle/system/BattleSpawnSystem.java` | 1 | 1 | 2 |
| `battle/world/BattlePlayerLookup.java` | 2 | 0 | 2 |
| `battle/world/BattleUnitContext.java` | 1 | 1 | 2 |
| `gameobject/unit/GameUnit.java` | 0 | 2 | 2 |
| `sight/object/LinkSightObject.java` | 0 | 2 | 2 |
| `sight/object/RangeSightObject.java` | 2 | 0 | 2 |
| `ai/AIController.java` | 0 | 1 | 1 |
| `battle/space/BattleSpaceService.java` | 0 | 1 | 1 |
| `battle/world/BattlePlayerRuntimeService.java` | 1 | 0 | 1 |
| `handler/NotifyOBUserHandler.java` | 1 | 0 | 1 |

其中 `BattleSession`（门面自身）、`BattleAssembler`（装配层）、`BattlePlayerLookup` 的 Javadoc 引用、
`BattleUnitContext` 的接口声明、`BattlePlayerRuntimeService` 的 getter 定义属合理保留点，不计入 45 行；
`BattleNotifyService` 已构造注入具体 `PlayerRegistry`，属部分收敛。

`BattlePlayerLookup`（1.2c 定义）含 4 个只读方法：`getPlayerHeroObjGuid` / `resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` / `getPlayerToHeroObjGuidMap`。目前 `PlayerRegistry` 是唯一实现，但没有任何 service 以它作为依赖类型。

## Goals / Non-Goals

- Goal：让「依赖玩家查找能力」在 service 构造签名上可见，消除经战斗上下文取具体 registry 的跨层链
- Goal：`BattleUnitContext` 不再暴露返回具体 registry 的句柄方法
- Non-Goal：不改 Dagger 装配拓扑、不动 `BattleSessionRuntimeFactory` / `BattleAssembler` 的创建顺序
- Non-Goal：不改行为树节点的 `BattleUnitLookup` 收窄成果（1.2a-1.2e 已完成）
- Non-Goal：不改任何战斗数值、协议或 C++ 对齐结论

## 方案

1. **窄接口注入（2.x）**：`SightSystem` / `BattleSpawnSystem` 的构造显式声明 `BattlePlayerLookup` 与
   `BattleUnitLookup`，由 `BattleAssembler` 从 `PlayerRegistry` / `UnitRegistry` 传入；
   **`session` 字段仍保留**——实测 `BattleSpawnSystem` 另有 30+ 处 `session.getUnitFactory()` /
   `getAltarBornNpcConfig()` / `registerUnit()` / `notify*` 等能力依赖，删除整字段既不现实也不属本轮目标。
   删除整字段与 `getUnitsMap()` 迁移放到 3.x 单独评估，不在 2.x 一次做完。
2. **视野对象路径**：`SightContext` 改为由 `SightSystem` 注入 `UnitRegistry`（不再转发 `session.getUnitRegistry()`），
   玩家侧 `getPlayerLookup()` 返回 `session`（`BattleUnitContext` 继承 `BattlePlayerLookup`）；
   `sight/object/*` 的 `ctx.getPlayerRegistry()` 收敛为 `ctx.getPlayerLookup()`，
   而 `ctx.getUnitRegistry().getUnitsMap().get(X)` 保持 Map 语义——实测 26 个 sight 测试都 stub 了
   `UnitRegistry.getUnitsMap()`，改成 `BattleUnitLookup.getUnit(X)` 会破坏这些 stub 且与改造前语义不等价。
3. **收敛大接口**：从 `BattleUnitContext` 删除 `getPlayerRegistry()` / `getUnitRegistry()` 句柄方法，调用点全部改走窄接口或直接注入；若某 service 确需整个上下文，须在设计评审中说明。

实现取舍：`BattleUnitLookup` 只暴露 `getUnit` / `getAllUnits` / `getSkillManager` / `getStatusEffectManager`，
没有 `getUnitsMap()`；而 `SightSystem` / `BattleSpaceService` / `SightContext` 有 18 处 Map 语义依赖。
因此这三处注入**具体 `UnitRegistry`**（由 `BattleAssembler` 传入），玩家侧则注入 `BattlePlayerLookup` 窄接口。
句柄链（service 内部从战斗上下文取 registry）与接口暴露两点均已消除，窄接口收窄做到 `BattlePlayerLookup` 这一层。
4. **测试证据**：补断言 service 构造不回调上下文取句柄，并保留现有 sight 行为回归。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。service 只声明自己需要的查找能力，不再兼作「从上下文捞句柄」。 |
| 2 | OCP | 触及并改善。新增查找能力只加窄接口绑定，不改 service 内部。 |
| 3 | LSP | 不涉及。`PlayerRegistry` 仍是 `BattlePlayerLookup` 唯一实现，替换语义不变。 |
| 4 | DIP | 触及并改善。依赖抽象窄接口，不依赖具体 registry。 |
| 5 | ISP | 触及并改善。service 不再被迫看到 `BattleUnitContext` 的 26+ 方法。 |
| 6 | LoD | 触及并改善。消除 `session.getPlayerRegistry().getXxx()` 跨层链。 |
| 7 | CARP | 不涉及。无组合/继承关系变化。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足。不改 `BattleSession`。 |
| 9 | A2 禁止 getInstance / 手写单例 | 满足。注入由 `BattleAssembler` 在既有装配路径完成，不引入静态入口。 |
| 10 | A3 VirtualExecutors | 不涉及。线程模型不变。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯重构）。 |
| 14 | A7 battle 内 ID 对齐 | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。不读写 `cpp_lastwar` / `unity_lastwar`。 |

## 落点（按 `BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 玩家查找窄接口 | `battle/world/BattlePlayerLookup.java`（已存在，不新增） | 属运行态与数据模型的对外契约 |
| service 依赖改造 | `battle/system/`、`sight/api/`、`sight/object/` | 非 tick 的业务服务与适配层 |
| 装配传参 | `battle/di/BattleAssembler.java` | 装配层，不进 `BattleSession` |
| 定向测试 | `scene-server/src/test/.../battle/system/`、`sight/` | 跟随被改模块 |

## 风险

- `SightSystem` 有 2600+ 行、26 次句柄调用，分批替换并逐批跑 sight 回归，禁止一次性全量改写后统一验证
- 18 处 `getUnitsMap()` 在窄接口中无对应方法，3.x 须逐个改为 `getUnit(objGuid)` / `getAllUnits()`，
  且须确认调用点没有依赖「Map 可被修改」的写语义
- 删除 `BattleUnitContext.getPlayerRegistry()` / `getUnitRegistry()` 会牵连 `AIController`、`GameUnit`、
  `NotifyOBUserHandler`、`BattleSpaceService`、`RobotSkillNotCdCondition` 等，须先全量 grep 调用点再动
- 若 `BattlePlayerLookup` 的 4 个方法不足以覆盖现有调用，须评审后再扩接口，不得回退成返回具体 registry

## 3.2 复核结论

删除 `getUnitRegistry()` / `getPlayerRegistry()` 后，`BattleUnitContext` 仍有 87 个自有方法，
并继承 `BattleUnitLookup` / `BattlePlayerLookup` / `BattleOutboundGateway` 三个契约，远宽于「窄接口」。
本 change 只承诺消除「返回具体 registry 的句柄方法」，不继续拆分；
继续按能力域拆分登记为后续独立 change 候选，不在本 change 实施。
