## Why

上一轮 `enforce-lombok-pojo-purity` 与 `enforce-rules-ci-and-pojo-purity` 建立了
「POJO 严格零手写方法」判据与 `BattleLayerContractTest.KNOWN_POJO_HANDWRITTEN_CLASSES`
渐进缺口清单，并示范销项了 `AStarPathResult`（试点）与 `UserNetInfo`（业务判定迁 service）。
清单仍余 35 个类。全库实测显示这 35 个类难度分 4 档：A 纯 DTO（5）、B 枚举查找（9）、
C 值对象/少量逻辑（11）、D 大类继承体系（10，`GameUnit` 228 方法）。

本轮按用户裁定先做 **A 档 5 个纯 DTO**：`BattleSeed`、`BattleMessageContext`、
`BattlePlayer`、`BattleUserInfoId`、`CombatResult`——它们只有纯 getter/setter 与
`equals`/`hashCode`/`toString`，可用 Lombok 注解接管，零调用点改动，作为后续批次的
低风险样板。B/C/D 档留后续 change 逐批推进。

## What Changes

- 5 个类删掉手写访问器，改用 Lombok 注解：`@Getter` / `@Setter` / `@EqualsAndHashCode`；
  `CombatResult.toString()`（零调用点的自定义格式化，含跨对象取数）按既有
  `battle-pojo-anemia`「SHALL NOT 迁移死代码」直接删除，不加 Lombok 替代。
- 从 `KNOWN_POJO_HANDWRITTEN_CLASSES` 删除这 5 个 FQN（35 → 30），同步注释计数；
  新增语义锁定测试断言 5 类零手写方法、未登记、访问器仍可用。
- 记录判据基准（用户在 4 档分级时裁定）：B/C 档的枚举查找 `fromCode/fromName` 与
  值对象原语 `distance/add/dot` 一律迁出到 service；D 档继承体系单独开后续 change
  分批。这两条本轮不实施，仅在 design/tasks 登记为后续批次的既定方针。

## Capabilities

### Modified Capabilities

- `battle-pojo-anemia`：新增「渐进缺口清单 SHALL 随批次收敛、纯 DTO 类完成 Lombok 化后
  SHALL 销项」的可观察验收，作为既有「零手写方法」与「业务判定迁 service 并销项」
  requirement 的批次执行补充。

## Impact

- **代码**：5 个 POJO 类 + `BattleLayerContractTest`（销项 5 行、注释计数、新增测试）。
  构造器、`implements`、`Serializable`、`serialVersionUID` 全部保留。
- **调用点**：零改动——Lombok 生成的方法签名与手写一致（含 `boolean` 的 `isXxx()`）。
- **语义差异**：`BattleUserInfoId.hashCode()` 具体数值实现由 `Objects.hash` 变为
  Lombok 累积式，契约（相等⇒同 hash）不变；`CombatResult` 不再有自定义 `toString()`
  （零调用点）。`equals` 对无子类场景等价。
- **C++ 语义**：无变更。纯 Java 重构，按 `移植文档沉淀规则.md` 第 4 节工程化例外
  不派 doc-syncer，在归档说明里注明。
- **不做**：不触及 B/C/D 档任何类；不引入新依赖（Lombok 已在 scene-server）；
  不改动构造器时间源（`BattleMessageContext` / `BattlePlayer` 的
  `System.currentTimeMillis()` 属既存缺口，登记为后续待办）；不 push。
