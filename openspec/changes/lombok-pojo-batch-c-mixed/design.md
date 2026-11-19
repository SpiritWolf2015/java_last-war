## Context

剩余 21 类实测（`grep -rn` + 逐文件读源码 + 逐方法调用点甄别），共 677 个手写方法，
访问器占比 90% 以上，零调用方法约 70 个。按同构与风险递增重划 6 块：

| 块 | 类 | 类数 | 方法数 | 调用点粗估 | 风险 / 约束 |
|---|---|---|---|---|---|
| C1 遗留枚举 | `AIState`/`StatusType`/`GoodsType`/`SkillType` | 4 | 27 | ~924 | 最低，与 B 档同构；13 个零调用方法直接删 |
| C2 小 DTO | `EnterBattleResult`/`MoveDirResult`/`NavMapSnapshot`/`InventoryItem` | 4 | 33 | ~2433 | 低，纯访问器 + `isSuccess`/`isEmpty`/`clone`/`toString` |
| C4 中 DTO/配置 | `DamageResult`/`GoodsConfig`/`PassiveEffectConfig`/`PassiveSkillConfig` | 4 | 127 | ~1323 | 中，访问器为主 + `getTotalBonus`/`clampPermille` 派生 |
| C5 协议/用户态 | `BattleInfo`/`BattleUserInfo` | 2 | 109 | ~2083 | 中高，`fromProto`/`toProto`/`fromCode` 涉及 protobuf |
| C3 值对象原语 | `Position`/`Vector3`/`AttributeValue` | 3 | 41 | ~2703 | 高，全库散布调用；按裁定原语一律迁 service |
| D 继承体系 | `GameObject`/`GameUnit`/`Hero`/`NPC` | 4 | 340 | ~6885 | 最高，另开 change；`GameObject implements Serializable` |

调用点粗估按方法名全库 `.name(` 计数，通用名（如 `get`/`add`/`size`）会高估，
`NavMapSnapshot` 的 `get`/`size` 尤其如此；粗估仅用于风险排序，实施时 SHALL 逐接收者核实。
C1 已实证：`skillManager.canCastSkill`（SkillManagerTest）、`config.isEquipment/isConsumable`
（GoodsUseSystem 中 `config` 是 `GoodsConfig`）属别的类，不计入枚举谓词调用点。

## Goals / Non-Goals

- Goals：21 类分 5 批 Lombok 化 + 逻辑迁就近 service + 销项（21→4）；生产/测试调用点全部改通；
  门禁代码不改；每批独立回归与单独 commit；change 全部批次完成才同步主 spec 并归档。
- Non-Goals：不触及 D 档继承体系（另开 change）；不改门禁判据代码；不改构造器时间源；不 push。

## Decisions

### 决策 1：6 块划分与执行顺序

用户裁定 6 块划分。执行顺序按风险递增 **C1→C2→C4→C5→C3**，D 档另开 change：
C1 与 B 档同构最成熟先做；C3 值对象原语调用点散布最广、`Vector3.add` 等需逐接收者甄别，
放在最后，前四批积累的 service 迁移模式可复用；D 档继承体系（父类字段 private、
子类经 getter 访问、`Serializable` 与 Lombok 的 `equals/hashCode` 交互）需单独设计与真红验证。

### 决策 2：就近静态判定 service（对齐 `UserNetInfoService` / B 档先例）

每个有逻辑要迁的类配一个 `implements InBattleService` 的静态 service，放各自包，
方法为 `static`，调用点从 `Xxx.method(a)` / `instance.method()` 改成
`XxxService.method(instance, a)`。静态方法、无状态、无需注入，不动 DI 装配图。
C1 实证 4 处真实调用，据此新建 3 个 service：
`effect/StatusTypeService.isCrowdControl`、`goods/GoodsTypeService.isEquipment/isConsumable`、
`skill/SkillTypeService.fromCode`；`AIState` 4 个谓词全零调用，不建 service。

### 决策 3：零调用死代码直接删除，不迁 service

C1 共 13 个零调用方法（`AIState` 4 谓词、`StatusType` 3 谓词 + `getByTypeId`、
`GoodsType.isMaterial` + `getByTypeId`、`SkillType` 3 谓词）按 `battle-pojo-anemia`
「SHALL NOT 迁移死代码」与 A/B 档先例直接删除，SHALL NOT 用 `@ToString` 造替代。
字段 getter 由 Lombok `@Getter` 生成（即使零调用也不手写）。

### 决策 4：门禁不改 + 修订 `primitive-exceptions` spec

- `BattleLayerContractTest` 每批只删对应 FQN（21→17→13→9→7→4）、同步 Javadoc 计数、
  新增该批语义锁定测试；`HANDWRITTEN_METHOD_DECL`、`pojoClassesHoldNoHandwrittenMethods`
  等判据代码不动。
- `battle-pojo-primitive-exceptions` spec 用 MODIFIED 明确：值对象原语与派生计算
  SHALL NOT 登记为原语例外、一律迁出；`D1_ALLOWED_METHODS`（GameUnit 8 个事件通知）保持不变。

### 决策 5：C5 协议转换边界

`BattleInfo.fromProto/toProto/fromCode/toRobotAiType` 与 `BattleUserInfo` 的 protobuf 转换
SHALL 迁入 service，pojo 只留字段 / 构造器 / Lombok 注解；协议字段编号与默认值 SHALL 不变，
SHALL NOT 因迁移改变线格式。

### 决策 6：分批与归档节奏

- 每批：实测 → 建/扩承载类 → 改调用点 → 门禁销项 + 语义锁定测试 → 定向回归 → 单独 commit。
- change 保持活动直到 C1~C5 全部完成，才同步 2 个主 spec、总索引进度 21→4、归档。
- 纯 Java 重构、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节工程化例外不派 doc-syncer。

## Architecture Principles Compliance

| 项 | 触及 | 说明 |
|---|---|---|
| SRP | 是 | 21 类回归纯数据；查找/谓词/值语义/协议转换各归就近 service |
| DIP / LoD | 是 | 调用点依赖 service 静态方法，单向 |
| A2 单例 DI 图 | 否 | service 为无状态静态工具，非进程级单例，无 `getInstance()` |
| A6 完整复刻 C++ | 否 | 纯 Java 重构，无 C++ 语义变更 |
| A9 外部源码只读 | 否 | 未读写 C++ |
| 4.1 战斗内四层 | 是 | 各类仍各 `implements InBattlePojo` 恰好一个契约；service `implements InBattleService` |
| 4.1.1 POJO 严格判据 | 是 | 本 change 是该判据的 C 档销项执行 |
| 3 编码/行尾 | 是 | 改既有 Java 保 CRLF，新增 service 纯 CRLF；Lombok import 按 checkstyle 分组 |

## Risks / Mitigations

- **同名方法误判**：C1 实测发现 `skillManager.canCastSkill`、`config.isEquipment` 属别的类；
  每批 SHALL 逐接收者甄别，改完再 grep 确认零残留。
- **通用名调用点高估**：`get`/`add`/`size`/`distance` 等全库计数不可直接当迁移面，
  实施时按接收者类型核实。
- **继承体系**：D 档另开 change，不在本 change 触碰父类字段与 `Serializable`。
- **protobuf 线格式**：C5 迁移 SHALL 保持字段编号与默认值，定向回归覆盖协议测试。
- **stale 登记**：每批销项后剩余登记项仍确有手写方法，门禁自然通过。

### 决策 7：C2 实测补充（2026-11-19）

按逐方法接收者甄别，C2 的实际处置与开工前粗估有三处差异：

- `InventoryItem` 全库仅自身文件与门禁 FQN 清单出现，**零生产零测试引用**；
  `isEmpty`/`clone`/`toString` 与带 `Math.max` 下限约束的 `setQuantity`/`setLevel`
  均为零调用死代码，按「SHALL NOT 迁移死代码」直接删除，不建 service；
  `quantity`/`level` 字段用 `@Setter(AccessLevel.NONE)` 禁用 Lombok setter，
  避免生成纯赋值破坏原下限约束，其余字段交 `@Getter`/`@Setter`。
- `NavMapSnapshot.get`/`size` 的粗估 1029/510 命中几乎全是别的 Map/List；
  真实调用仅 `NavMapManager:46,57` 两处，迁 `NavMapSnapshotService`，
  经 Lombok 生成的 `getByMapId()`（返回 `Map.copyOf` 不可变映射）只读查询。
- `EnterBattleResult.isSuccess`/`MoveDirResult.isSuccess` 真实调用 3/2 处，
  分别迁就近 service；`AStarPathResult.isSuccess`（`NavigationService`、
  `BattleUnitMovementService` 等）与 Netty future 的 `isSuccess()` 属别的类，
  SHALL NOT 改动。两者的 `ERR_OK` 常量随 `isSuccess` 一并迁入 service。

### 决策 8：C4 拆 C4a / C4b（2026-11-19）

C4 实测发现 4 类共 127 手写方法中，`PassiveEffectConfig` / `PassiveSkillConfig`
有大量带不变量约束的 setter（`clampPermille`/`Math.max`/null 兜底/
`unmodifiableList` 防御性拷贝/`addTriggerType` 过滤/`addPassiveEffect` 懒初始化），
Lombok 纯 setter 会改变语义；两者调用点约 150 处、分布 20+ 文件，且
`setTargetType`/`setConsumeCp`/`setEndNextEffectIds` 等与 `SkillConfig` 同名，
误改风险高。用户裁定拆两小批、本轮只做 C4a：

- **C4a（本轮）**：`DamageResult` / `GoodsConfig`。前者 `toString`（有
  `DamageResultTest.testDamageResultSerialization` 断言依赖）与 4 个兼容别名
  （`getAttackerId`/`getDefenderId`/`getTimestamp`/`setTimestamp`）迁
  `DamageResultService`；`setAttacker`/`setTarget` 联动 setter 零调用，用
  `@Setter(AccessLevel.NONE)` 禁用以免生成语义不同的纯 setter；4 个构造器
  （含既存时间源缺口）保留不动。后者 20 个纯 getter 交 Lombok，
  `isConsumable`/`isEquipment` 委托已有的 `GoodsTypeService`（改 `GoodsUseSystem` 3 处），
  `getRarityLevel`/`getTotalBonus`/`toString` 零调用直接删。门禁销 2 FQN（13→11）。
- **C4b（下一轮）**：两个 Passive*Config，新建 `PassiveEffectConfigService` /
  `PassiveSkillConfigService` 承载约束逻辑，逐接收者改约 150 处调用点，
  门禁销 2 FQN（11→9）。

C5 / C3 的销项编号（9→7、7→4）不受拆分影响。

### 决策 9：C5 全部迁 service 方案（2026-11-19）

C5 实测：两类共 109 个手写方法，真实调用点约 180 处、分布 60+ 文件；
大量是**非标准命名访问器**，Lombok `@Getter/@Setter` 生成签名不匹配：
`BattleInfo.getStatus/setStatus`（字段 `battleStatus`）、
`BattleUserInfo.getOffline/getReconnected/getIsAI/setIsAI/getIsObserver/setIsObserver/`
`getIsGM/setIsGM/getHeroChoosed/getLoadComplete`（boolean 字段却用 `getXxx` 命名）、
`setCharacterId(Long)`/`setPosition(Integer)`/`setMaxPlayers(Integer)`/`setLoadingDeadline(Long)`/
`setMapId(Integer)`（包装类型参数带 null 兜底）。
另有内嵌 `BattleType` enum 的 5 个方法（`fromProto`/`toProto`/`getCode`/`fromCode`/
`toRobotAiType`）会被门禁并入 `BattleInfo.java` 扫描。用户裁定「全部迁 service」：

- 两个 pojo 用 `@Getter/@Setter` 生成标准访问器；`BattleType` enum 加 `@Getter` 生成 `getCode()`；
  删全部手写方法，保留字段 / enum 常量 / 构造器（含既存时间源缺口）。
- 新建 3 个就近 service（均放 `battle/model/` 包、`implements InBattleService`）：
  - `BattleInfoService`：`getStatus`/`setStatus`/`setMaxPlayers`/`setLoadingDeadline`/`setMapId`/
    `isFull`/`getPlayerCount`/`addBattleUser`/`getDuration`/`setDuration`/`setStateStartTime`。
  - `BattleTypeService`：`fromProto(int)`/`fromCode(int)`/`toProto(BattleType)`/
    `toRobotAiType(BattleType)`；协议枚举值与 C++ 映射、默认值 FREE、AI 类型 0/1/2 SHALL 不变。
  - `BattleUserInfoService`：`getOffline`/`getReconnected`/`getIsAI`/`getIsObserver`/`getIsGM`/
    `getHeroChoosed`/`getLoadComplete`/`setIsAI`/`setIsObserver`/`setIsGM`/
    `setCharacterId(Long)`/`setPosition(Integer)`。
- 零调用死代码直接删：`BattleInfo.isCancelled`/`getBattleUsers`/`getUserBattleInfo`/
  `getAllBattleInfos`/`setTeam1Players`/`setTeam2Players`、`BattleUserInfo.canUseHero`；
  纯访问器由 Lombok 生成（签名一致，调用点零改动）。
- 关键签名差异（Lombok 生成 vs 原手写）：`battleStatus`→`getBattleStatus()`（故 getStatus 迁 service）；
  `isOffline`→`isOffline()`（getter 不匹配，setter `setOffline(boolean)` 匹配可零改动）；
  `isAI`→`isAI()`/`setAI(boolean)`（getter、setter 均迁 service）；
  `heroChoosed`→`isHeroChoosed()`（getter 迁 service，setter 匹配）；
  `isAlive`→`isAlive()`/`setAlive(boolean)`（均匹配，零改动）；
  `setBattleId(long)` 重载删除后由 `setBattleId(Long)` 自动装箱兼容。
- 调用点按接收者类型精确批量替换（只改 `BattleInfo`/`BattleUserInfo`/`BattleType` 实例，
  `BattleInfo.BattleType.fromProto(` 等静态形式单独替换），排除 `ServerManager.setStatus`、
  `GameUnit.getCurrentHealth` 等其它类同名方法；编译 + 全模块回归兜底。
- `BattleType` 方法调用集中在 `BattleTypeTest`/`BattleInfoBattleTypeTest`/
  `BattleMessageService:191`，`getCode()` 由 enum `@Getter` 生成，调用点零改动。
- 门禁销 2 FQN（9→7）、Javadoc 计数（9→7）、新增
  `batchC5DtosShallBeCleanAndUnregistered` 语义锁定测试（2 类零手写方法、未登记、
  3 个 service 的协议映射与不变量语义断言）。

#### 决策 9 实施订正（2026-11-19，C5 全库实测复核）

上一节把 `getBattleUsers` / `getUserBattleInfo` 列为「零调用死代码直接删」，
实施时全库 `grep -rn` + `mvn compile` 实证推翻，按真实调用点订正：

- `BattleInfo.getBattleUsers()` 实为 `playerInfos` 字段的纯别名，全库 **55 处**
  `battle.getBattleUsers()` 生产/测试调用（`.values()` / `.get()` / `.put()` /
  `.remove()` / `.size()`），非零调用。收敛为 Lombok 生成的标准访问器：55 处调用点
  改名 `battle.getPlayerInfos()`（返回同一 Map，语义等价），不迁 service、不删除。
- `BattleInfo.getUserBattleInfo(long)` 有 **2 处方法引用** `battleInfo::getUserBattleInfo`
  （`BattleSessionRuntimeFactory:119,188`，作为 `LongFunction<BattleUserInfo>` 传入），
  非零调用。迁 `BattleInfoService.getUserBattleInfo(BattleInfo, long)`，2 处方法引用改
  lambda `uid -> BattleInfoService.getUserBattleInfo(battleInfo, uid)`。
- 真正零 BattleInfo 调用、直接删的是 `getAllBattleInfos`（命中均为
  `EnhancedBattleSessionManager` / `BattleSessionRegistry` 自身方法）、`isCancelled`
  （命中均为 `Future.isCancelled()`）、`setTeam1Players` / `setTeam2Players` 与
  `BattleUserInfo.canUseHero`；`getIsGM` 零调用但按对称性保留 service 方法供语义锁定覆盖。
- `getStatus`/`setStatus` 在 central-server 的命中是 `BattleRoom`（比较用 `BattleStatus`），
  scene-server 侧才用 `BattleState`；import 实测确认除 scene-server 外无模块引用
  `battle.model.BattleInfo`，`-pl scene-server` 编译可精确区分，central/balance 同名调用零改动。
- 实施共 244 处调用点替换 + 2 处链式接收者补改（`users.get(i).getIsObserver()` /
  `runtime.getBattleInfo().getStatus()`，正则漏网由 `test-compile` 兜底）+ 1 处
  `@DisplayName` 文字同步；`getBattleUsers` → `getPlayerInfos` 收敛计入其中。

### 决策 10：C3 值对象原语方案（2026-11-19，全库实测）

C3 实测：3 类共 41 手写方法，按方法名粗估 2703 处调用，但逐接收者甄别后
真实目标类调用约 100 处，集中在 `Vector3Test` / `MoveManagerTest` /
`HeroAttribute` / `MoveManager` / `SkillEffectFactory` / `BattleUnitMovementService`。
通用名 `add`(574) / `set`(92) / `equals`(73) / `length`(46) / `toString`(44) 的
绝大多数命中是 `List.add` / `AtomicBoolean.set` / `String.equals` / `Path.toString` 等别的类。

- 3 个 pojo 统一 `@Data`（`Position` 已有 `@Data @NoArgsConstructor`）：Lombok 生成
  getter/setter/equals/hashCode/toString，Vector3 的值语义与 public 字段保持不变；
  手写 equals/hashCode/toString 删除后由 Lombok 接管，Object 方法调用点零改动。
- 原语与派生计算迁 3 个就近静态 service（`implements InBattleService`）：
  `PositionService`（distance/directionTo）、`Vector3Service`（add/subtract/dot/
  cross/scale/multiply/normalized/length/normalize/angleTo/toDebugString）、
  `AttributeValueService`（addModificationValue/百分比 clamp/addPercentModification/
  getFinalValue）。
- `Vector3.toString()` 的格式化串被 `Vector3Test.testToString` 断言（`x=3.00` 等），
  故迁 `Vector3Service.toDebugString` 并改该 1 处调用点；`Position` / `AttributeValue`
  的 toString 全库零调用，按 spec 5.3 直接删（由 Lombok 生成展示串、无格式依赖）。
- 零调用死代码直接删：`Vector3.set`、`Position.isWithinRange`、
  `AttributeValue.getFinalValueAsInt` / `clone` / `toString`，以及
  `setPercentModification` 的手写 clamp（改由 service 承载，Lombok 生成纯 setter
  供 service 写入截断后的值）。
- 调用点采用「编译错误清单驱动」替换：改 pojo 后 `mvn compile` / `test-compile` 只对
  目标类对象报「找不到符号」，据此按 (文件,行,方法) 精确把 `RECV.method(...)` 替换为
  `Service.method(RECV, ...)` 并自动补 import。首版脚本逐行补 import 导致行号偏移，
  改为「按文件一次读改写」后收敛；4 处链式接收者（`new Vector3(...).normalized()`、
  `assertTrue(small.length() > ...)` 等）因正则贪婪误吞，按原始语义手工订正；
  javac 100 错误上限经 2 轮 `test-compile` 迭代收敛。
- 门禁销 3 FQN（7→4）、Javadoc 计数（7→4）、新增
  `batchC3ValueObjectsShallBeCleanAndUnregistered` 语义锁定测试（3 类零手写方法、
  未登记、距离/方向/向量运算/格式化串/百分比 clamp 断言）。
