## 1. 全库实测与子批划分（调研，不改生产代码）

- [x] 1.1 以**文件名**为权威类名重做全库实测：`scene-server` 374 个生产类型，
      74 个已声明四层契约（controller 3 + 23 间接、service 39、dao 2、pojo 7），
      300 个未声明；剔除既有边界个案约 80 个，得约 220 个待归类战斗内实现类
      —— 首次统计误把 `SightType.java` 报成 `ESightType`（Javadoc 文本误匹配），
      已用文件名口径复核更正，design `Context` 记录口径与更正说明
- [x] 1.2 按能力域拆 5 个子批并写入 proposal / design：A sight 18、B 空间/移动/道具/数据 22、
      C 战斗数值/效果 47、D AI 行为树 78、E battle 核心残留 55；逐类画像写入 design `Context`
- [x] 1.3 核实前置依赖：`battle/layer/` 四空标记接口、`battle-layer-contract` 主规格、
      `BattleLayerContractTest` 反射检查、Dagger 装配拓扑、`BattleUnitContext` 窄接口体系均已稳定
- [x] 1.4 用户确认：主线选「四层覆盖面闭环」，节奏选「拆子批只做一块」，首块选「A · sight 视野」

## 2. 批次 A · sight 视野（本轮）

- [x] 2.1 13 个实现类补唯一层次声明（落点均为既有包，见 design D6）：
      `sight/notify/SightNotifyService.java`、`sight/cssight/CssSightMgr.java`、
      `sight/bridge/CssSightSourceAdapter.java`、`sight/object/` 6 个 → `InBattleService`；
      `sight/cssight/CssSight.java`、`sight/registry/DefaultSightRegistryCenter.java` → `InBattleDao`；
      `sight/cssight/SightMsgType.java`、`sight/cssight/SightType.java` → `InBattlePojo`。
      每个文件只改 import + 类声明两处，保持原行尾（12 个纯 CRLF、1 个纯 LF）
- [x] 2.2 扩充 `battle/layer/BattleLayerContractTest.java`：
      `SERVICE_CLASSES` +9、`DAO_CLASSES` +2、`POJO_CLASSES` +2、补齐对应 import；
      按 design D4 在 `isAccessorOrValueQuery` 增加「枚举 `values` / `valueOf` 按 `isEnum()` 豁免」，
      实证依据是 JDK 21 实测 `values` / `valueOf` 的 `isSynthetic()` 为 false
- [x] 2.3 5 个边界个案显式定稿不纳入，登记到 design D3 与本文件：
      `ISSightLight`、`ISSightObject`、`SightContext`（BUC 提供方）、
      `SightLightRegistry`、`SightObjectRegistry`；留批次 E 与 `battle/world` 接口体系统一处理
- [x] 2.4 依赖单向基线复核（design D7）：sight 包零 `battle.processor` import、
      零 26 个 controller 实现类引用；2 个 dao 类零 service / controller 实现类引用；
      注释文本中的类名（`CssSight.java:140`、`DefaultSightRegistryCenter.java:15`）不算代码依赖
- [x] 2.5 定向回归：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
      后跑 `mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`
- [x] 2.6 模块全量 `mvn -pl scene-server test` 与全模块 `mvn test`；
      `mvn spotless:check` / `mvn checkstyle:check` 无新增违规；
      `git diff --stat` / `git diff --check` 复核无整文件重写与行尾噪音
- [x] 2.7 `openspec validate complete-battle-layer-coverage` 单独跑通过（不看 `--changes` 汇总 Totals）
- [x] 2.8 回填本文件验证记录、proposal 批次进度（A → 已完成），单独本地 commit（不 push）；
      change 保持活动、不归档、不同步主 spec

## 3. 批次 B · 空间 / 移动 / 道具 / gameobject 数据类（拆 B1 / B2）

- [x] 3.1 全量实测：目录 26 个文件 = **22 个待归类** + 4 个 Change 3 已声明 pojo
      （`GameObject` / `GameUnit` / `Hero` / `NPC` 不重复纳入，proposal 的「22」口径正确）；
      纠正 `EGameObjectCamp` 误报为真实文件名 `GameObjectCamp.java`；
      22 个类去注释后**零引用** 51 个 controller/service 实现类、**无零调用点死代码**
- [x] 3.2 用户确认：批次 B 拆两块，本轮只做 **B1（8 个 service/dao）**，
      B2（11 个 pojo + 契约白名单口径）留后续

### B1 · 8 个 service / dao 类（本轮）

- [x] 3.3 层次定稿（design D11）：service 6 / dao 2，逐个给出职责依据与反向依赖规避
- [x] 3.4 `MoveManager.java` 纯 LF 已按 design D10 转 CRLF
- [x] 3.5 8 个类补 `implements` + import，扩充 `BattleLayerContractTest` 的
      `SERVICE_CLASSES` / `DAO_CLASSES` 与 import；**未触碰** `isAccessorOrValueQuery`
- [x] 3.6 定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`
- [x] 3.7 回填验证记录与 proposal 进度，单独本地 commit（不 push），change 保持活动

### B2 · 11 个 pojo 类与契约白名单定稿（口径已定稿，待实施）

- [x] 3.8 值对象口径实测与定稿（design D13）：反射探针与契约测试同源，11 类零上层依赖、
      4 类零被拦、7 类共 22 个方法被拦；定为「新增独立 `VALUE_OBJECT_PRIMITIVES` 清单 +
      语言结构按 `isRecord` / `isEnum` 通用判定，`D1_ALLOWED_METHODS` 与注释不动」；
      状态刷新原语按「字段级原语、非业务方法」论证，不放宽 D1 口径
- [x] 3.9 枚举静态工厂与 record 访问器判定定稿：`fromXxx` 按 `isEnum` + `static` 通用放行、
      record 组件访问器按 `isRecord` + 组件名通用放行；批次 A D4 的 `values`/`valueOf` 豁免保持不变
- [x] 3.10 3 个接口（`GameUnitListener` / `GoodsUseListener` / `MoveListener`）按 A 批 D3 留批次 E
- [x] 3.11 11 个类补 `implements InBattlePojo` + import（11 文件全纯 CRLF，无 D10 处理）；
      4 个零被拦类（`GoodsConfig` / `GoodsType` / `AStarPathResult` / `TriBlockDir`）直接纳入
- [x] 3.12 契约测试：`POJO_CLASSES` +11、import +11、`isAccessorOrValueQuery` 增加 D13 (1)(2)(3)
      判定分支、新增 `VALUE_OBJECT_PRIMITIVES`（15 个名字）与配套断言；
      `D1_ALLOWED_METHODS` **零改动**
- [x] 3.13 定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`
- [x] 3.14 回填验证记录与 proposal 进度，单独本地 commit（不 push），change 保持活动

## 4. 批次 C · 战斗数值 / 效果体系（拆 C1 / C2）

- [x] 4.1 全库实测（文件名口径）：47 个文件 = 36 class / 7 enum / 4 interface；
      纠正 `ordinal` 误报为 `PassiveSkillTriggerType.java`；全部未声明层次契约、
      零引用 80 个 controller/service 实现类、零死代码；2 个纯 LF 文件
      （`HeroAttribute` / `StatusEffectManager`）；反射探针按被拦方法数定量分为
      service 29 / pojo 零被拦 10 / pojo 轻量 4 / 接口 4
- [x] 4.2 用户确认：按层拆，本轮只做 **C1 · service 侧 29 类**；pojo 14 与接口 4 留后续

### C1 · service 侧（本轮，实际 25 类）

- [x] 4.3 2 个纯 LF 文件按 D10 转 CRLF（`HeroAttribute` 保留；`StatusEffectManager` 因列入
      边界个案已恢复原状）；29 个类补 `implements InBattleService` + import，
      含 `SkillEffect` 基类 + 8 个 `extends` 子类、3 个 `implements PassiveEffect` 实现类
- [x] 4.4 扩充 `BattleLayerContractTest`：`SERVICE_CLASSES` +29、import +29（4 个锚点按 ASCII）
- [x] 4.5 **实测发现反向依赖并收敛范围**（design D14）：`BuffManager` / `BattleSkillFactory` /
      `SkillManager` / `StatusEffectManager` 被既有 pojo/dao 字段与方法签名反向持有，
      标 service 后触发 `pojoDoesNotDependOnUpperLayers` / `daoDoesNotDependOnUpperLayers` 失败；
      用户确认「登记边界个案，本轮交 25 类」，4 个恢复原状并从清单移除
- [x] 4.6 定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`
- [x] 4.7 回填验证记录与 proposal 进度，单独本地 commit（不 push），change 保持活动

### C2 · pojo 14 类 + 接口 4 边界定稿（待后续）

- [x] 4.8 全局实测（C2/D/E 共 165 个待归类，D14 双向依赖扫描命中 14 个）+ 用户确认拆子批本轮只做 C2；
      `BuffEvent` 因持有 `BuffInstance`(C1 service) 登记为边界个案（design D15），本轮实际交付 **13 类**
- [x] 4.9 13 个 pojo 补 `InBattlePojo`：10 个零被拦类（7 枚举 + `CombatResult` / `DamageResult`）+
      4 个轻量类；`VALUE_OBJECT_PRIMITIVES` 按 D13 登记 9 个方法（`AttributeModifier` 2 /
      `AttributeValue` 4 / `PassiveSkillConfig` 2 / `PassiveEffectConfig` 1），9 个方法体逐一实证
- [x] 4.10 4 个接口（`AttributeListener` / `BuffEventListener` / `PassiveEffect` /
      `SkillListener`）按 A 批 D3 留批次 E
- [x] 4.11 4 个 C1 边界个案（`BuffManager` / `BattleSkillFactory` / `SkillManager` /
      `StatusEffectManager`）+ `BuffEvent` 共 5 个留批次 E 与 `UnitRegistry` / `GameUnit` 运行态一起定稿
- [x] 4.12 契约测试 `POJO_CLASSES` +13、import +13（145 个全升序）；`D1_ALLOWED_METHODS` /
      `isAccessorOrValueQuery` / `DAO` / `SERVICE` 清单零改动；
      定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`，
      单独本地 commit（不 push），change 保持活动

## 5. 批次 D · AI 行为树（拆 D1 / D2）

- [x] 5.1 深入实测（文件名口径）：D 批真实待归类 **78 个**（77 class + 1 enum，无接口）；
      `ai` 13 + `ai.factory` 1 + `ai.robot` 64；零死代码、零混合行尾，1 个纯 LF `ai/NPCBehavior.java`；
      E 批真实待归类 60 个（35 class + 23 interface + 2 enum），含 23 个接口与 13 个根对象/全局注册表
- [x] 5.2 精确计算继承闭包：`BehaviorNode` 传递子类 **63 个**（`ai` 5 + `ai.robot` 58），
      D2 独立类 15 个（`HeroRobotAiController extends HeroAiController` 归 D2）；
      design Open Questions 的「55 个贫血节点」核实为 58 个 `extends` 节点
- [x] 5.3 D14 双向依赖核实：反向 8 个（D 仅 `AIController`←`GameUnit`、`HeroAiController`←`Hero`，
      均在 D2）、正向 9 个（E 为主）；63 个闭包类零既有契约、零 controller 引用、零反向持有
- [x] 5.4 用户确认：D 拆两块，本轮只做 **D1 继承体系块**

### D1 · BehaviorNode 继承体系（本轮）

- [x] 5.5 只给 `BehaviorNode` 补 `implements InBattleService` + import（1 个生产文件）；
      63 个类经 `isAssignableFrom` 间接覆盖（A 批 23 个 handler 间接继承先例）
- [x] 5.6 契约测试 `SERVICE_CLASSES` +61、import +61（206 个全 ASCII 升序）；
      `RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 为 **package-private**，跨包不可 import，
      显式登记为边界个案从清单移除（design D16），但经继承仍满足契约
- [x] 5.7 反射复核 63 个类恰好 1 个 service 契约、2 个 package-private 类亦覆盖；
      定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`
- [x] 5.8 回填验证记录与 proposal 进度，单独本地 commit（不 push），change 保持活动

### D2 · 15 个独立类（本轮完成 12 纳入 + 3 边界个案）

- [x] 5.9 反射预检（D14 双向）：`AIController`←`GameUnit`、`HeroAiController`←`Hero` 被 pojo 字段
      反向持有，标 service 会触发 `pojoDoesNotDependOnUpperLayers`；二者登记边界个案、零改动，交 E 定稿
- [x] 5.10 `NPCBehavior.java` 按 D10 由纯 LF 转 CRLF；`RobotBtUtil` 为 package-private，
      按 D16 登记边界个案（跨包不可 import），交 E 定稿
- [x] 5.11 12 个类补声明：**service 10**（`AIConfig` / `AIManager` / `BehaviorTree` /
      `HeroRobotAiController` / `NPCBehavior` / `BattleAiFactory` / `RobotAiConfigManager` /
      `RobotHeroBehaviorTreeFactory` / `RobotPathRuntimeSupport` / `RobotSkillMemory`）、
      **pojo 2**（`AIState` 枚举 / `RobotAiConstants` 常量类）；`SERVICE_CLASSES` +10、
      `POJO_CLASSES` +2、import +12（218 个全升序）
- [x] 5.12 `RobotAcquireTargetAction` 属 D1 闭包已标 service；D2 正向引用预检零 controller 实现类，
      全部标 service 安全；`HeroRobotAiController extends HeroAiController` 显式声明（父类为边界个案）
- [x] 5.13 定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`；
      3 个边界个案零改动复核；单独本地 commit（不 push），change 保持活动

## 6. 批次 E · battle 核心残留与边界个案（边界已定稿，待实施）

- [x] 6.1 精确分类（文件名口径 + 反射 `isAssignableFrom`）：E 批真实待归类 **60 个** =
      23 接口 + 13 根对象/全局注册表/装配件 + 24 可判定类；全库真实剩余 75 个
      （= E 60 + 其它批次累计 15 个边界个案），已覆盖 218 / 扫描 295
- [x] 6.2 边界归属定稿见 **design D18**：23 接口按 A 批 D3 永久不纳入；
      13 个根对象/装配按 `layer-class-mapping.md` 与 A1 永久不纳入；
      24 个可判定类给出层次建议与双向依赖冲突清单；累计 15 个边界个案汇总定稿
- [x] 6.3 实施 E（本轮）：按 D18 给 **24 个可判定类**补声明 —— 9 个 pojo
      （`UserNetInfo` / `BattleMessageContext` / `BattlePlayer` / `BattleUserInfoId` /
      `UnitMovementState` / `MoveDirResult` / `DefaultHatePolicy` / `SessionLifecycleState` /
      `BattleState`）+ 15 个 service（10 个充血 + 5 个持有 service 字段）；
      `SERVICE_CLASSES` +15、`POJO_CLASSES` +9、import +24（242 个全升序）；
      D14 双向预检零冲突、D16 可见性全 public、D10 行尾全 CRLF 无需转换；
      5 个已有 implements 的类（`BattleUserInfoId` / `DefaultHatePolicy` / `BattleRecord` /
      `GuideBattleEventRule` / `BattleTickDispatcher`）追加层次契约到首位；
      `BattleMessageContext` 的 `io.netty` 第三方 import 分组踩坑按 D19 修正
- [x] 6.3.1 反射复核 24 类恰好 1 个契约、9 个 pojo 的 39 个方法零被拦；
      定向 + 模块 / 全模块回归、spotless / checkstyle / `git diff --check` / `openspec validate`，
      单独本地 commit（不 push），change 保持活动
- [x] 6.4 全部批次完成后：`openspec validate complete-battle-layer-coverage` 通过，
      用 `openspec archive` 同步 `battle-layer-coverage-closure` 到 `openspec/specs/` 并归档 change；
      归档说明注明「纯 Java 重构，无 C++ 语义变更，不同步 SceneServerAnalysis」

## 7. 收尾：同步主 spec 并归档（已被 6.4 合并执行）

- [x] 7.1 5 批全部完成且逐批回归通过后，把 `battle-layer-coverage-closure` 同步到 `openspec/specs/`
      —— 由 6.4 的 `openspec archive` 自动完成
- [x] 7.2 `openspec validate complete-battle-layer-coverage` 通过、`openspec archive` 归档
      —— 由 6.4 执行
- [x] 7.3 归档说明注明「纯 Java 重构，无 C++ 语义变更，不同步 SceneServerAnalysis」
      —— 按 `移植文档沉淀规则.md` 第 4 节，本 change 为纯 Java 重构不涉及 C++ 语义，
      不适用 `SceneServerAnalysis` 回写，已在 design 与 commit message 中注明

## 验证记录

### 批次 A · sight 视野（2026-11-08）

- 2.1 13 个实现类补声明完成，逐文件复核 `implements` 与实际层次一致；5 个边界个案零改动
- 2.2 契约测试扩充完成：service +9、dao +2、pojo +2；枚举 `values` / `valueOf` 按 `isEnum()` 豁免
- 2.4 依赖单向基线核实完成：sight 包零 controller 实现类引用，2 个 dao 类零 service 实现类引用
- 2.5 定向 `mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`：**12 tests / 0 errors / 0 failures**
- 2.6 模块全量 `mvn -pl scene-server test`：**1086 tests / 0 errors / 0 failures**；
      全模块 `mvn test`：BUILD SUCCESS；`mvn spotless:check` 通过；
      `mvn checkstyle:check` BUILD SUCCESS（仅存量 WARN/INFO，零新增）；
      `git diff --check` 无输出、`git diff --stat` 14 文件 / 52 增 / 15 删，无整文件重写与行尾噪音
- 2.7 `openspec validate complete-battle-layer-coverage` → `Change ... is valid`
- 2.8 见本 change 的本地 commit；change 保持活动、不归档、不同步主 spec

**新增实测发现（design D10）**：`DefaultSightRegistryCenter.java` 是唯一纯 LF 文件，
被 Spotless `ratchetFrom` 纳入检查后判整文件违规；已按 `core.autocrlf=true` 的工作区约定转回 CRLF，
`git diff` 仍只显示 2 行真实改动。

### 批次 B1 · 8 个 service / dao 类（2026-11-08）

- 3.1 实测纠正：目录 26 文件 = 22 待归类 + 4 个 Change 3 已声明 pojo（不重复纳入）；
  `EGameObjectCamp` 为误报，真实文件名 `GameObjectCamp.java`；22 个类零 controller/service 引用、无死代码
- 3.3 层次定稿：service 6（`AStarPathFinder` / `MapFileNavMapLoader` / `NavMapManager` /
  `BattleUnitFactory` / `GoodsUseSystem` / `MoveManager`）、dao 2（`GridNavMap` / `GoodsManager`）；
  `NavMapManager` 与 `MapFileNavMapLoader` 同归 service 以规避 dao→service 反向依赖
- 3.4 `MoveManager.java` 按 D10 由纯 LF 转 CRLF，`git diff --stat` 仍只显示 2 行真实改动
- 3.5 8 个声明逐文件复核通过；2 个 dao 类在 6 个类变成 service 后重新核实仍零反向引用；
  9 个 Java 文件全部纯 CRLF
- 3.6 定向 `BattleLayerContractTest` **12 / 0 / 0**；模块全量 `mvn -pl scene-server test`
  **1086 / 0 / 0**；全模块 `mvn test` BUILD SUCCESS；`mvn spotless:check` 通过、
  `mvn checkstyle:check` 零新增 WARN、`git diff --check` 无输出、
  `openspec validate complete-battle-layer-coverage` → valid；diff 12 文件 / 114 增 / 16 删
- 3.7 见本 change 的本地 commit；change 保持活动，B2（11 个 pojo + 白名单）与 C–E 留后续

### 值对象口径定稿（2026-11-08，本轮只定稿不改代码）

- 用户定范围：**只定口径不改代码**；零 Java 文件改动，HEAD 保持 `29347e48`
- 反射探针实测：11 个 pojo 候选零上层依赖、4 个零被拦、7 个共 **22 个方法**被拦；
  11 文件全纯 CRLF；3 个接口按 A 批 D3 留批次 E
- 口径定稿（design D13）：新增独立 `VALUE_OBJECT_PRIMITIVES` 清单（15 个名字）+
  语言结构按 `isRecord` / `isEnum` 通用判定；`D1_ALLOWED_METHODS` 与注释零改动；
  状态刷新原语按「字段级原语、非业务方法」论证放行
- 产物：design D13 +「值对象口径定稿结果」小节、本文件 3.8/3.9/3.10 勾选与 3.11–3.14 展开、
  proposal B2 状态；`openspec validate` 通过、单独本地 commit（不 push）、change 保持活动
- B2 实施（3.11–3.14）留下一轮，按 D13 落点直接执行

### 批次 B2 · 11 个 pojo 类 + 放行清单（2026-11-08）

- 3.11 11 个类声明逐文件复核通过；107 个 group-3 import 全 ASCII 升序；
      12 个 Java 文件全部纯 CRLF，`git diff --check` 无输出
- 3.12 `D1_ALLOWED_METHODS` 声明行与注释零改动；新增 `VALUE_OBJECT_PRIMITIVES`
      （`Vector3` 10 / `Position` 2 / `InventoryItem` 3，共 15 个名字）、
      `isAccessorOrValueQuery` 三条 D13 分支、配套断言
      `valueObjectPrimitivesAreDeclaredAndNonRedundant`
- 反射探针复核：11 类共 **110 个 declared methods，零未放行**；
      命中分布 = 白名单 / A 批 D4 枚举 / D13 清单 / D13 record / D13 枚举工厂 / synthetic
- 3.13 定向 `BattleLayerContractTest` **13 / 0 / 0**（新增 1 条断言）；
      模块全量 `mvn -pl scene-server test` **1087 / 0 / 0**；全模块 `mvn test` BUILD SUCCESS；
      `mvn spotless:check` 通过、`mvn checkstyle:check` 零新增 WARN、
      `git diff --check` 无输出、`openspec validate complete-battle-layer-coverage` → valid；
      diff 12 文件 / 107 增 / 15 删
- 3.14 见本 change 的本地 commit；change 保持活动，批次 C–E 留后续
