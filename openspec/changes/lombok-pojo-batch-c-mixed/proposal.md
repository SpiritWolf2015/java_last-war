## Why

接 B 档（`lombok-pojo-batch-b-enums`，9 类销项，30→21）。渐进缺口清单剩余 **21 类**，
实测共 677 个手写方法，访问器（getter/setter/is）占 90% 以上，约 70 个方法全库零调用。
原登记「C 档 11 值对象 / D 档 10 大类」为粗分，实测后按同构与风险递增重划为 6 块，
本 change 承载 C1~C5 五个子批；D 档继承体系（`GameObject→GameUnit→Hero/NPC`，
340 方法 / 1666 行、`GameObject implements Serializable`）另开 change。
用户裁定：6 块划分，本轮建 change 并实施第一批 C1。

## What Changes

- **执行顺序 C1→C2→C4→C5→C3**（值对象原语调用点散布最广，放最后）：
  - C1 遗留枚举 4 类：`AIState`/`StatusType`/`GoodsType`/`SkillType`，与 B 档同构。
  - C2 小 DTO 4 类：`EnterBattleResult`/`MoveDirResult`/`NavMapSnapshot`/`InventoryItem`。
  - C4 中型 DTO/配置 4 类：`DamageResult`/`GoodsConfig`/`PassiveEffectConfig`/`PassiveSkillConfig`
    （实测后拆 C4a / C4b 两小批，见 design 决策 8）。
  - C5 协议/用户态 2 类：`BattleInfo`/`BattleUserInfo`（`fromProto`/`toProto`/`fromCode`）。
  - C3 值对象原语 3 类：`Position`/`Vector3`/`AttributeValue`（调用点 769/1739/195）。
- **逻辑一律迁就近静态 service**：查找、谓词、值对象原语、派生计算与协议转换迁各自就近
  `implements InBattleService` 静态 service（对齐 `UserNetInfoService` 先例，不动 DI 装配图）；
  字段访问器交 Lombok；零调用死代码按 `battle-pojo-anemia`「SHALL NOT 迁移死代码」直接删除。
- **门禁代码不改**：每批销项后 `pojoClassesHoldNoHandwrittenMethods` 自然放行，
  `knownPojoHandwrittenClassesAreStillImpure` 确认剩余登记项仍含手写方法；补语义锁定测试。
- **修订 `battle-pojo-primitive-exceptions` spec**：明确值对象原语与派生计算 SHALL NOT 登记为例外。

## Capabilities

### Modified Capabilities

- `battle-pojo-anemia`：新增「值对象值语义、派生计算与协议转换逻辑 SHALL 迁入 service 并销项」验收。
- `battle-pojo-primitive-exceptions`：修订原语例外判据，明确值对象原语不登记例外。

## Impact

- **代码**：21 个 POJO 分 5 批 Lombok 化；新建若干就近静态 service；改生产/测试调用点；
  每批单独本地 commit（不 push）。
- **门禁**：`BattleLayerContractTest` 分 5 批销项 21 FQN（21→17→13→9→7→4），
  Javadoc 计数同步、每批补语义锁定测试；总索引进度 21→4；门禁判据代码不动。
- **语义**：零调用死代码直接删除；值对象原语迁 service 后行为不变；
  C5 的 protobuf 转换迁 service 后协议字段 SHALL 保持不变。
- **C++ 语义**：无变更，纯 Java 重构，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **不做**：D 档继承体系另开 change；不改构造器时间源（既存缺口）；不 push。
