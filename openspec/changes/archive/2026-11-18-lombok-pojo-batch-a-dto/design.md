## Context

`BattleLayerContractTest.KNOWN_POJO_HANDWRITTEN_CLASSES` 是「POJO 严格零手写方法」
判据的渐进缺口清单，现有 35 项。全库实测（按方法体形态分类）分 4 档：

| 档 | 数量 | 形态 | 本轮 |
|---|---|---|---|
| A 纯 DTO | 5 | 只有纯 getter/setter、`equals`/`hashCode`/`toString` | **做** |
| B 枚举 | 9 | `fromCode`/`fromName`/`getByTypeId` 静态查找 + `isXxx` 谓词 | 后续 |
| C 值对象/少量逻辑 | 11 | `Position.distance`、`Vector3.add/dot/cross`、`getFinalValue` 等，调用点密集 | 后续 |
| D 大类继承体系 | 10 | `GameUnit`（228 方法/1665 行）、`Hero`、`NPC`、`GameObject`、`BattleInfo` 等 | 后续独立 change |

用户裁定：本轮只做 A 档；B/C 档的枚举查找与值对象原语「一律迁出到 service」；
D 档单独开后续 change 分批。

## Goals / Non-Goals

- Goals：A 档 5 类完成 Lombok 化与销项；清单 35→30；语义锁定测试；全量回归通过；
  单独本地 commit（不 push）。
- Non-Goals：不触及 B/C/D 档；不修订 `battle-pojo-primitive-exceptions` spec
  （B/C 档那轮再评估）；不改构造器时间源；不动 `GameUnit` 继承体系；不 push。

## Decisions

### 决策 1：逐类 Lombok 映射（调用点零改动是关键约束）

实测 5 类调用点：`getBattleId` 162、`getBattleName` 14、`getPlayerId` 18、
`getLifeSteal` 7、`getTimestamp` 4、`getMessageBytes` 3 等。Lombok 生成的方法签名
必须与手写完全一致，否则这些调用点全断：

| 类 | 删掉的手写方法 | Lombok 注解 | 签名核对 |
|---|---|---|---|
| `BattleSeed` | 6 个 getter | `@Getter` | `getBattleId()` 等，均为 `private final` 字段 |
| `BattleMessageContext` | 5 个 getter | `@Getter` | `getCtx()` 返回 `ChannelHandlerContext`、`getMessageBytes()` 返回 `byte[]` |
| `BattlePlayer` | 3 getter + `isReady()` + `setReady()` | `@Getter` + `@Setter` | `private boolean ready` → Lombok 生成 `isReady()`/`setReady(boolean)`；其余 3 个 `final` 字段只生成 getter |
| `BattleUserInfoId` | 2 getter + 2 setter + `equals` + `hashCode` | `@Getter` + `@Setter` + `@EqualsAndHashCode` | 字段为 `Long`（包装类型），Lombok 生成 `getBattleId(): Long` 一致 |
| `CombatResult` | 3 getter + `toString()` | `@Getter` | `private boolean targetKilled` → `isTargetKilled()` 一致 |

`@Setter` 加在类上时，`final` 字段不会生成 setter；`BattlePlayer` 只有 `ready`
非 final，故结果恰好是原来的 `setReady` 一个。

### 决策 2：`CombatResult.toString()` 删除而非用 `@ToString` 替代

手写 `toString()` 是 `String.format("CombatResult{damage=%d, ...}", damageResult.getFinalDamage(), ...)`，
含跨对象取数（`getFinalDamage`/`isCritical`/`isDodged`）与自定义字段名，属「有逻辑的
展示方法」而非纯访问器。全库 grep 确认**零调用点**（`DamageCalculator` 只 `new CombatResult(...)`，
无日志/断言使用该字符串）。

- 用 Lombok `@ToString` 会得到不同格式（`CombatResult(damageResult=..., lifeSteal=..., ...)`）
  且把整个 `DamageResult` 对象的 `toString` 嵌进来，反而改变语义、可读性更差。
- 按 `battle-pojo-anemia` req「贫血化 SHALL 分批验证且 SHALL NOT 迁移死代码」，
  零调用点方法直接删除，不迁到 service。
- 若将来真需要调试字符串，应在 service 层按格式化需求重建（登记后续待办）。

### 决策 3：`BattleUserInfoId.equals/hashCode` 语义等价核对

手写 `equals` 用 `getClass()` 判定 + `Objects.equals(battleId, that.battleId) && Objects.equals(userId, that.userId)`，
`hashCode` 用 `Objects.hash(battleId, userId)`。Lombok `@EqualsAndHashCode`：

- 默认包含所有非 static 非 transient 实例字段 = `battleId`、`userId`（`serialVersionUID`
  是 `static final`，自动排除）；
- `equals` 用 `instanceof` + `canEqual`，对本类（`final` 未修饰、但全库实测无子类）
  与 `getClass()` 版本在现有对象集上等价；
- `hashCode` 具体数值实现变化（Lombok 累积式 vs `Objects.hash`），但契约
  「相等 ⇒ 同 hash、不等 ⇒ 尽量不同」保持；全库无 `hashCode()` 具体值断言。
- 保留 `implements Serializable` 与 `serialVersionUID = 1L`，删除 `java.util.Objects` import。

### 决策 4：构造器时间源不扩范围

`BattleMessageContext`（`timestamp = System.currentTimeMillis()`）与 `BattlePlayer`
（`joinTime = System.currentTimeMillis()`）构造器自带时间源，与
`battle-pojo-anemia` req「pojo 构造器 SHALL NOT 触达系统时间或随机源」相悖。但：

- 这是**既存**状态，本轮 Lombok 化只删访问器、不动构造器；
- 构造器无返回类型，`HANDWRITTEN_METHOD_DECL` 与 `methodBodies` 都不匹配，
  不触发任何现有门禁；
- 修复需把 `nowMillis` 参数化并改所有构造调用点，属独立 change。

按「不扩范围」登记为后续待办，本轮不动，在 tasks 与汇总里显式说明。

### 决策 5：判据基准登记（本轮不实施）

用户在 4 档分级时裁定：B/C 档的枚举查找 `fromCode/fromName/fromValue/getByXxx` 与
值对象原语 `distance/add/dot/cross/getFinalValue` **一律迁出到 service**，不保留在
POJO。这与既有 `battle-pojo-primitive-exceptions` spec「访问器等价原语可显式登记保留」
存在冲突——该 spec 的修订 SHALL 在 B/C 档那轮连同具体迁移一起评估，本轮只登记方针、
不改 spec、不动那些类。D 档（`GameObject→GameUnit→Hero/NPC` 继承体系）单独开后续
change 逐层拆子批。

## Architecture Principles Compliance（openspec/config.yaml design rules）

| 项 | 是否触及 | 说明 |
|---|---|---|
| SRP | 是 | 5 类回归纯数据载体，访问器由 Lombok 生成 |
| OCP / LSP / DIP / ISP / LoD / CARP | 否 | 无扩展点、继承、依赖、接口变化；`implements` 契约保持 |
| A1 线程边界 | 否 | 不涉及 `BattleSession` |
| A2 单例 DI 图 | 否 | 无 `getInstance()`；`BattleSeed` 仍由 `BattleComponent` 图绑定 |
| A3 / A4 / A5 | 否 | 不涉及线程 / Nacos / 路由 |
| A6 完整复刻 C++ | 否 | 纯 Java 重构，无 C++ 语义变更、无死代码迁移 |
| A7 GUID / A8 协议 | 否 | — |
| A9 外部源码只读 | 否 | 未读未写 C++ |
| 4.1 战斗内四层 | 是 | 5 类仍各 `implements InBattlePojo` 恰好一个契约 |
| 4.1.1 POJO 严格判据 | 是 | 本轮正是该判据的销项执行 |
| 4.2 进程级/TCP 四层 | 否 | 不触及 |
| 3 编码/行尾 | 是 | 改既有 Java 保持原 CRLF；新增 Lombok import 按 checkstyle 分组 |

## Risks / Mitigations

- **Lombok 生成签名与手写不一致导致调用点编译断**：逐类核对（决策 1），
  `test-compile` + 全量 `mvn test` 兜底。
- **`equals/hashCode` 语义偏移**：无子类、无具体值断言，契约等价（决策 3）。
- **stale 登记**：`knownPojoHandwrittenClassesAreStillImpure` 会校验剩余 30 项
  仍确有手写方法；`pojoClassesHoldNoHandwrittenMethods` 会校验销项的 5 类零手写方法。
- **真红验证**：把某个手写 getter 写回销项类，两个门禁 SHALL FAIL。
