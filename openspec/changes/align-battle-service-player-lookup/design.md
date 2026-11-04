## Context

现状（2026-11-04 实证复核）：

| 位置 | 形态 | 数量 |
|---|---|---|
| `SightSystem` | 字段 `BattleUnitContext session`，方法内 `session.getPlayerRegistry()` | 13 |
| `sight/object/*` | 经 `SightContext.getPlayerRegistry()` 取具体 `PlayerRegistry` | 10 |
| `BattleSpawnSystem` | 构造 `this.playerRegistry = session.getPlayerRegistry()` | 1 |
| `BattleNotifyService` | 已构造注入具体 `PlayerRegistry` | 已部分收敛 |

`BattlePlayerLookup`（1.2c 定义）含 4 个只读方法：`getPlayerHeroObjGuid` / `resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` / `getPlayerToHeroObjGuidMap`。目前 `PlayerRegistry` 是唯一实现，但没有任何 service 以它作为依赖类型。

## Goals / Non-Goals

- Goal：让「依赖玩家查找能力」在 service 构造签名上可见，消除经战斗上下文取具体 registry 的跨层链
- Goal：`BattleUnitContext` 不再暴露返回具体 registry 的句柄方法
- Non-Goal：不改 Dagger 装配拓扑、不动 `BattleSessionRuntimeFactory` / `BattleAssembler` 的创建顺序
- Non-Goal：不改行为树节点的 `BattleUnitLookup` 收窄成果（1.2a-1.2e 已完成）
- Non-Goal：不改任何战斗数值、协议或 C++ 对齐结论

## 方案

1. **窄接口注入**：`SightSystem` / `BattleSpawnSystem` 的构造改为显式声明 `BattlePlayerLookup`（及已需要的 `BattleUnitLookup`），由 `BattleAssembler` 从 `PlayerRegistry` 传入；字段不再保存整个 `BattleUnitContext`。
2. **视野对象路径**：`SightContext` 改为持有 `BattlePlayerLookup` 而非 `PlayerRegistry`；`sight/object/*` 的 `ctx.getPlayerRegistry().getPlayerToHeroObjGuidMap()` 收敛为窄接口方法调用。
3. **收敛大接口**：从 `BattleUnitContext` 删除 `getPlayerRegistry()` / `getUnitRegistry()` 句柄方法，调用点全部改走窄接口；若某 service 确需整个上下文，须在设计评审中说明。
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

- `SightSystem` 有 2600+ 行、13 处句柄，分批替换并逐批跑 sight 回归，禁止一次性全量改写后统一验证
- 删除 `BattleUnitContext.getPlayerRegistry()` 会牵连 4.x 已收窄的 service，须先全量 grep 调用点再动
- 若 `BattlePlayerLookup` 的 4 个方法不足以覆盖现有调用，须评审后再扩接口，不得回退成返回具体 registry
