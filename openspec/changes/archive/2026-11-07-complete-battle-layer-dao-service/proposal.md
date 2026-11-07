## Why

`battle-scoped-message-routing` 归档时只落地了 controller 层与单个 service 类的层次声明，`InBattleDao`
至今没有任何实现类，`battle/` 包下大量状态仓储与业务编排类仍未声明所属层次。四层契约主规格要求
「重构触及的战斗内类显式声明唯一层次」，但覆盖面停留在消息链路，层间依赖单向也无法对 dao / service
两层做静态校验。现在闭环，是因为 controller 层与契约测试已稳定，dao / service 候选清单与依赖方向
已全量核实完毕，具备一次性补齐的条件。

## What Changes

- 把 dao 层与 service 层的实现类纳入四层契约：补齐所属层次的显式声明，每个类恰好一个层次契约
- 扩充四层契约静态检查：将本轮纳入的实现类加入清单，新增 dao / service 两层的「恰好一个契约」
  「单层声明」「层间依赖单向」断言
- 明确登记本轮的边界个案（进程级消息入口、装配元数据、全局会话注册表、pojo 继承体系、
  能力域窄接口）不纳入，避免四层契约被误当作「全库类扫描」
- 不改任何战斗语义、协议、数值、线程模型与类作用域；不新建类、不删除类、不改方法签名

## Capabilities

### New Capabilities

- `battle-layer-dao-service-declaration`：dao / service 两层实现类的层次声明契约——实现类可判定
  所属层次、层间依赖不反向穿透、补齐声明不改变战斗行为

### Modified Capabilities

（无。既有 `battle-layer-contract` 的三条 requirement 已覆盖「显式声明唯一层次 / 依赖单向 /
不引入跨战斗共享状态」，本轮只扩大其落地范围，不改动 requirement 描述的行为。）

## Impact

- 主要落在 `scene-server/src/main/java/.../sceneserver/battle/`：37 个实现类（2 个 dao、35 个 service）
  与 `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`
- 架构原则：触及 SRP / OCP / ISP / DIP / LoD 与 A1（`BattleSession` 零改动）、A6（纯 Java 重构，
  无 C++ 语义变更）；不触及 A2（不新增单例 / `getInstance()`）、A3（不新建虚拟线程）、
  A4 / A5（Nacos / 消息路由不涉及）、A7 / A8（battle 内 ID / 线格式不涉及）、A9（本轮不读取外部源码）
- 与已归档 change 的 Dagger 装配拓扑不冲突：只加标记接口实现，不改 `BattleComponent` /
  `BattleAssembler` 的创建顺序与注入图
- 纯 Java 重构，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步 `SceneServerAnalysis`
- 回归：`mvn -pl scene-server -Dtest=... test` 定向测试、`mvn -pl scene-server test` 与全模块 `mvn test`
