## Context

B 档 9 类实测（`grep -rn` + 逐文件读源码）分两类：

| 类 | kind | 字段 getter | 需迁出的逻辑方法 | 零调用死代码 |
|---|---|---|---|---|
| `AttributeType` | enum | `getDisplayName`/`getPropertyName`/`isAffectedByBuff` | — | `getByPropertyName` |
| `BattleState` | enum | `getCode` | — | `fromCode` |
| `DamageType` | enum | `getCode`/`getName`/`getDamageMultiplier` | `fromCode`/`canBeDefended`/`isDOT`（0 生产 / 47 测试） | — |
| `GameObjectCamp` | enum | `getCode` | `fromCode`（6 生产 / 14 测试） | — |
| `GameObjectType` | enum | `getCode`/`getName` | — | `fromCode`/`fromName` |
| `GameUnitType` | enum | `getCode`/`getChineseName`/`getEnglishName` | — | `fromCode` |
| `PassiveSkillTriggerType` | enum | `getCode` | `fromCode`（1 生产） | — |
| `SkillState` | enum | `getName`/`getValue` | `isRunning`（9 生产）/ `canBeInterrupted`（1 生产） | `fromValue`/`toString` |
| `AttributeModifier` | class | 10 个 getter | `update`（1 生产）/ `deactivate`（1 生产） | `toString` |

`AttributeModifier` 顶层是 `class`（内部有个 `enum ModifierType` 被上一轮探针误判成 enum），
带可变状态与 3 个构造器（其中 `nowMillis` 已参数化，符合「构造器不触达时间源」）。

## Goals / Non-Goals

- Goals：9 类 Lombok 化 + 逻辑迁就近 service + 销项（30→21）；生产/测试调用点全部改通；
  门禁代码不改；全量回归通过；3 个子批各自单独 commit（不 push）。
- Non-Goals：不触及 C/D 档；不改门禁判据代码；不改构造器时间源；不 push。

## Decisions

### 决策 1：用户三个选择的组合解读（自洽性核对）

用户裁定：9 个全做 + 逻辑「一律迁出 service」+「仅销项不改进门禁」。三者自洽：

- 「一律迁出」把枚举/class 里所有手写方法（静态查找、实例谓词、可变状态逻辑、自定义 toString）
  迁到 service 或删死代码，源码只剩常量 / 字段 / 构造器 / Lombok 注解 → 真的零手写方法；
- 此时从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 销项，`pojoClassesHoldNoHandwrittenMethods`
  （未登记类须零手写方法）自然通过，`knownPojoHandwrittenClassesAreStillImpure`
  （登记类须确有手写方法）也因销项不再检查它们 → **门禁代码一行不用改**，与「仅销项」一致。

### 决策 2：就近静态判定 service（对齐 `UserNetInfoService` 先例）

每个有逻辑要迁的类配一个 `implements InBattleService` 的静态 service，放各自包，方法为
`static`，调用点从 `Enum.method(x)` / `enumInstance.method()` 改成 `XxxService.method(enumInstance, x)`：

| service（新建） | 承载 | 主要调用点改动 |
|---|---|---|
| `damage/DamageTypeService` | `fromCode(int)`、`canBeDefended(DamageType)`、`isDOT(DamageType)` | `DamageTypeTest` 47 处（生产 0） |
| `gameobject/base/GameObjectCampService` | `fromCode(int)` | `BattleMapNpcManager`/`BattleSpawnSystem`×3/`SightSystem`×2 共 6 + `GameObjectCampTest`/`CampRelationServiceTest` 14 |
| `passive/PassiveSkillTriggerTypeService` | `fromCode(int)` | `PassiveSkillConfigManager:240` |
| `skill/SkillStateService` | `isRunning(SkillState)`、`canBeInterrupted(SkillState)` | `SkillStateSyncSystem` 6、`GameUnit` 2、`MoveRejectStateSyncService` 1、`Skill.java:379` 1 |
| `attribute/AttributeModifierService` | `update(AttributeModifier,long)`、`deactivate(AttributeModifier)` | `HeroAttribute:272` |

静态方法、无状态、无需注入，不动 DI 装配图；service 与被迁类同包，就近可读。

### 决策 3：`isRunning` 同名方法甄别（防止误改）

全库 `.isRunning()` 生产调用点 19 个，但接收者分两类：

- **接收者是 `SkillState`（要改，共 9）**：`SkillStateSyncSystem:97,102,103,107,129,143`（`Snapshot.state`
  为 `SkillState`）、`GameUnit:1060,1068`（`skillSyncState` / 形参 `state` 均为 `SkillState`）、
  `MoveRejectStateSyncService:101`。改为 `SkillStateService.isRunning(state)`。
- **接收者是别的类（不动）**：`Skill.isRunning()`（`Skill.java:1450` 定义，`SkillManager`、
  `HeroAutoAttackSupport`、大量测试使用）、`BattleActorRuntime.isRunning()`/`BattleThreadContext`、
  `SceneGlobalActorRuntime`、`BattleSession.isRunning()`。这些是各自类的状态方法，与 `SkillState` 无关。

`Skill.java:379 state.canBeInterrupted()` 接收者是 `SkillState`（字段 `private SkillState state`），
改成 `SkillStateService.canBeInterrupted(state)`。

### 决策 4：零调用死代码直接删除，不迁到 service

6 个查找方法（`BattleState.fromCode`、`GameObjectType.fromCode/fromName`、`GameUnitType.fromCode`、
`SkillState.fromValue`、`AttributeType.getByPropertyName`）实测零生产零测试调用；
2 个自定义 `toString`（`SkillState` 的 `name(value)`、`AttributeModifier` 的格式化串）无断言、
无字符串拼接、无日志 `{}` 依赖。按 `battle-pojo-anemia` req「SHALL NOT 迁移死代码」与
A 档 `CombatResult.toString` 先例，直接删除，SHALL NOT 用 `@ToString` 造不同语义的替代。
`DamageType` 无自定义 `toString`，测试断言的 `"PHYSICAL"` 等是 enum 默认 `name()`，保持不变。

### 决策 5：`AttributeModifier` 的 `@Setter` 与可变状态

10 个字段中 7 个 `final`（`id/name/attributeType/modifierType/value/percentValue/duration`）、
3 个可变（`startTime/endTime/active`）。`@Getter` 生成全部 getter（含 `boolean active → isActive()`），
`@Setter` 只为非 final 的 3 个生成 setter。service 的 `update`/`deactivate` 通过
`getStartTime/getEndTime/isActive/setActive` 读写，行为与原方法体一致。
3 个构造器（含已参数化的 `nowMillis`）与内部 `enum ModifierType` 保留不动。

### 决策 6：门禁不改 + 修订 `primitive-exceptions` spec

- `BattleLayerContractTest` 只删 9 个 FQN（30→21）、同步 Javadoc 计数、新增语义锁定测试
  `batchBClassesShallBeCleanAndUnregistered`（断言 9 类零手写方法、未登记、service 方法语义正确）；
  `HANDWRITTEN_METHOD_DECL`、`pojoClassesHoldNoHandwrittenMethods` 等判据代码不动。
- `battle-pojo-primitive-exceptions` spec 的「原语例外登记」与本轮「一律迁出」冲突，
  用 MODIFIED 明确：枚举查找/谓词/可变状态逻辑 SHALL 迁出、SHALL NOT 登记为例外；
  `D1_ALLOWED_METHODS` 里 `GameUnit` 的 8 个事件通知是另一批、保持不变。

### 决策 7：三子批拆分

- **B1**：8 个纯枚举 + 4 个 service（`DamageType`/`GameObjectCamp`/`PassiveSkillTriggerType`/`SkillState`）
  + 全部生产/测试调用点改动 + 销项 8 FQN（30→22）+ 语义锁定测试 + 定向回归 + 单独 commit。
- **B2**：`AttributeModifier` + `AttributeModifierService` + `HeroAttribute` 调用点 + 销项最后 1 FQN
  （22→21）+ 定向回归（`HeroAttributeTest`）+ 单独 commit。
- **B3**：真红验证、全量 `mvn test` + `check_all.py` 6 步 + `clean install` + `openspec validate`、
  勾齐 tasks、归档、同步 2 个主 spec、总索引进度（30→21）、最终 commit。

## Architecture Principles Compliance

| 项 | 触及 | 说明 |
|---|---|---|
| SRP | 是 | 9 类回归纯数据；查找/谓词/状态逻辑各归就近 service |
| DIP / LoD | 是 | 调用点依赖 service 静态方法，单向 |
| A2 单例 DI 图 | 否 | service 为无状态静态工具，非进程级单例，无 `getInstance()` |
| A6 完整复刻 C++ | 否 | 纯 Java 重构，`GameObjectCamp.fromCode` 默认值 `ALL_PEACE` 等 C++ 语义原样保留在 service |
| A9 外部源码只读 | 否 | 未读写 C++ |
| 4.1 战斗内四层 | 是 | 9 类仍各 `implements InBattlePojo` 恰好一个契约；service `implements InBattleService` |
| 4.1.1 POJO 严格判据 | 是 | 本轮是该判据的 B 档销项执行 |
| 3 编码/行尾 | 是 | 改既有 Java 保 CRLF，新增 service 纯 CRLF；Lombok import 按 checkstyle 分组 |

## Risks / Mitigations

- **`isRunning` 误改同名方法**：逐接收者甄别（决策 3），只改 9 处 `SkillState` 调用；
  `test-compile` + 全量 `mvn test` 兜底。
- **调用点遗漏**：`grep ClassName.method` 全量清单 + 改完后再 grep 确认零残留。
- **`toString` 隐式行为**：确认无断言/拼接/日志依赖（决策 4）。
- **`@Getter` 生成签名不匹配**：`boolean` 字段生成 `isXxx()` 与原手写一致；`test-compile` 验证全库调用点。
- **stale 登记**：剩余 21 项仍确有手写方法，门禁自然通过；真红验证把某手写方法写回销项类应 FAIL。
