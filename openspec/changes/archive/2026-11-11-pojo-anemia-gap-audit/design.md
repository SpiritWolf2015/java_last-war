## Context

用户指出 `GameUnit#getRecentAttackerObjGuidsForAssist` 等业务逻辑仍在 POJO 类里，质疑「四层架构重构完毕」的说法。实证确认质疑成立，本 change 先做**全库贫血化差距盘点定稿**，不改 Java、不归档，为后续分批实施提供范围依据。

### 纠正之前的口径

| 说法 | 实际 |
|---|---|
| 「四层架构重构闭环」 | 只是我自己梳理出的候选清单（P0-1 / P0-2 / P1-3 / P1-4 / P1-5 / P2-6 + 两个后续方向）做完，属**自我设限** |
| `battle-pojo-anemia` 目标 | 从未按「方法体是否含业务逻辑」验收过；收敛的是**声明契约**（层次归属、扫描门禁、依赖单向、隔离），不是 POJO 内容 |
| P1-5 `align-battle-pojo-anemia-exceptions` | 把现状写进 spec 当「例外」承认（「登记的原语视为访问器等价形态」），**把漏的门禁制度化**，且只覆盖已登记的 40 项，未覆盖靠 `get` 前缀蒙混的未登记方法 |
| P1-5 `remove-dead-pojo-primitives` | 只删了 3 个零调用死方法（清单 43→40），未触及活跃业务逻辑 |

### 根因：门禁按名字前缀判定

`scene-server/src/test/.../battle/layer/BattleLayerContractTest.java:517-542`：

```java
private static boolean isAccessorOrValueQuery(Method method) {
    ...
    return name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
        || name.startsWith("has") || name.startsWith("can") || name.equals("equals")
        || name.equals("hashCode") || name.equals("toString");
}
```

`pojoClassesHaveNoBusinessMethods` 遍历 `layerClasses(InBattlePojo.class)` 的 `getDeclaredMethods()`，逐个交给上述判定。**只看方法名，不读方法体**，因此任何叫 `getXxx` 的领域逻辑都直接放行。

`battle-pojo-anemia` spec req1 字面：「SHALL 只保留字段、构造器、状态访问器与基于自身字段的只读值查询，SHALL NOT 承载会修改状态、跨对象协作、触达时间或随机源…」。下列实证方法明确违反。

**代码内已有自认证据**：`GameUnit.getShieldValueRaw()` 的 Javadoc 写着「计算链自己按传入的战斗时间调用 `updateShieldState`，避免 `getShieldValue` 的系统时间副作用」——即开发者已知 `getShieldValue` 有系统时间副作用，却加了 Raw 版本绕过而非迁出，贫血化并未完成。

## 盘点方法

1. **pojo 层类集合**：源码里显式 `implements InBattlePojo` 的类 + 传递继承 pojo 基类的子类，共 **45 个**（与扫描驱动门禁的 `InBattlePojo` 分层一致）。
2. **方法块解析**：按花括号深度切分每个类的方法体（去注释与字符串字面量），不依赖名字前缀。
3. **确定性违规标记**（命中任一即列入）：
   - 触达时间 / 随机源：`System.currentTimeMillis` / `nanoTime` / `Random` / `ThreadLocalRandom`；
   - getter / is / has / can 方法体里 `this.field = ...`（**读操作带副作用**）；
   - `synchronized` 块；
   - C++ 对齐分支（`SS*::` / `CSS*` / `.cpp:` 引用 + 多分支）；
   - 控制流 `if|for|while|switch` >= 6。
4. **误报剔除**：枚举静态查表（`getByTypeId` / `getCode` / `isEquipment` 等）、语言结构（`equals` / `hashCode` / `toString` / `values` / `valueOf`）、多字段直写 setter、纯字段分发（如 `GameUnit.getAttribute` 的 45 行 switch 只读自身字段）、已在 `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 登记的 40 项。
5. **调用点**：全库 `.java`（生产 / 测试分离）按 `.methodName(` 统计，排除定义所在文件。

### 规模

| 指标 | 值 |
|---|---|
| `GameUnit` | 1923 行 / 236 个 public/protected 方法 |
| 靠 `get/set/is/has/can` 前缀过关 | **223 个** |
| 全库粗筛命中 | 62 个 |
| **确定性违反 req1** | **28 个**（下表） |
| 45 个 pojo 类中含确定性违规的类 | 8 个（GameUnit / Hero / NPC / GameObject / GameObjectCamp / AttributeModifier / DefaultHatePolicy / BattleInfo 等） |

## 确定性违规清单（28 个）

`标记`：time=触达时间/随机源，side=读方法带状态副作用，sync=synchronized，cpp=C++ 对齐分支，ctrl6=控制流≥6。调用点为生产/测试次数。

| 类.方法 | 行 | 标记 | main | test |
|---|---|---|---|---|
| `AttributeModifier.isExpired` | 185 | time+side | 4 | 0 |
| `AttributeModifier.getRemainingDuration` | 194 | time+side | 1 | 0 |
| `DefaultHatePolicy.getHateLevel` | 17 | ctrl6（57 行仇恨策略 + `session.getUnit` 跨对象） | 1 | 0 |
| `GameObject.setPosition` | 224 | time（`System.currentTimeMillis`） | 12 | 138 |
| `GameObjectCamp.isEnemy` | 53 | ctrl6 | 38 | 30 |
| `GameUnit.getImpactType` | 292 | ctrl6 | 4 | 5 |
| `GameUnit.getImpactGroupId` | 307 | ctrl6 + **C++ `SSNPC::GetDefalutImpactGruopID` 对齐** | 5 | 4 |
| `GameUnit.canCollideWith` | 367 | side（碰撞规则） | 3 | 1 |
| `GameUnit.setSummonTotalLife` | 672 | time | 1 | 1 |
| `GameUnit.getSummonRestLifeTimeMs` | 685 | time+side | 1 | 0 |
| `GameUnit.getRecentHeroAttackerObjGuidsForRobotAi` | 927 | time+sync+ctrl6 | 2 | 0 |
| **`GameUnit.getRecentAttackerObjGuidsForAssist`** | **960** | **time+sync**（时间窗 + `Set` 聚合，助攻结算） | **1** | **1** |
| `GameUnit.getShieldValue` | 989 | time+cpp+side（Javadoc 自认副作用） | 0 | 3 |
| `GameUnit.hasShield` | 1002 | time+side | 0 | 0 |
| `GameUnit.isStunned` | 1581 | time+side | 22 | 24 |
| `GameUnit.isSilenced` | 1588 | time+side | 12 | 17 |
| `GameUnit.isRooted` | 1595 | time+side | 12 | 2 |
| `GameUnit.isBlinded` | 1602 | time+side | 8 | 4 |
| `GameUnit.isDisarmed` | 1609 | time+side | 8 | 3 |
| `Hero.getGoodsNotifyCountAt` | 351 | ctrl6 | 1 | 0 |
| `Hero.setGoodsSlot` | 417 | ctrl6（27 行道具槽状态机） | 3 | 18 |
| `Hero.setCurrentFuryValue` | 522 | time+ctrl6 | 0 | 7 |
| `Hero.setFuryState` | 552 | time+ctrl6（狂暴状态机） | 3 | 1 |
| `NPC.getWmBornPos` | 103 | side+ctrl6 | 1 | 2 |
| `NPC.setWmBornPos` | 108 | ctrl6 | 1 | 1 |
| `NPC.getOccupyPath` | 116 | side+ctrl6（路径列表处理） | 6 | 4 |
| `NPC.getDropGold` | 341 | time+side（`Random` / `ThreadLocalRandom` + `session.getRandom`） | 0 | 3 |
| `NPC.getDropExp` | 357 | time+side | 0 | 3 |

补充实证（未计入 28 但同属充血）：`GameUnit.getAttribute`（:1373，45 行 switch 字段分发，12 main / 29 test）、`GameUnit.isEnemy/isAlly`（:1516/:1526，跨对象阵营判定，37/2 main）、`BattleInfo.setDuration`（:338，`endTime = startTime + duration` 派生计算，9 main / 43 test）、`Hero.setAbsorbSlot` / `NPC.getDropGold` 等状态机与掉落计算。另有 `BattleInfo.getAllBattleInfos()` 返回 `new HashMap<>()` 标注「简化实现」的占位死代码。

## Decisions

### D1 · 验收准则改为按方法体特征

后续贫血化验收 SHALL NOT 以 `get/set/is/has/can` 前缀作为「访问器」的充分条件。判定 SHALL 至少覆盖：触达时间/随机源、读方法体写自身字段（副作用）、`synchronized`、跨对象协作调用、控制流阈值、C++ 对齐分支。实现路径二选一（实施批先实测）：① 源码文本特征扫描（无新依赖，精度靠规则迭代）；② 字节码分析（spring-core 的 repackaged ASM 已在依赖链上，精度高但引入测试侧复杂度）。

### D2 · 分批方案（后续实施批次，本轮不实施）

按内聚方法组 + 调用点归属切分，每批独立定向 / 模块 / 全模块回归 + 单独本地 commit：

1. **批 0（前置）**：先落地 D1 的门禁改造，让门禁能报出 28 个漏网；不改生产代码。以报出的清单为准复核本盘点。
2. **批 1 · 时间源/状态副作用组**：`isStunned/isSilenced/isRooted/isBlinded/isDisarmed`、`getShieldValue/hasShield`、`updateShieldState`、`summon` 生命期、`AttributeModifier.isExpired/getRemainingDuration` —— 统一把「当前时间」改为由调用方传入（战斗时间），消去 getter 副作用；调用点最多（22/12/12/8/8 main），需按调用链分批。
3. **批 2 · 伤害记录/助攻组**：`getRecentAttackerObjGuidsForAssist`、`getRecentHeroAttackerObjGuidsForRobotAi`、`sumDamageTakenForRobotAi`、`classifyHurtSourceType` —— 伤害记录聚合迁到 `BattleUnitEventBridgeService` / 专门的 `battle/combat` 查询 service；`hurtRecord` 数组与锁随状态对象迁移或改由 service 持有。
4. **批 3 · 碰撞/阵营/Impact 组**：`getImpactGroupId`（含 C++ `SSNPC::GetDefalutImpactGruopID` 对齐）、`getImpactType`、`canCollideWith`、`isEnemy/isAlly`、`GameObjectCamp.isEnemy/isAlly` —— 迁到 `battle/combat` / `battle/space` 规则 service，C++ 行号引用随迁移保留。
5. **批 4 · 掉落/随机组**：`NPC.getDropGold/getDropExp`、`setDropGoldRange/setDropExpRange` —— 随机源 SHALL 来自战斗级 `BattleIdentityAccess.getRandom()`，逻辑迁到 `battle/spawn` service。
6. **批 5 · 状态机/槽位组**：`Hero.setGoodsSlot/setAbsorbSlot/setFuryState/setCurrentFuryValue/getGoodsNotifyCountAt`、`NPC.getOccupyPath/setOccupyPath/getWmBornPos/setWmBornPos/setHoldNpcState`、`GameObject.setPosition/setDirection` —— 按 Hero / NPC / GameObject 三组分别迁到对应 service。
7. **批 6 · 策略类**：`DefaultHatePolicy.getHateLevel`（57 行仇恨策略 + 跨对象查询）—— 该类本身应重新判层（更像 service 而非 pojo），或把策略体迁到 `battle/target` service。
8. **批 7 · 收尾**：门禁验收（按 D1）、`D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 与 `battle-pojo-anemia` 主 spec 例外口径复核、全库残留归零、全量回归、同步主 spec、归档。

**相邻小组可由用户按轮次合并**；每轮仍先实测该组范围再定本轮拆法。

### D3 · 口径纠正（后续处理，本轮不改）

`align-battle-pojo-anemia-exceptions` 在 `battle-pojo-anemia` req1 补的「例外」条款，把「已登记的 40 项」合法化，但没解决「未登记但靠前缀蒙混」的 28 项。后续实施到批 7 时 SHALL 复核该条款：要么把剩余例外收敛为真正少量、要么改回严格表述。本轮不改 spec，避免与尚未实施的迁移冲突。

### D4 · C++ 语义与文档回写

`getImpactGroupId` 等含 C++ 行号引用的方法迁移时 SHALL 保留 C++ 引用；若实施中触发 C++ 语义核对，归档时按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。本轮纯盘点、无 C++ 语义变更。

### D5 · 行尾与编码

本轮无 Java 改动；新建 change artifacts 纯 LF / UTF-8 无 BOM。盘点脚本为临时文件，跑完即删，不入库。

### D6 · 3b 阵营组静态纯函数处置口径（2026-11-10 用户拍板）

`GameObjectCamp.isEnemy/isAlly` 是枚举（pojo 层）里的两个 `static` 纯函数：只读两个入参、
无状态、不触达时间/随机源、不写自身字段，控制流仅 3；门禁按方法体特征（`is` 前缀、
控制流 < 6、无 `writeInRead`）**detected 根本不命中**，它只是批 0 明确的 9 项 stale 登记之一。
`GameUnit.isEnemy/isAlly` 则是「跨对象协作」（读 `other.getCamp()` 后委托静态），属 req1 明确禁止。

两个候选口径：

- 按「值对象原语」放行（把 `GameObjectCamp.isEnemy/isAlly` 加进 `VALUE_OBJECT_PRIMITIVES`）：
  改动小，但等于把盘点点名的漏网制度化，重演 P1-5 `align-battle-pojo-anemia-exceptions`
  被否掉的结论，与本 change 立项目的冲突。
- 完整迁到静态规则 service：对齐 3a 的 `BattleUnitImpactService`，最彻底、无制度化放行。

**用户拍板选「完整迁移」**。落地口径：新建 `CampRelationService`（`battle/space`，
`implements InBattleService`，4 个静态纯判定），`GameObjectCamp` 收敛为纯值枚举、
`GameUnit` 删 2 个实例方法；`KNOWN_POJO_BUSINESS_METHODS` 移除 `GameObjectCamp.isEnemy` stale 登记。
C++ 对齐注释随迁移保留（D4）。

`GameUnit.isEnemy/isAlly` 不保留委托壳：委托 service 会让 pojo 反向依赖上层，
且批 3（3a）已否掉「POJO 跨对象协作」的委托形态。30 处依赖这两个实例方法的
mock 桩（`FlyEffectTest` 18 + `RangeEffectTest` 12）改用测试侧 `markEnemies` 辅助方法
显式 stub 双方 `getCamp()`，不触及生产语义。

### D7 · 批 4 掉落/随机组口径改为删除死代码（2026-11-10 用户拍板）

D2 定稿假设这 4 个方法是「有随机源需要收敛的活跃逻辑」，计划迁 `battle/spawn` service。
实施前全库实测推翻该假设：

| 项 | 实测 |
|---|---|
| `getDropGold` / `getDropExp` / `setDropGoldRange` / `setDropExpRange` 生产调用 | 全为 0（全库 `src/main` 只有定义） |
| 4 个 min/max 字段 | 零外部引用（无配置注入、无反射） |
| C++ 对应 | 无：`cpp_lastwar/SceneServer` 全库无掉落金币/经验区间计算（`SSHero::ChangeExp` 是英雄升级经验、连杀奖励是 `c_n32EndXxxReward`），属 Java 自造未接线功能 |
| 现成死亡钩子 | `BattleSpawnSystem.onWildMonsterDead` / `onAltarBornSoldierDead` 只维护刷新状态与计数，不发放掉落 |
| 承接点 | design 说迁 `battle/spawn` service，该目录不存在；野怪刷新实际在 `battle/system/BattleSpawnSystem` |
| 随机源 | `getSession()` → `BattleContextView`（`BattleIdentityAccess` 子接口，已有 `getRandom()` / `nextRandomInt(int)`）；`session == null -> ThreadLocalRandom` 回退正是 `NPCTest` 走的路径，去掉会破坏测试 |

即这 4 个方法是**生产零调用、C++ 无对应、字段零引用的孤立功能**，不是移植产物。
按 `.codebuddy/rules/`「禁止照抄无调用点的死代码」精神，本组不迁 service、不新建目录。

**用户拍板选「删除死代码」**：删除 4 方法 + 4 字段 + 8 访问器 + 构造器初始化 + 仅本组使用的
`BattleIdentityAccess` import，以及 `NPCTest` 里专门测掉落的两个 @Test 与相关断言/内部类字段；
门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 `getDropGold` / `getDropExp`（**11 -> 9**）。
排除「迁 service」（为一个生产没人调的方法新建目录/类，过度工程）与「保留并放行」。

`NPCTest.TestNPC` 里 `deathProcessed` / `onDeath()` / `isDeathProcessed()` / `resetTestState()`
是既有零调用测试结构，与掉落组无直接依赖，**不在本批范围**，如实登记、不静默扩大删除面。

### D8 · 批 5 拆为 5a/5b/5c 与 GameObject 组口径（2026-11-10 用户拍板）

D2 批 5 计划「按 Hero / NPC / GameObject 三组分别迁到对应 service」。实施前实测：
该组是 change 内最大的一组（3 类 / 12 方法 / ~46 main + ~170 test 调用点），
且 8 项门禁登记里只有 `setFuryState`、`GameObject.setPosition` 是真正按方法体特征
命中的时间源违规，其余 6 项是批 0 明确的 stale 登记（45 行窗口虚高）。
按用户一贯的拆批节奏，**本轮只做 GameObject 组（5a）**，5b NPC 组 / 5c Hero 组留后续轮次。

GameObject 组的实测与口径：

- `setPosition(Position)` 的违规**仅**是方法体里一行 `this.lastUpdateTime = System.currentTimeMillis()`；
  其余 3 行是纯字段赋值，`setDirection(Vector3)` 是纯 setter（合规，未登记）。
- `lastUpdateTime` 字段由构造器初始化为 `createTime`，且 `BattleUnitBehaviorService:42/48`
  已显式调用 `setLastUpdateTime(System.currentTimeMillis())` 维护；
  `getLastUpdateTime()` **生产零调用**（仅 `GameObjectTest` 与 getter 自身），
  `GameObjectTest` 也没有断言依赖 `setPosition` 更新时间戳（:68 设位置后 :77 仅断言
  `>= createTime`，构造时已相等）。
- 结论：该时间源是**冗余副作用**。按批 1b（summon 去系统时间回退）先例，
  直接删掉这一行即可让 `setPosition` 变纯字段写入、门禁 `detected` 不再命中，
  **零调用点改动**（12 main / 122 test 全部不动）、production 行为不变。
- 不采用「迁 service」：为一行冗余时间源新建 service 并让 122 处测试改调用入口，
  收益远低于成本；也不采用「给 setPosition 加 nowMillis 参数」（同样要改 134 个调用点）。
- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 `GameObject.class, Set.of("setPosition")`，
  并删掉随之不再使用的 `GameObject` import；登记 **9 -> 8**。

`setPosition` 方法本身保留（签名与 3 行字段写入不变），故本批负向验证改为
「临时把时间源加回方法体 → 门禁正向校验应报未登记充血方法 `GameObject.setPosition`」，
而非前几批的「加回已删方法的 stale 登记」（方法未删，该形态不适用）。

### D9 · 批 5b NPC 组口径改为纠正盘点误报（2026-11-10 用户拍板）

D2 批 5 计划「按 Hero / NPC / GameObject 三组分别迁到对应 service」，D8 把批 5 拆为
5a / 5b / 5c。实施 5b 前全库实测 + 门禁判定模拟推翻「这 3 项是充血方法」的假设：

- 5 个方法（`getWmBornPos` / `setWmBornPos` / `getOccupyPath` / `setOccupyPath` /
  `setHoldNpcState`）按门禁 `hasBusinessFeature` 口径 **detected 全部 false**：
  无时间/随机源、无 `synchronized`、读方法不写自身字段、控制流最多 3（< 6）、
  且全为 get/set 前缀。3 项 KNOWN 登记是批 0 明确的 9 项 stale 之一（45 行窗口虚高）。
- 逐方法按批 0 要求的更严规则复核，结论见「批 5b 实施」章节的复核表：
  本质是值对象防御性拷贝（`getWmBornPos` / `getOccupyPath`，与
  `VALUE_OBJECT_PRIMITIVES` 的 `InventoryItem.clone`、`Vector3.add` 同类）与
  多字段 setter / 带条件的多字段赋值（`setWmBornPos` / `setOccupyPath` / `setHoldNpcState`，
  盘点本身把「多字段直写 setter」列为误报剔除项）。
- 字段零外部直接引用（外部全走 getter/setter），C++ 对齐注释齐全，
  `CSSAI_Soldier::SetOccupyPath` 亦是「将数据拷贝保存下来」的拷贝语义。

**用户拍板选「纠正盘点误报」**：移除 3 项 stale 登记（**8 -> 5**）及随之不再使用的
`NPC` import，**零生产代码改动**；按批 0「不静默略过」原则在 design 逐方法登记复核依据。
排除「迁 service」（为合规的值对象原语建无谓间接层、需暴露 Raw 访问器、改 22 个调用点）
与「按值对象原语放行」（重演 P1-5 被否掉的制度化，D3 已批评；本批是纠正误报，
**不新增任何放行登记项**）。

### D10 · 批 5c 拆为 5c-1/5c-2 与 Fury 时间源口径（2026-11-10 用户拍板）

D8 把批 5 拆为 5a / 5b / 5c。实施 5c（Hero 组）前全库实测，发现它是 change 内最复杂的一组：
4 项 KNOWN 里只有 `setFuryState` 被门禁 detected 命中（`System.currentTimeMillis()`），
其余 3 项（`getGoodsNotifyCountAt` / `setGoodsSlot` / `setCurrentFuryValue`）是批 0 stale 登记。

关键实测：

- **Fury 时间源是冗余副作用**：`setFuryState(FURY_STATE_RUN)` 里写
  `furyRunStartTimeMillis = System.currentTimeMillis()`，但 3 个生产调用点
  （`BattleUnitBehaviorService:299/316/339`）后面 service 都紧接着显式
  `setFuryRunStartTimeMillis(...)`（:300 设 0、:318 传 `currentTime`、:340 设 0）立即覆盖它。
  该字段被 `BattleUnitBehaviorService:330/334` 用于 `now - start < FURY_RUN_DURATION_MS` 超时判定，
  但生产路径的赋值来源是 service 传入的 `currentTime`，不是 pojo 内的系统时间。
- **C++ 对齐**：`CSSHero::ChangeFuryState`（`SSHero.cpp:1368-1381`）用
  `m_tFuryMilsec = GetUTCMiliSecond()` 记录狂暴起点；Java 侧由 service 层用传入 `currentTime`
  承担，去掉 pojo 内时间源不改变生产行为，且 C++ 语义仍由 service 保持。
- **门禁 D1 缺口（如实登记，留 5c-1 处理）**：`hasBusinessFeature` 未实现 design D1 要求的
  「跨对象协作」判定，`setGoodsSlot` 6 参数版本里的
  `getBehaviorAccess().clearGoodsSlot(this, pos)`（pojo → service）检测不到。
  故本批 **SHALL NOT** 移除 `setGoodsSlot` 登记（否则等于隐形放过真充血方法），
  留批 5c-1 迁 service 时补门禁判定并一并销项。

按用户一贯的拆批节奏，**本轮只做 5c-2 Fury 组**：

- **用户拍板选「去冗余时间源」**（按批 5a `setPosition` 先例）：删除 `setFuryState` 里
  `if (furyRunStartTimeMillis <= 0L) { ... System.currentTimeMillis(); }` 一块，
  **零生产调用点改动**、production 行为不变；`setCurrentFuryValue` 按盘点误报纠正
  （生产零调用、方法保留，逐方法复核依据见实施章节）；门禁 KNOWN **5 -> 3**。
- 排除「整体迁 service」（贫血更彻底但改动 7+8 处测试，超出本轮）与
  「本轮先定稿」（用户要求继续实施）。

### D11 · 批 5c-1 道具槽组迁移形态与门禁 D1 补判定（2026-11-10 用户拍板）

承接 D10 登记的遗留：批 5c-2 完成后 KNOWN 剩 Hero 2 项
（`getGoodsNotifyCountAt` / `setGoodsSlot`）+ `DefaultHatePolicy.getHateLevel`。

实测与承接条件：

- `setGoodsSlot` 有 **6 个重载**（5 个薄转发 + 1 个 6 参数核心版本）；核心版本含
  `normalizeGoodsSpecialFlag` / `normalizeGoodsCount` 归一化、7 个槽位数组字段写入、
  以及 `getBehaviorAccess().clearGoodsSlot(this, pos)` **跨对象协作**（pojo → service）。
- `Hero` 带 `@Data`（lombok），7 个槽位数组的 public 访问器已存在，
  `BattleUnitBehaviorService.clearGoodsSlot` 已在用 `hero.getGoodsTypeIds()[pos] = 0` 直接写；
  静态 service 无需新增 raw 访问器。
- 18 处测试调用的 hero **全是 `new Hero(...)` 真实对象**（非 mock），
  3a 的 `mock(GameUnit.class)` 能力入口 NPE 坑不适用；`BattleGoodsRuleService` 是实例 service
  （3 个构造器依赖），并入它会让 18 处测试难以构造，故选静态规则 service。
- C++ 对应 `CSSHero::m_asGoodsRunTimeData[]`（`SSHero.cpp` 大量逻辑），属移植产物。

**用户拍板选「静态规则 service 全迁 + 补门禁」**：

- 新建 `battle/goods/HeroGoodsSlotService`（`implements InBattleService`，6 个静态重载 +
  2 个归一化 helper），对齐 3a `BattleUnitImpactService` / 3b `CampRelationService` 先例；
  21 处调用点（3 生产 + 18 测试）改静态直调；`Hero` 删 6 重载 + 2 helper。
- `getGoodsNotifyCountAt` 按盘点误报纠正（3 行只读值查询、方法保留、销登记）；
  `setAbsorbSlot` 合规多字段 setter，原地保留；D1 Hero 组移除 2 个已迁走的 helper。
- **补 design D1 要求的「跨对象协作」判定**：`hasBusinessFeature` 新增
  `getBehaviorAccess().` / `getCombatAccess().` / `getImpactAccess().` 检测。
  实测全库 127 处能力调用中 pojo 层仅 3 处：`Hero.setGoodsSlot`（本批已迁）、
  `GameUnit.setAttackSpeed`、`NPC.isSoldier`——后两者按「不隐形放过」登记为 KNOWN 缺口，
  留后续批次迁移；**未放宽任何门禁断言**。
- 实施纠错（如实登记）：原计划把 `GameUnit.setAttackSpeed` 补进 `D1_ALLOWED_METHODS`
  （事件通知原语），但 `d1AllowedMethodsAreDeclaredAndNonRedundant` 禁止 `set` 前缀登记
  → 实测报「登记冗余」。经用户拍板改为登记到 `KNOWN_POJO_BUSINESS_METHODS`（承认其为
  待迁移的跨对象协作），D1 恢复原样、门禁断言零放宽。

### D12 · 批 6 仇恨策略类重新判层（2026-11-10 用户拍板）

D2 批 6 给两个候选：「该类本身应重新判层（更像 service 而非 pojo）」或
「把策略体迁到 `battle/target` service」。实施前全库实测：

- `DefaultHatePolicy`（`battle/target/`）`implements InBattlePojo, HatePolicy` + `@Component`，
  **无字段**（无状态策略对象），仅 `getHateLevel`（57 行、14 个 if、含
  `session.getUnit(atkGuid)` 跨对象查询）+ `isBuilding` 两个方法；门禁 `detected=True`
  （control≥6），是**真违规**（非 stale）。
- 有真实生产调用链：`TargetSelectionService:108` 经 `HatePolicy` 接口调用
  `hatePolicy.getHateLevel(...)`；构造点 1 生产（`RobotAcquireTargetAction:31`）+ 2 测试，
  **不是死代码**，不能删。
- C++ 对应 `CSSGameUnit::GetHateLevel`（`SSGameUnit.cpp:355`）的主干类型优先级，
  Java 以 1/2/3/4/6/7/8 对齐，属移植产物，语义需保持不变。
- `HatePolicy` 不是层次契约（门禁 `CONTRACTS` 只有 4 个），
  `TargetSelectionService implements InBattleService`（`@Service`）已在同包。

**用户拍板选「重新判层为 service」**：把 `implements InBattlePojo` 改为
`implements InBattleService`（1 行 + import），类与 57 行策略体原地保留；
门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 `DefaultHatePolicy.getHateLevel` 登记与
`DefaultHatePolicy` import（**3 -> 2**）。属**纠正架构归属**而非代码搬迁：
无状态策略规则本就属 service 层（同 3a/3b/5c-1 的静态规则 service），
判层后不再被 pojo 门禁扫描，方法体在 service 层合规。
零调用点改动、C++ 注释与逻辑不变、**未放宽任何门禁断言**。
排除「迁策略体到静态 service / 并入 TargetSelectionService」：为已合规归属的规则
再做一次搬迁收益低于成本，且会动 `HatePolicy` 调用链。

### D13 · 批 7 收尾归档（2026-11-10 用户拍板）

全部实施批次（批 0 ~ 批 6）完成后，实测收尾范围：

- 门禁 KNOWN 剩 2 项：`GameUnit.setAttackSpeed`（6 处调用）与 `NPC.isSoldier`（3 处调用），
  均为批 5c-1 补跨对象协作判定后暴露的真缺口；D1 10 项、VALUE_OBJECT ~22 项待复核。
- `battle-pojo-anemia` req1 含 `align-battle-pojo-anemia-exceptions` 的例外条款（D3 要求复核）；
  delta spec `battle-pojo-anemia-gap-closure/spec.md` 待同步为主 spec。
- 本 change 涉及 C++ 语义核对（3a / 3b / 5b / 5c-1 / 5c-2 / 6 / 7），按移植文档沉淀规则
  归档前须回写 SceneServerAnalysis。

**用户拍板选「完整收尾归档」**，一次做完：

- 迁移 2 项缺口使 KNOWN 归零：`GameUnit.setAttackSpeed` 改纯 setter，
  `notifyAttackSpeedChanged` 移到 `BattleUnitCombatService.addAttackSpeed/multiplyAttackSpeed`
  与 buff 层调用点（6 处全覆盖、行为等价）；`NPC.isSoldier()` 删除，
  新增 `battle/system/NpcAiKindService`（`resolveAiKind` 逐句迁移 + `isSoldier` 静态判定，
  `BattleUnitBehaviorService.resolveAiKind` 委托之），3 处调用点改静态直调。
- 按 D3 收敛 `battle-pojo-anemia` req1 例外表述：明确登记名单为经逐方法论证的最小集合，
  SHALL NOT 用于放行跨对象协作 / 时间随机源 / 重控制流 / 状态机业务方法。
- 按规则 2 派 `doc-syncer` 回写 SceneServerAnalysis（details/10 新增、00 索引、08 对照表 §23、
  03 / 04 / 06 主文档附录），批 3b 阵营语义差异留【待确认】并注明需另开 change；
  主 agent 复核（只增不改、行尾保持、无 BOM）后提交。
- 全量回归 + `openspec archive` 同步主 spec 并归档；归档生成的新主 spec
  `battle-pojo-anemia-gap-closure` 的 Purpose placeholder 由主 agent 手动补全。
- **未放宽任何门禁断言**；KNOWN 归零后门禁 `detected` 亦为空，双向核对绿。

### Architecture Principles Compliance

| 原则 | 结论 |
|---|---|
| SRP | 盘点指出充血职责，后续按内聚组迁到 service |
| A6 / 完整移植 | C++ 对齐分支随迁移保留，不丢语义 |
| A1-A9 | 本轮不改线程模型、不引入全局结构、不改层次契约、不放宽断言、不新增依赖 |
| 规则 29 | 本 change 如实登记之前「闭环」结论的错误，不掩盖 |

## Risks / Trade-offs

- 28 个是**确定性**违规的下界；粗筛 62 个里还有 `getAttribute`（45 行分发）、`isEnemy/isAlly`（跨对象）、`BattleInfo.setDuration`（派生计算）等边界项，实施批 SHALL 按 D1 门禁报出的实际清单为准复核，不静默略过。
- 部分方法调用点极多（`GameObject.setPosition` 12 main / 138 test、`isStunned` 22/24、`GameObjectCamp.isEnemy` 38/30），迁移 SHALL 保持签名或提供等价 service 入口，避免测试大面积改写；这也是分批的依据。
- 门禁改造（批 0）若用源码文本扫描，规则需迭代；若用字节码，需评估 spring-core ASM 的 API 稳定性。两者都不应反过来放宽既有断言。

## Non-Goals

本轮不实施任何迁移、不改 Java / 门禁 / 主 spec requirement 文本、不跑 mvn、不归档；不顺手做 P1-4 之后的其它候选。change 保持活动，后续实施批次继续在此推进。

## 批 0 实施修正（2026-11-09）

- **实现路径**：design D1 的路径① 源码文本特征扫描（无新依赖、与盘点脚本同口径、报出清单可直接复核）；不用字节码 / ASM（spring-core 的 repackaged ASM 属内部 API）。

- **门禁改造落地**：`BattleLayerContractTest.pojoClassesHaveNoBusinessMethods` 从

  `getDeclaredMethods() + isAccessorOrValueQuery`（名字前缀）改为「源码方法体特征扫描 + 28 项已知缺口登记双向核对」；

  删除不再被调用的 `isAccessorOrValueQuery`。新增 `KNOWN_POJO_BUSINESS_METHODS`（28 项）与

  `pojoSourceRoot` / `methodBodies` / `stripLine` / `hasBusinessFeature` / `detectPojoBusinessMethodsByBody` 等辅助。

- **判定口径**（不依赖名字前缀）：触达时间/随机源、`synchronized`、get/is/has/can 方法体写自身字段（读操作副作用）、

  控制流 >= 6、非访问器前缀且控制流 >= 3；剔除语言结构、枚举静态查表、以及已在

  `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` 登记的 40 项例外。

- **精确复核**：`detectPojoBusinessMethodsByBody()` 实测 detected = **19**，登记 = 28，

  **0 项未登记**；9 项 stale（盘点脚本以「方法名起 45 行」窗口统计控制流导致虚高，精确按花括号切分后不再命中）：

  `GameObjectCamp.isEnemy`、`GameUnit.canCollideWith`、`GameUnit.getImpactType`、

  `Hero.getGoodsNotifyCountAt`、`Hero.setCurrentFuryValue`、`Hero.setGoodsSlot`、

  `NPC.getOccupyPath`、`NPC.getWmBornPos`、`NPC.setWmBornPos`。

- **处置（重要）**：这 9 项里有真业务方法（`Hero.setGoodsSlot` 27 行道具槽状态机、

  `NPC.getOccupyPath` 路径列表处理等），SHALL NOT 因规则精度不足而隐形放过。故**保留 28 项完整登记**，

  把反向校验从「登记项必须被 detected 命中」改为「登记项在目标类仍有 `getDeclaredMethods()` 声明」——

  迁移删方法后仍会提醒移除登记（双向约束不弱化），同时避免把真业务方法从登记里误删。

- **门禁能力（两个方向均经负向验证）**：正向「detected 里每个方法必须在登记里」防新增未登记充血方法；

  反向「登记项必须仍有声明」防登记腐化。负向验证分别临时删 1 项登记、临时加 1 个不存在的登记项，

  两次定向均如预期失败并精确报出目标名，恢复后全绿。

- **结论**：28 项缺口**仍然开放**。批 0 只让门禁具备按方法体特征识别的能力并显式登记，

  **未迁移任何方法、未改生产代码**。后续批次按 D2 推进，每迁移一个方法从登记移除一项；

  9 项 stale 在对应批次实施时 SHALL 用更严规则（跨对象调用 / 方法体行数 / 状态机分支）复核，不静默略过。

## 批 1 实施：护盾组 + summon 组（2026-11-09）

按用户选择的「拆子批、本轮只做一块」，把 D2 批 1 拆成三块，本轮完成前两块：

| 子块 | 范围 | 实测 | 状态 |
|---|---|---|---|
| 1a 护盾组 | `getShieldValue` / `hasShield` / `updateShieldState` | `getShieldValue` 生产零调用、仅 3 处测试；`hasShield` **全库零调用**；伤害链 `BattleUnitCombatService` 早已用 `updateShieldState(now)` + `getShieldValueRaw()` | **已完成** |
| 1b summon 组 | `setSummonTotalLife` / `getSummonRestLifeTimeMs` | 2 个生产 + 1 个测试调用点**全部已传 nowMillis**（`startTime` / `snapshotNowMillis` / `1000`），方法体里的 `System.currentTimeMillis()` 只是 `nowMillis <= 0` 时的回退 | **已完成** |
| 1c AttributeModifier 组 | `isExpired` / `getRemainingDuration` | 盘点调用点统计有同名噪声（`StatusEffectManager` 调的是 `StatusEffect.getRemainingDuration`），真实范围需重测 | 留后续 |
| 1d 控制状态组 | 5 个 `isXxx`（惰性过期 + getter 副作用） | **62 生产 + 50 测试**调用点，分散 10+ 文件；需先定「惰性过期 → 显式刷新 / 调用方传时间」方案 | 留后续 |

### 1a/1b 具体改动

- 删 `GameUnit.getShieldValue()` / `hasShield()` 及其 Javadoc 引用（后者改为「SHALL NOT 在读取路径触发系统时间副作用」）；

  保留 `updateShieldState(long)`（已合规、D1 登记）与 `getShieldValueRaw()`（纯访问器）。

- `GameUnitTest` 3 处 `getShieldValue()` → `getShieldValueRaw()`；`testShieldExpire` 的 `Thread.sleep(20)` 保留

  （伤害链仍按自身 now 刷新护盾，读取改 Raw 后语义等价），测试行为零变化。

- `setSummonTotalLife` / `getSummonRestLifeTimeMs` 去掉 `long now = (nowMillis > 0) ? nowMillis : System.currentTimeMillis()`

  回退，改为 `long now = nowMillis;`；**零调用点改动、零签名改动**。

- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 的 GameUnit 集合移除 4 项，登记 **28 → 24**。

### 剩余时间源分布（供 1c/1d/批 2）

`GameUnit` 里还剩 9 处 `System.currentTimeMillis`：1 处在**构造器**（初始化时间戳字段，spec req1 允许构造器，

不是违规）、1 处 `sumDamageTakenForRobotAi`（D1 已登记例外，属批 2）、2 处 `getRecentAttacker*`（批 2 组）、

5 处 `isStunned/isSilenced/isRooted/isBlinded/isDisarmed`（1d 组）。即护盾/summon 两组的时间源已清零。

## 批 1（1c AttributeModifier 组）实施（2026-11-10）

### 实测纠正 1c 的真实范围

上轮盘点把 `AttributeModifier.isExpired/getRemainingDuration` 记为 4 / 1 个调用点，实测**含同名噪声**：

| 调用点 | 实际类型 |
|---|---|
| `HeroAttribute:288/301` `modifier.isExpired()` | `AttributeModifier`（**真实**，2 处） |
| `StatusEffectManager:376` `effect.getRemainingDuration()` | `StatusEffect`，非本类 |
| `BuffSightObject:61` `buff.isExpired()` | `BuffInstance`，非本类 |
| `PassiveSightObject:63` `passive.isExpired()` | `PassiveSkillInstance`，非本类 |

即 `AttributeModifier.getRemainingDuration()` **生产外部调用为 0**（仅自身 `toString()` 用），

`isExpired()` 真实调用只有 2 处。`HeroAttribute implements InBattleService`，

且已有 `updateModifiers(long currentTime)` + `modifier.update(currentTime)` 的传时间模式。

### 关键约束与方案

`AttributeModifier.update(long)` 过期时置 `active=false`，但 `updateModifiers(long)` **全库无生产调用点**——

过期移除目前完全靠 `isExpired()` 惰性判定，因此**不能**简单把 `isExpired()` 换成 `isActive()`（会漏清理）。

`getActiveModifiers()` / `getModifiersForAttribute()` 生产零调用、仅 4 处测试，故采用：

- **把过期判定整体搬到 service**：`HeroAttribute` 新增私有 `isModifierExpired(AttributeModifier)`，

  逻辑逐字不变（`!isActive() || System.currentTimeMillis() >= getEndTime()`），2 处调用改用它；

  service 层触达时间源符合 spec req1（该条只约束 pojo 层），`getActiveModifiers()` 等签名与 4 处测试零改动。

- `AttributeModifier` 删 `isExpired()` / `getRemainingDuration()` 及 Javadoc；`toString()` 改用 `duration` 字段；

  保留 `update(long)` / `deactivate()`（D13 登记）与 `isActive()` / `getEndTime()` 等访问器，变纯数据 + 访问器。

- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 2 项，登记 **24 -> 22**。

### 如实登记：构造器仍有时间源

`AttributeModifier` 的 3 个构造器里各有 `this.startTime = System.currentTimeMillis()`（共 3 处）。

spec req1 显式允许「构造器」，门禁的 `methodBodies` 不解析构造器故不报，与 `GameUnit` 构造器同理，

**不是漏网**。若要完全消去系统时间需给 3 个构造器加 `nowMillis` 并改 **15 个 `new AttributeModifier` 调用点**

（4 生产 + 11 测试），超出 1c 范围，留后续批次与 1d 的 tick 刷新点设计一并处理。

## 2.2c-0 1d 控制状态组方案定稿（2026-11-10）

本轮**不改 Java**，只把 1d 的实施方案、调用链分组、验收准则定死，供 2.2c-1 实施。

### 实测纠正上轮的判断

上轮记「`Skill.java` 有 11 处调用但拿不到战斗时间（0 处 `getCurrentBattleTimeMillis`）」**不准确**：

`Skill.java` 实际 12 处调用，其中 8 处在 `startCast(long currentTime, ...)` / `canCast(long currentTime)` 里

**已有 currentTime 参数**，只有 `isBlockedByRuntimeStatus()` 的 4 处无时间参数；而该方法只被

`startCast`（:160）调用，加参数链路极短。上轮"0 处"是按整文件搜时间 API 得出的，没看方法签名，属实测口径错误，此处更正。

### C++ 语义核对（只读，本轮完成）

`cpp_lastwar/SceneServer` 全库无 `IsStun` / `m_bStun` / `IsSilence` / `IsRoot` / `IsBlind` / `IsDisarm` 等

对应字段——5 个控制状态是 **Java 自造**（`BuffInstance` 把 buff 效果映射成 `GameUnit` 的 5 个布尔 + endTime 字段），

不是 C++ 移植产物。故「完整复刻 C++ 语义」在 1d 不适用，方案选择以**行为不变 + pojo 贫血 + 最小改动**为准；

`setStunned(true, startTime + effectConfig.getDuration())`（`BuffInstance:289`）的时间基准是 buff 的 startTime。

### 调用点全量清单

生产 **62** 处 / 16 文件：

| 文件 | 处数 | 时间可用性 |
|---|---|---|
| `Skill.java` | 12 | 8 处所在方法已有 `currentTime` 参数；4 处经 `isBlockedByRuntimeStatus()` 加参数可解 |
| `AIController.java` | 7 | 已有 `currentTime`（3 处时间相关） |
| `BattleUnitCombatService.java` | 6 | `getCurrentBattleTimeMillis()` 12 处 |
| `BattleUnitMovementService.java` | 6 | 11 处时间相关 |
| `BattleCombatAppService.java` | 5 | 18 处时间相关 |
| `SkillManager.java` | 4 | 4 处时间相关 |
| `HeroAutoAttackSupport.java` | 4 | 10 处时间相关 |
| `HeroSkillChaseSupport.java` | 4 | 同上体系 |
| `LeadingEffect` / `LinkEffect` / `Robot*Condition` / `Battle*AppService` 等 | 14 | 机器人侧有 `RobotBtUtil.nowMillis(sessionOf(unit), unit)` 既有先例 |

测试 **50** 处 / 10 文件：`LeadingEffectTest` 18、`LinkEffectTest` 10、`SkillMasterRemapTest` 5、

`SkillCastSwitchTest` 4、`SkillManagerTest` 3，其余 5 个文件各 2。

### 现成刷新点（关键证据）

`BattleUnitTickSystem.tick(nowMillis, deltaMillis)`（`battle/system/BattleUnitTickSystem.java:98`）遍历

`unitRegistry.getAllUnits()`，逐单位调 `processUnitTick(unit, nowMillis, ...)`（:120）；

`processUnitHeartbeat(unit, nowMillis, ...)` 是每单位每 tick 的第一个动作。**这是天然的显式刷新点**，

且 `battle/system` 下此前无任何控制状态刷新逻辑（现状完全靠 getter 惰性清理）。

### 三方案对比与选择

| | 方案 A：getter 加 nowMillis | 方案 B：tick 刷新 + getter 纯读（**推荐**） | 方案 C：混合 |
|---|---|---|---|
| getter 形态 | `isStunned(long now)`，**仍写字段**清过期 | `isStunned()` 纯 `return field` | 两者并存 |
| 时间源 | 调用方传 | tick 的 nowMillis | 两者 |
| pojo 触达时间源 | 否 | 否 | 否 |
| **pojo 读方法写字段** | **仍是**（门禁 `writeInRead` 仍会报） | 否 | 否 |
| 调用点改动 | 112 处全改 | **0 处** | 0 + 少量 |
| 行为 | 与现状等价 | 过期状态最多残留 1 tick（50ms） | 同 B |
| 改动面 | 最大 | 最小 | 中 |

**方案 A 不彻底**：只是把时间源挪到参数，getter 仍在查询时 `stunned = false`，

门禁的「读方法带状态副作用」判定依旧命中，无法从 `KNOWN_POJO_BUSINESS_METHODS` 移除这 5 项，

不满足本 change 的目标，故排除。

**选方案 B**，配套缓解：刷新放在 `processUnitTick` 最前（`processUnitHeartbeat` 之前），

保证每 tick 开始就按 nowMillis 清理；同 tick 内状态一致反而更符合帧语义。

### 具体实施形态（2.2c-1 按此落地）

1. **刷新逻辑放 service，`GameUnit` 零新增方法**（避免新增非访问器前缀方法被门禁 `nonAccessorName` 报）：

   `BattleUnitTickSystem` 新增私有 `refreshControlStates(GameUnit unit, long nowMillis)`，

   用已有的 `isXxx()` + `getStunEndTime()` 等 getter 判定，过期则调已有的 `setXxx(false, 0)` setter；

   在 `processUnitTick` 开头调用。这些 getter/setter 都是访问器前缀，门禁不报。

2. `GameUnit` 的 5 个 `isXxx()` 方法体改为纯 `return field;`（删 `System.currentTimeMillis()` 与字段写入）。

3. 门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除这 5 项，登记 **22 -> 17**；

   `detected` 随方法体净化同步减少，双向核对仍绿。

4. **112 个调用点零改动**：方案 B 下所有 `isXxx()` 签名不变，编译通过即证明覆盖面。

### 2.2c-1 分批计划

- 批 0：按上述形态实施 `BattleUnitTickSystem.refreshControlStates` + 5 个 getter 净化 + 门禁登记移除；

  不改任何调用点。定向 `BattleLayerContractTest` + `BattleUnitTickSystemTest`（若无则 `MoveGateTest` 等）。

- 批 1：新增验收测试——构造 `stunned=true` 且 `stunEndTime <= nowMillis` 的单位，

  跑一次 `tick(nowMillis, ...)` 后断言 `isStunned() == false`、且 tick 前 `isStunned()` 仍为 true

  （证明刷新时机与「同 tick 一致」语义）；覆盖 5 个状态。

- 批 2：模块全量 / 全模块回归 + 静态校验；若发现某调用链依赖「查询即时清理」导致测试失败，

  按 design 记录**回退到方案 A**（并接受 getter 加参数但仍写字段、需保留 5 项登记的代价），不静默放过。

### 验收准则

- 5 个 `isXxx()` 方法体只有 `return field;`，无时间源、无字段写入；

- 门禁 detected 不再命中这 5 项，登记 22 -> 17 且双向核对全绿；

- 112 个调用点零改动；新增 tick 刷新验收测试覆盖 5 个状态；

- 战斗语义、协议、数值与现有 1050+ 测试结论不变；

- 若 1-tick 延迟被证明不可接受，按批 2 回退方案 A 并在 design 记录理由。

### 如实登记：仍开放项

- `AttributeModifier` 3 个构造器的 `startTime = System.currentTimeMillis()`（spec 允许构造器，

  15 个 `new` 调用点），与 1d 无直接依赖，留批 2/后续统一处理时间基准；

- 批 2 助攻/伤害记录组、批 3 碰撞/阵营组、批 4 掉落组、批 5 状态机/槽位组、批 6 策略类、批 7 收尾，

  均按 D2 原计划，不因 1d 定稿改动顺序。

## 2.2c-1 批 0 实施（2026-11-10）

### 纠正 2.2c-0 定稿的形态（第三处实测纠错）

定稿写「`battle/system` 下无任何控制状态刷新逻辑，需在 `BattleUnitTickSystem` 新增

`refreshControlStates`、`GameUnit` 零新增方法」——**不准确**。实施前追调用链发现：

`BattleUnitTickSystem.processUnitHeartbeat`（:138）→ `unit.getCombatAccess().heartBeat(unit, nowMillis, ...)`（:146）

→ `BattleUnitCombatService.heartBeat`（:845）→ `updateControlStates(unit, currentTime)`（:854），

后者**每 tick 已按 currentTime 清理 4 个控制状态**（stun/silence/root/blind），只漏 `disarmed`。

定稿时只 grep 了 `battle/system` 目录下的 `isStunned`，没追 `getCombatAccess()` 跨到 `battle/combat` 的链，属实测口径遗漏。

### 实际实施形态（比定稿更简、行为更不变）

- **复用既有刷新**：`BattleUnitCombatService.updateControlStates` 补 `disarmed` 分支

  （`unit.isDisarmed() && currentTime >= unit.getDisarmEndTime()` → `setDisarmed(false, 0L)`）；

  **零新增 service 方法**。`GameUnit` 补 1 个纯 `get` 访问器 `getDisarmEndTime()`（补齐 5 个 endTime getter 的对称缺口，门禁不报）。

- 5 个 `isXxx()` 方法体净化为 `return field;`（删 `System.currentTimeMillis()` 与 `field=false` 写入）；

  **112 个调用点零改动、零签名改动**。

- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 5 项，登记 **22 -> 17**；detected 随方法体净化同步减少，双向核对仍绿。

### 行为分析与负向验证

- 改前：`isXxx()` 每次查询惰性清过期 + 每 tick `updateControlStates` 又清一遍（重复）；改后：纯读 + 每 tick 统一清 5 个。

  同 tick 内状态一致，最多 1 tick（50ms）延迟；且 `disarmed` 从「只有 getter 惰性清」变为「tick 也清」，是补漏而非回归。

- 定向 93/0/0 覆盖 50 个测试调用点集中的 8 个测试类（`LeadingEffectTest` / `LinkEffectTest` /

  `SkillManagerTest` / `SkillCastSwitchTest` / `BuffRuleTest` / `MoveGateTest` 等），全绿证明行为不变。

- 负向验证：临时把 `isStunned()` 改回带 `System.currentTimeMillis()` 的惰性过期，

  定向如预期失败并报出 `isStunned`，恢复后基线绿——门禁仍能拦住回退的充血 getter。

### GameUnit 剩余时间源（4 处，均非本批）

1 处构造器（spec 允许）、1 处 `sumDamageTakenForRobotAi`（D1 已登记例外）、

2 处 `getRecentAttacker*`（批 2 组）。护盾 / summon / 控制状态三组已清零。

### 剩余子批

- **2.2c-1b 批 1**：新增 tick 刷新验收测试——构造 `stunned=true` 且 `stunEndTime <= nowMillis` 的单位，

  跑一次 `heartBeat(unit, nowMillis, ...)` 后断言 5 个状态均被清除、且刷新前 `isStunned()` 仍为 true

  （证明刷新时机与「同 tick 一致」语义）。

- **2.2c-1c 批 2**：行为复核；若发现某调用链依赖「查询即时清理」，按 2.2c-0 准则回退方案 A 并记录，不静默放过。

## 2.2c-1b 批 1 验收测试（2026-11-10）

在 `GameUnitTest`（复用已构造的 `gameUnit` 字段与 `TestGameUnit`）追加 2 个 @Test，

不新建文件；用 `new BattleUnitCombatService().heartBeat(gameUnit, now, 50)` 直接触发

`updateControlStates`，避开 `BattleSession` 内部 combatService 依赖（该 service 有无参构造、无字段依赖，

`heartBeat` 里的 buffManager/护盾对新建单位均为空操作）。

| 用例 | 断言 |
|---|---|
| `heartBeatShouldRefreshExpiredControlStates` | 设 5 个状态 `endTime = now - 1`；**刷新前** 5 个 `isXxx()` 仍为 true（证明 getter 纯读、不触达系统时间、不自行清理）；跑 `heartBeat(now)` 后 5 个均为 false |
| `heartBeatShouldKeepActiveControlStates` | 设 5 个状态 `endTime = now + 5000`；跑 `heartBeat(now)` 后 5 个仍为 true（未到期不误清） |

- **负向验证**：临时删掉 `updateControlStates` 的 `disarmed` 分支，

  `heartBeatShouldRefreshExpiredControlStates` 如预期断言失败（无编译错误），恢复后基线绿——

  证明验收测试确实覆盖新增的第 5 个状态，不是恒真断言。

- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 保持 **17 项**（本批只加测试，不改生产代码 / 登记）。

- `GameUnitTest` @Test 数 **39 -> 41**；定向 56/0/0、模块全量 / 全模块 `mvn test` BUILD SUCCESS；

  `spotless:check` / `checkstyle:check`（零新增 WARN）/ `git diff --check` /

  `openspec validate`（--changes 13/0、--specs 94/0）全通过；单文件 46 增、纯 CRLF、无临时文件。

### 剩余

**2.2c-1c 批 2**：行为复核——确认无调用链依赖「查询即时清理」（本批 2 个验收用例 +

定向覆盖 50 个测试调用点的 8 个测试类全绿，已给出较强证据）；若后续发现依赖，

按 2.2c-0 准则回退方案 A 并记录。之后按 D2 推进批 2 助攻/伤害记录组、批 3 碰撞/阵营组、

批 4 掉落组、批 5 状态机/槽位组、批 6 策略类、批 7 收尾。

## 2.2c-1c 批 2 行为复核（2026-11-10）：方案 B 成立，1d 闭环

本轮**不改 Java / 不跑 mvn**（纯复核，复用 2.2c-1a/1b 的三级回归结论 + 本轮调用链/时间基准实证）。

### 复核项与结论

| 复核项 | 实证 | 结论 |
|---|---|---|
| 时间基准一致性 | `BattleActorRuntime:129` `tickConsumer.accept(System.currentTimeMillis())` 驱动主循环；`BattleLifecycleCoordinator.updateBattleState(nowMillis)` → `setCurrentBattleTimeMillis(nowMillis)` 与各 tick 系统同源；`BuffManager:245` 把 `currentTime` 传给 `createBuffInstance`，`endTime = startTime + duration`；护盾 / summon 同基准 | setter 的 endTime 与 `updateControlStates(currentTime)` **同源**，无提前/延后清理漂移 |
| tick 外读取路径 | 62 个生产调用点全在 AI / skill / combat / move 逻辑链；`grep` sight / handler / broadcast / notify / network 下无 `isXxx()` 直接读取 | 无「网络下行 / 视野判定」等 tick 外决策依赖即时清理 |
| 无时间参数路径 | `Skill.isBlockedByRuntimeStatus()`（4 处）在 `Skill.heartBeat(long currentTime, int tickSpan)`（:160）里，由 `SkillManager.heartBeat` → `BattleUnitTickSystem.processUnitSkill` 驱动 | 仍在 tick 链上 |
| 刷新时机 | `processUnitHeartbeat` 是每单位每 tick 第一个动作，`getCombatAccess().heartBeat(...)` → `updateControlStates` 在其中 | 同 tick 内状态一致；过期最多残留 1 tick（50ms） |
| 回归证据 | 2.2c-1b 定向 56/0/0（含 50 个测试调用点集中的 8 个测试类）、1a 定向 93/0/0、模块全量 / 全模块 `mvn test` 全绿；门禁 17 项双向核对绿，5 个 `isXxx` 已销项 | 行为未回归 |

### 结论

**方案 B（tick 显式刷新 + getter 纯读）成立，SHALL NOT 回退方案 A。**

唯一残留差异是「两次 tick 之间（≤50ms）查询可能返回已过期 true」，但时间基准同源、

所有决策路径均在 tick 链上、刷新在每 tick 开头，且全量测试绿——无调用链依赖「查询即时清理」。

若未来新增 tick 外直读控制状态的路径，SHALL 先补一次显式刷新或改走带 `nowMillis` 的 service 判定，

SHALL NOT 把系统时间副作用放回 getter。

**1d 控制状态组至此闭环**：5 个 getter 纯读、过期清理由既有 service 每 tick 承担、

2 个验收测试覆盖 5 个状态、门禁登记 22 -> 17（本组销 5 项）。

### 后续（按 D2 原计划，顺序不变）

批 2 助攻/伤害记录组、批 3 碰撞/阵营/Impact 组、批 4 掉落/随机组、批 5 状态机/槽位组、

批 6 策略类 `DefaultHatePolicy.getHateLevel`、批 7 收尾（门禁验收、放行清单与

`battle-pojo-anemia` 主 spec 例外口径复核、全库残留归零、全量回归、同步主 spec、归档）。

## 批 2 助攻/伤害记录组实施（2026-11-10）

### 承接点已现成（实施前实测）

`BattleUnitBehaviorAccess` 接口注释即写「承接…受击记录逻辑」，已有

`recordDamageTakenForRobotAi` / `clearRecentDamageTakenRecords`；`BattleUnitBehaviorService` 实现它，

用 `unit.getHurtRecordLock()` / `getHurtTimesMillis()` 等 pojo 访问器写入 `hurtRecord`；

`GameUnit.getBehaviorAccess()` 返回本场实例（standalone 回退 `new BattleUnitBehaviorService()`）。

`BattleUnitEventBridgeServiceTest` 甚至已 mock 了 `behaviorAccess`。故 4 个查询方法整体搬到该 service 即可，

`GameUnit` 只留 `hurtRecord` 字段与访问器（贫血化：数据 + 访问器在 pojo，读写逻辑在 service）。

### 改动

- `BattleUnitBehaviorAccess` +4 方法签名、`BattleUnitBehaviorService` +4 实现（方法体逐句迁移，隐式 this 换成显式 unit）；

  `BattleSession` +4 个 `behaviorService.xxx(...)` 委托（因其实现该窄接口，编译期强制）。

- `GameUnit` 删 `classifyHurtSourceType`（static）/ `sumDamageTakenForRobotAi` / `getRecentHeroAttackerObjGuidsForRobotAi` /

  `getRecentAttackerObjGuidsForAssist` 及其 Javadoc；`hurtRecord` 数组/锁/访问器保留。

- 6 个生产调用点改走 `unit.getBehaviorAccess().xxx(unit, ...)`：`RobotBeHurtedCondition` /

  `RobotNotBeHurtCondition` / `RobotEnemyHeroAttackFriendHeroCondition` / `RobotFriendHeroHurtedCondition` /

  `BattleUnitBehaviorService` 内部（`GameUnit.classifyHurtSourceType` → 实例方法）/ `BattleUnitEventBridgeService:317`。

- 测试 `BattleUnitEventBridgeServiceTest` 的 stub 从 `victim.getRecentAttackerObjGuidsForAssist(...)` 改到

  `behaviorAccess.getRecentAttackerObjGuidsForAssist(victim, ...)`。

- 门禁两处登记同步：`KNOWN_POJO_BUSINESS_METHODS` 移除 2 项（**17 -> 15**），`D1_ALLOWED_METHODS` 移除

  `classifyHurtSourceType` / `sumDamageTakenForRobotAi` 2 项（**19 -> 17**）；detected 随方法删除同步减少，双向核对绿。

### 过程纠错（如实登记）

1. **删除区间误命中**：`受击记录（机器人 AI：BeHurted 80013）` 分节注释在 `GameUnit` 出现两次

   （L475 字段区、L865 方法区），首次脚本取了第一处，把 L475→L987 共 515 行（含构造器与 getter）一并删除，

   编译报 `getCurrentHealth/getMaxHealth` 找不到。`git checkout HEAD -- GameUnit.java` 恢复后改取第二处、

   精确删除 122 行（4 个方法分节），重跑编译通过。

2. **接口实现类补委托**：新增 4 个接口方法后 `BattleSession`（实现 `BattleUnitBehaviorAccess`）编译期报未实现，

   按现有 `recordDamageTakenForRobotAi` 委托形态补 4 个 `behaviorService.xxx(...)` 委托。

### 结论

`GameUnit` 剩余 `System.currentTimeMillis` **仅 1 处**（构造器，spec 允许）；伤害记录/助攻组时间源与

`synchronized` 聚合逻辑全部归 service，门禁 KNOWN 15 / D1 17 项双向核对绿。批 3 碰撞/阵营/Impact 组待推进。

## 批 3（3a）碰撞 / Impact 组实施（2026-11-10）

本轮按用户选择的「只做 3a 碰撞/Impact」，**3b 阵营组留后续**。

### 实测范围（与盘点口径的差异）

| 方法 | 生产 / 测试调用点 | 处置 |
|---|---|---|
| `GameUnit.getImpactType` | 5 / ~6 | 迁 service |
| `GameUnit.getImpactGroupId` | 5 / ~4 | 迁 service，含 C++ `SSNPC::GetDefalutImpactGruopID` 对齐 |
| `GameUnit.canCollideWith` | 3 / 1 | 迁 service |
| `GameUnit.ifCanImpact` | 4 / 1 | **连带扩展**（见下） |

盘点把 `GameObjectCamp.isEnemy` 记为 38 main / 30 test，实测为 **36 / 0**；`GameObjectCamp.isAlly` 实测 2 / 0。
这 4 个阵营方法连同 `GameUnit.isEnemy/isAlly`（3 / 0）一并留 3b，本轮不动。现成承接点
`BattleSpaceService.isDynamicBlockedAt` 已内联同样的 `getImpactType/getImpactGroupId` 判定，迁移后改走同一份规则。

### 承接形态：两处实测纠错

1. **先按批 2 的 access 模式实现，模块全量暴露 23 failures / 10 errors**。
   形态为新建 `BattleUnitImpactAccess` 窄接口、`BattleContextView extends` 之、`BattleSession` 委托、
   `GameUnit.getImpactAccess()` 返回本场实例。但 7+ 测试类（`FlyEffectTest` / `RangeEffectTest` /
   `SkillManagerTest` / `SkillMasterRemapTest` / `GuideBattleEventRuleTest` / `BattleHurtRuleServiceTest` /
   `SummonEffectNotifyTest`）以 `mock(GameUnit.class)` 作参数，`getImpactAccess()` 在 mock 上返回 null
   → `SkillConfig` / `EffectConfig` / `GuideBattleEventRule` 调用点 NPE；`BattleContextViewContractTest`
   硬编码的 13 个能力域接口清单也未同步。逐个补桩需改 30+ 处且易漏。

2. **改为静态规则 service 直调**（最终形态）。这 4 个方法都是**无状态纯判定**——只读 unit 自身的
   `impactTypeOverride` / `impactGroupOverride` / `objectType` / 状态位，不依赖本场上下文，"经 unit 取
   本场 access" 是不必要的间接层。故撤销 access 间接层（删窄接口、恢复 `BattleContextView` / `BattleSession`、
   删 `GameUnit.getImpactAccess()`），`BattleUnitImpactService` 提供 4 个 `static` 方法，调用点直接
   `BattleUnitImpactService.xxx(unit, ...)`。mock 单位不再参与能力入口，7+ 测试类**零改动**，
   且没有放宽任何门禁（未把漏网制度化）。

`BattleUnitImpactService` 位于 `battle/space`，`implements InBattleService`（空标记契约），
方法全静态且无状态字段；这符合「无状态规则工具类」定位，同时满足四层契约对新增类的要求。

### 连带扩展：第 4 个方法 `ifCanImpact`

`ifCanImpact()` 是 `getImpactType()` 在 `GameUnit` 内的唯一调用方。删除 `getImpactType()` 后若只把方法体
改成委托 service，它就变成「POJO 跨对象协作」，与 `battle-pojo-anemia` req1 及本 change 目标直接冲突；
它本身也属 Impact 组（对齐 C++ `IfCanImpact`）。故一并迁出。这是相对 28 项清单的 **1 项扩展**，
理由与形态如实登记，不静默略过。相应地 `D1_ALLOWED_METHODS` 里 `ifCanImpact` 的登记项移除
（新门禁按方法体特征不再命中它，该登记已失效）。

### 改动清单

- 新增 `battle/space/BattleUnitImpactService.java`：4 个静态纯判定，C++ 对齐注释
  （`SSMoveObjectImpactType_ALL` / `GetDefalutImpactGruopID` / `IfPosImpact` / `IfCanImpact`）全部随迁保留。
- `GameUnit`：删 4 个方法；新增 `getImpactTypeOverride()` / `getImpactGroupOverride()` 两个纯 getter
  （供 service 读覆盖字段）；保留 `setImpactType` / `setImpactGroupId` setter 与两个枚举。
- 生产 **16 处**调用点改静态直调：`NavigationService` 3、`BattleUnitMovementService` 6、
  `BattleSpaceService` 4、`EffectConfig` 1、`SkillConfig` 1、`GuideBattleEventRule` 1。
  `BattleSpaceService` 与 service 同包免 import，其余 6 个文件补 import。
- 测试 5 文件：门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 GameUnit 3 项（**15 -> 12**）、
  `D1_ALLOWED_METHODS` 移除 `ifCanImpact`（**17 -> 16**）；`UnitCollisionConfigFromCsCfgTest` 4 处、
  `NpcBelongAltarImpactGroupOverrideTest` 2 处改静态调用；`GameUnitMovementStabilityTest.NoImpactUnit`
  由覆写 `getImpactType()` 改为构造器 `setImpactType(NO_IMPACT)`；`NavigationServiceTest` 的 mock 桩
  从 `getImpactType()` 改到 `getImpactTypeOverride()`。
- 6 处替换后超 120 字符的行按规则 7 折行（断在 `||` / `&&` / `?` 之前）。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` **15 / 0 / 0**，双向核对绿（detected 随方法删除同步减少）。
  负向验证：临时加回已失效登记项 `GameUnit.getImpactType` → 定向失败并精确报出该方法名，
  恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 14 个测试类（含此前失败的 7 个）**152 / 0 / 0**；
  模块全量 `mvn -pl scene-server test` **1091 / 0 / 0**；全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN，全库 16 条为存量）/
  `git diff --check` / `openspec validate pojo-anemia-gap-audit --strict` **valid** 全通过；
  改动 Java 文件与新增文件均保持纯 CRLF / UTF-8 无 BOM，无临时脚本残留。
- `openspec validate --changes --specs` 报 **1 个既有 failed**：`fix-hero-auto-attack-and-relive`
  的 overview Purpose 仍是 placeholder（已提交的历史 change `eb94583f` 引入，与本批无关），
  留该 change 自行处理；本批不因此放宽或改他人 change。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

3b 阵营组（`GameObjectCamp.isEnemy/isAlly` 静态纯函数的处置口径：迁 service 需改 38 处静态调用点；
按「值对象原语」放行会重演 P1-5 被否掉的「把漏的门禁制度化」，需用户拍板）、批 4 掉落/随机、
批 5 状态机/槽位、批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
以及 docs 历史测试类名残留、构造器时间源、40 项活跃放行登记。

## 批 3（3b）阵营组实施（2026-11-10）

按用户拍板的「完整迁移」（D6），本轮一次做完 3b（3a 已单独成批）。

### 实测范围（与盘点 / 3a 记录的差异）

| 方法 | 生产 / 测试调用点 | 门禁登记 |
|---|---|---|
| `GameObjectCamp.isEnemy` | 36 / 0（`GameUnit` 内部 1 处随方法删除消失） | `KNOWN` 有 1 项 stale |
| `GameObjectCamp.isAlly` | 2 / 0（同上 1 处） | 未登记（盘点漏项） |
| `GameUnit.isEnemy(GameUnit)` | 3（`SkillEffect` / `EffectConfig`×2） | 未登记（`is` 前缀过关） |
| `GameUnit.isAlly(GameUnit)` | 1（`EffectConfig`） | 未登记 |
| `GameUnit.isEnemy/isAlly` 的 mock 桩 | 0 / 30（`FlyEffectTest` 18 + `RangeEffectTest` 12） | — |

盘点把 `GameUnit.isEnemy/isAlly` 记为 37/2 main 是 `.isEnemy(` 同名噪声（把 36 处
`GameObjectCamp.isEnemy` 静态调用算到实例方法头上）；3a 已纠正为 3/0，本轮再次实测确认。
门禁的 `GameObjectCamp.isEnemy` 是批 0 的 stale 登记（`detected` 不命中），
故 3b 的门禁销项只是移除 1 项误报登记，**12 -> 11**，不涉及 `detected` 减少。

### 改动清单

- 新增 `battle/space/CampRelationService.java`：`implements InBattleService`，4 个静态纯判定
  （`isEnemy/isAlly` 各两个重载：按 `GameObjectCamp` 与按 `GameUnit`），逻辑逐句迁移，
  C++ 对齐注释随迁保留；`GameUnit` 重载保留原 `other == null -> false` 分支。
- 新增 `battle/space/CampRelationServiceTest.java`：3 个 @Test 覆盖 4 个方法全部分支
  （null / ALL_PEACE / ALL_ENEMY 自反 / 不同阵营 / 同阵营 / 单位委托 / null other）。
  迁移前这 4 个方法**无直接单测**（仅被生产调用点与 mock 桩间接覆盖），本类补齐分支覆盖，
  作为「行为逐句迁移、不变」的实证。
- `GameObjectCamp` 删 2 个静态方法及 Javadoc，收敛为枚举常量 + `getCode` + `fromCode` 的纯值枚举；
  `GameUnit` 删 2 个实例方法及 Javadoc（保留 `import GameObjectCamp`，构造器仍用）。
- 生产 39 处调用点改静态直调：36 处 `GameObjectCamp.isEnemy/isAlly` → `CampRelationService.xxx`
  （24 个文件，含 `RobotPrepareSkillCondition` 的全限定名调用），3 处 `caster.isEnemy/isAlly`
  → `CampRelationService.isEnemy/isAlly(caster, target)`；按文件实际需要增删
  `GameObjectCamp` import、补 `CampRelationService` import（本工程组 ASCII 升序）。
- 测试 30 处 `when(caster.isEnemy(X)).thenReturn(true)` → `markEnemies(caster, X)`
  （两个测试类各加 1 个私有辅助方法，stub `getCamp()` 为 `CAMP_1` / `CAMP_2`）；
  两个测试类全部用例为 `TargetType.ENEMY`，无 ALLY 场景需同阵营。
- 门禁 `KNOWN_POJO_BUSINESS_METHODS` 移除 `GameObjectCamp.class, Set.of("isEnemy")`（12 -> 11），
  同时删去不再使用的 `GameObjectCamp` import。

### C++ 语义核对（只读）与【待确认】

`cpp_lastwar` 侧存在对应实现，非纯 Java 自造：

- `CFunction::IfEnemy(INT32, INT32)`（`CommonCPlus/Include/FBAll_Const.h:2935`，全局静态函数）
  对应 `GameObjectCamp.isEnemy`；`CSSGameObject::IfEnemy`（`SSGameObject.cpp:118`）对应 `GameUnit.isEnemy`；
  `SSSkillEffect.cpp:90-92` 以 `IfEnemy` 及其取反表达敌方 / 友方。
- **既有语义差异**：C++ 为「`0` 为和平、相同不敌对、`left%2 == right%2` 同奇偶分组不敌对」，
  Java 为「`ALL_PEACE` 不敌对、`ALL_ENEMY` 与所有敌对、其余不同即敌对」。
  例如 C++ 的 `CAMP_1` 与 `CAMP_3` 不敌对，Java 判为敌对。

**【待确认】** 该差异是否为有意的 Java 侧简化、还是移植偏差，本轮未做对抗验证；
本轮是贫血化重构，遵守行为不变，**SHALL NOT** 顺手修正该差异。
按 `.codebuddy/rules/移植文档沉淀规则.md` 规则 5 留此段落，
归档时（tasks 3.3）回写 `SceneServerAnalysis` 并另开 change 登记偏差，不静默放过。

### 规则 29 注释修正

迁移过来的 `// ALL_ENEMY（所有敌人）与所有阵营敌对（除了自己）` 与实现矛盾
（实现未排除两侧同为 `ALL_ENEMY`，`isEnemy(ALL_ENEMY, ALL_ENEMY)` 返回 true）。
按规则 29 修正为「（实现不排除两侧同为 ALL_ENEMY）」，并由
`CampRelationServiceTest.isEnemyByCampShouldMatchLegacyBehavior` 锁住该既有行为。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言）；负向验证「临时加回
  `GameObjectCamp.isEnemy` stale 登记（用全限定类名避免补 import）」→ 定向失败并精确报出
  `[GameObjectCamp.isEnemy]`，恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 14 类 **134 / 0 / 0 / 0**（含新增 `CampRelationServiceTest`）；
  模块全量 `mvn -pl scene-server test` **1094 / 0 / 0 / 0**（3a 基线 1091 + 新增 3）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；32 个改动 Java 文件与 2 个新增 Java 文件均纯 CRLF / UTF-8 无 BOM；
  临时脚本 `tmp_3b_camp_migrate.py` / `tmp_3b_neg.py` 跑完即删，无残留。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关，同 3a 如实登记）。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 4 掉落/随机、批 5 状态机/槽位、批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
以及本批登记的 C++ 阵营语义【待确认】差异。

## 批 4 掉落/随机组实施（2026-11-10）

按用户拍板的「删除死代码」（D7），本轮清理 D2 批 4。实测范围与定稿假设的差异见 D7 表格。

### 改动清单

- `NPC.java`：删 4 个掉落字段（`dropGoldMin/Max`、`dropExpMin/Max`）、构造器 4 行初始化、
  8 个 getter/setter、`getDropGold()` / `getDropExp()`（含 `ThreadLocalRandom` 回退与
  `BattleIdentityAccess` 引用）、`setDropGoldRange()` / `setDropExpRange()`，
  以及仅本组使用的 `import BattleIdentityAccess`；共 **119 行删除**。
- `NPCTest.java`：删 `testNPCCreation` 的 4 个掉落断言、`testDropGoldSettings` /
  `testDropExpSettings` 两个 @Test、`testComplexNPCScenarios` 的掉落设置与验证、
  `TestNPC` 内部类的 `droppedGold/droppedExp` 字段与 `getDroppedGold/getDroppedExp` 及
  `onDeath()` / `resetTestState()` 里的掉落行；共 **82 行删除**。
  `TestNPC` 的 `deathProcessed` / `onDeath()` / `isDeathProcessed()` / `resetTestState()`
  既有零调用结构保留（D7 已登记，不在本批范围）。
- 门禁 `KNOWN_POJO_BUSINESS_METHODS` NPC 组移除 `getDropGold` / `getDropExp`（**11 -> 9**）。

### 行为影响

生产调用点为 0，故 **production 行为零变化**；`NPC` 构造器不再初始化 4 个已删字段，
`NPCTest` 剩余业务断言不变（仅移除对死代码的断言）。`NPCTest` 的 @Test 数 **15 -> 13**，
模块全量 **1094 -> 1092**。

### 全库零引用实证

删除前 `grep -rn` 覆盖 12 个方法名 + 4 个字段名（排除 `target`、`NPC.java`、`NPCTest.java`、
门禁文件）**零命中**；删除后对 `NPC.java` / `NPCTest.java` 的残留复核同样清零。
`BattleIdentityAccess` import 删除后 `NPC.java` 该符号计数为 0，其余 import 均有活跃使用。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言）；负向验证「临时加回
  `getDropGold` / `getDropExp` 登记」→ 定向失败并精确报出 `[NPC.getDropGold, NPC.getDropExp]`，
  恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 8 类 **77 / 0 / 0 / 0**（门禁 + `NPCTest` + NPC/野怪/配置相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（3b 基线 1094 - 2）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；3 个改动 Java 文件纯 CRLF / UTF-8 无 BOM、无连续空行、
  文件末尾单个换行；临时脚本 `tmp_3c_drop_remove.py` / `tmp_4_neg.py` 跑完即删。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关，同 3a/3b 如实登记）。
- C++ 语义：本批为纯 Java 死代码清理，**无 C++ 语义变更**；归档说明按 tasks 3.3 注明，
  不适用 `SceneServerAnalysis` 回写，但「C++ 无对应实现」的只读核对结论已在本章与 D7 登记，
  供后续批次参考。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 5 状态机/槽位组、批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异；以及本批如实登记的
`NPCTest.TestNPC` 既有零调用测试结构（若后续要清理需另开批次）。

## 批 5a GameObject 组实施（2026-11-10）

按用户拍板「本轮只做 GameObject 组」（D8），5b NPC / 5c Hero 留后续。

### 改动清单

- `GameObject.setPosition(Position)`：删 `this.lastUpdateTime = System.currentTimeMillis();`
  一行；方法签名与其余 3 行字段写入不变，`setDirection` 纯 setter 不动。
- `BattleLayerContractTest`：`KNOWN_POJO_BUSINESS_METHODS` 移除
  `GameObject.class, Set.of("setPosition")`（**9 -> 8**），并删掉不再使用的
  `import ...gameobject.base.GameObject`。共 2 文件 / 3 行删除，**零调用点改动**。

### 行为影响与实证

- `getLastUpdateTime()` 生产零调用；`lastUpdateTime` 已由 `BattleUnitBehaviorService:42/48`
  显式维护；`GameObjectTest` 无断言依赖 `setPosition` 更新时间戳。故删除该行是
  **零行为变化**，12 个生产 / 122 个测试调用点零改动。
- `GameObject` 剩余 `System.currentTimeMillis` **仅构造器 1 处**（`createTime` 初始化，
  spec req1 显式允许构造器，门禁 `methodBodies` 不解析构造器故不报）。
- 门禁 `detected` 不再命中 `setPosition`（无时间源、无控制流、读方法无字段写副作用）。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言）；负向验证「临时把时间源加回
  `setPosition` 方法体」→ 定向失败并精确报出未登记的 `GameObject.setPosition`，
  恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 7 类 **88 / 0 / 0 / 0**（门禁 + `GameObjectTest` + 位置/移动/视野相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 4 基线持平，无 @Test 增删）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；2 个改动 Java 文件纯 CRLF / UTF-8 无 BOM。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关，同 3a/3b/4 如实登记）。
- C++ 语义：纯 Java 时间源净化、**无 C++ 语义变更**，归档说明按 tasks 3.3 注明，
  不适用 `SceneServerAnalysis` 回写。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 5b NPC 组（`getWmBornPos` / `setWmBornPos` / `getOccupyPath` + `setOccupyPath` /
`setHoldNpcState`，C++ `SetWMBornPos` / `SetOccupyPath` / `SetHoldNPCState` 对应）、
批 5c Hero 组（`getGoodsNotifyCountAt` / `setGoodsSlot` 6 重载 / `setCurrentFuryValue` /
`setFuryState` + `setAbsorbSlot`，现成承接点 `battle/goods/BattleGoodsRuleService`）、
批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异。

## 批 5b NPC 组实施（2026-11-10）

按用户拍板「纠正盘点误报」（D9），本轮零生产代码改动，只纠正门禁登记 + 逐方法复核登记。

### 实测与复核（批 0 要求的更严规则）

| 方法 | 更严规则复核 | 结论 |
|---|---|---|
| `getWmBornPos()` | 3 行；仅读自身 `wmBornPos`，调 `Position` 值对象 getter；返回 `new Position` 深拷贝；无跨业务对象协作、无时间/随机、无状态分支 | 值对象防御性拷贝，合规（同 `InventoryItem.clone`） |
| `setWmBornPos(Position)` | 6 行；1 个 null 兜底分支；深拷贝写入自身字段；无跨对象、无时间源 | 等价字段 setter，合规 |
| `getOccupyPath()` | 12 行；`null/empty` 兜底 + 1 个 for + 1 个 null 跳过；列表深拷贝 + `unmodifiableList`；只读自身 `occupyPath` | 值对象容器复制，合规 |
| `setOccupyPath(List)` | 13 行；同上拷贝逻辑写入自身字段 | 等价容器字段 setter，合规 |
| `setHoldNpcState(...)` | 10 行；1 个 if 分支（启用/清空两态）联动写 3 个自身字段；无状态枚举、无时间/随机、无跨对象调用 | 带条件的多字段 setter（盘点误报剔除项），合规 |

共同结论：5 个方法均属 spec req1 允许的「字段 / 状态访问器 / 基于自身字段的只读值查询」，
不含跨对象业务协作、时间/随机源、状态机或大段算法；盘点把 3 个登记项标为 ctrl6 是
45 行窗口把相邻方法控制流算进来的虚高，属误报。C++ 对齐注释原地保留
（`CSSNPC::m_WMBornPos` / `CSSAI_Soldier::SetOccupyPath` / `SetHoldNPCState`）。

### 改动清单

- `BattleLayerContractTest`：`KNOWN_POJO_BUSINESS_METHODS` 移除
  `NPC.class, Set.of("getWmBornPos", "setWmBornPos", "getOccupyPath")`（**8 -> 5**，
  现剩 Hero 4 + DefaultHatePolicy 1），并删掉不再使用的 `import ...gameobject.unit.NPC`。
- **生产代码零改动**：`NPC.java` 与 HEAD 完全一致（`git diff` 为空），
  5 个方法及 C++ 对齐注释原地保留；**未新增任何 D1 / VALUE_OBJECT_PRIMITIVES 放行登记项**。

### 本批验证记录（2026-11-10）

- 门禁基线：移除 3 项登记后 `BattleLayerContractTest` 双向核对绿（15 条断言），
  **实证 detected 不命中这 3 个方法**（stale 确认）。
- 负向验证：临时给 `getOccupyPath()` 方法体加 `System.currentTimeMillis();`
  → 定向失败并精确报出未登记的 `NPC.getOccupyPath`，恢复后基线绿；
  **未放宽任何断言**，且证明销项后门禁仍能拦住该方法回退为充血。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 8 类 **55 / 0 / 0 / 0**（门禁 + `NPCTest` + NPC 巡逻/刷新/通知/祭坛相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 5a 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；门禁文件纯 CRLF，文档纯 LF。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关，同 3a/3b/4/5a 如实登记）。
- C++ 语义：本批无 Java 生产代码改动、**无 C++ 语义变更**；C++ 对应关系
  （`SetWMBornPos` / `SetOccupyPath` / `SetHoldNPCState`）已在本章登记，
  归档说明按 tasks 3.3 注明，不适用 `SceneServerAnalysis` 回写。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 5c Hero 组（`getGoodsNotifyCountAt` / `setGoodsSlot` 6 重载 / `setCurrentFuryValue` /
`setFuryState` + `setAbsorbSlot`，现成承接点 `battle/goods/BattleGoodsRuleService`）、
批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异。

## 批 5c-2 Fury 组实施（2026-11-10）

按用户拍板「只做 Fury 组·去冗余时间源」（D10），5c-1 道具槽组留后续。

### 逐方法复核（批 0 要求的更严规则）

| 方法 | 复核 | 结论 |
|---|---|---|
| `setFuryState(int)` | 原 21 行 → 删 3 行后 18 行；2 个 if 分支（RUN/NULL/FULL 三态）；写自身 4 字段；原唯一时间源已被 service 层覆盖（见 D10）；无跨对象协作、无随机源 | 删除时间源后为纯字段状态刷新，合规；KNOWN 销项 |
| `setCurrentFuryValue(int)` | 12 行、2 个 if；钳制 `furyValue`、按 `hasFullFuryValue()` 派生 `furyState`，全部为自身字段读写；调 `getMaxFuryValue()` / `isFuryRunState()` / `hasFullFuryValue()` 均为自身字段只读查询；无时间/随机源、无跨对象协作；**生产零调用**（仅 7 处测试） | 多字段状态刷新原语（同 D13 `AttributeModifier.update` / `deactivate`），合规；stale 登记纠正 |
| `setFuryRunState(boolean)` | 7 行、2 个 if；写 3 自身字段 / 调 `setFuryState`；未登记、detected false | 保持原样；7 处测试调用点零改动 |
| `normalizeFuryState(int)` | D1 已登记（纯值归一化） | 保持原样 |

### 行为影响与实证

- 3 个生产 `setFuryState` 调用点（`BattleUnitBehaviorService:299/316/339`）后 service 均显式
  设置 `furyRunStartTimeMillis`，删除 pojo 内赋值**不改变任何生产路径的字段终值**。
- `setFuryRunState(true)`（仅 7 处测试）走 `setFuryState(RUN)` 后不再自动设起始时间；
  定向 8 类（含全部 7 处调用所在测试）**145 / 0 / 0 / 0** 全绿，无需补偿测试。
- C++ `CSSHero::ChangeFuryState` 的 `m_tFuryMilsec = GetUTCMiliSecond()` 语义由
  `BattleUnitBehaviorService.tryEnterFuryRunState(unit, currentTime)` 的 `currentTime` 承担，对齐关系保留。

### 改动清单

- `Hero.setFuryState`：删 `if (furyRunStartTimeMillis <= 0L) { furyRunStartTimeMillis = System.currentTimeMillis(); }`
  一块（3 行）；方法签名与其余逻辑不变。
- `BattleLayerContractTest`：`KNOWN_POJO_BUSINESS_METHODS` Hero 组移除
  `setCurrentFuryValue` / `setFuryState` 2 项（**5 -> 3**，现剩
  `getGoodsNotifyCountAt` / `setGoodsSlot` + `DefaultHatePolicy.getHateLevel`）。
- **其余零改动**：`setCurrentFuryValue` / `setFuryRunState` / `normalizeFuryState` 方法保留，
  `setGoodsSlot` 登记保留（D1 缺口留 5c-1），未新增任何放行登记项。

### 本批验证记录（2026-11-10）

- 门禁基线：销 2 项后 `BattleLayerContractTest` 双向核对绿（15 条断言）。
- 负向验证：临时把时间源加回 `setFuryState` → 定向失败并精确报出未登记的
  `Hero.setFuryState`，恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 8 类 **145 / 0 / 0 / 0**（门禁 + 全部 7 处 `setFuryRunState` 测试所在类 + fury/notify 相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 5b 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；2 个改动 Java 文件纯 CRLF / UTF-8 无 BOM。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关，同 3a/3b/4/5a/5b 如实登记）。
- C++ 语义：本批未改变狂暴时间基准（service 传入 `currentTime`），**无 C++ 语义变更**；
  C++ 对齐证据已在 D10 与本章登记，归档说明按 tasks 3.3 注明，不适用 `SceneServerAnalysis` 回写。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 5c-1 道具槽组（`setGoodsSlot` 6 重载 + 跨对象协作迁 `BattleGoodsRuleService`、
`getGoodsNotifyCountAt` / `setAbsorbSlot`，**需补门禁「跨对象协作」判定**）、
批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异。

## 批 5c-1 道具槽组实施（2026-11-10）

按用户拍板「静态规则 service 全迁 + 补门禁」（D11），批 5（5a / 5b / 5c）至此全部完成。

### 改动清单

- 新增 `battle/goods/HeroGoodsSlotService.java`：`implements InBattleService`，
  6 个静态 `setGoodsSlot(Hero hero, ...)` 重载（逐句迁移核心逻辑，用 lombok 数组访问器写字段，
  `clearGoodsSlot` 改走 `hero.getBehaviorAccess().clearGoodsSlot(hero, pos)`），
  2 个 private static 归一化 helper 随迁。
- `Hero.java`：删 6 个 `setGoodsSlot` 重载与 2 个 normalize helper，共 65 行；
  `getGoodsNotifyCountAt` / `setAbsorbSlot` / `getGoods*` getter 族 / `normalizeFuryState`
  全部保留。
- 21 处调用点改静态直调：`BattleGoodsRuleService` 3 处（同包免 import）、
  5 个测试文件 18 处（补 import）。
- 门禁 `BattleLayerContractTest`：
  - `KNOWN_POJO_BUSINESS_METHODS` 销 `getGoodsNotifyCountAt` / `setGoodsSlot` 2 项，
    新增 `GameUnit.setAttackSpeed` / `NPC.isSoldier` 2 项（补判定暴露的真实缺口），
    净 3 项不变但内容收敛为「真跨对象协作」。
  - `D1_ALLOWED_METHODS` Hero 组移除 2 个已迁 helper，仅剩 `normalizeFuryState`；
    GameUnit 组恢复原样（未新增 set 前缀登记）。
  - `hasBusinessFeature` 补「跨对象协作」判定（见 D11）；补回 `NPC` import（批 5b 曾删除）。

### 行为影响

逐句迁移，production 行为不变：6 个重载的转发关系、归一化、槽位写入顺序、
`keepRuntime` 判定与 `clearGoodsSlot` 委托全部一致；21 处调用点仅换调用入口。
`getGoodsNotifyCountAt` / `setAbsorbSlot` 未改动，C++ 对齐注释随 Hero 保留。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言）；补判定后 detected 新增
  `GameUnit.setAttackSpeed` / `NPC.isSoldier` 均由 KNOWN 承接，未隐形放过。
- 负向验证：临时移除 `GameUnit.setAttackSpeed` 的 KNOWN 登记 → 定向失败并精确报出
  `[GameUnit.setAttackSpeed]`（证明新增跨对象协作判定生效），恢复后基线绿；
  **未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**
  （首次因同包 import 被 spotless 拦下，删除后通过）；
  定向 8 类 **144 / 0 / 0 / 0**（门禁 + goods/absorb/notify/robot 相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 5c-2 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；8 个改动 + 1 个新增 Java 文件均纯 CRLF / UTF-8 无 BOM；
  全库残留复核：`Hero` 内 `setGoodsSlot` / `normalizeGoods*` 归零，21 处静态调用全覆盖。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关）。
- C++ 语义：纯 Java 逻辑迁移、**无 C++ 语义变更**；C++ 对应关系（`m_asGoodsRunTimeData`）
  已在 D11 登记，归档说明按 tasks 3.3 注明，不适用 `SceneServerAnalysis` 回写。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 6 `DefaultHatePolicy.getHateLevel`、批 7 收尾/归档；
`GameUnit.setAttackSpeed` / `NPC.isSoldier` 两项新登记的跨对象协作缺口（留后续批次迁移）；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异。

## 批 6 仇恨等级组实施（2026-11-10）

按用户拍板「重新判层为 service」（D12），本轮零调用点改动。

### 改动清单

- `DefaultHatePolicy.java`：`import ...InBattlePojo` → `InBattleService`；
  `implements InBattlePojo, HatePolicy` → `implements InBattleService, HatePolicy`。
  类 Javadoc（C++ `CSSGameUnit::GetHateLevel` 对齐）、`@Component`、
  `getHateLevel` 57 行策略体、`isBuilding` 全部原地保留。
- `BattleLayerContractTest`：`KNOWN_POJO_BUSINESS_METHODS` 移除
  `DefaultHatePolicy.class, Set.of("getHateLevel")`（**3 -> 2**，现剩
  `GameUnit.setAttackSpeed` / `NPC.isSoldier`），并删不再使用的
  `DefaultHatePolicy` import。

### 门禁影响（实证）

- `everyTouchedClassDeclaresExactlyOneLayer`：`DefaultHatePolicy` 仍恰好实现 1 个
  层次契约（InBattleService）✓；`serviceClassesDeclareOnlyService` 通过
  （`HatePolicy` 非层次契约、类无字段）。
- `pojoClassesHaveNoBusinessMethods`：`layerClasses(InBattlePojo.class)` 不再包含
  `DefaultHatePolicy`，`getHateLevel` 不再属 pojo 扫描范围 ✓；
  KNOWN 减少 1 项且无 stale / unregistered。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言）。
- 负向验证：临时把 `DefaultHatePolicy` 改回 `implements InBattlePojo`
  → 定向失败并精确报出未登记的 `[DefaultHatePolicy.getHateLevel]`
  （证明销项依赖判层、门禁仍能拦住回退），恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**；
  定向 6 类 **120 / 0 / 0 / 0**（门禁 + `TargetSelectionServiceTest` /
  `BattleCombatAppServiceTargetingTest` / robot / AI 相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 5c-1 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check`（改动文件 **0** 新增 WARN）/
  `git diff --check` 全通过；2 个改动 Java 文件纯 CRLF / UTF-8 无 BOM。
- `openspec validate pojo-anemia-gap-audit --strict` valid；`--changes --specs` **106 passed / 1 failed**
  （`fix-hero-auto-attack-and-relive` 既有 Purpose placeholder，与本批无关）。
- C++ 语义：零逻辑改动、**无 C++ 语义变更**；C++ 对应关系已在 D12 登记，
  归档说明按 tasks 3.3 注明，不适用 `SceneServerAnalysis` 回写。
- 提交：见本 change 的本地 commit（**change 保持活动、未归档、未 push，由用户推送**）。

### 仍开放

批 7 收尾/归档（门禁验收、放行清单与 `battle-pojo-anemia` 主 spec 例外口径复核、
全库残留归零、全量回归、同步主 spec、归档）；
`GameUnit.setAttackSpeed` / `NPC.isSoldier` 两项跨对象协作缺口；
`AttributeModifier` 构造器时间源、40 项活跃放行登记、docs 历史测试类名残留；
批 3b 登记的 C++ 阵营语义【待确认】差异。

## 批 7 收尾归档实施（2026-11-10）

按用户拍板「完整收尾归档」（D13），本轮完成全部收尾动作，change 归档。

### 改动清单

- **2 项 KNOWN 缺口迁移（KNOWN 归零）**：
  - `GameUnit.setAttackSpeed` 改纯 setter（去 `getCombatAccess().notifyAttackSpeedChanged`）；
    `BattleUnitCombatService.addAttackSpeed` / `multiplyAttackSpeed` 补 old/new 与
    `notifyAttackSpeedChanged` 自身调用；`AttributeModificationRecord` / `BuffInstance`
    改走 `unit.getCombatAccess().addAttackSpeed(...)`；`GameUnitTest` 两处同步改走 service
    （6 处调用点全覆盖，`GameUnitTest` 的「改攻速后 release 完成点推迟」断言仍通过）。
  - `NPC.isSoldier()` 删除（含 `@Override`）；新增 `battle/system/NpcAiKindService`
    （`implements InBattleService`，`resolveAiKind` 逐句迁移 + `isSoldier` 静态判定，
    非 NPC 返回 false 对齐基类）；`BattleUnitBehaviorService.resolveAiKind` 委托静态 service；
    `RobotHasTargetCondition` / `BattleUnitBehaviorService` / `AIControllerNpcStrategyTest`
    3 处调用点改 `NpcAiKindService.isSoldier(...)`。
  - 门禁 `KNOWN_POJO_BUSINESS_METHODS` 改为空 `Map.of()`，`NPC` import 删除；
    `BattleUnitBehaviorService` 委托后 `UnitConfigManager` import 清理。
- **D3 主 spec 例外口径复核**：`battle-pojo-anemia` req1 例外条款收敛为
  「登记名单 SHALL 为经逐方法论证的最小集合，SHALL NOT 用于放行跨对象协作、
  触达时间或随机源、重控制流或状态机业务方法，SHALL NOT 新增未论证项」。
- **移植文档沉淀（规则 1/2/3）**：派 `doc-syncer` 回写 `SceneServerAnalysis`
  （新增 `details/10-POJO贫血化治理-C++语义对齐结论与Java落点.md`；
  `details/00-索引与写作约定.md` 增「10」章节；`08-Java迁移代码对照表.md` 增 §23；
  `03` / `04` / `06` 主文档末尾追加附录）。批 3b「C++ 奇偶分组 vs Java 不同即敌对」
  语义差异在 details/10 §8.1、08 §23.2、03 附录三处留【待确认】并注明需另开 change。
  主 agent 复核：5 个既有文档只增 0 删、行尾按实测保持（CRLF/LF 各自一致）、
  UTF-8 无 BOM、无临时文件残留。
- **tasks 全勾选**（2.8 / 2.9 / 3.1 / 3.2 / 3.3）、proposal 批次进度补批 7。

### 本批验证记录（2026-11-10）

- 门禁：`BattleLayerContractTest` 双向核对绿（15 条断言），KNOWN 与 detected 同时归零；
  负向验证「临时把 `notifyAttackSpeedChanged` 加回 `setAttackSpeed`」→ 定向失败并精确报出
  `[GameUnit.setAttackSpeed]`，恢复后基线绿；**未放宽任何断言**。
- 回归（JDK 21）：D6 `mvn -pl scene-server -am clean test-compile` **BUILD SUCCESS**
  （首次因委托后 `UnitConfigManager` 未用 import 被 spotless 拦下，清理后通过）；
  定向 8 类 **139 / 0 / 0 / 0**（门禁 + 攻速时序 + isSoldier 判定 + buff/AI 相关）；
  模块全量 `mvn -pl scene-server test` **1092 / 0 / 0 / 0**（批 6 基线持平）；
  全模块 `mvn test` **BUILD SUCCESS**。
- 静态校验：`spotless:check` / `checkstyle:check` / `git diff --check` 全通过；
  11 个改动 + 1 个新增 Java 文件纯 CRLF / UTF-8 无 BOM。
- `openspec validate pojo-anemia-gap-audit --strict` valid；归档后补新主 spec Purpose
  并复验 `--specs`，消除 Purpose placeholder。
- C++ 语义：本批为 Java 侧行为不变迁移（攻速通知 / NPC AI 类型判定），**无 C++ 语义变更**；
  全部 C++ 核对结论已按移植文档沉淀规则回写 SceneServerAnalysis（规则 3：归档前确认文档改动已提交）。
- 提交：见本 change 的本地 commit（**归档完成、未 push，由用户推送**）。

### 归档后仍开放（不属于本 change）

批 3b 登记的 C++ 阵营语义【待确认】差异需另开 change 做对抗验证与偏差登记；
`AttributeModifier` 构造器时间源、40 项活跃放行登记的后续收敛、docs 历史测试类名残留。
