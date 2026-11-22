## Why

接 C 档（`lombok-pojo-batch-c-mixed`，17 类销项，21→4）。渐进缺口清单剩余 **4 类**，
即 D 档继承体系 `GameObject` / `GameUnit` / `Hero` / `NPC`，实测共 2806 行 / 340 个手写方法
（GameObject 42 / GameUnit 229 / Hero 44 / NPC 25）。该 4 类构成
`GameObject(Serializable, abstract) ← GameUnit(abstract) ← Hero / NPC(abstract)` 继承链，
父类字段全 private、子类经 getter 访问，且存在 `D1_ALLOWED_METHODS` 登记（GameUnit 8 项）、
Hero 已有 `@Data`、GameObject 构造器触达时间/随机源等特殊约束，风险为各档最高，
按 C 档 design 决策 1 另开 change。
用户裁定：按类拆 4 子批、父类→子类推进，本轮建 change 并只实施第一批 D1（GameObject）。

## What Changes

- **执行顺序 D1→D2→D3→D4**（父类→子类，GameUnit 内部再按方法组拆小批）：
  - D1 `GameObject`（42 方法）：34 纯访问器交 Lombok，8 派生迁就近 `GameObjectService`。
  - D2 `GameUnit`（229 方法）：按方法组拆（纯访问器 / 派生 getter / 联动 setter / 14 逻辑方法与
    7 个 notify），同步处理 `D1_ALLOWED_METHODS` 判据销项。
  - D3 `Hero`（44 方法）：已有 `@Data`，派生数组访问与 2 个逻辑方法迁就近 service。
  - D4 `NPC`（25 方法）：5 个派生 getter 迁就近 service。
- **逻辑一律迁就近静态 service**（`implements InBattleService`，不动 DI 装配图）；字段访问器交
  Lombok；零调用死代码按「SHALL NOT 迁移死代码」直接删除；调用点按接收者精确甄别
  （复用 C3/C5 的编译错误清单驱动法）。
- **每批销 1 FQN**（4→3→2→1→0），Javadoc 计数同步、补语义锁定测试；change 保持活动
  直到 4 批全部完成才同步主 spec 并归档。
- **继承体系特有约束**：`Serializable` 与 `serialVersionUID` SHALL 保持；父类不生成
  equals/hashCode/toString（避免子类 `callSuper` 语义歧义）；Object 方法调用点单独甄别。
- **本轮不做**：构造器时间/随机源参数化（既存缺口，登记后续 change）；不 push。
  `D1_ALLOWED_METHODS` 判据改造已由 D2a-1 提前完成（见「已完成批次」）。

## Capabilities

### Modified Capabilities

- `battle-pojo-anemia`：新增「继承体系 pojo SHALL 按父类→子类分批 Lombok 化、派生逻辑迁就近
  service、Serializable 与构造器时间源约束分治」验收。

## Impact

- **代码**：4 个 POJO 分 4 批 Lombok 化；新建若干就近静态 service；改生产/测试调用点；
  每批单独本地 commit（不 push）。
- **门禁**：`BattleLayerContractTest` 分 4 批销项 4 FQN（4→0），Javadoc 计数同步、
  每批补语义锁定测试；D2 批同步改造 `D1_ALLOWED_METHODS` 与相关判据测试；总索引进度 4→0。
- **语义**：纯访问器签名 SHALL 与 Lombok 生成一致（继承链上子类调用点零改动）；
  派生逻辑迁 service 后行为不变；Serializable 序列化形状不变。
- **C++ 语义**：无变更，纯 Java 重构，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **不做**：构造器时间源参数化、D 档之外的既存缺口、push。

## 已完成批次（随每批同步）

- D1 `GameObject`（commit `de2a1fdc`）：42 方法清零、8 派生迁 `GameObjectService`、
  销 FQN 4→3。
- D2a-1 `GameUnit` 判据 8 项（本轮）：7 个 notify + `normalizePermille` 迁
  `GameUnitService`、判据改造、新增语义锁定测试；FQN 保持 3，change 保持活动。
  D2 按实测订正为两阶段多子批（详见 design 决策 9），D2a 后续子批与 D2b 留后续轮次。
- D2a-2-A `GameUnit` A 组 22 个纯 clamp setter（本轮）：迁 `GameUnitService`、
  107 处调用点替换、语义锁定测试；FQN 保持 3，change 保持活动。
  D2a-2 按 93 个 setter 实测拆成 A / B 两批（详见 design 决策 10），B 组与后续留后续轮次。
- D2a-2-B `GameUnit` 17 个 setter（本轮）：B1 15 个 movement 转发 + B2a 2 个
  双字段 clamp 迁 `GameUnitService`、86 处调用点逐接收者甄别（替换 60 / 保留 26）、
  语义锁定测试；FQN 保持 3。B2b 5 个委托方法与 D2b 对 7 个委托方法的二次改造
  见 tasks 2.3b / design 决策 11，留后续轮次。
- D2a-2-C `GameUnit` 剩余 5 个委托方法（本轮）：B2b 5 个 CC 状态 setter 薄转发迁
  `GameUnitService`、38 处调用点替换、语义锁定测试；FQN 保持 3。
  7 个委托方法的 D2b 二次改造清单已逐方法定死（design 决策 12 / tasks 2.3c），
  本轮只登记不实施，留 D2b 批次。
- D2a-3-A `GameUnit` 16 个方法（本轮）：13 个（2 纯函数工具 + 11 薄转发）迁
  `GameUnitService`、3 个死方法（`toString` / `getHpPercent` / `isInRange`）直接删、
  51 处调用点逐接收者甄别、语义锁定测试；FQN 保持 3。
  D2a-3 候选实测约 37 个（订正原粗估），派生 getter 23 个与 D2b 对 18 个方法的
  二次改造见 design 决策 13 / tasks 2.4b，留后续轮次。
- D2a-4b `GameUnit` 10 个 movement 派生 getter（本轮，任务 2.4b）：薄转发迁
  `GameUnitService`、96 处调用点逐接收者甄别（替换 96 / 保留 22 stub 与非 GameUnit
  接收者）、`BattleService` 3 处 `BattleUserInfo u.getSpeed()` 误改回退、
  新增语义锁定测试；FQN 保持 3、change 保持活动。任务 2.4b 实测订正派生 getter
  为 21 个（原粗估 23），剩余 11 个其它派生 getter 与 D2b 对 28 个方法的二次改造
  （18→28）见 design 决策 14 / tasks 2.4b-2，留后续轮次。
- D2a-4c `GameUnit` 8 个逻辑型派生 getter（本轮，任务 2.4b-2）：薄转发迁
  `GameUnitService`（含 `getSummonRestLifeTimeMs(long)` / `getAttribute(AttributeType)`
  两个带参方法）、49 处调用点逐接收者甄别（保留 10 处值 stub 与 37 处
  `HeroAttribute` / XML `Element` 同名方法，2 处 central-server 零改动）、
  9 处行宽折行、新增语义锁定测试；FQN 保持 3、change 保持活动。B 组
  `getX/Y/Z`（646 处粗估、32 唯一行 GameUnit 接收者、同行混合接收者）与
  D2b 对 36 个方法的二次改造（28→36）见 design 决策 15 / tasks 2.4b-3，留后续轮次。
- D2a-4d `GameUnit` 3 个坐标 getter（本轮，任务 2.4b-3）：`getX`/`getY`/`getZ`
  薄转发迁 `GameUnitService`、42 处 GameUnit 调用点按「行号 + 行内接收者」逐处
  甄别替换（保留 `currentPoint` / `(float) target.getX()` / `currentPos` 等
  600+ 处非 GameUnit 同名方法）、6 处行宽折行、新增语义锁定测试；FQN 保持 3、
  change 保持活动。本批实测订正 GameUnit 调用点为 42 处 / 34 唯一行（原粗估
  32）；零值 stub、零内部自调用。D2b 二次改造范围由 36 订正为 39
  （见 design 决策 16 / tasks 2.4b-4）。至此 D2a 阶段全部完成，剩 2.5
  `*Access` getter 与 2.6 D2b 主体。
- D2a-5a `GameUnit` 2 个 *Access getter（本轮，任务 2.5a）：`getMovementAccess` /
  `getBehaviorAccess` 薄转发迁 `GameUnitService`（返回接口、含 `getSession()`
  兜底 + `new XxxService()` 真实逻辑）、152 处链式调用替换、31 处值 stub 保留、
  9 处行宽折行、新增语义锁定测试；FQN 保持 3、change 保持活动。任务 2.5 实测
  3 个 *Access 共 601 处 / 32 处 stub，stub 使 self-contained 不可行、只能薄转发；
  `getCombatAccess`（418 处）与 D2b 对 41 个方法的二次改造（39→41）见
  design 决策 17 / tasks 2.5b / 2.4b-4，留后续轮次。订正上条「D2a 阶段全部
  完成」：实为 2.4b-3 坐标 getter 完成，2.5b 仍待。
- D2a-5b `GameUnit` 最后一个 *Access getter（本轮，任务 2.5b）：`getCombatAccess`
  薄转发迁 `GameUnitService`、417 处调用点替换 / 75 文件、1 处值 stub 保留、
  12 处行宽折行、回退 1 处 Javadoc 注释误改、新增语义锁定测试；FQN 保持 3、
  change 保持活动。D2b 二次改造范围由 41 订正为 42（见 design 决策 18 /
  tasks 2.5b / 2.4b-4）。**D2a 阶段至此全部完成**，剩 2.6 D2b 主体、
  D3 Hero、D4 NPC 与归档。
- D2b-1 `GameUnit` 13 个未迁非标准方法（本轮，任务 2.6a）：薄转发迁
  `GameUnitService`、197 处调用点逐接收者甄别替换 / 46 文件、116 处值 stub
  与 9 处同名/注释保留项原样、5 处行宽折行、新增语义锁定测试；POJO 形状不变、
  216 手写方法全保留，FQN 保持 3。2.6 实测 GameUnit 216 手写方法 / 93 字段，
  加 `@Getter/@Setter` 后 61 个非标准方法不补回；用户裁定两阶段，本轮为 D2b-1
  铺路。D2b 二次改造范围由 42 订正为 54；阶段 2（2.6b：删 216 方法 + Lombok +
  54 个 self-contained 改造 + 销 FQN 3→2）见 design 决策 19 / tasks 2.6b。
- D2b-2 `GameUnit` A 组 Lombok 化（本轮，任务 2.6b-1）：加 `@Getter/@Setter`、
  删除 **145 个**标准命名手写方法（Lombok 同名补回），POJO 1573→938 行、剩 70 个
  手写方法、FQN 仍 3（不销项）。纯访问器判据从 A 组 150 个中排除 5 个
  （`setCriticalRate`/`setCritRate`/`setLifeSteal`/`setSpellVamp` 属阶段 2 委托
  /薄转发对象，`setLockedTargetObjGuid` 为无 service 入口带 clamp 的新发现遗漏）；
  D2b 二次改造范围由 54 订正为 55。本批不改 service / Hero/NPC / 语义锁定测试，
  11 个语义锁定测试仍全绿。阶段 2（2.6b-2：删剩余 70 方法 + 55 个 self-contained
  改造 + 销 FQN 3→2）见 design 决策 20 / tasks 2.6b-2。

## 已完成批次（续，本轮收尾）

- D2b-2 `GameUnit` 销项（commit `c698b366`）：删剩余 **71 个**手写方法（旧文档记 70），
  `GameUnitUtils` 55 个薄转发改 self-contained、新增 `setLockedTargetObjGuid` /
  `setSkillSyncState` 入口与 `movementOf` 空兜底，销 FQN 3→2。全库 `mvn clean test`
  1477 例全绿、`check_all.py` 8 步 ALL CHECKS PASSED。
- D3 `Hero` 销项（commit `c4eaa4da`）：删 43 个手写方法、`@Data` 改
  `@Getter`/`@Setter`/`@EqualsAndHashCode`，新建 `HeroUtils`（35 个静态工具方法），
  全库 181 行 / 29 文件调用点迁移，销 FQN 2→1。
- D4 `NPC` 销项（commit `a5041c8f`）：删 24 个手写方法、补 `@Getter`/`@Setter`，
  新建 `NpcUtils`（10 个静态工具方法）与测试辅助 `NpcTypeConfigStub`，
  销 FQN 1→0（`KNOWN_POJO_HANDWRITTEN_CLASSES` 清空为 `Set.of()`）。
- 全量验证：全库 `mvn clean test` EXIT=0；`python scripts/ci/check_all.py` 8 步
  ALL CHECKS PASSED（hotswap `--all` 0 违规）；`openspec validate --changes` 通过。

## 现状订正（历史正文不重写，追加说明为准）

本 change 跨多个后续专项整改轮次收尾，历史正文以下口径已与当前代码不一致，按用户裁定
「同步订正 + 追加说明」记录，以本节为准：

1. **静态 service 已改名 Utils 并脱离四层契约**：`GameObjectService` → `GameObjectUtils`、
   `GameUnitService` → `GameUnitUtils`，另新建 `HeroUtils` / `NpcUtils`；逻辑落点是
   就近静态工具类（`XxxUtils`），`implements InBattleService` 已去除。
2. **`Serializable` 已删除**：change `remove-java-serializable` 已删除 `GameObject` /
   `GameUnit` / `Hero` / `NPC` 等的 `implements Serializable` 与 `serialVersionUID`；
   历史正文「SHALL 保持」与 delta spec「Serializable 形状不变」口径已按本轮订正。
   common 侧 Spring Data JPA 的 `<I extends Serializable>` 属框架契约，不在删除范围。
3. **门禁步数**：`check_all.py` 由 6 步扩为 **8 步**，第 4 步 hotswap 形态门禁已切
   `--all` 全量硬门禁（存量违规清零）。
4. **嵌套类型已拆顶层**：`cleanup-hotswap-shape-violations` 已把 `GameUnit.MoveMode` /
   `MoveHolder` / `ImpactType` / `ImpactGroup` 等拆为独立顶层类型。
5. **Hero 注解**：`@Data` 已改 `@Getter` / `@Setter` /
   `@EqualsAndHashCode(callSuper = false)`，避免 Lombok 自动生成 toString 覆盖调试展示串；
   toString 逻辑迁 `HeroUtils.toDebugString` / `NpcUtils.toDebugString`。
6. **`setOffline`**：Hero 删手写后由 `@Setter` 裸 setter 兜底（仅丢运维日志、零调用点改动），
   不迁 Utils；多类同名的 `setOffline` 调用点保持不动。
7. **2.6b-2 实测 71 个**直接成员方法（旧文档记 70），销项后 FQN 3→2。
