## Why

`refine-battle-context-contracts` 归档时（5.4 复核）把 28 个 `BattleUnitContext` 残留文件
分成 6 类：(b)–(f) 共 **18 个**消费方 / 运行时对象 / 继承体系文件登记为后续候选，
(a) **10 个**契约提供方属架构上必须保留的全能力视图。现在闭环，是因为 9 个能力域窄接口、
`BattleMessageGateway`、9 接口版契约测试与 Dagger 装配均已稳定，遗留项也已按形态与
调用量完成分类，具备按批推进的条件。

## What Changes

- 按「文件形态 + 调用量」分 6 批收窄 18 个残留消费方，使聚合契约只被 10 个永久保留文件引用
- 继承体系：保持 `SkillEffect.boundSession` / `bindBattleSession` / `resolveBattleSession`
  基类契约不变，只收窄 `FlyEffect` / `LeadingEffect` / `LinkEffect` / `RangeEffect` 4 个子类的字段
- 两个大文件（`SightSystem` 39 处、`BattleSpawnSystem` 40 处能力域调用）单独成批，
  逐段替换并逐批跑 sight / spawn 回归，禁止一次性全量改写后统一验证
- 跨组字段类继续用「多窄接口字段 + 多构造参数」，局部变量用「多窄接口局部变量」，
  工具方法参数按实际用到的能力域收窄
- 同步 `battle/di/BattleAssembler.java` 装配与受影响测试构造
- 不改任何战斗语义、协议、数值与 C++ 对齐结论；不引入新的进程级单例或全局反查表

## Capabilities

### New Capabilities

- `battle-context-residual-closure`：战斗上下文聚合契约的引用边界闭环——只有架构上
  必须的全能力视图可引用聚合契约，其余消费方 / 运行时对象 / 继承体系只依赖窄接口

### Modified Capabilities

（无。不改 `battle-context-residual-refinement` 等既有 requirement 描述的行为，
只补充引用边界的落地范围。）

## Impact

- 主要落在 `scene-server`：`battle/system/`、`effect/`、`skill/`、`ai/robot/`、`buff/`、
  `damage/`、`gameobject/`、`battle/manager/` 共 18 个文件及其定向测试
- 架构原则：触及并改善 ISP / SRP / DIP / LoD；不触及 A1（战斗根对象仍只保留门禁与
  单行委托）、A2（不引入 `getInstance()` / 手写单例）、A3（不新建虚拟线程）、A4-A9
  （Nacos / 路由 / C++ 语义 / ID / 线格式 / 外部源码只读均不涉及）
- 与已归档 change 的 Dagger 装配拓扑不冲突：只改接口类型与字段 / 构造参数，不改
  `BattleComponent` / `BattleAssembler` 的创建顺序
- 纯 Java 重构，无 C++ 语义变更，按「移植文档沉淀规则」第 4 节不同步 SceneServerAnalysis
- 回归：`mvn -pl scene-server test` 与全模块 `mvn test`
