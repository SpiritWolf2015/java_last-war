## Why

`refactor-battle-object-graph-composition` 的 1.2f 经实证复核确认未完成。该任务要求把图内 service 的 22 处 `session.getPlayerRegistry()` 句柄改为构造注入 `BattlePlayerLookup` 窄接口，但：

- 全库 0 个 service 把 `BattlePlayerLookup` 作为构造参数或字段注入（该接口目前只被 `PlayerRegistry` 实现、`BattleUnitContext` 继承、`BattleSession` 实现）；
- 句柄仍有 23 处：`session.getPlayerRegistry()` 13 处、`ctx.getPlayerRegistry()` 10 处（`SightSystem` / `BattleSpawnSystem` / `sight/object/*`）；
- `BattleNotifyService` 虽已改为构造注入 `PlayerRegistry`，但注入的是具体类而非窄接口。

根因是第 4/5 章为让 19 个 service 编译，把 `BattleUnitContext` 扩成含 26+ 方法的大接口，其中保留了 `getPlayerRegistry()` / `getUnitRegistry()` 这类返回具体 registry 的句柄方法。于是 service 不再持有 `BattleSession`，却仍依赖「从上下文取句柄」的跨层链，ISP / LoD 的改善只完成了一半。

本 change 只登记该缺口与收敛方案，不把 1.2f 静默记为完成；实施按 tasks 分批推进。

## What Changes

- 图内 service 与视野对象改为由构造参数显式声明玩家查找能力窄接口，不再从战斗上下文取 registry 句柄
- 收敛 `BattleUnitContext` 上暴露具体 registry 的句柄方法，避免已收窄的接口重新变宽
- 补定向测试锁住「service 构造不再回调上下文取句柄」
- 不改战斗语义、不改协议、不改 C++ 对齐结论

## Capabilities

### New Capabilities

- `battle-player-lookup-injection`：图内 service 对玩家查找能力的依赖方式（显式注入窄接口，不取句柄）

### Modified Capabilities

（无。`battle-object-graph-composition` 由原 change 承载，本 change 不重复声明其行为。）

## Impact

- 触及 `battle/system/SightSystem.java`、`battle/system/BattleSpawnSystem.java`、`sight/api/SightContext.java`、`sight/object/*` 与 `battle/world/BattleUnitContext.java` 契约
- 架构原则：触及并改善 ISP / LoD / DIP；不触及 A1（战斗根对象仍只保留门禁与单行委托）、A2（不引入 getInstance / 手写单例）、A3（不新建虚拟线程）、A4-A9（Nacos / 路由 / C++ 语义 / ID / 线格式 / 外部源码只读均不涉及）
- 与已定型的 `BattleUnitContext` 大接口方案存在张力：本 change 收窄该接口而非新增能力，属对既有重构的收敛，不引入新的全局结构
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节不同步 SceneServerAnalysis
- 回归：`mvn -pl scene-server test` 与全模块 `mvn test`
