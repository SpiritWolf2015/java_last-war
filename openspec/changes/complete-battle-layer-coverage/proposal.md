## Why

`battle-scoped-message-routing` / `complete-battle-layer-dao-service` / `battle-pojo-anemia`
三个 change 建立并落地了战斗内 controller / service / dao / pojo 四层契约，但覆盖面停留在
消息链路、dao / service 声明与 pojo 继承体系。全库实测（`scene-server` 374 个生产类型）：
仅 74 个声明了四层契约，300 个未声明；剔除既有边界个案（进程级入口、配置、装配元数据、
契约接口自身）约 80 个后，仍有约 220 个战斗内实现类未归入任何一层。主规格
`battle-layer-contract` 要求「重构触及的战斗内类显式声明唯一层次」，覆盖面不闭环会让
四层契约被误读为「只管消息链路」。现在开启覆盖面闭环，是因为契约测试、Dagger 装配与
上下文收窄系列均已稳定，待归类清单与依赖方向已全量实测，具备按批推进的条件。

## What Changes

- 按能力域把约 220 个待归类战斗内实现类拆成 5 个子批（A–E），逐批按职责补唯一层次声明
- 每批同步扩充 `BattleLayerContractTest` 的类清单与「恰好一个契约 / 层间依赖单向」断言
- 接口与聚合契约提供方等边界个案显式定稿（不纳入或留后续批次），不静默放过
- 分批推进、每批独立跑定向与模块回归、单独本地 commit；change 保持活动直到全部批次完成
  才同步主 spec 并归档
- 不改任何战斗语义、协议、数值、线程模型、类作用域与方法签名；契约接口保持空标记

## Capabilities

### New Capabilities

- `battle-layer-coverage-closure`：四层契约覆盖面闭环——战斗内实现类按职责归入唯一层次、
  接口与边界个案显式定稿、分批补齐不改变战斗行为

### Modified Capabilities

（无。既有 `battle-layer-contract` 的三条 requirement 已描述「显式声明唯一层次 / 依赖单向 /
不引入跨战斗共享状态」，本轮只扩大其落地范围，不改动 requirement 描述的行为。）

## Impact

- 落在 `scene-server/src/main/java/.../sceneserver/sight/` 与契约测试
  `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`；后续批次扩展到
  `effect/` `skill/` `ai/` `battle/manager/` 等包
- 架构原则：触及 SRP / OCP / ISP / DIP / LoD；不触及 A1（`BattleSession` 零改动）、
  A2（不新增单例 / `getInstance()`）、A3（不新建虚拟线程）、A4 / A5（Nacos / 消息路由不涉及）、
  A6（纯 Java 重构，无 C++ 语义变更）、A7 / A8（battle 内 ID / 线格式不涉及）、A9（不读取外部源码）
- 纯 Java 重构，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步 `SceneServerAnalysis`
- 回归：`mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`、
  `mvn -pl scene-server test`、全模块 `mvn test`（先 export JDK 21）

## 批次进度

| 批次 | 范围 | 状态 |
|---|---|---|
| A | sight 视野（18 类，13 纳入 + 5 边界个案定稿） | 已完成（2026-11-08，定向 12 / 模块 1086 / 全模块全绿） |
| B1 | 空间 / 移动 / 道具 / gameobject 的 8 个 service / dao 类 | 已完成（2026-11-08，定向 12 / 模块 1086 / 全模块全绿） |
| B2 | 批次 B 剩余 11 个 pojo 类 + 契约白名单口径定稿 | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
| C1 | 战斗数值 / 效果体系 service 侧（25 类，4 个边界个案定稿） | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
| C2 | 批次 C 剩余 pojo 类 + 清单扩展（13 纳入 + 1 边界个案定稿） | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
| D1 | AI 行为树 BehaviorNode 继承体系（63 类，2 个 package-private 定稿） | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
| D2 | AI 行为树剩余 15 个独立类（12 纳入 + 3 边界个案） | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
| E | battle 核心残留 + 接口与边界定稿（60 类，24 纳入 + 36 永久排除） | 已完成（2026-11-08，定向 13 / 模块 1087 / 全模块全绿） |
