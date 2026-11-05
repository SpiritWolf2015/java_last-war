## Why

上一条 change `align-battle-service-player-lookup` 的 3.2 复核结论：删除两个 registry 句柄方法后，
`BattleUnitContext` 仍有 87 个自有方法，并继承 `BattleUnitLookup` / `BattlePlayerLookup` /
`BattleOutboundGateway` 三个契约；它与继承契约之间还存在重复声明（`getUnit` / `getAllUnits` /
`getSkillManager` / `sendMsgToAllWatcher` / `notify*` 等）。运行时对象与战斗级 service 虽已不持有
`BattleSession` 具体类，却仍被迫看到整个战斗根对象的能力面，ISP / SRP 的改善只做到
「不持有具体类」，没做到「只依赖所需能力」。现在拆分，是因为 Dagger 每场组件与工厂体系已落地、
对象图装配已稳定，是收敛接口的合适时机。

## What Changes

- 按能力域把战斗上下文的方法分组为若干窄接口（配置查询 / 出站通知 / 单位与空间 / 玩家意图 /
  效果链 / 身份与 ID / 引导专属 / 生命周期与结束），由战斗根对象统一实现
- 消除与 `BattleUnitLookup` / `BattlePlayerLookup` / `BattleOutboundGateway` 的重复声明，改为纯继承
- 运行时对象与战斗级 service 的字段 / 构造参数按实际用到的方法组收窄到对应窄接口
- 战斗上下文契约退化为「组合窄接口的聚合契约」，调用方逐步替换为所需窄接口
- 不改任何战斗语义、协议、数值与 C++ 对齐结论；不引入新的全局注册表或进程级单例

## Capabilities

### New Capabilities

- `battle-unit-context-segregation`：战斗上下文对外契约按能力域隔离，调用方只看到所需能力，
  聚合契约不重复声明继承契约已有的方法

### Modified Capabilities

（无。纯接口重构，不改任何现有 requirement 描述的行为。）

## Impact

- 主要落在 `scene-server`：`battle/world/BattleUnitContext.java`、
  `battle/manager/BattleSession.java`，以及约 75 个引用该契约的源码文件（含测试）里
  直接把契约作为字段 / 构造参数的运行时对象与战斗级 service
- 架构原则：触及并改善 ISP / SRP / DIP / LoD；不触及 A1（战斗根对象仍只保留门禁与单行委托）、
  A2（不引入 `getInstance()` / 手写单例）、A3（不新建虚拟线程）、A4-A9
  （Nacos / 路由 / C++ 语义 / ID / 线格式 / 外部源码只读均不涉及）
- 与已定型的 Dagger 装配拓扑不冲突：只改接口类型与构造参数，不改 `BattleComponent` /
  `BattleAssembler` 的创建顺序
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节不同步 SceneServerAnalysis
- 回归：`mvn -pl scene-server test` 与全模块 `mvn test`
