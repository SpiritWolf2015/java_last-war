## Why

`battle-scoped-message-routing` 建立四层契约时把 pojo 层留给了 Change 3：当时的判断是
「`GameObject` → `GameUnit` → `Hero` / `NPC` 继承体系贫血 POJO 化」。实测这批类仍是充血模型——
`GameUnit` 3746 行 / 67 个业务方法、`Hero` 30 个、`NPC` 10 个、`GameObject` 5 个，另有
`BattleInfo` / `BattleUserInfo` 共 9 个，合计 **121 个业务方法**（含重载）。这与用户最初
「把某一 BattleSession 内的代码严格改成 ctrl + service + dao + pojo 分层」的要求不符：
伤害、移动、技能、属性、控制效果等逻辑仍长在 POJO 上。Change 2 已补齐 dao / service 两层的
层次声明，现在开启第三阶段，按「一步步来」的既定节奏分批剥离。

## What Changes

- 把 pojo 层的业务方法分批迁入 service 层，使实现类最终只保留字段、构造与访问器
- 每批遵循同一范式：剥离逻辑 → 并入（或新建）职责匹配的 service → 改调用点 → 定向回归
- 只有**完全贫血**的类才 `implements InBattlePojo`；未贫血完的类不提前声明，避免契约语义失真
- 迁移前核实调用点；零调用的死代码项登记后按「不留零调用代码」处理，不迁移、不假装覆盖
- 按批次推进，已完成**第 1 批试点**（`BattleUserInfo` 战绩组）、**批次 3c**（复活状态计时
  + 注入范式落地）、**批次 3a**（伤害 / 治疗计算链 8 个方法逻辑外移）、**批次 3b**
  （死亡复活多态链）、**5.2d**（全部委托缝收口，`GameUnit` 已无业务方法）与
  **批次 4**（生命 / 法力 / 护盾 6 个方法）、**批次 5a**（移动组 4 个独立入口）与
  **批次 5b**（`UnitMovementState` 值对象 + 起步链 + `updateMove` + 11 个 helper）、
  **批次 6**（13 个属性修正方法迁移 + 9 个零调用死方法与 `DebuffEffect.java` 清理，见 D14）、
  **批次 7a**（`GameUnit` 侧剩余 9 个业务方法清零，见 D15）、
  **批次 7b-1**（生命周期 override 链 `initialize` / `destroy` / `onHeartBeat` 从 4 类迁出并按
  类型分发，见 D16）、**批次 7b-2a**（契约判定口径对齐 D1 显式登记 18 个原语 +
  3 个零调用死代码清理，见 D17）、**批次 7b-2b**（35 个业务方法迁入
  `BattleUnitBehaviorService` + 第 12 个窄接口，见 D18）、**批次 7b-3**（5 个类补
  `InBattlePojo` 声明 + 契约测试扩充，见 D18）；全部批次已完成，change 已归档
- 不改任何战斗语义、协议、数值、C++ 对齐结论与线格式；不引入进程级单例或全局反查表

## Capabilities

### New Capabilities

- `battle-pojo-anemia`：pojo 层贫血化契约——实现类只承载数据与访问器、业务逻辑迁入 service
  且行为不变、贫血化分批验证且不迁移死代码

### Modified Capabilities

（无。既有 `battle-layer-contract` 的三条 requirement 与 `battle-layer-dao-service-declaration`
的三条 requirement 描述的是层次声明与依赖单向，本轮不改变其行为约束，只扩大 pojo 层的落地范围。）

## Impact

- 主要落在 `scene-server`：`battle/model/`、`gameobject/` 继承体系、`battle/system/` 等承接
  service，以及 `scene-server/src/test/.../battle/layer/BattleLayerContractTest.java`
- 架构原则：触及 SRP / OCP / DIP / ISP / LoD 与 A1（`BattleSession` 只做 facade 单行委托）、
  A6（纯 Java 重构，无 C++ 语义变更）；不触及 A2（不新增 `getInstance()` / 手写单例）、
  A3（不新建虚拟线程）、A4 / A5（Nacos / 消息路由不涉及）、A7 / A8（battle 内 ID / 线格式
  不涉及）、A9（本轮不读取外部源码）
- 分期 change：tasks 按批次组织，本轮只勾选第 1 批，change 保持活动、暂不归档，
  全部批次完成后再同步主 spec 并归档
- 纯 Java 重构，无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步 `SceneServerAnalysis`
- 回归：每批跑定向 `mvn -pl scene-server -Dtest=... test`，批次收口时跑模块全量与全模块 `mvn test`
