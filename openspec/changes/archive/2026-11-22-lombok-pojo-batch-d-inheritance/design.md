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

### 决策 9：D2 两阶段、D2a 首个子批收窄（2026-11-19，全库实测订正）

D2 轮次实测把「229 方法」拆成更精确的结构，并发现两个影响方案的技术约束：

- **方法构成实测**：229 个手写方法 = 175 个纯访问器（单语句 get/set/is/can/has）
  + 54 个方法体含多重语句或复杂关键字的方法。按前缀另分出 13 个 OTHER
  （7 个 notify、`addListener`、3 个 private static 工具、`updateShieldState`、`toString`）；
  两视角并集为需处理集合。另有 6 个宿主方法（`setEmitPosOffset` / `setOnHitPosOffset` /
  `getEmitPosition` / `getOnHitPosition` / `setLifeSteal` / `setSpellVamp`）调用 3 个
  private static 工具，工具迁出后它们也要改调 service。
- **约束 1（private 字段）**：93 个字段全 `private`。若删除带语义的手写方法且暂不加
  `@Setter`，service 将没有途径写这些字段（约束 setter 就是字段唯一写入口）。
- **约束 2（静默丢语义）**：D1 的派生方法无对应字段，删了调用点必报「找不到符号」，
  编译清单驱动有效；但 GameUnit 的约 35 个约束 / 联动 setter **有对应字段**，加 `@Setter`
  后 Lombok 生成同名裸 setter，漏改的 `unit.setXxx(v)` 调用点不报错、静默丢掉 clamp /
  联动语义，编译清单驱动失效，必须靠全库逐接收者 grep + 语义锁定测试兜底。
- **`*Access` 重子块**：`getCombatAccess` / `getMovementAccess` / `getBehaviorAccess`
  独占 601 处链式调用（75+ 文件）与 30+ 处 Mockito `when(unit.getXxxAccess())` stub，
  迁静态 service 后 stub 无法生效，需专门改造；`getAttribute` 高频命中混入大量
  `org.w3c.dom.Element.getAttribute` 等非 GameUnit 接收者，须逐接收者甄别。
- **final 字段与别名**：6 个 `final` 字段（含 `battleSession` / `movement` / 4 个受击
  ring buffer）`@Setter` 不生成 setter；`getSession()` 是非标准名（字段 `battleSession`，
  Lombok 会生成 `getBattleSession()`），D2b 销项时要处理该别名调用点。

据此把 D2 拆成 **两阶段**，D2a 阶段内再分多个独立 commit；本轮只做首个最小闭环。
先前「暂不加 @Getter/@Setter、删 54 方法」的前提因约束 1 不成立，订正如下：
D2a **不加 `@Getter/@Setter`、不销 FQN、175 个纯访问器原样保留**，只把不写 private
字段的纯逻辑方法迁出并改调用点到 service；漏改的 `unit.setXxx(v)` 仍走 POJO 带完整
语义的手写方法，**绝对安全**。

- **D2a-1（首个 commit，本轮）**：只迁 `D1_ALLOWED_METHODS` 登记的 **8 项**
  （7 个 `notifyXxx` + `normalizePermille`）。选它们的理由：纯逻辑、删了不需要 `@Setter`
  （notify 经 `getListeners()` 读、`normalizePermille` 为纯函数）、零 Mockito stub、
  调用点仅 24 处生产代码 + 2 处内部宿主，且正好完成用户裁定要求的 **判据改造**（决策 6）。
  - 新建 `GameUnitService`（`implements InBattleService`、静态无状态），7 个 notify 经
    `unit.getListeners().forEach(...)` 派发，`normalizePermille` 逐字保留 `[0,1]` 比例兼容
    与 `[0,1000]` 截断。
  - `GameUnit.java` 删 8 项；`setLifeSteal` / `setSpellVamp` 改调
    `GameUnitService.normalizePermille(...)`；其余 221 个手写方法原样保留。
  - 24 处调用点（`BattleUnitCombatService` 10 / `BattleUnitMovementService` 14）按接收者
    精确替换为 `GameUnitService.notifyXxx(unit, ...)`；`s.notifyBlastHurt`、
    `session.notifySkillModelStartForceMoveStop` 与一句历史注释经甄别为别的方法 / 注释，不改。
  - 判据改造：`D1_ALLOWED_METHODS` 清空为 `Map.of()`；
    `d1AllowedMethodsAreDeclaredAndNonRedundant` 改为断言名单已清空；
    `gameUnitEventNotificationsShallBeRegistered` 改为反射断言 7 个 notify 已在
    `GameUnitService` 声明且 `GameUnit` 不再声明；`isRegisteredException` 因空名单恒返回
    false，`pojoClassesHaveNoBusinessMethods` 对全部 pojo 方法按方法体特征扫描。
  - 新增 `batchD2aNotifyAndPermilleShallBeInService` 语义锁定测试（归一化边界 + 7 个 notify
    经 Mockito mock listener 验证派发参数与接收者）。
  - FQN 保持 3（GameUnit 仍有 221 个手写方法，登记有效），change 保持活动。
- **D2a 后续 commit**（本轮不做）：约束 / 联动 setter 组、派生 getter 组、
  3 个 `*Access` 组（含 601 处调用与 30+ stub 改造）、真逻辑 / 工具 / `toString` 组。
- **D2b**：加 `@Getter/@Setter`、删 175 纯访问器与剩余逻辑方法的手写版本、处理
  `getSession` 别名、销 FQN 3→2、补语义锁定；此时 service 内部经 Lombok 裸访问器写入
  已计算好的值，语义不丢。

详见 tasks 2.1 的 D2a-1 证据与后续子项。

### 决策 10：D2a-2 约束组范围实测与 A 组实施（2026-11-19）

D2a-2 轮次对 GameUnit 的 **93 个 setter** 逐方法实测，把「约束组约 35」精确拆成六类：

| 分类 | 数量 | 归属 |
|---|---|---|
| A 纯 clamp（单字段 `Math.max/min`） | 22 | **D2a-2 本批** |
| B1 movement 转发（写 `movement.<public 字段>`） | 15 | D2a-2-B |
| B2 双字段联动（布尔 + `xxxEndTime` / `critRate` + `criticalRate`） | 7 | D2a-2-B |
| C 复杂真逻辑（`setTarget` / `setSkillSyncState` / `setSummonTotalLife` / `setUnderControl` / `setListeners`） | 5 | D2a-3 |
| D 工具宿主（`setEmitPosOffset` / `setOnHitPosOffset` / `setLifeSteal` / `setSpellVamp`） | 4 | D2a-3 |
| ? 纯裸赋值（单字段 `this.x = x`） | 40 | D2b（Lombok 直接生成，无需迁 service） |

用户裁定「A 组优先·本轮 22 个」。两个关键实测：

- **service 可写途径**：`UnitMovementState` 的字段全部 `public`，B1 组 service 可
  self-contained（`unit.getMovement().speed = v`）。B2 组的 `stunEndTime` 等 EndTime 字段
  **无单参 setter**，D2a 阶段 POJO 形状不变时 service 只能委托 POJO 双参方法，
  D2b 加 `@Setter` 生成单字段裸 setter 后再改造为分别写两个字段——这是 B 组形态分歧点，
  故按用户裁定与 A 组拆成两批。
- **通用名逐接收者甄别**：`setNavMap`(42) 多为 `space` / `battleSession` / `mockSession`
  等非 GameUnit 接收者、`setSpeed` 混入 `CharacterService` 的 `newCharacter`、
  `setCritRate` 含链式接收者。A 组本批的兜底是 **service 方法首参类型为 `GameUnit`**：
  任何误改到非 GameUnit 接收者的调用点都会编译报错，`clean test-compile` 自动验证
  107 处替换全部命中 GameUnit 类型接收者。

**A 组实施**（本批）：

- 从 `GameUnit.java` 逐方法提取 22 个 clamp 表达式（`Math.max(0, v)` /
  `Math.max(0, Math.min(1000, v))` / `Math.max(0, Math.min(10000, v))`），
  生成 `GameUnitService` 的 22 个静态 self-contained 方法：service 内做 clamp 后
  调 POJO 实例 setter 写入；POJO 22 个手写 setter 原样保留（D2b 切 Lombok 裸 setter 后
  写入的是已 clamp 值，语义不丢）。参数类型实测 18 个 `int` + 4 个 `long`
  （`setHealthRecoverDelay` / `setManaRecoverDelay` / `setCurrentAttackerObjGuid` /
  `setCurrentEnemyObjGuid`）。
- 调用点 **107 处 / 19 文件**按接收者精确替换为 `GameUnitService.setXxx(RECV, ...)`：
  5 处 `verify(mockNpc...).setCurrentEnemyObjGuid(...)` 因接收者是 `verify(...)`
  表达式天然未被正则匹配、原样保留（service 经 POJO 实例方法写入，verify 仍命中，零改造）；
  `BattleNotifyService.java:513` 的 `.setTeamCp(...)` 是 protobuf `CurCP.Builder`
  链式方法，经甄别为同名非 GameUnit 方法，SHALL NOT 改动。
- POJO 方法保留使调用点漏改**不会编译报错**，故以「全库残留核查」兜底：替换后
  A 组 22 个方法名的非 service / 非 stub / 非定义命中为 0（仅上述 protobuf 同名方法）。
- 11 处替换后 >120 行宽按 `, ` 折行（续行 +4 缩进），`spotless:apply` 去行尾空格；
  5 处 `BattleService.java` 存量长字符串日志模板属 `LineLength.ignorePattern` 豁免，未动。
- 新增 `batchD2a2ClampSettersShallBeInService` 语义锁定测试：反射断言 22 个方法已在
  service 声明，Mockito mock 单位验证 4 类 clamp 边界（负值→0、1000 上限、10000 上限、
  正常值不变）与 long 型入参。
- 判据与 FQN 不变（`D1_ALLOWED_METHODS` 保持空、GameUnit 仍登记、FQN 仍 3），
  change 保持活动。

详见 tasks 2.2 证据与 2.3 后续子项。

### 决策 11：D2a-2-B 范围实测、形态订正与 17 个 setter 实施（2026-11-19）

B 组 22 个方法逐方法实测（body / 参数类型 / 调用点接收者 / 单参 setter 可用性）：

| 子组 | 数量 | 实测形态 | 调用点 |
|---|---|---|---|
| B1 movement 转发 | 15 | `UnitMovementState` 字段全 `public`，service 可 self-contained（`unit.getMovement().field = v`） | ~71 |
| B2a 双字段 clamp | 2 | **委托**（见下订正） | 15 |
| B2b CC 状态联动 | 5 | 委托 POJO 双参方法（`stunEndTime` 等 EndTime 字段无单参 setter） | 38 |

**形态订正（重要）**：决策 10 曾按「字段是否有 setXxx 方法」把 B2a 判为 self-contained，
实测推翻——`criticalRate` 的 setter 就是含 clamp + 联动的 `setCriticalRate(double)` 本身，
`critRate` 的 setter 就是含 clamp + 联动的 `setCritRate(int)` 本身，**两者都没有裸 setter**，
service 在 D2a 阶段无法分别写两个字段，只能薄转发 `unit.setCriticalRate(v)` /
`unit.setCritRate(v)`。故 B 组按真实形态是 **15 self-contained + 7 委托**；本轮按用户裁定
「按形态拆·本轮 17 个」实施 B1 15 + B2a 2，其中 B2a 2 个与 B2b 5 个同属委托形态。
**D2b 二次改造范围随之由 5 个订正为 7 个**（B2a 2 + B2b 5），在 tasks 2.3b 显式登记，
避免归档遗漏：D2b 加 `@Getter/@Setter` 后 Lombok 为 `stunned` / `stunEndTime` /
`critRate` / `criticalRate` 等字段生成裸 setter，service 二次改造成分别写两个裸 setter
（B2a 复刻 clamp + 万分比联动），D2a 阶段的薄转发随之删除。

**调用点逐接收者甄别**（本轮最关键工作量）：17 个方法共 86 处粗估命中，精确分为
**替换 60 处 / 保留 26 处**：

- 保留 21 处非 GameUnit 同名方法：`setNavMap` 的 `session` 15 处（`BattleSession`）、
  `space` 1（`BattleUnitSpaceLookup`）、`battleSession` 1；`setSpeed` 的 `newCharacter` /
  `result`；`setMoveSpeed` 的 `cfg` 2 处（配置对象）。
- 保留 5 处链式 / verify：3 处 `.setSpeed(...)` 是 protobuf `GSToGC.*.Builder` 链式方法，
  2 处 `verify(mockSession).setNavMap(...)` 落在非 GameUnit mock。
- 替换 60 处 = 59 处白名单接收者（`unit` / `hero` / `target` / `mover` / `blocker` /
  `soldier` / `building` / `u` / `caster` / `heroUnit` / `npc` / `atk` 等，均实测声明为
  GameUnit 子类）+ 1 处 `BattleGoodsRuleService.java:434` 跨行 `hero\n.setCritRate(...)`
  手工替换并按相邻 `case 24` 格式折行。
- **编译兜底实证**：`BattleService.java:996` 的 `u` 是 `BattleUserInfo`（非 GameUnit），
  误改后 `clean test-compile` 报「BattleUserInfo 无法转换为 GameUnit」，回退为
  `u.setSpeed(...)` 保留；其余 59 处全部编译通过，证明接收者甄别完整。
- POJO 方法保留使漏改不报错，靠全库残留核查兜底：非 service / 非定义 / 非预期保留命中为 0。

**实施要点**：

- `GameUnitService` 追加 17 个方法：B1 15 个 `unit.getMovement().<field> = <param>;`
  （参数含 `GameUnit.MoveMode` / `GameUnit.MoveHolder` 嵌套类型、`java.util.List<WorldPoint>`、
  `GridNavMap`，补 2 个 import）；B2a 2 个薄转发 POJO 联动方法。
- 新增 `batchD2a2bMovementAndLinkedSettersShallBeInService` 语义锁定测试：反射断言
  17 个方法已在 service 声明，Mockito mock 单位 + 真实 `UnitMovementState` 验证
  movement 公共字段写入（speed / moveMode / hasMoveTarget / navMap），并验证 B2a 委托到
  POJO 实例方法。
- 判据与 FQN 不变（`D1_ALLOWED_METHODS` 保持空、GameUnit 仍登记、FQN 仍 3），
  change 保持活动。

详见 tasks 2.3 证据与 2.3b 的 D2b 二次改造登记。

### 决策 12：剩余 5 个委托方法迁移与 7 个委托方法 D2b 改造清单（2026-11-20）

本轮按用户裁定「迁 5 个 + 定死改造清单」：实施 B2b 5 个 CC 状态 setter 薄转发迁
`GameUnitService`，并把 B2a 2 + B2b 5 共 **7 个委托方法**在 D2b 的二次改造范围逐方法定死。

#### 本轮实测（B2b 5 个方法）

- body 全为「布尔标志 + EndTime」双字段写：`this.stunned = stunned;
  this.stunEndTime = endTime;` 等 5 组，无 clamp / 无控制流 / 无日志。
- **38 处调用点**接收者全是 GameUnit 子类（`unit` 17 / `gameUnit` 10 / `target` 9 /
  `hero` 2），零 stub / verify、零链式、零死代码、零 GameUnit 内部自调用，为全 D 档最干净一批。
- 10 个 EndTime 字段（`stunEndTime` / `silenceEndTime` / `rootEndTime` / `blindEndTime` /
  `disarmEndTime`）**无任何 setter**；标志字段的现有 setter 是 2 参方法本身
  （`setStunned(boolean, long)` 等），故 D2a 阶段 service 只能薄转发。

#### 本轮实施（D2a-2-C）

- `GameUnitService` 追加 5 个薄转发方法：`unit.setStunned(stunned, endTime)` 等，逻辑仍在 POJO。
- 38 处调用点 / 4 文件（`BattleUnitCombatService` 17 / `GameUnitTest` 10 / `BuffInstance` 9 /
  `RobotHighFreqNodesSemanticTest` 2）按接收者精确替换为
  `GameUnitService.setXxx(RECV, flag, endTime)`，零保留、零残留；
  service 首参 `GameUnit` 类型提供编译兜底。
- 新增 `batchD2a2cDelegatedCcSettersShallBeInService` 语义锁定测试
  （5 方法声明 + 5 组薄转发参数 verify）。
- 判据与 FQN 不变（`D1_ALLOWED_METHODS` 保持空、GameUnit 仍登记、FQN 仍 3），change 保持活动。

#### D2b 二次改造清单（7 个委托方法，本轮只登记、不实施）

实测 12 个字段全部 `private` 非 `final`（`criticalRate` / `critRate` / `stunned` /
`stunEndTime` / `silenced` / `silenceEndTime` / `rooted` / `rootEndTime` / `blinded` /
`blindEndTime` / `disarmed` / `disarmEndTime`），`@Setter` 均可生成裸 setter。

**硬前提**：Lombok 按方法名跳过已有同名方法——`setStunned(boolean, long)`、
`setCriticalRate(double)` 存在时不会生成单参裸 setter。故 D2b 必须**同一批**
① 先删 POJO 这 7 个手写方法 ② 再加 `@Getter/@Setter`，否则 service 改造后
`unit.setStunEndTime(...)` 等方法找不到符号。顺序 SHALL NOT 颠倒。

逐方法改造后的 service 目标形态（7 个方法从薄转发变为 self-contained）：

| service 方法 | D2a 现状（薄转发） | D2b 目标形态 |
|---|---|---|
| `setStunned` | `unit.setStunned(f, t)` | `unit.setStunned(f); unit.setStunEndTime(t);` |
| `setSilenced` | `unit.setSilenced(f, t)` | `unit.setSilenced(f); unit.setSilenceEndTime(t);` |
| `setRooted` | `unit.setRooted(f, t)` | `unit.setRooted(f); unit.setRootEndTime(t);` |
| `setBlinded` | `unit.setBlinded(f, t)` | `unit.setBlinded(f); unit.setBlindEndTime(t);` |
| `setDisarmed` | `unit.setDisarmed(f, t)` | `unit.setDisarmed(f); unit.setDisarmEndTime(t);` |
| `setCriticalRate` | `unit.setCriticalRate(v)` | `double c = Math.max(0.0, Math.min(1.0, v)); unit.setCriticalRate(c); unit.setCritRate((int) Math.round(c * 10000.0));` |
| `setCritRate` | `unit.setCritRate(v)` | `int c = Math.max(0, Math.min(10000, v)); unit.setCritRate(c); unit.setCriticalRate(c / 10000.0);` |

改造触达文件：`GameUnitService.java`（7 个方法体）、`GameUnit.java`（删 7 个手写方法 +
加 `@Getter/@Setter`，属 D2b 主体）、`BattleLayerContractTest.java`（语义锁定改为断言
裸 setter 写入与 clamp 边界）、tasks / spec 同步。**FQN 3→2 在 D2b 才销。**
该改造已登记 tasks 2.3c，归档前 SHALL 逐项核验，SHALL NOT 静默遗漏。

### 决策 13：D2a-3 范围实测、形态订正与 16 个方法实施（2026-11-20）

本轮按用户裁定「工具/真逻辑/死代码·本轮 16 个」实施 D2a-3 首个子批。

#### 范围实测（订正 tasks 2.4 的粗估）

GameUnit 当前 221 个手写方法逐方法实测分类：纯访问器 136（D2b）、`*Access` 3（D2a-4）、
已迁出 44（D2a-1/2）、其它 4；**D2a-3 候选约 37 个** = 派生 getter 23 + 真逻辑 5 +
工具宿主 6 + `private static` 工具 2 + `toString` 1 + 死代码 2。tasks 2.4 曾写
「C 5 + D 4 + 6 宿主 = 15」，实测远大于此。

关键订正：

- `sanitizeOffset` / `applyPositionOffset` 此前被标「零调用死代码」是**假象**：
  `private static` 被 GameUnit 内部方法**不带点直接调用**（3 / 2 处），`.name(` 模式匹配不到。
  真死代码只有 `getHpPercent` / `isInRange` 2 个。
- 4 个工具宿主 setter（`setEmitPosOffset` / `setOnHitPosOffset` / `setLifeSteal` /
  `setSpellVamp`）被分类脚本误判为纯访问器，实为工具调用，属 D2a-3。
- `toString` **零格式断言**（全库仅 GameUnit.java 定义处出现 `GameUnit{`），可按零调用直接删。
- 派生 getter 23 个含 `getX`(259) / `getZ`(247) / `getY`(98) 通用名高估与 45 处
  `when`/`doReturn` 值 stub；本轮不动，留下一批单独论证形态（薄转发零 stub 改造
  vs self-contained 需改 stub）。`setUnderControl` 依赖 `getMovementAccess()`（D2a-4）。

#### 本轮实施（16 个方法）

- **13 个迁 `GameUnitService`**：
  - 2 个纯函数工具 **self-contained**：`sanitizeOffset(Vector3)` /
    `applyPositionOffset(Position, Vector3)`，逐字保留 null 兜底、值复制与坐标叠加，
    service 补 `Position` / `Vector3` import。
  - 11 个**薄转发**：6 个工具宿主 setter/getter + 5 个真逻辑（`setUnderControl` /
    `setSummonTotalLife` / `updateShieldState` / `setTarget` / `addListener`）。
    形态为 `unit.xxx(...)`，因 `emitPosOffsetOverride` / `onHitPosOffsetOverride` /
    `summonTotalLifeTimeMs` / `summonExpireAtMillis` / `shieldValue` 等字段无独立
    setter 或 getter（D2a 阶段不加 `@Setter`）；`setTarget` 因 LOGGER 依赖、
    `setUnderControl` 因依赖 `*Access` 同样先薄转发。
- **3 个直接删**（零调用 / 零格式断言，按「SHALL NOT 迁移死代码」）：
  `toString` / `getHpPercent` / `isInRange`，连带删除前置 Javadoc 与 `@Override`。
- POJO 4 处工具调用改指 `GameUnitService.sanitizeOffset` / `applyPositionOffset`。
- 调用点 51 处粗估精确甄别为 **替换 39 / 保留 12**：
  4 处 `when` stub（FlyEffectTest 的 `getEmitPosition` / `getOnHitPosition`）保留
  （薄转发仍命中）、1 处 `doNothing().when(caster).addListener(any())` 天然跳过、
  3 处 Netty `ChannelFuture.addListener`（ServerConnectionManager / NettyRobotClient /
  common/NetUtils）同名保留、5 处非 GameUnit 接收者（MoveManager ×4 /
  HeroAttribute ×1）由 **scene-server 编译兜底**（service 首参 `GameUnit` 类型报错）
  拦下并回退；另修复无参方法替换产生的多余逗号 3 处
  （FlyEffect ×2 / BattleMapNpcManager ×1）。
- **跨模块误改订正（本轮教训）**：`addListener` / `setTarget` 是通用名，实施脚本遍历
  全库时误改了 `central-server/AchievementManagerTest`（AchievementManager.addListener）
  与 `common/NetUtils`（Netty `ChannelFuture.addListener`）并补了 scene-server 的
  import。`mvn -pl scene-server` 使用已装 common jar、未重新编译该两模块，故
  scene-server 编译未暴露；**全库 `mvn spotless:check`（check_all.py 第 4 步）才在
  central-server 报格式违规**。两处已按「非 GameUnit 同名方法」精确回退、与 HEAD
  无差异，全库跨模块 `GameUnitService` 引用核查为 0。后续批次 SHALL 把调用点替换
  范围收窄到 scene-server 模块，并在 spotless:apply 之后跑一次全库
  `mvn spotless:check` 再归档。
- 新增 `batchD2a3ToolsAndLogicShallBeInService` 语义锁定测试：反射断言 13 个方法已在
  service 声明、5 个方法不再由 GameUnit 声明；纯函数工具边界与坐标叠加；薄转发委托参数。
- 判据与 FQN 不变（`D1_ALLOWED_METHODS` 保持空、GameUnit 仍登记、FQN 仍 3），
  change 保持活动。

#### D2b 二次改造范围订正（7 → 18 个方法）

本轮 11 个薄转发加入「D2b 二次改造」清单，与决策 12 的 7 个委托方法合计 **18 个**：

- 6 个工具宿主：D2b 加 `@Getter/@Setter` 后 Lombok 为 `emitPosOffsetOverride` /
  `onHitPosOffsetOverride` / `lifeSteal` / `spellVamp` 生成裸访问器，service 改为
  self-contained（调本轮迁入的 2 个纯函数工具）。
- 5 个真逻辑：`setSummonTotalLife` / `updateShieldState` 改分别写 Lombok 裸 setter；
  `setTarget` 把英文日志迁入 service；`setUnderControl` 改调 D2a-4 迁入的
  `GameUnitService.getMovementAccess(unit)`；`addListener` 用 `getListeners()`。
- 硬前提仍是「先删 POJO 手写方法再加 `@Getter/@Setter`」（Lombok 按方法名跳过已有同名方法）。

已在 tasks 2.4b 登记，归档前 SHALL 逐项核验，SHALL NOT 静默遗漏。
详见 tasks 2.4 证据与 2.4b 登记。

### 决策 14：任务 2.4b 范围实测、形态订正与 10 个 movement 派生 getter 实施（2026-11-20）

任务 2.4b 实测两块：① 派生 getter 21 个（订正 tasks 2.4b 原「23 个」粗估，含
`getX` / `getY` / `getZ` 614 处通用名高估、45 处值 stub、`getAttribute` 与 XML
`Element.getAttribute` 混淆），其中 3 个 `*Access` 属 D2a-4（tasks 2.5）；
② D2b 对 18 个方法的二次改造依赖 D2b 主体，本轮不能单独实施。用户裁定本轮只做
「movement getter 批·本轮 10 个」。

本轮迁入 `GameUnitService` 的 10 个 movement 派生 getter：
`getSpeed` / `isUnderControl` / `isMoving` / `getMoveSpeed` / `getMoveMode` /
`isForceMoveImpact` / `getForceMoveEffectId` / `getMoveHolder` /
`isForceMoveAppliedControl` / `getNavMap`。10 个方法签名全部无参，返回类型含
`double` / `boolean` / `int` / `GameUnit.MoveMode` / `GameUnit.MoveHolder` /
`GridNavMap`；GameUnit 原方法体均为 `return movement.<field>`，字段在
`UnitMovementState` 且为 `public`，**非 GameUnit 自身字段**。

形态：D2a 阶段一律薄转发 `return unit.getXxx()`，保住 22 处 Mockito 值 stub 命中
（静态 service 无法直接 stub，薄转发是本批不改动测试的既定选择）。

调用点甄别：149 处粗估全部在 scene-server，逐接收者甄别后替换 96 处 / 43 文件、
保留 22 处 stub 行与非 GameUnit 同名方法接收者（`moveManager` / `sm` / `obstacle` /
`config` / `navMapManager` / `session` / `battleSession` / `space`）。编译兜底暴露
`BattleService` 3 处 `BattleUserInfo u.getSpeed()` 误改（类型不兼容），精确回退为
`u.getSpeed()`，保留上一批 `GameUnitService.setSpeed(heroUnit, ...)`。
残留核查：非 service / 非 stub / 非预期保留的 10 方法调用为 0。

#### D2b 二次改造范围订正（18 → 28 个方法）

本轮 10 个 movement getter 加入「D2b 二次改造」清单，与决策 13 的 18 个合计 **28 个**。
关键：这 10 个 getter 读的是 `UnitMovementState` 的公共字段，D2b 给 GameUnit 加
`@Getter/@Setter` 后 Lombok **不会**为它们生成裸访问器（GameUnit 无对应自身字段），
因此 D2b 删去 GameUnit 手写方法后，service 必须 self-contained 直接读
`unit.getMovement().<field>`，不能继续依赖薄转发。硬前提仍是「先删 POJO 手写方法
再加 `@Getter/@Setter`」，与决策 12 / 13 一致。

验证：`mvn -pl scene-server clean test` 1143 例全绿（较上批 1142 正好 +1，即新增
`batchD2a4bMovementGettersShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 文件纯
CRLF、md 产物纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.4b 证据与 2.4b-2 登记。

### 决策 15：任务 2.4b-2 范围实测、形态订正与 A 组 8 个逻辑型派生 getter 实施（2026-11-20）

任务 2.4b-2 实测 11 个派生 getter 分两组：

- **A 组 8 个**：`getCollisionRadius`（NaN 兜底）/ `getSummonRestLifeTimeMs`（带
  `long` 参数 + 时间计算）/ `isInSkillSyncState`（调 `SkillStateService`）/ `getAttribute`
  （带 `AttributeType` 参数 + 16 分支 switch）/ `getLifeStealPermilleInt` /
  `getSpellVampPermilleInt`（调 `BattleMath.truncToInt`）/ `isInvisibleForSight`（buff
  查询）/ `getDirectionAngle`（`atan2`）。全部含**真实计算逻辑**，与前批「纯
  `return movement.<field>`」形态不同；字段均在 GameUnit 自身。
- **B 组 3 个**：`getX` / `getY` / `getZ`，方法体 `(float) getPosX()` 转发；全库
  646 处粗估中 GameUnit 真实接收者仅 32 唯一行（`AIController.owner` 确认为
  `GameUnit`），其余是 `Position` / `Vector3` / `self` / `desired` 同名方法，且同一行
  混有 `owner.getX()` 与 `currentPoint.getX()` 需逐处甄别。

用户裁定「A 组优先·本轮 8 个」，沿用 D2a 薄转发形态（逻辑留 POJO、D2b 再迁）。
`GameUnitService` 现有 75 个方法无重名冲突。

调用点甄别：按「方法 + 接收者白名单 + 排除 stub 行 + 仅 scene-server」替换
**49 处**（14 / 1 / 11 / 6 / 5 / 3 / 4 / 5），保留 **10 处** Mockito 值 stub
（`isInSkillSyncState` 7 / `getCollisionRadius` 2 / `getDirectionAngle` 1）与
**37 处** `getAttribute` 同名方法（12 处 config XML、23 处 `HeroAttributeTest`、
2 处 central-server），2 处 central-server 跨模块文件零改动。
残留核查：SERVICE 49 / STUB 10 / OTHER 37，OTHER 全为预期保留项，零漏改。

实施教训（三处订正）：

1. 替换脚本遍历到 `GameUnitService.java` 自身，把新加的 5 处薄转发方法体
   （`return unit.getXxx();`）误改成 `GameUnitService.getXxx(unit)` 无限递归；
   按文本块精确回退为 POJO 调用。
2. 17 个文件缺 `GameUnitService` import：10 个跨包文件需补（编译期「找不到符号」），
   7 个同包文件（`GameUnit.java` 与 `gameobject.unit` 包下测试）被脚本误补冗余 import；
   `mvn -pl scene-server spotless:apply` 一次完成 ASCII 排序与冗余删除。
3. 替换后 9 处 `LineLength` 超宽（123~137），按 `&&` / `||` / `, ` / 参数边界折行、
   续行 +4，重扫归零。

#### D2b 二次改造范围订正（28 → 36 个方法）

本轮 8 个薄转发加入清单，与决策 14 的 28 个合计 **36 个**。这 8 个字段在
GameUnit 自身（`collisionRadiusOverride` / `summonExpireAtMillis` / `skillSyncState` /
`attack` 等 / `lifeSteal` / `spellVamp` / `sightInvisibleCounter`），D2b 加
`@Getter/@Setter` 生成的是**不同名**裸 getter（如 `getCollisionRadiusOverride()`），
且 2 个带参方法需透传参数，故 service 二次改造须改调裸 getter 并保留 NaN 兜底、
switch、时间计算等计算逻辑，不能简单改为字段直读。B 组 `getX/Y/Z` 留 tasks 2.4b-3。

验证：`mvn -pl scene-server clean test` 1144 例全绿（较上批 1143 正好 +1，即新增
`batchD2a4cLogicalGettersShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 纯 CRLF、
md 纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.4b-2 证据与 2.4b-3 登记。

### 决策 16：任务 2.4b-3 范围实测、逐处甄别与 B 组 getX/Y/Z 实施（2026-11-20）

任务 2.4b-3 只剩 3 个坐标 getter。实测订正 tasks 2.4b-3 原「32 唯一行」粗估：
全库 `getX` / `getY` / `getZ` 共 **646 处粗估 / 448 唯一行**，其中 GameUnit 真实
调用点 **42 处 / 34 唯一行**（`AIController.java` 38 处 +
`AIControllerNpcStrategyTest.java` 4 处）。三方法体均 `(float) getPosX()`，
`getPosX/Y/Z` 在 scene-server 源码无手写定义——来自 `GameObject` 的 `@Getter` 从
`private double posX/posY/posZ` 生成（robot-client 另有一份手写同名，不在本批范围）。
`GameUnitService` 现有 83 方法无重名；**零值 stub**（12 处 stub 全为
`when(u.getPosX()).thenReturn(pos.getX())`，stub 目标是 `getPosX` 而非 `getX`）、
**GameUnit 内部自调用 0**。

形态：用户裁定「一次做 3 个·薄转发」，与前 9 批一致——service 加 `getX/getY/getZ`
三个 `return unit.getXxx()`，逻辑留 POJO 待 D2b；放弃 self-contained 选项
（虽因零 stub 与 `getPosX` 为继承 Lombok getter 而可行，但会偏离既定 D2a 策略）。

#### 逐处甄别（本批最大风险，按行号 + 行内接收者替换，SHALL NOT 按变量名批量替换）

`target` 变量名在 AIController 跨作用域类型不同，是误改主因：

- `AIController:511`（`Position target`，`(float)` 强转）/ `:503` 的 `currentPoint`
  （`Position`）/ `RobotMoveByPathAction:66`（`Position target`）/
  `MoveManager:121-122`（`Position target` + `currentPos`）：**保留**，
  600+ 处非 GameUnit 同名方法同此。
- `AIController:1048-1050`（`attack(GameUnit target)`）/ `:1106-1107`
  （`moveToTarget(GameUnit target)`）：**替换**。
- `owner`（`private final GameUnit owner`）/ `currentTarget`（`private GameUnit`）
  / 测试 `soldier` / `building`（`NPC`）：**替换**。
- 同一行混合接收者 `AIController:503` `isNear(owner.getX(), owner.getZ(),
  currentPoint.getX(), currentPoint.getZ(), ...)`：只改前两处，后两处保留。

实施：按「文件 + 行号 + 该行允许替换的接收者集合」精确替换 42 处；
`AIController.java` 已有 import、`AIControllerNpcStrategyTest.java` 补 1 处 import
（spotless 排序）；编译兜底 BUILD SUCCESS 证明 42 处接收者均可转 GameUnit、
零 Position 误传；替换后 6 处 `LineLength` 超宽（123~135）按 `, ` 后折行、
续行 +4，重扫归零。残留核查：`GameUnitService.getX/Y/Z` 调用 45 处
（42 生产 + 3 语义锁定测试）、GameUnit 接收者仍为 OTHER 0 处、`currentPoint` /
`(float) target.getX()` / `currentPos` 等保留项原样。新增
`batchD2a4dCoordinateGettersShallBeInService`。

#### D2b 二次改造范围订正（36 → 39 个方法）

本轮 3 个薄转发加入清单，与决策 15 的 36 个合计 **39 个**（决策 12 的 7 委托 +
决策 13 的 11 薄转发 + 决策 14 的 10 movement getter + 决策 15 的 8 逻辑型 +
本轮 3 坐标）。注意：D2b 删 GameUnit 手写 `getX/getY/getZ` 并加 `@Getter/@Setter`
后，Lombok 不会为 GameUnit 生成 `getX()`（字段 `posX` 在 GameObject、生成的
getter 名是 `getPosX()`），故这 3 个 service 方法 D2b 须改为 self-contained
`return (float) unit.getPosX();`，不能继续薄转发。其余 36 个的目标形态见
决策 12 / 13 / 14 / 15。

验证：`mvn -pl scene-server clean test` 1145 例全绿（较上批 1144 正好 +1，即新增
`batchD2a4dCoordinateGettersShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 纯 CRLF、
md 纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.4b-3 证据与 2.4b-4 登记。D2a 阶段至此全部完成。

### 决策 17：任务 2.5 范围实测、形态裁定与 2.5a（M+B）实施（2026-11-20）

订正决策 16 末尾「D2a 阶段至此全部完成」：实为 2.4b-3 坐标 getter 完成，
tasks 2.5 的 3 个 `*Access` getter 仍待迁，D2a 尚未收尾（proposal 已完成批次
同句一并订正）。

任务 2.5 实测：3 个 `*Access` getter 返回接口
（`BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess`），
方法体均为 `getSession()` 依赖查找 + `new XxxService()` 兜底的真实逻辑
（`return session != null ? session : new BattleUnitCombatService();` 等），
不是纯字段/转发访问器。全库 **601 处**调用（`getCombatAccess` 418 /
`getBehaviorAccess` 131 / `getMovementAccess` 52；main 158 / test 443），
全在 scene-server、接收者全为 GameUnit 系变量、零同名方法混淆；
**32 处 Mockito 值 stub**（`getBehaviorAccess` 28 / `getMovementAccess` 3 /
`getCombatAccess` 1，形态 `when(hero.getXxxAccess()).thenReturn(mock)`）。
`GameUnitService` 现有 86 方法无重名。链式后续方法以 `initialize`(192) /
`onHeartBeat`(41) / `die`(33) / `modifyAttribute`(22) 为主。

形态裁定：**self-contained 不可行**——32 处 stub 直接 stub POJO 方法，若
service 不调 `unit.getXxxAccess()`，stub 失效、测试拿到真实 `new XxxService()`
实例，大面积失败。故只能沿用 D2a 薄转发（用户裁定「先做 2 个小的·本轮 M+B」）。

#### 2.5a 实施（getMovementAccess + getBehaviorAccess）

按「方法名 + 排除 stub 行 + 仅 scene-server + 排除 GameUnitService 自身」替换
**152 处**（`getBehaviorAccess` 103 / `getMovementAccess` 49）/ 43 文件；
接收者分布复核全为 GameUnit 系变量、无 `this`/`super`、无非 GameUnit 接收者；
保留 **31 处** stub（3 + 28）；残留核查 SERVICE 152 / STUB 31 / OTHER 0 零漏改
（含语义锁定测试后 SERVICE 154）。补 25 个文件 import（同包冗余由
`mvn -pl scene-server spotless:apply` 删除、跨包文件保留并排序）；编译兜底
BUILD SUCCESS 证明 152 处接收者均可转 GameUnit。替换后 9 处链式
`LineLength` 超宽（121~134）按 `, ` 后 / 方法链 `.` 置行首 / `=` 后折行、
续行 +4，重扫归零（另 9 处超宽为长日志字符串 / `@DisplayName`，checkstyle
`LineLength.ignorePattern` 已豁免，不折行）。新增
`batchD2a5aAccessGettersShallBeInService`（service 声明 + verify 薄转发）。

#### D2b 二次改造范围订正（39 → 41 个方法）

本轮 2 个薄转发加入清单，与决策 16 的 39 个合计 **41 个**。这 2 个方法体含
`getSession()` 依赖查找 + `new XxxService()` 兜底，D2b 加 `@Getter/@Setter`
后 Lombok 不会生成 `getMovementAccess()` / `getBehaviorAccess()`（GameUnit 无
对应字段），故 service 二次改造须 self-contained 复刻该逻辑，且 `getSession()`
非标准别名须在 D2b 一并处理。`getCombatAccess`（418 处）留 tasks 2.5b，
完成后 D2b 范围再订正为 42。

验证：`mvn -pl scene-server clean test` 1146 例全绿（较上批 1145 正好 +1，即新增
`batchD2a5aAccessGettersShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 纯 CRLF、
md 纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.5a 证据与 2.5b 登记。

### 决策 18：任务 2.5b 范围实测与 getCombatAccess 实施（2026-11-20，D2a 收尾）

任务 2.5b 只剩 `getCombatAccess`：返回 `BattleCombatAccess` 接口，方法体
`getSession()` 兜底 + `new BattleUnitCombatService()`（与 2.5a 两方法同形态）。
实测 **418 处**调用（main 82 / test 335 / stub 1），排除 stub 后需替换 417 处，
分布在 **75 文件**（main 21 / test 54，比 2.5a 的 43 文件更分散）；接收者全为
GameUnit 系变量（60+ 种）、非 scene-server 0；`GameUnitService` 现有 88 方法
无重名、GameUnit 内部自调用 0、POJO 文件（GameUnit/Hero/NPC）零命中。
链式后续方法以 `initialize`(192) / `onHeartBeat`(41) / `die`(33) /
`modifyAttribute`(22) 为主。文件密度：Top1 `GameUnitTest` 62 处、
`>=8` 处的 17 文件覆盖 268 处（64%）、剩余 51 文件各 1~7 处。
**1 处 stub**（`SkillManagerTest:72 when(mockOwner.getCombatAccess())
.thenReturn(mockCombatAccess)`）⇒ self-contained 不可行，沿用薄转发。
用户裁定「一次做完·417 处」。

实施：按「方法名 + 排除 stub 行 + 仅 scene-server + 排除 GameUnitService 自身」
替换 417 处 / 75 文件，补 46 文件 import（同包冗余由 spotless 删除）；
编译兜底 BUILD SUCCESS 证明 417 处接收者均可转 GameUnit。
残留核查 SERVICE 417 / STUB 1 / OTHER 1（OTHER 为 `BattleCombatAccess.java`
Javadoc 注释里 `unit.getCombatAccess()`，属预期保留）——脚本曾把该注释
误改为 `GameUnitService.getCombatAccess(unit)` 并补冗余 import，已精确回退，
接口文件与 HEAD 一致、注释误改归零。替换后 12 处链式 `LineLength` 超宽
（121~132）按 `, ` 后 / 方法链 `.` 置行首 / `case ->` 后折行、续行 +4，
重扫归零（长日志字符串 / `@DisplayName` 按 checkstyle 豁免不折行）。
新增 `batchD2a5bCombatAccessShallBeInService`。

#### D2b 二次改造范围订正（41 → 42 个方法，D2a 收尾）

本轮 1 个薄转发加入清单，与决策 17 的 41 个合计 **42 个**（决策 12 的 7 委托 +
决策 13 的 11 薄转发 + 决策 14 的 10 movement getter + 决策 15 的 8 逻辑型 +
决策 16 的 3 坐标 getter + 决策 17 的 2 + 本轮 1 = 42）。D2b 删 GameUnit
手写方法并加 `@Getter/@Setter` 后，`getCombatAccess` 同 2.5a 两方法须
self-contained 复刻 `getSession()` 兜底 + `new BattleUnitCombatService()`，
且 `getSession()` 非标准别名须一并处理。**D2a 阶段至此全部完成**（订正
决策 16 的误述、闭合 tasks 2.5），GameUnit 剩余手写方法统一留 D2b 处理。

验证：`mvn -pl scene-server clean test` 1147 例全绿（较上批 1146 正好 +1，即新增
`batchD2a5bCombatAccessShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 纯 CRLF、
md 纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.5b 证据。

### 决策 19：任务 2.6 范围实测、两阶段裁定与 2.6a（D2b-1 铺路）实施（2026-11-20）

任务 2.6 实测（GameUnit 销项关键批次）：GameUnit.java 1573 行、**216 个手写方法**、
**93 字段**（含 `battleSession` final、4 个 final transient 数组、static 常量）。
加 `@Getter/@Setter` 后 Lombok 预期生成约 194 个访问器，但 **61 个「非标准命名」
方法删后不会被补回**：其中 48 个已在 `GameUnitService`（D2a 各批迁过）、
**13 个未迁**（需新建 service 入口 + 改调用点）。13 个未迁方法合计约 337 处调用：
`getSession` 158、`isHero` 85、`getMovement` 30、`getShieldValueRaw` 16、
`setImpactGroupId` 11、`isNPC` / `setCollisionRadius` 各 9、`setImpactType` 8 等。

关键结构风险：

- `battleSession` 为 `private final BattleContextView` ⇒ Lombok 生成
  `getBattleSession()` / 无 setter，而代码用 `getSession()` ⇒ 别名须显式处理。
- `Hero` / `NPC` 有 `@Override isHero()` / `isNPC()`（+ `toString()`），删基类
  方法会让子类 `@Override` 失效；测试里另有 6 处匿名类覆盖 `isHero/isNPC`。
- `SightContext.getSession()` 同名、`BuffManager.hasBuffType()` 同名、
  `NpcAiKindService.isSoldier(...)` 静态方法 ⇒ 逐接收者甄别，不得批量按变量名替换。
- `GameUnitService` 89 方法中 **71 个依赖 POJO 手写方法**；约 **42 个**薄转发/委托
  需二次改造 self-contained，其余 29 个（clamp setter / notify / movement setter）
  由 Lombok 补回同名标准访问器后无需改造（clamp 逻辑已在 service）。
- **硬前提**：Lombok 按方法名跳过已有同名方法 ⇒ 阶段 2 必须「同一批先删 216 个
  手写方法再加 `@Getter/@Setter`」，顺序不可颠倒。
- 门禁：`pojoClassesHoldNoHandwrittenMethods` 要求 POJO 零手写方法；销 FQN 3→2
  后 42+ 个语义锁定测试的 `verify(unit.getXxx())` 断言在 service 改 self-contained
  后会失效，须同步调整。

用户裁定「两阶段·本轮 D2b-1 铺路」：本轮只迁 13 个未迁方法的调用点、
POJO 形状不变（216 方法全保留）；阶段 2（2.6b）再删方法 + Lombok + 销项。

#### 2.6a 实施（13 个未迁方法）

`GameUnitService` 新增 13 个薄转发方法（含 `UnitMovementState` /
`BattleContextView` / `EffectConfig` import；`ImpactType` / `ImpactGroup` 用
`GameUnit.` 同包嵌套枚举）。按「方法 + 排除 stub 行 / 注释行 / 黑名单接收者
（`ctx` / `buffManager` / `NpcAiKindService` / `GameUnit`）/ service 自身」替换
**197 处 / 46 文件**；`isSoldier`（3 处均为 `NpcAiKindService.isSoldier`）与
`hasBuffType`（1 处为 `buffManager.hasBuffType`）**GameUnit 本体零外部调用点**，
仅建 service 入口。保留 **116 处值 stub**（`getSession` 62 / `isHero` 47 等，
薄转发仍命中）与 **9 处预期保留项**（`NpcAiKindService.isSoldier` 3、
`ctx.getSession()` 3、2 处 Javadoc/`//` 注释、`buffManager.hasBuffType` 1）。
残留核查 SERVICE 197 / STUB 116 / OTHER 9 零漏改、注释误改 0；补 22 文件 import
（spotless 排序删同包冗余）；5 处链式 `LineLength` 超宽折行（121~130）；
新增 `batchD2b1UnmigratedMethodsShallBeInService`（13 方法声明 + verify 薄转发，
引用类型参数用 null 规避额外 import）。

#### D2b 二次改造范围订正（42 → 54 个方法）

本批 13 个薄转发中，`getMovement` 由 Lombok 从 `movement` 字段补回同名、
无需改造；其余 **12 个**因 Lombok 生成的是不同名裸访问器（或不生成）须
self-contained 改造：`getSession`→`getBattleSession()`、
`setCollisionRadius`→`setCollisionRadiusOverride()`、
`setImpactType`→`setImpactTypeOverride()`、
`setImpactGroupId`→`setImpactGroupOverride()`、
`getShieldValueRaw`→`getShieldValue()`、
`isHero/isNPC/isSoldier/isCasting`→类型/字段判断（含子类 `@Override` 收口）、
`hasBuffType`→`getBuffManager()`、`canAttemptPathFind` /
`canRevealInvisibleForSight`→裸字段 + 逻辑。与决策 18 的 42 个合计 **54 个**。
阶段 2 实施归入 tasks 2.6b，逐方法目标形态见 2.4b-4 与决策 12~19。

验证：`mvn -pl scene-server clean test` 1148 例全绿（较上批 1147 正好 +1，即新增
`batchD2b1UnmigratedMethodsShallBeInService`）；`python scripts/ci/check_all.py`
6 步 EXIT=0；`openspec validate --changes` 通过；`git diff --check`；Java 纯 CRLF、
md 纯 LF、UTF-8 无 BOM。FQN 保持 3、change 保持活动。
详见 tasks 2.6a 证据与 2.6b 登记。

### 决策 20：2.6b 范围实测、两阶段裁定与 2.6b-1（删 A 组 + Lombok）实施（2026-11-20）

2.6b 实测：GameUnit 1573 行 / **215 手写方法** / **94 字段**；`@Getter/@Setter`
预期 190 个访问器。按「方法名 ∈ Lombok 预期名 且 0/1 参」分 A 组 **150 个**
（删后 Lombok 同名补回、service 无需改造）与 B 组 **65 个**（非标准/带参/双参，
删后须同批完成 54 个 service 二次改造）。加注解即生成 **27 个不同名访问器**
（`getBattleSession` / `setCollisionRadiusOverride` / `getShieldValue` 等），
**68 个**因同名手写方法被跳过、须删手写后才生成 ⇒ 渐进路径「先加注解、再分批删」
不违反硬前提。Hero/NPC 4 处 `@Override`、测试 6 文件匿名类覆盖、11 个语义锁定
测试 35 处 verify/when 断言须在阶段 2 调整。

用户裁定「两阶段·本轮先删 A 组 150 个」。

#### 纯访问器判据订正：A 组实际可删 145 个（排除 5 个）

对 A 组 150 个做「方法体只含 `return <field>;` 或 `this.<field>=<param>;`」
判据，发现 **27 个非纯方法**，其中：

- 22 个 clamp setter（`setPersonalCp` 等）：D2a-2-A 已把 clamp 迁入
  `GameUnitService`（service 方法体 `unit.setXxx(Math.max(...))`），调用点已迁
  service ⇒ 删 POJO 方法后 Lombok 裸 setter 承接、**语义不丢**，本批可删。
- `setCriticalRate` / `setCritRate`：service 是**薄转发**（`unit.setXxx(v)`），
  clamp 与 `criticalRate`/`critRate` 双字段联动仍在 POJO ⇒ 属决策 12 的委托方法，
  **本批排除**、留阶段 2 二次改造。
- `setLifeSteal` / `setSpellVamp`：service 薄转发，POJO 内调
  `GameUnitService.normalizePermille` ⇒ 属决策 13 的薄转发对象，**本批排除**。
- `setLockedTargetObjGuid`：**新发现遗漏**——service 无入口、方法体带
  `targetObjGuid > 0 ? ... : 0L` clamp、14 处生产直调且 `GameUnitTest` 明确
  验证 `-1L → 0L`。删了会丢 clamp 且无 service 承接 ⇒ **本批排除**，
  阶段 2 须新建 service 入口并改 14 处调用点。

故本批实际删除 **145 个** A 组方法，保留 5 个 + B 组 65 个 = **70 个手写方法**
（实测剩余 71 个直接成员方法）；POJO 从 1573 行降至 938 行。

#### 阶段 2 二次改造范围订正（54 → 55 个方法）

新增 `setLockedTargetObjGuid`（+1），与决策 19 的 54 个合计 **55 个**；
其余 4 个排除项本就在 54 个清单内（决策 12/13）。

实施：同一批加 `@Getter/@Setter` + `lombok.Getter/Setter` import、删除 145 个
方法块（连同上方 Javadoc / `//` 注释，压缩连续空行）。编译兜底 BUILD SUCCESS
证明 145 个方法均由 Lombok 同名补回、与保留方法零冲突；`mvn -pl scene-server
clean test` 1148 例全绿（11 个语义锁定测试的 `verify(unit.setXxx())` 仍命中
Lombok 生成方法）；`python scripts/ci/check_all.py` 六步 ALL CHECKS PASSED
（契约门禁确认 GameUnit 仍登记且仍含手写方法）；enum / interface / 2 个构造器 /
`serialVersionUID` / final 字段 / `Serializable` 形状完好。

本批**不销 FQN**（仍为 3）、不改任何 service 方法、不动 Hero/NPC 与语义锁定测试。

验证：`git diff --check`；Java 纯 CRLF、md 纯 LF、UTF-8 无 BOM；
`openspec validate --changes` 通过。change 保持活动。
详见 tasks 2.6b-1 证据与 2.6b-2 登记。

## 决策 21：本轮收尾的现状订正（D2b-2 / D3 / D4，历史决策正文不重写）

本 change 的 D2b-2 / D3 / D4 三个子批在后续多个专项整改轮次后完成，历史决策 8~20
正文中的类名、注解、门禁步数与序列化口径已与当前代码不一致，按用户裁定
「同步订正 + 追加说明」以本节为准：

- 落点：`GameUnitService` / `GameObjectService` 等静态 service 已改名
  `GameUnitUtils` / `GameObjectUtils` / `HeroUtils` / `NpcUtils`，且已脱离
  `InBattleService` 四层契约（见 change `convert-static-services-to-utils`）。
- `Serializable` / `serialVersionUID` 已由 change `remove-java-serializable` 删除；
  决策 20「Serializable 形状完好」等表述以本订正为准。
- `check_all.py` 由 6 步扩为 8 步，第 4 步 hotswap 形态门禁切 `--all` 全量硬门禁。
- `MoveMode` / `MoveHolder` / `ImpactType` / `ImpactGroup` 已拆为独立顶层类型。
- D2b-2（commit `c698b366`）：删 71 个手写方法、55 个 self-contained 改造、
  `movementOf` 空兜底、`isHero/isNPC/isSoldier/isCasting` 改读裸 getter 字段判断，
  销 FQN 3→2。
- D3（commit `c4eaa4da`）：Hero 删 43 个手写方法、`@Data` 改
  `@Getter`/`@Setter`/`@EqualsAndHashCode`；`getBuyRebornCost` / `getAbsorbMonsterTypeId`
  等 int 箭头 switch 在全量形态门禁下合规；`getFuryState`/`setFuryState` 逻辑方法
  与 Lombok 裸 getter/setter 同名，调用点全量改走 `HeroUtils` 消除静默降级。
- D4（commit `a5041c8f`）：NPC 删 24 个手写方法、补 `@Getter`/`@Setter`；
  `getWmBornPos`/`getOccupyPath` 等带防御性拷贝的方法与 Lombok 裸访问器同名，
  调用点全量改走 `NpcUtils`；9 处 `mock(NPC.class)` 的
  `isBaseBuilding`/`isAltarBuildingForIcon` stub 改打底层配置链
  （`NpcTypeConfigStub`），销 FQN 1→0。
