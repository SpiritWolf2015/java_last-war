## Context

D 档实测（`grep -rn` + 逐文件读源码 + 逐方法声明扫描 + 调用点按方法名粗估）：

| 类 | 行数 | 字段 | 手写方法 | 构成 | 调用点粗估 |
|---|---|---|---|---|---|
| `GameObject` | 275 | 18 | 42 | 34 纯访问器 + 8 派生 | 2529（通用名高估） |
| `GameUnit` | 1665 | 95 | 229 | ~214 访问器 + 14 逻辑/工具 + 派生 getter/联动 setter | 377（34 个关键方法名） |
| `Hero` | 585 | 62 | 44 | 已有 `@Data`；32 getter 多为数组/派生访问 + 2 逻辑 | 291（35 方法名） |
| `NPC` | 281 | 13 | 25 | ~20 纯访问器 + 5 派生 | 136（24 方法名） |

共 340 手写方法。通用名（`getObjectId` 614 / `getPosition` 114 / `setPosition` 136 /
`isAlive` 41 / `toString` 75 等）大量高估，粗估仅用于风险排序，实施时 SHALL 逐接收者核实。

**继承链**：`GameObject(Serializable, abstract) ← GameUnit(abstract) ← Hero / NPC(abstract)`；
父类字段全 private，子类经 getter 访问；`new Hero(` 215 处、`new NPC(` 25 处、
`extends GameUnit` 42 处、`extends GameObject` 2 处。

**5 个硬约束**：

1. `D1_ALLOWED_METHODS` 登记 GameUnit 8 项（`normalizePermille` + 7 个 `notifyXxx`），
   门禁 `d1AllowedMethodsAreDeclaredAndNonRedundant` 与
   `gameUnitEventNotificationsShallBeRegistered` 断言它们"在类中确有声明"。GameUnit 销项
   （零手写方法）必须同步改造该判据；C 档 spec 的「门禁判据代码不改」仅约束 C 档，
   D 档由本 change 的 spec delta 论证。
2. `Serializable` + `serialVersionUID` 在 4 类均存在；`@Data` 在子类生成 equals/hashCode
   会有 `callSuper=false` 语义歧义，父类 SHALL NOT 生成 equals/hashCode/toString。
3. `Hero` 已有 `@Data` 但 44 个手写方法覆盖它；其 `getGoodsXxxAt` 等 32 个 getter 多为
   数组下标/派生访问，Lombok 生成签名与语义均不同。
4. `GameObject` 构造器含 `UUID.randomUUID()` 与 `System.currentTimeMillis()`，触达随机/时间源，
   与 `battle-pojo-anemia`「构造器不触达时间源」requirement 相悖（既存缺口），
   且 215 处 `new Hero(` 走 super 构造链，参数化会牵动大量调用点。
5. 派生/联动方法（如 `GameObject.setPosition(Position)` 拆解三字段、
   `GameUnit.setSummonTotalLife` 联动、`isAlive` 派生）签名与 Lombok 生成不一致，
   SHALL 迁就近 service 而非保留在 pojo。

## Goals / Non-Goals

- Goals：4 类分 4 批 Lombok 化 + 派生逻辑迁就近 service + 销项（4→0）；生产/测试调用点
  全部改通；每批独立回归与单独 commit；change 全部批次完成才同步主 spec 并归档。
- Non-Goals：不改 GameObject 构造器时间/随机源（既存缺口另开 change，与
  `BattleMessageContext`/`BattlePlayer` 同批）；不在本轮改 `D1_ALLOWED_METHODS` 判据
  （D2 批处理）；不改门禁判据的其它部分；不 push。

## Decisions

### 决策 1：按类拆 4 子批、父类→子类，GameUnit 内部再拆方法组

用户裁定按类拆、本轮只做 D1。顺序 **D1 GameObject → D2 GameUnit → D3 Hero → D4 NPC**：
父类先改，子类仍在 `KNOWN_POJO_HANDWRITTEN_CLASSES` 清单内保留手写方法，
其经 getter 访问父类字段的调用点因 Lombok 生成签名一致而零改动；避免先改子类时
`@Data` 的 `callSuper` 语义歧义。GameUnit 229 方法最重，内部再按方法组拆小批
（纯访问器 / 派生 getter / 联动 setter / 逻辑与 notify），具体拆法在 D2 轮次实测后定。

### 决策 2：GameObject 用 `@Getter/@Setter`，不生成 equals/hashCode/toString

GameObject 34 个纯访问器交 Lombok `@Getter/@Setter`（不生成 equals/hashCode/toString），
以保持 Serializable 序列化形状不变、避免子类继承链上 `callSuper` 歧义，
且 `hashCode/equals` 若在父类生成会影响子类值语义。字段 `serialVersionUID` 保留。

### 决策 3：GameObject 8 个派生方法迁 `GameObjectService`

`getPosition` / `setPosition` / `getDirection` / `setDirection` / `getDistance` /
`getDebugString` / `isAlive` 迁就近静态 `GameObjectService`（`implements InBattleService`）；
`toString()` 为 `@Override` 且委托 `getDebugString`，按实测调用点决定：
零 GameObject 实例调用则直接删（Object 默认 toString 无格式依赖），
有调用点则统一改调 `GameObjectService.toDebugString`。
逻辑 SHALL 与原文一致（如 `isAlive` 为 `active && !destroyed`、
`getDistance` 用两对象 posX/Y/Z 欧氏距离）。

### 决策 4：调用点按编译错误清单驱动，通用名逐接收者甄别

复用 C3/C5 验证过的做法：先改 pojo 与建 service，`mvn compile` / `test-compile` 只对
目标类对象报「找不到符号」，据此按 (文件,行,方法) 精确把 `RECV.method(...)`
替换为 `Service.method(RECV, ...)` 并自动补 import；Object 方法（toString）单独实测；
链式接收者与 javac 100 错误上限按 C3 经验迭代收敛。

### 决策 5：构造器时间/随机源既存缺口另开 change

GameObject 构造器的 `UUID.randomUUID()` / `System.currentTimeMillis()` 属既存缺口，
参数化会牵动 215 处 `new Hero(` 构造链，超出本轮「只做一块」范围；
在 tasks 后续待办登记，与 `BattleMessageContext`/`BattlePlayer` 构造器时间源同批参数化。

### 决策 6：`D1_ALLOWED_METHODS` 判据随 D2 GameUnit 销项

GameUnit 销项时 8 个登记方法全部迁出，`d1AllowedMethodsAreDeclaredAndNonRedundant` 的
"登记项在类中确有声明"断言与 `gameUnitEventNotificationsShallBeRegistered` 需同步改造
（清空登记、改为断言 notify 已迁入 service），由 D2 批的 spec delta 论证；本轮不动。

### 决策 7：门禁销项与语义锁定测试

每批销 1 FQN（4→3→2→1→0）、Javadoc 计数同步、新增对应语义锁定测试
（零手写方法、未登记、service 语义断言）。`knownPojoHandwrittenClassesAreStillImpure`
确认剩余登记类仍确有手写方法。

## Risks / Mitigations

- 继承链上子类调用父类 getter：Lombok 生成签名与手写一致，编译 + 全模块回归兜底。
- `Serializable` 序列化：不新增/删除字段，不生成 equals/hashCode/toString，序列化形状不变。
- 派生方法语义：`GameObjectService` 逐方法对齐原文，语义锁定测试断言关键输出。
- 通用名误改：编译清单驱动 + 接收者甄别，其它类同名方法零改动。

## Open Questions

- D2 GameUnit 内部按方法组的具体拆法（229 方法、95 字段、D1 判据）待该轮实测后定。
- GameObject 构造器时间/随机源参数化的调用点改造范围，待后续 change 实测。

### 决策 8：D1 实施订正（2026-11-19，全库实测复核）

实施时逐方法实证推翻了 Context 中「派生方法仅父类使用」的隐含假设：

- **继承链调用面**：`GameUnit` / `Hero` / `NPC` 仅 override 了 `isAlive()` 与 `toString()`，
  其余 6 个派生方法（`getPosition`/`setPosition`/`getDirection`/`setDirection`/
  `getDistance`/`getDebugString`）全部继承自 `GameObject`。删父类方法后，子类实例上的
  调用点（约 230 处）全部报「找不到符号」，由编译错误清单驱动 4 轮迭代收敛
  （main 3 轮含 100 上限截断、test 4 轮同因截断；每轮 `clean test-compile` 强制重编译，
  首次增量编译缓存曾造成「零错误」假象）。
- **Mockito stub 失效**：`when(mock.getPosition()).thenReturn(...)` 被替换为
  `when(GameObjectService.getPosition(mock))` 后，静态 service 调用无法被 Mockito stub
  （`MissingMethodInvocationException` / `WrongTypeOfReturnValue`）。实测 77 处
  `when(GameObjectService.getPosition/getDirection(...))` 全部改造成 stub 底层 Lombok
  getter（`getPosX/Y/Z`、`getDirectionX/Y/Z`），多值 `thenReturn` 拆为
  `thenReturn(v1, v2)` 保持逐次取值语义；2 处 `verify(...).setPosition(...)` 改
  `verify(...).setPosX(anyDouble())`（service 内部经 setter 写字段）。
- **null stub 语义消失**：`GameObjectService.getPosition` 恒返回坐标对象，不再可 stub
  为 null。`MoveManagerTest.testMoveToInvalidTargetUnit` 原依赖该 null 跳过距离检查，
  迁移后目标有坐标、初始速度为零时 `moveToPosition` 安全停止，断言诚实适配为
  `assertDoesNotThrow` + `assertFalse(isMoving())`，DisplayName 同步说明。
- **toString 格式断言**：`GameObjectTest` 断言 `toString()` 返回 `getDebugString` 格式串，
  故 service 保留 `toDebugString`（委托 `getDebugString`），该调用点改调 service；
  `GameUnit`/`Hero`/`NPC` 各自 override `toString`，不受父类删除影响。
- **构造器时间/随机源**：`UUID.randomUUID()` / `System.currentTimeMillis()` 按决策 5
  原样保留，未在 D1 牵动 215 处 `new Hero(` 构造链。
- **5 处行宽**：批量替换使行变长，`checkstyle` 报 5 处 >120，按 `, ` / `:` 折行修复。
- **残留甄别**：`unit.isAlive()`（GameUnit override）、`info.getPosition()`（BattleUserInfo
  的 int 座位）、`t.isAlive()`（Thread）等 53 处命中均为别的类同名方法，SHALL NOT 改动；
  编译通过 + 全模块回归确认目标类调用点零残留。
