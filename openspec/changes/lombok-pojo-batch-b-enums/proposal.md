## Why

接 A 档（5 个纯 DTO 销项，35→30）。本轮销项渐进缺口清单里的 **B 档 9 个类**：实测其中 8 个是纯枚举
（`AttributeType`、`BattleState`、`DamageType`、`GameObjectCamp`、`GameObjectType`、`GameUnitType`、
`PassiveSkillTriggerType`、`SkillState`），第 9 个 `AttributeModifier` 是误分组的 `class`（带可变状态
`startTime/endTime/active` 与 `update/deactivate` 业务逻辑）。用户裁定 9 个全做。

## What Changes

- **逻辑一律迁出到就近静态判定 service**：按用户裁定，枚举/class 的静态查找
  （`fromCode`/`fromName`/`fromValue`/`getByPropertyName`）、实例谓词（`isRunning`/`canBeInterrupted`/
  `isDOT`/`canBeDefended`）、可变状态逻辑（`update`/`deactivate`）全部迁到各自就近的
  `implements InBattleService` 静态 service（对齐 `UserNetInfoService` 先例，不动 DI 装配图）。
- **字段访问器交 Lombok**：9 个类加 `@Getter`（`AttributeModifier` 另加 `@Setter` 供 service 写
  `startTime/endTime/active`），删除全部手写 getter/setter；签名与调用点一致。
- **零调用死代码直接删除**：6 个零生产零测试调用的查找方法（`BattleState.fromCode`、
  `GameObjectType.fromCode/fromName`、`GameUnitType.fromCode`、`SkillState.fromValue`、
  `AttributeType.getByPropertyName`）与 2 个自定义 `toString`（`SkillState`、`AttributeModifier`，
  无断言/日志依赖）按既有 `battle-pojo-anemia`「SHALL NOT 迁移死代码」直接删除，不迁到 service。
- **门禁代码不改**：迁出/删除后 9 类源码真的零手写方法，从 `KNOWN_POJO_HANDWRITTEN_CLASSES`
  销项（30→21）后 `pojoClassesHoldNoHandwrittenMethods` 自然放行；补语义锁定测试。
- **修订 `battle-pojo-primitive-exceptions` spec**：该 spec 原先允许「访问器等价原语登记例外保留」，
  与用户本轮「一律迁出 service」裁定冲突。以 MODIFIED 声明枚举查找/谓词不属于登记例外、一律迁出，
  既有 `D1_ALLOWED_METHODS`（GameUnit 8 个事件通知）保持不变。

## Capabilities

### Modified Capabilities

- `battle-pojo-anemia`：新增「枚举/带状态 POJO 的查找与谓词逻辑 SHALL 迁入 service 并销项」验收。
- `battle-pojo-primitive-exceptions`：修订「原语例外」判据，明确枚举查找/谓词不登记例外、一律迁出。

## Impact

- **代码**：9 个 POJO 加 Lombok 注解、删手写方法；新建若干就近静态 service；改生产调用点
  （`SkillStateSyncSystem` 6、`GameUnit` 2、`MoveRejectStateSyncService` 1、`Skill.java` 1、
  `BattleSpawnSystem`/`SightSystem`/`BattleMapNpcManager` 等 `GameObjectCamp.fromCode` 6、
  `PassiveSkillConfigManager` 1、`HeroAttribute` 1）与测试调用点（`DamageTypeTest` 47、
  `GameObjectCampTest` 9、`CampRelationServiceTest` 5 等）改调 service。
- **门禁**：`BattleLayerContractTest` 销项 9 FQN（30→21）、Javadoc 计数、语义锁定测试；门禁判据代码不动。
- **语义**：`SkillState` 自定义 `toString`（`name(value)`）删除后回落 enum 默认 `name()`，无断言依赖；
  `AttributeModifier.equals/hashCode` 未手写、不受影响；`DamageType` 无自定义 `toString`，
  测试断言 `"PHYSICAL"` 用 enum 默认 `name()`，保持不变。
- **C++ 语义**：无变更，纯 Java 重构，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **不做**：不触及 C/D 档其余 21 个类；不改构造器时间源（既存缺口）；不 push。
