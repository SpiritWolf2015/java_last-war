## Context

实测口径：以**文件名**作为权威类名（Java public 类型名必等于文件名），先剔除注释再定位类型声明，
避免 Javadoc 里的 `enum ESightType {` 之类文本被误识别为类型声明。本轮首次统计曾把
`SightType.java` 误报为 `ESightType`，已用文件名口径复核更正；总数不变。

全库 `scene-server/src/main/java` 共 **374 个生产类型**：

| 状态 | 数量 | 构成 |
|---|---|---|
| 已声明四层契约 | 74 | controller 3 + 23 间接、service 39、dao 2、pojo 7 |
| 未声明 | 300 | 约 80 个既有边界个案 + 约 220 个待归类战斗内实现类 |

既有 change 明确登记的边界个案（约 80 个，本 change 不重新判定）：顶层入口 2、`config` 20、
进程级 `handler` 33、`service` / `util` / `serializer` / `connection` / `gs` 9、`battle.di` 装配元数据 12、
`battle.layer` 契约接口自身 4。它们按 `layer-class-mapping.md` 的「进程级 Spring 入口与装配元数据
不纳入四层契约」口径排除。

约 220 个待归类类按能力域拆 5 批（见 `tasks.md`）：A sight 18、B 空间/移动/道具/数据 22、
C 战斗数值/效果 47、D AI 行为树 78、E battle 核心残留 55。

**批次 A · sight 逐类画像**（18 个类型，方法数 / 业务方法数按「去注释后的方法声明」统计）：

| 包 | 类 | 形态 | 方法/业务 | 关键引用 |
|---|---|---|---|---|
| api | `ISSightLight` | interface | 2 / 0 | — |
| api | `ISSightObject` | interface | 3 / 0 | — |
| api | `SightContext` | class | 7 / 1 | `BattleUnitContext`、`SightNotifyService` |
| bridge | `CssSightSourceAdapter` | class | 20 / 4 | `CssSightMgr` 的 3 个内部接口 |
| cssight | `CssSight` | class | 17 / 5 | `ISSightLight`、`ISSightObject`、`SightContext` |
| cssight | `CssSightMgr` | class | 37 / 21 | `BattleSession`、`SightContext` |
| cssight | `SightMsgType` | enum | 0 / 0 | — |
| cssight | `SightType` | enum | 0 / 0 | — |
| notify | `SightNotifyService` | class | 35 / 26 | `SightSystem`（service 同层） |
| object | `BuffSightObject` | class | 16 / 4 | `CssSight`、`SightContext` |
| object | `GameUnitSightAdapter` | class | 16 / 3 | `CssSight`、`SightContext` |
| object | `LinkSightObject` | class | 15 / 3 | `SightContext` |
| object | `PassiveSightObject` | class | 15 / 3 | `CssSight`、`SightContext` |
| object | `RangeSightObject` | class | 21 / 2 | `CssSight`、`SightContext` |
| object | `VirtualSightObject` | class | 16 / 2 | `CssSight`、`SightContext` |
| registry | `DefaultSightRegistryCenter` | class | 8 / 6 | `ISSightObject`、`ISSightLight` |
| registry | `SightLightRegistry` | interface | 0 / 0 | — |
| registry | `SightObjectRegistry` | interface | 0 / 0 | — |

前置依赖已稳定：`battle/layer/` 四个空标记接口、`battle-layer-contract` 主规格、
`BattleLayerContractTest` 反射静态检查、Dagger `BattleAssembler` 装配拓扑，以及
`finish-battle-context-narrowing` 归档后的 `BattleUnitContext` 窄接口体系。

## Goals / Non-Goals

**Goals**

- 批次 A 把 sight 包 13 个实现类按职责补唯一层次声明，并扩充契约静态检查
- 5 个边界个案显式定稿（不纳入 + 登记后续批次），不静默放过
- 每批独立提交、逐批跑定向 + 模块全量 + 全模块测试，change 保持活动
- 保持战斗语义、协议、数值、线程模型、C++ 对齐结论与线格式完全不变

**Non-Goals**

- 不改 5 个边界个案的类型 / 构造 / 引用关系（`SightContext` 是 BUC 提供方边界）
- 不改 `BattleSession` 职责边界（A1），不改 Dagger 装配拓扑与 `BattleAssembler` 创建顺序
- 不贫血化任何类：四层契约只要求「声明唯一层次」，贫血化只针对 pojo，
  `BattleLayerContractTest.pojoClassesHaveNoBusinessMethods` 会拦截充血类
- 不新建 / 删除类、不改字段、方法签名、注解与作用域
- 不引入进程级单例 / 全局反查表 / 裸虚拟线程
- 不做全库一次性重写（分批验证）

## Decisions

### D1 · 一个 change 承载全部 5 批，逐批勾选，change 保持活动

对齐 `battle-pojo-anemia` 的分期节奏：单 change 的 tasks 展开 A–E 五批，本轮只勾选第 1 章调研与
第 2 章批次 A；每批单独本地 commit，主 spec 只在全部批次完成后同步并归档。
替代方案（每批一个 change）会让「四层覆盖面闭环」的上下文碎片化，且主 spec 要反复改动。

### D2 · 层归属判定准则：沿用既有类名规则，再按职责补充

沿用 `complete-battle-layer-dao-service` D1 的类名规则（`*AppService` / `*Service` / `*System` → service；
`*Registry` → dao），并按职责补充 sight 包特有的形态：

| 形态 | 层 | 依据 |
|---|---|---|
| 业务编排 / 协议构包 / tick 阶段分发（`SightNotifyService`、`CssSightMgr`） | service | 非 tick 业务编排 |
| 适配 / 桥接（`CssSightSourceAdapter` 实现 3 个 Source/Sink 接口） | service | 同类 facade / 适配层，非纯数据 |
| 视野对象（`sight.object` 6 个，实现 `ISSightObject`，响应 appear/disappear） | service | 有事件响应行为，非纯数据载体 |
| 状态容器 / 内存仓储（`CssSight` 的 watcher/light 集合、`DefaultSightRegistryCenter`） | dao | 战斗状态访问，字段只依赖 api 接口 |
| 纯枚举（`SightMsgType`、`SightType`） | pojo | 无业务方法、无状态的纯数据 |

理由：四层契约是**层次声明**而非作用域约束（`complete-battle-layer-dao-service` D1）；
`BattleSession拆分开发规则.md` 第 4.1 节把「复杂适配层」归入 facade/服务一类，
`battle/world/*Registry` 归入 dao。视野对象与适配器均不属于「纯数据载体」，不进 pojo。

### D3 · 5 个边界个案显式定稿，不纳入本批

| 类型 | 结论 | 理由 |
|---|---|---|
| `ISSightLight`、`ISSightObject`、`SightLightRegistry`、`SightObjectRegistry` | 不纳入 | 接口而非实现类；`complete-battle-layer-dao-service` 已把 `battle/world` 能力域窄接口与聚合契约登记为「留后续」，sight 接口与之同类，统一在批次 E 处理 |
| `SightContext` | 不纳入 | `finish-battle-context-narrowing` D5 的 10 个永久保留文件之一，构造首参必须是 `BattleUnitContext`，是 BUC 提供方边界；`SightContext.getPlayerLookup()` 直接返回 session，改动会触及 BUC 引用边界闭环结论 |

结论写入本 design 与 tasks，不在代码里留 `// removed` 之类标记；后续批次 E 与
`BattleUnitContext` / `BattleContextView` 命名层一起复核。

### D4 · 枚举编译器生成方法按 `isEnum()` 豁免，不放宽普通类白名单

**实证**：`java /tmp/EnumProbe.java`（JDK 21）输出 `values synthetic=false`、
`valueOf synthetic=false`、`$values synthetic=true`。
`BattleLayerContractTest.pojoClassesHaveNoBusinessMethods` 只跳过 `isSynthetic()` 方法，
而白名单只有 `get/set/is/has/can/equals/hashCode/toString`，因此把 2 个枚举加入
`POJO_CLASSES` 会被 `values()` / `valueOf()` 判为业务方法而失败。

改法：在 `isAccessorOrValueQuery(Method)` 增加一条窄豁免——仅当
`method.getDeclaringClass().isEnum()` 且方法名为 `values` / `valueOf` 时返回 true，
并写明「枚举由编译器生成、非 synthetic，属语言结构而非业务逻辑」。
替代方案（把 `values` / `valueOf` 加进全局白名单或 D1 登记名单）会放宽所有 pojo 类的判定，
可能让真正的业务方法漏过，不采纳。

### D5 · dao 候选里出现的 service 类名是注释文本，非代码依赖

文本 grep 显示 `CssSight` 命中 `CssSightMgr`、`DefaultSightRegistryCenter` 命中
`GameUnitSightAdapter` / `RangeSightObject`。逐文件复核命中位置：
`CssSight.java:140` 是 `// Getters（包级私有，供 CssSightMgr 访问）`，
`DefaultSightRegistryCenter.java:15` 是 Javadoc「后续 `GameUnitSightAdapter` / `RangeSightObject`
等对象接入时直接复用」。两者都是注释，不是字段 / 构造参数 / 方法签名，
而 `daoDoesNotDependOnUpperLayers` 用反射检查签名，不受注释影响。
与 `complete-battle-layer-dao-service` D4 中「`BattleService:1119` 的 `{@code ...}` 属 Javadoc
引用、非代码依赖」的判定口径一致。

### D6 · 批次 A 的 13 类层次映射

| 层 | 类 | 落点 |
|---|---|---|
| service (9) | `SightNotifyService`、`CssSightMgr`、`CssSightSourceAdapter`、`BuffSightObject`、`GameUnitSightAdapter`、`LinkSightObject`、`PassiveSightObject`、`RangeSightObject`、`VirtualSightObject` | 既有包，不迁移 |
| dao (2) | `CssSight`、`DefaultSightRegistryCenter` | 既有包，不迁移 |
| pojo (2) | `SightMsgType`、`SightType` | 既有包，不迁移 |

### D7 · 依赖单向基线核实

- 全库 grep（去注释后）确认 sight 包**零** `battle.processor` import、**零** 26 个 controller
  实现类引用 → service / dao 层不会反向依赖 controller
- `SightNotifyService` 引用 `SightSystem`（service）、`LinkSightObject` / `RangeSightObject`
  （本批 service）、`SightMsgType`（pojo）→ 同层或向下，允许
- `CssSightSourceAdapter` 引用 `CssSight`（dao）、`CssSightMgr`（service）及 2 个 registry 接口 → 向下或同层
- `CssSightMgr` 引用 `BattleSession`（战斗根对象，边界个案，未声明层次契约）→ 不构成 controller 依赖
- 2 个 dao 类的字段 / 构造参数 / 方法签名只涉及 api 接口、`SightContext`（未声明层次）、
  java 集合与基本类型，**零** service / controller 实现类引用

### D8 · 纯声明补齐

只加 `implements InBattleService` / `InBattleDao` / `InBattlePojo` 与对应 import；契约接口保持
空标记、不加方法。13 个目标类均已有类级 Javadoc，追加空标记接口不改变职责描述，按
`Java代码格式规范.md` 规则 29 不改写既有 Javadoc，避免 13 处无业务价值的额外 diff。
`BattleLayerContractTest` 的改动仅限：import、三个类清单、
`isAccessorOrValueQuery` 的 D4 枚举豁免。

### D9 · 行尾与改法

逐文件实测：12 个目标文件纯 CRLF、`DefaultSightRegistryCenter.java` 纯 LF、
`BattleLayerContractTest.java` 纯 CRLF，**无混合行尾**。用 Edit 逐文件改「import + 类声明」两处，
提交前用 `git diff --stat` / `git diff --check` 复核无整文件重写与行尾噪音，
避免 `sed -i` 把 CRLF 改成 LF 产生假改动。

### D10 · 唯一纯 LF 文件触发 Spotless 整文件违规，已按工作区约定转回 CRLF

**实测**（批次 A 首次跑 `mvn -pl scene-server "-Dtest=BattleLayerContractTest" test`）：
Spotless `spotless-check`（`ratchetFrom=origin/main`，绑定 `validate`）把
`DefaultSightRegistryCenter.java` 判为整文件 81 行格式违规，其余 13 个改动文件均无违规。
根因不是内容或 import 顺序，而是该文件是 sight 包里**唯一纯 LF**，与 git `core.autocrlf=true`
下「仓库存 LF、工作区为 CRLF」的项目约定不一致；文件被 ratchet 纳入检查后，
Spotless 按 CRLF 期望输出，于是逐行判差异（git 此前已提示
`LF will be replaced by CRLF the next time Git touches it`）。

**处理**：只把该文件按字节 `LF -> CRLF` 转换（内容一个字节不改），转换后 `git diff --stat`
仍为 `3 ++-`（2 增 1 删），无整文件噪音，`spotless:check` 通过。这是恢复项目正常工作区状态，
不是改变提交到仓库的行尾（git 提交时仍规范化为 LF）。

**结论**：后续批次开工前 SHALL 先对目标文件实测行尾；若发现个别纯 LF 文件，
SHALL 在改动前先按工作区约定转 CRLF，避免测试被 `validate` 阶段的 Spotless 挡住。
批次 B 实测命中同类文件 `move/MoveManager.java`（纯 LF），按本决策在 B1 改动前处理。

### D11 · 批次 B 拆 B1 / B2，并扩展 D2 的层归属准则

**实测口径纠正**：批次 B 目录共 **26 个文件**，其中 4 个
（`GameObject` / `GameUnit` / `Hero` / `NPC`）已在 `battle-pojo-anemia` 声明 `InBattlePojo`，
不重复纳入 → 待归类仍是 **22 个**，与 proposal「22 类」一致。
另：首轮全库清单里的 `EGameObjectCamp` 是「从正文捕获类型名」的误报，
真实文件名是 `GameObjectCamp.java`（`CssSight.java` 的 import 亦为此名），本轮起一律以文件名口径为准。

**实测结论**：22 个类去注释后全库核实，**零引用** 51 个 controller/service 实现类，
**无零调用点死代码**（最冷 `GoodsUseSystem` 3 处、`GoodsManager` 4 处均有生产调用点），
因此归 service / dao / pojo 均不存在反向穿透风险。

**用户定范围**：批次 B 拆两块，本轮只做 **B1 = 8 个 service/dao 类**（零契约测试逻辑改动、
纯声明补齐），**B2 = 11 个 pojo 类 + 值对象白名单口径**留后续。

**D2 准则扩展**（`*Manager` / `*Loader` / `*Factory` 现准则未覆盖，按职责判定）：

| 类 | 层 | 职责依据 |
|---|---|---|
| `AStarPathFinder` | service | 寻路算法编排（`findPath` / 启发式 / 路径压缩 / 二叉堆），持有 `GridNavMap` 但非纯状态索引 |
| `MapFileNavMapLoader` | service | 读二进制地图并构建 `GridNavMap`，有 IO 与构建编排 |
| `NavMapManager` | service | 按 mapId 加载 / 缓存导航图的编排（`loadOrDefault` + `missingLogged`） |
| `BattleUnitFactory` | service | 单位运行时工厂，注入 `BattleUnitContext` 并创建 Hero / NPC |
| `GoodsUseSystem` | service | 购买 / 使用 / 售卖 / 装备的业务编排与事件通知 |
| `MoveManager` | service | 移动、碰撞、速度修正与移动事件通知（对齐 C++ `SSMoveMgr`） |
| `GridNavMap` | dao | 纯状态容器：世界↔格子坐标、静态阻挡查询，字段为 `boolean[]` / `TriBlockDir[]` 数组 |
| `GoodsManager` | dao | 物品配置的注册 / 查询仓储（对齐 C++ `SGoodsConfigMgr`），无业务编排 |

**关键约束 · 反向依赖规避**：`NavMapManager` 字段持有
`private final MapFileNavMapLoader loader = new MapFileNavMapLoader();`。
若一个归 dao、一个归 service，`daoDoesNotDependOnUpperLayers` 的反射断言
（`InBattleService.isAssignableFrom(字段类型)`）会直接判失败。
故两者**同归 service**；`GridNavMap` 仅被 service 侧向下引用，归 dao 不反向。
`GoodsUseSystem`(service) → `GoodsManager`(dao)、`AStarPathFinder`(service) → `GridNavMap`(dao)
均为向下依赖，符合单向。

**B2 待定稿项**（不在 B1 范围，登记以免静默放过）：
`Vector3.normalize()` 原地改自身状态且有 11 个生产调用点、`Position.distance/directionTo`、
`InventoryItem.addQuantity/reduceQuantity`、3 个枚举的 `fromCode/fromName` 静态工厂，
均不在 `isAccessorOrValueQuery` 白名单；直接登记 `D1_ALLOWED_METHODS` 需对照
`battle-pojo-anemia` D1「SHALL NOT 放行状态变更业务方法」与
`GameUnit.updateShieldState` 刷新原语先例给出明确理由。

### D12 · B1 只改声明与清单，不改契约判定逻辑

B1 的 8 个类都是 service / dao，不进 `POJO_CLASSES`，因此
`pojoClassesHaveNoBusinessMethods` / `D1_ALLOWED_METHODS` / D4 枚举例外**一律不触碰**；
契约测试改动仅限 import 与两个类清单。这是「先做零争议块」的核心：
把值对象白名单这类会放宽判定规则的决策整体隔离到 B2，避免 B1 引入规则性回归风险。

### D13 · 值对象原语口径定稿（B2 实施依据，本轮只定稿不改代码）

**实测方法**：用 Java 反射探针直接调用 `getDeclaredMethods()` / `isSynthetic()` / `isEnum()`，
与 `BattleLayerContractTest.pojoClassesHaveNoBusinessMethods` 完全同源。
首轮用 `javap -p` 文本解析时把构造器（javap 显示为类名）和枚举 `values`/`valueOf`
（编译后是 `extends java.lang.Enum`）误判为被拦，反射探针纠正后结论如下。

**实测结论**：11 个 pojo 候选全部**零上层依赖**（字段 / 构造参数均不引用 51 个
controller/service 实现类），`pojoDoesNotDependOnUpperLayers` 不会因本批失败；
11 个文件全纯 CRLF，无 D10 行尾例外。

| 类别 | 类 | 被拦方法（反射口径） | 数量 |
|---|---|---|---|
| 零被拦 | `GoodsConfig`、`GoodsType`、`AStarPathResult`、`TriBlockDir` | — | 0 |
| 语言结构 · record 组件访问器 | `WorldPoint` | `x()` / `z()` | 2 |
| 语言结构 · 枚举静态工厂 | `GameObjectCamp`、`GameObjectType`、`GameUnitType` | `fromCode` / `fromName` | 4 |
| 纯值计算（返回新对象 / 标量） | `Vector3`、`Position` | `Vector3` 的 `add`/`subtract`/`dot`/`cross`/`scale`/`multiply`/`normalized`/`length`/`angleTo`、`Position.distance`/`directionTo` | 12 |
| 状态刷新原语（原地改自身） | `Vector3`、`InventoryItem` | `normalize`、`addQuantity` / `reduceQuantity` | 3 |
| 对象复制 | `InventoryItem` | `clone` | 1 |

合计 **22 个被拦方法**；`Vector3.multiply` 有两个重载，按名字去重后需显式登记 **15 个**。
方法体已实证：`addQuantity` = `this.quantity += amount`、
`reduceQuantity` = `this.quantity = Math.max(0, this.quantity - amount)`、
`clone` 返回新实例不改自身、`fromCode` 为遍历 `values()` 的静态查表。

**口径决策 · 新增独立清单，`D1_ALLOWED_METHODS` 不动**

`D1_ALLOWED_METHODS` 及其注释（「SHALL NOT 放行控制流 / 跨对象协作 / 时间 / IO /
状态变更业务方法」）**保持不变**，不为值对象放宽既有贫血化约束。改在契约测试新增并列机制：

1. **语言结构按结构通用判定**（无需登记）：
   - record 组件访问器：`method.getDeclaringClass().isRecord()` 且方法名等于任一
     `getRecordComponents()[i].getName()` → 放行（`WorldPoint.x/z`）
   - 枚举静态工厂：`isEnum()` 且 `Modifier.isStatic(mod)` 且方法名以 `from` 开头 → 放行
     （`fromCode` / `fromName`；批次 A D4 已豁免 `values` / `valueOf`，本条是补充，不重复）
2. **值对象原语按类显式登记**：新增 `VALUE_OBJECT_PRIMITIVES: Map<Class<?>, Set<String>>`，
   登记 15 个名字 —— `Vector3`（`add`, `subtract`, `dot`, `cross`, `scale`, `multiply`,
   `normalized`, `length`, `normalize`, `angleTo`）、`Position`（`distance`, `directionTo`）、
   `InventoryItem`（`addQuantity`, `reduceQuantity`, `clone`）。
3. **配套断言**：新增一条与 `d1AllowedMethodsAreDeclaredAndNonRedundant` 同构的测试，
   校验每个登记项在对应类确有 declared method、且不以 `get/set/is/has/can` 开头
   （不与通用白名单冗余）。清单注释 SHALL 明确「只登记基于自身字段的纯值计算 /
   返回新对象的复制 / 等价字段 setter 的状态刷新原语，SHALL NOT 放行控制流、跨对象协作、时间、IO」。

**状态刷新原语为何不违反 D1 口径**（关键论证）

- `Vector3.normalize()` 仅读写自身 `x/y/z`，无跨对象协作 / 时间 / IO / 控制流；
  11 个生产调用点（跨 5 文件）均为纯数值语义。
- `InventoryItem.addQuantity` / `reduceQuantity` 等价于 `quantity` 字段的 setter；
  `clone()` 返回新实例、不修改自身。
- 三者都是**值对象自身的字段级原语**，与既有 `GameUnit.updateShieldState`
  （按传入时间刷新自身字段）、`addListener`（集合字段 add 访问器）同类；
  D1 禁止的是「状态变更**业务方法**」（含业务编排 / 跨对象协作），不是字段级访问原语。
  用**独立清单**表达这一区分，既不放宽 D1 注释，也不把这些方法伪装成贫血化产物。
- 替代方案（把 22 个方法登记进 D1）会与 D1 注释直接冲突，不采纳；
  替代方案（先贫血化迁出 `normalize` 等）会改动 11 个生产调用点、超出「纯声明补齐」范围，不采纳。

**B2 实施落点**（下一轮，不在本轮）

- 11 个类补 `implements InBattlePojo` + import（全纯 CRLF，无 D10 处理）
- `POJO_CLASSES` +11、`isAccessorOrValueQuery` 增加上述 (1)(2) 判定分支、
  新增 `VALUE_OBJECT_PRIMITIVES` 与配套断言；`D1_ALLOWED_METHODS` **零改动**
- 4 个零被拦类无需任何登记，直接纳入；3 个接口按 A 批 D3 留批次 E
- 定向 + 模块 / 全模块回归、`openspec validate`、单独本地 commit（不 push）

## Architecture Principles Compliance

对照 `openspec/architecture-principles.md` 代码评审检查清单 1-16 逐条核对：

| # | 检查项 | 触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 是（改善） | 层次声明使职责归属可判定；不新增职责、不改类体逻辑 |
| 2 | 扩展而非修改（OCP） | 是（改善） | 通过实现标记接口扩展，不修改既有契约接口与类体 |
| 3 | 子类可安全替换（LSP） | 否 | 无继承体系改动；标记接口无方法，不破坏替换语义 |
| 4 | 依赖抽象（DIP） | 是 | 依赖单向由静态检查固化；未引入对具体实现的反向依赖 |
| 5 | 接口精简（ISP） | 是（改善） | 四个契约保持空标记，不强迫实现用不到的方法 |
| 6 | 不跨层访问（LoD） | 是 | 新增 service / dao 层不引用上层，基线已核实 |
| 7 | 组合优于继承（CARP） | 否 | 用接口实现而非继承复用，无新增继承关系 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 否 | `BattleSession` 零改动 |
| 9 | 无 `getInstance()` / 手写单例（A2） | 否 | 不新增单例、不新增桥接入口 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 否 | 不新建虚拟线程 |
| 11 | 无 Nacos 静态兜底（A4） | 否 | 服务发现不涉及 |
| 12 | 路由唯一归属（A5） | 否 | 消息路由不涉及 |
| 13 | 完整复刻 C++ 语义（A6） | 是（按例外） | 纯 Java 重构，无 C++ 语义变更；按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写 |
| 14 | battle 内 ID 对齐 C++（A7） | 否 | objguid / 效果 ID 不涉及 |
| 15 | 线格式一致（A8） | 否 | 协议与序列化不涉及 |
| 16 | 外部源码只读（A9） | 否 | 本轮不读取 `cpp_lastwar` / `unity_lastwar` |

## 落点（按 `BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| service 声明 | `sight/notify/`、`sight/cssight/`、`sight/bridge/`、`sight/object/` | 非 tick 的业务服务与复杂适配层 |
| dao 声明 | `sight/cssight/`、`sight/registry/` | 状态仓储 / 内存索引 |
| pojo 声明 | `sight/cssight/` | 纯数据载体（枚举） |
| 契约测试 | `scene-server/src/test/.../battle/layer/` | 跟随被测契约 |

无新类，不新建目录，不改 `BattleSession` 与 `BattleAssembler`。

## Risks / Trade-offs

- [层次归属误判] → 逐类画像 + D2 准则 + D7 基线核实；由 `BattleLayerContractTest` 的
  「恰好一个契约 / 依赖单向」断言兜底，误判会直接编译期 / 测试期暴露。
- [枚举加入 POJO_CLASSES 触发 `pojoClassesHaveNoBusinessMethods`] → D4 实证 + 按 `isEnum()`
  窄豁免；豁免限定在枚举声明类，不放宽普通类白名单。
- [文本 grep 把注释里的类名当成代码依赖] → D5 逐文件复核命中位置；最终以反射断言为准。
- [CRLF / LF 混用导致整文件重写] → D9 逐文件实测行尾，用 Edit 改两处，`git diff --check` 复核。
- [进程级单例被标 service 的语义张力] → 沿用 `complete-battle-layer-dao-service` D1：
  主规格「两场战斗实例互不影响」以「两场战斗各自创建实例」为前提，进程级单例不适用该前提。

## Migration Plan

1. 调研与分组定稿（第 1 章）→ 2. 批次 A（第 2 章）→ 3. 批次 B / C / D（第 3–5 章）→
   4. 批次 E 边界定稿（第 6 章）→ 5. 全量验证 → 6. 同步主 spec → 7. 归档。
2. 每批独立提交、逐批跑定向 + 模块全量 + 全模块测试；不改 Dagger 装配时序，无运行时迁移。
3. 纯 Java 重构，无数据 / 协议迁移，无需回滚脚本。

## Open Questions

- 批次 E 需要统一处理 `battle/world` 16 个能力域窄接口与聚合契约、sight 4 个接口，
  以及 `BattleUnitContext` 是否改名 `BattleContextView`（`finish-battle-context-narrowing`
  已登记为更后续候选）。本 change 不在批次 A 提前开特例。
- 批次 D 的 55 个贫血行为树节点（Condition / Action）该归 service 还是 pojo，
  需在批次 D 调研后按 D2 准则定稿。

## 批次 A 结果（2026-11-08）

- 13 个实现类声明落地，5 个边界个案显式定稿；sight 包 `UNDECLARED` 18 → 5，剩余 5 个均为
  design D3 登记的边界个案（4 个接口 + `SightContext`）
- 契约测试 `SERVICE_CLASSES` +9、`DAO_CLASSES` +2、`POJO_CLASSES` +2，并新增 D4 枚举例外
- 定向 `BattleLayerContractTest` 12 / 0 / 0；模块全量 1086 / 0 / 0；全模块 `mvn test` BUILD SUCCESS
- `mvn spotless:check`、`mvn checkstyle:check`（零新增 WARN）、`git diff --check`、
  `openspec validate complete-battle-layer-coverage` 全部通过
- change 保持活动，批次 B–E 留后续

## 批次 B1 结果（2026-11-08）

- 8 个类声明落地：service 6 / dao 2；`NavMapManager` 与 `MapFileNavMapLoader` 同归 service
  规避了 dao→service 反向依赖（D11），2 个 dao 类在声明重新核实后仍零 controller/service 引用
- 契约测试 `SERVICE_CLASSES` +6、`DAO_CLASSES` +2；`isAccessorOrValueQuery` /
  `D1_ALLOWED_METHODS` / D4 枚举例外**零改动**（D12）
- `MoveManager.java` 按 D10 由纯 LF 转 CRLF，git diff 仍只显示 2 行真实改动
- 定向 12 / 0 / 0；模块全量 1086 / 0 / 0；全模块 BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过
- 批次 B 剩余 **11 个 pojo 类 + 值对象白名单定稿（B2）** 与批次 C–E 留后续

## 值对象口径定稿结果（2026-11-08，本轮）

- 用户定范围：**只定口径不改代码**；本轮零 Java 文件改动，HEAD 保持 `29347e48`
- 反射探针（与契约测试同源）实测：11 个 pojo 候选零上层依赖、4 个零被拦、
  7 个共 **22 个方法**被 `pojoClassesHaveNoBusinessMethods` 拦下；11 文件全纯 CRLF
- 口径定稿见 **D13**：新增独立 `VALUE_OBJECT_PRIMITIVES` 清单（15 个名字）+ 语言结构
  按 `isRecord` / `isEnum` 通用判定，`D1_ALLOWED_METHODS` 与注释**零改动**
- 状态刷新原语（`Vector3.normalize`、`InventoryItem.addQuantity/reduceQuantity`）
  按「字段级原语、非业务方法」论证放行，不放宽 D1 既有口径
- tasks 3.8 / 3.9 / 3.10 转为已完成（定稿），3.11–3.14 为 B2 实施子项；
  change 保持活动、不归档、不同步主 spec

## 批次 B2 结果（2026-11-08）

- 11 个类补 `InBattlePojo` 声明落地；`POJO_CLASSES` +11；`D1_ALLOWED_METHODS` 零改动（D12/D13 兑现）
- 新增 `VALUE_OBJECT_PRIMITIVES`（15 个名字）+ `isAccessorOrValueQuery` 三条 D13 分支
  （清单查表 / record 组件访问器 / 枚举 `fromXxx` 静态工厂）+ 配套断言
  `valueObjectPrimitivesAreDeclaredAndNonRedundant`
- 反射探针复核 11 类共 110 个 declared methods **零未放行**；四条放行分支与 A 批 D4 全部命中
- 定向 13 / 0 / 0（新增 1 条断言）；模块全量 1087 / 0 / 0；全模块 BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过；
  12 文件 / 107 增 / 15 删，无行尾噪音
- 批次 B（A + B1 + B2）全部完成；剩余批次 C（47 类）、D（78 类）、
  E（55 类 + 接口与边界个案定稿）留后续

### D14 · 批次 C 实测盲点：反向依赖需双向核实，4 个 service 类登记为边界个案

**问题**：D11 之前的实测只检查「待归类类是否引用已声明的 controller/service 实现类」
（批次 C 47 个类全部零引用），**没有反向检查**「已声明的 pojo/dao 是否通过字段或方法签名
引用待归类类」。批次 C1 给 29 个类补 `InBattleService` 后，定向测试暴露 2 个 FAILURE：

| 新 service 类 | 反向持有方 | 触发断言 |
|---|---|---|
| `BuffManager` | `GameUnit`(pojo) 字段 `buffManager` | `pojoDoesNotDependOnUpperLayers` |
| `BattleSkillFactory` | `UnitRegistry`(dao) 字段 + 构造参数 `skillFactory` | `daoDoesNotDependOnUpperLayers` |
| `SkillManager` | `UnitRegistry` 方法 `getSkillManager` 返回类型 | 同上 |
| `StatusEffectManager` | `UnitRegistry` 方法 `getStatusEffectManager` 返回类型 | 同上 |

全量反射扫描（`/tmp/DepProbe.java`，遍历 20 个 pojo 的字段/构造参数与 6 个 dao 的
字段/构造参数/方法签名）确认恰好 4 个冲突类，无遗漏。这些是**既有运行态耦合**，不是 C1 引入；
但一旦声明层次就会违反主规格「依赖单向」。

**用户定范围**：4 个显式登记为边界个案、恢复原状并从契约清单移除，本轮按 **25 个 service 类**
交付；4 个留批次 E 与 `UnitRegistry` / `GameUnit` 运行态一起定稿。不改字段、不改语义、
不放宽契约断言（替代方案「改字段让 29 个全纳入」超出纯声明补齐范围；
「4 个归 dao」与既有 dao 判定不一致且语义偏差，均不采纳）。

**结论（后续批次适用）**：每批补声明前 SHALL 做**双向**依赖核实——既要查待归类类引用谁，
也要查已声明的 pojo/dao 是否通过字段、构造参数、方法参数与返回类型引用待归类类；
被反向持有的类 SHALL 先登记为边界个案，不得为凑齐数量而错标层次或放宽断言。

## 批次 C1 结果（2026-11-08）

- 25 个类补 `InBattleService` 声明落地（含 `SkillEffect` 基类 + 8 个 `extends` 子类、
  3 个 `implements PassiveEffect` 实现类）；`SERVICE_CLASSES` +25、import +25 全 ASCII 升序
- 4 个边界个案零改动并登记（D14）；`POJO_CLASSES` / `DAO_CLASSES` /
  `VALUE_OBJECT_PRIMITIVES` / `D1_ALLOWED_METHODS` / `isAccessorOrValueQuery` **全部零改动**
- `HeroAttribute.java` 按 D10 由纯 LF 转 CRLF；26 个 Java 文件全纯 CRLF
- 定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过
- 批次 C 剩余 **C2（pojo 14 类 + 清单扩展 + 接口 4 定稿）** 与批次 D、E 留后续

### D15 · C2 的 BuffEvent 边界个案（D14 双向核实的镜像命中）

**全局实测**（文件名口径，C2/D/E 开工前）：剩余待归类 **165 个**（125 class / 30 interface /
10 enum），1 个纯 LF 文件 `ai/NPCBehavior.java`（批次 D 按 D10 处理），零混合行尾。
D14 双向依赖扫描（遍历已声明 20 个 pojo 与 6 个 dao 的字段 / 构造参数 / 方法签名）命中 14 个：
`BattleUnitContext` / `GameUnitListener` / `ISSightLight` / `ISSightObject` / `SightContext` /
`BuffManager` / `SkillManager` / `StatusEffectManager` / `BattleSkillFactory` 属已登记边界个案或接口；
`SkillState` / `BattleState` / `UnitMovementState` 标 pojo 为同层持有，合法；
**仅 `AIController` / `HeroAiController` 是 D 批需定稿的新冲突**（被 `GameUnit` / `Hero` 字段持有）。

**C2 自己的镜像冲突**：`BuffEvent` 的字段 `buffInstance`、构造参数与 `getBuffInstance()` 返回类型
均指向 `BuffInstance`（C1 已标 `InBattleService`）。给 `BuffEvent` 标 pojo 会触发
`pojoDoesNotDependOnUpperLayers` 失败——方向与 C1 相反（C1 是「已声明 pojo/dao 反向持有新 service」，
此处是「新 pojo 自身持有既有 service」），但同属 D14 结论覆盖的双向依赖。

**用户定范围**：`BuffEvent` 显式登记为边界个案、零改动，留批次 E 与 `BuffManager` 等运行态一起定稿；
本轮按 **13 个 pojo 类**交付。不改字段类型、不把纯事件对象错标 service、不放宽断言。
全量反射复核其余 13 个类零上层引用（`/tmp/C2Deps.java`）。

**C2 的 9 个登记方法语义实证**（按 D13 分类，注释与代码一致）：
- `AttributeModifier.update(long)` 按传入时间判定并刷新 `active`；`deactivate()` 置 `active=false`
- `AttributeValue.resetModification()` 清零修正值；`addModificationValue` / `addPercentModification`
  等价字段累加 setter；`clone()` 返回新实例
- `PassiveSkillConfig.addTriggerType` / `addPassiveEffect` 为集合 add 原语
- `PassiveEffectConfig.clampPermille(int)` 为 private static 千分比钳制
均为字段级原语 / 纯值计算 / 集合访问器，不含控制流编排、跨对象协作、时间 IO。

## 批次 C2 结果（2026-11-08）

- 13 个类补 `InBattlePojo` 声明落地；`POJO_CLASSES` +13、import +13（145 个全 ASCII 升序）
- `VALUE_OBJECT_PRIMITIVES` 追加 4 个类共 9 个方法；`D1_ALLOWED_METHODS` /
  `isAccessorOrValueQuery` / `DAO_CLASSES` / `SERVICE_CLASSES` **全部零改动**
- `BuffEvent` 零改动并登记边界个案（D15）；反射复核 13 类共 **191 个 declared methods 零未放行**
- 定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过；
  14 文件 / 70 增 / 15 删，全纯 CRLF
- 批次 C（C1 + C2）全部完成；剩余批次 D（78 类，55 个贫血节点归属待定稿 +
  `AIController`/`HeroAiController` 冲突）、E（~55 类 + ~30 接口 + 全部边界个案定稿）留后续

### D16 · 批次 D 拆 D1 / D2，继承体系经基类间接覆盖 + 2 个 package-private 边界个案

**深入实测**（文件名口径，剔除已声明契约类）：D 批真实待归类 **78 个**（77 class + 1 enum，
无接口），E 批 **60 个**（35 class + 23 interface + 2 enum）。此前粗测「E 55 类」把 35 个
已声明契约类误计入，本轮按「未声明契约」精确过滤纠正。

**继承闭包**（解析 `extends` 关系求传递闭包，不靠手数）：`BehaviorNode` 传递子类 **63 个**
—— `ai` 包 5 个（`BehaviorNode` / `ActionNode` / `ConditionNode` / `SelectorNode` / `SequenceNode`）
+ `ai.robot` 58 个 `extends ConditionNode|ActionNode` 节点。design Open Questions 的
「55 个贫血节点」核实为 **58 个 `extends` 节点**（方法基本只有 `tick(GameUnit, long)`）。
D2 独立类 15 个，含 `HeroRobotAiController extends HeroAiController`（不属 BehaviorNode 体系）。

**用户定范围**：D 拆两块，本轮只做 D1 继承体系块。只给 `BehaviorNode` 补
`implements InBattleService`，63 个类经 `Class.isAssignableFrom` 间接覆盖——与 A 批
`BattleMessageHandler extends InBattleController` + 23 个 handler 间接继承完全同构。
替代方案（63 个文件逐个补声明）产生 126 行无业务价值 diff，不采纳。

**预检**（改代码前，反射 + 静态）：63 个类零既有层次契约、零 controller 实现类引用、
继承链根全部为 `BehaviorNode`、未被已声明 pojo/dao 反向持有（D14 双向核实）。
D14 双向扫描在 D/E 上命中：反向 8 个（D 仅 `AIController`←`GameUnit`、
`HeroAiController`←`Hero`，均在 D2）、正向 9 个（E 为主，标 pojo 才违规）。

**实测漏项与修正**：`RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 是
**package-private**（`final class`，无 `public`），契约测试在 `battle.layer` 包无法 import，
首次 testCompile 报错暴露。全量扫描 78 类确认仅这 2 个（另有 D2 的 `RobotBtUtil`）非 public。
二者显式登记为边界个案、从 import 与 `SERVICE_CLASSES` 移除，但经继承仍满足
`InBattleService.isAssignableFrom`（反射复核为 true），不放宽断言、不改可见性、不静默放过。
**结论**：后续批次开工前 SHALL 检查目标类可见性，package-private 类不得放入跨包测试清单。

**E 批实测结论**（供下一轮定范围）：60 = 23 个接口（`battle/world` 16 个窄接口与聚合契约
+ `sight` 4 + 其它 3，按 A 批 D3 均为边界个案）+ 13 个根对象/全局注册表
（`BattleSession` 337 方法/227 业务且持有 34 个 service 字段、`GuideBattleSession`、
`BattleActorRuntime`、`BattleSessionRegistry`/`UserNetRegistry` 等，`layer-class-mapping.md`
已列为边界个案）+ 24 个可判定类；正向 9 / 反向 8 个双向冲突需逐个定稿。

## 批次 D1 结果（2026-11-08）

- 1 个生产文件 `BehaviorNode.java` 补 `InBattleService`；`SERVICE_CLASSES` +61、import +61
  （206 个全 ASCII 升序）；`POJO_CLASSES` / `DAO_CLASSES` / `D1_ALLOWED_METHODS` /
  `VALUE_OBJECT_PRIMITIVES` / `isAccessorOrValueQuery` **全部零改动**
- 反射复核 63 个类恰好 1 个 service 契约、2 个 package-private 类亦经继承覆盖（D16）
- 定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过；
  2 文件 / 87 增 / 2 删，全纯 CRLF
- 剩余 **D2（15 个独立类）** 与批次 E 留后续

### D17 · 批次 D2 结果：12 纳入 + 3 边界个案

**实测**（15 个独立类）：`RobotBtUtil` package-private（D16）、`NPCBehavior.java` 纯 LF（D10）、
`HeroRobotAiController extends HeroAiController`；D14 双向预检反向恰 2 个
（`AIController`←`GameUnit`、`HeroAiController`←`Hero`），正向零 controller 引用。

**交付**：10 个 service（`AIConfig` / `AIManager` / `BehaviorTree` / `HeroRobotAiController` /
`NPCBehavior` / `BattleAiFactory` / `RobotAiConfigManager` / `RobotHeroBehaviorTreeFactory` /
`RobotPathRuntimeSupport` / `RobotSkillMemory`）与 2 个 pojo（`AIState` 枚举、
`RobotAiConstants` 常量类）补声明；`SERVICE_CLASSES` +10、`POJO_CLASSES` +2、import +12。
`AIController` / `HeroAiController` / `RobotBtUtil` 3 个登记边界个案、零改动，交 E 定稿。
`NPCBehavior.java` 按 D10 转 CRLF；`HeroRobotAiController` 虽继承边界个案父类仍显式声明。

**验证**：定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 BUILD SUCCESS；
spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全通过；
13 文件 / 47 增 / 14 删，全纯 CRLF；其它清单与判定逻辑零改动。

### D18 · 批次 E 边界定稿（本轮只定稿，不实施）

**精确口径**：文件名口径 + 反射 `isAssignableFrom`（不用「文本 implements」——后者会把
D1 的 63 个继承覆盖类误算为剩余）。全库扫描 295 个类，**已覆盖 218 / 真实剩余 75**，
其中加载失败 2 个（`sight.cssight.package-info` 等非类型文件，忽略）。
75 = E 批 60 + 其它批次累计 15 个边界个案，两组清单完全对上。

#### E-1 · 23 个接口：按 A 批 D3 永久不纳入

`battle/world` 16 个能力域窄接口与聚合契约（`BattleCombatAccess` / `BattleConfigLookup` /
`BattleEffectChainAccess` / `BattleGuideAccess` / `BattleIdentityAccess` / `BattleLifecycleAccess` /
`BattleMessageGateway` / `BattleMovementAccess` / `BattleNotifyGateway` / `BattleOutboundGateway` /
`BattlePlayerIntentLookup` / `BattlePlayerLookup` / `BattleUnitBehaviorAccess` /
`BattleUnitContext` / `BattleUnitLookup` / `BattleUnitSpaceLookup`）、`sight` 4 个
（`ISSightLight` / `ISSightObject` / `SightLightRegistry` / `SightObjectRegistry`）、
其它 3 个（`BattleFinishSink` / `BattleCommand` / `HatePolicy`）。

**依据**：四层契约针对实现类；接口由实现类经 `extends` 承载层次（A 批
`BattleMessageHandler extends InBattleController` 先例），接口本身不声明层次。
`BattleUnitContext` 另是 `finish-battle-context-narrowing` D5 的 10 个永久保留文件之一，
改名 `BattleContextView` 仍登记为更后续候选，不在此处理。

#### E-2 · 13 个根对象/全局注册表/装配件：按既有边界个案永久不纳入

`BattleSession`（337 方法 / 227 业务，持有 34 个 service 字段，A1 明定战斗根对象 facade）、
`GuideBattleSession`、`BattleActorRuntime`、`BattleSessionRegistry`、`UserNetRegistry`、
`BattleSessionRuntimeFactory`、`EnhancedBattleSessionManager`、`BattleInbox`、
`BattleCommandExecutor`、`BattleRuntimeContext`、`BattleThreadContext`、`HeroRuntime`、
`SightContext`（BUC 提供方，A 批 D3/D5 已定稿）。

**依据**：`layer-class-mapping.md` 边界个案 + `BattleSession拆分开发规则.md` 第 2 节职责白名单
（战斗根对象只做线程边界 / 系统装配 / facade，不单独声明四层）+ 进程级全局注册表不属
单场战斗对象图。给 `BattleSession` 标 service 还会与它持有的 34 个 service 字段形成
service→service 同层合法但语义失真的结果，且 A1 明令禁止扩大其职责。

#### E-3 · 24 个可判定类：层次建议（实施时按 D14 双向复核后落地）

| 组 | 类 | 建议层 | 依据 |
|---|---|---|---|
| 纯数据 / 枚举（被拦 0） | `UserNetInfo`、`BattleMessageContext`、`BattlePlayer`、`BattleUserInfoId`、`UnitMovementState`、`MoveDirResult`、`DefaultHatePolicy`、`SessionLifecycleState`、`BattleState` | pojo | 零业务方法或无状态；`BattleState`/`UnitMovementState` 被 `BattleInfo`/`GameUnit` 字段持有，标 pojo 为同层合法，标 service 会触发 `pojoDoesNotDependOnUpperLayers` |
| 充血无 service 字段 | `HeroAutoAttackSupport`、`HeroSkillChaseSupport`、`BattleEffectManager`、`BattleHeroTypeAssigner`、`BattleReconnectAssembler`、`BattleLifecycleState`、`BattleRecord`、`GuideBattleEventRule`、`BattleMath`、`BattleThreadGateHelper` | service | 业务编排 / 计算 / 规则；不进 POJO_CLASSES 故无需扩放行清单 |
| 持有已声明 service 字段 | `BattleEffectChainFacade`、`BattleHeartbeatManager`、`BattleLifecycleCoordinator`、`BattleMapNpcManager`、`BattleTickDispatcher` | service | service→service 同层合法；标 pojo 会触发 `pojoDoesNotDependOnUpperLayers` |

**实施期冲突清单**（D14 双向依赖，供 6.3 逐项收敛）：
- 反向 8 个：`BattleUnitContext`←`GameUnit`/`Hero`/`NPC`、`ISSightLight`/`ISSightObject`←
  `CssSight`/`DefaultSightRegistryCenter`、`SightContext`←`CssSight`、`BattleState`←`BattleInfo`、
  `UnitMovementState`←`GameUnit` —— 均属 E-1/E-2 或 E-3 pojo 组，按同层合法处理
- 正向 9 个：`BattleSession`(34)、`BattleTickDispatcher`、`BattleLifecycleCoordinator`、
  `BattleMapNpcManager`、`BattleCommandExecutor`、`BattleSessionRuntimeFactory`、
  `BattleEffectChainFacade`、`BattleHeartbeatManager` —— 标 service 同层合法
- `BattleRecord` 有 6 个被拦方法，若归 pojo 需按 D13 登记；建议归 service 免扩清单

#### E-4 · 累计 15 个边界个案汇总（75 − 60 = 15，全部永久不纳入）

反射实测「全库未覆盖 75 − E 批 60」恰为下列 15 个，逐类定稿：

| 来源 | 类 | 定稿理由 |
|---|---|---|
| B/C2 批（7 个接口） | `AttributeListener`、`BuffEventListener`、`GameUnitListener`、`GoodsUseListener`、`MoveListener`、`PassiveEffect`、`SkillListener` | 接口，按 A 批 D3 不纳入 |
| C1 D14（4 个） | `BuffManager`、`BattleSkillFactory`、`SkillManager`、`StatusEffectManager` | 被 `GameUnit`/`UnitRegistry` 反向持有，标 service 触发断言 |
| C2 D15（1 个） | `BuffEvent` | 字段/构造参数持有 `BuffInstance`(service)，标 pojo 触发断言 |
| D2 D17（3 个） | `AIController`、`HeroAiController`、`RobotBtUtil` | 前二者被 pojo 反向持有，后者 package-private |

**口径说明**：A 批 5 个接口（`ISSightLight` / `ISSightObject` / `SightContext` /
`SightLightRegistry` / `SightObjectRegistry`）已计入 E-1/E-2 的 60 内，不重复累加；
D1 D16 的 `RobotAlwaysCondition` / `RobotHasLockedTargetCondition` 经 `BehaviorNode`
继承已被 `isAssignableFrom` 判为覆盖，不在 75 里，故不列入本表。
全部按「不放宽断言、不改字段、不错标层次」显式登记，不静默放过。

**结论**：E 批边界已定稿——23 接口 + 13 根对象/装配永久不纳入，24 个可判定类给出层次建议，
累计 15 个边界个案归属明确。E 的代码实施（6.3）与后续归档（6.4）留下一轮，
开工前仍按 D14 做双向依赖复核、按 D16 查可见性、按 D10 查行尾。

## 批次 D2 与 E 边界定稿结果（2026-11-08）

- D2：12 个类补声明（service 10 + pojo 2）；`SERVICE_CLASSES` +10、`POJO_CLASSES` +2、
  import +12（218 个全 ASCII 升序）；3 个边界个案零改动；`NPCBehavior.java` 按 D10 转 CRLF；
  其它清单与判定逻辑零改动；13 文件 / 47 增 / 14 删
- D2 验证：定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle（零新增 WARN）/ `git diff --check` / `openspec validate` 全部通过
- E 定稿：本轮**零 E 生产代码改动**，仅 design D18 + tasks 6.1/6.2 定稿 + proposal 状态；
  23 接口 / 13 根对象永久不纳入，24 个可判定类层次建议与冲突清单已写实，
  累计 15 个边界个案归属明确（D18）
- 全库进度：反射 `isAssignableFrom` 口径 295 扫描 / 218 已覆盖 / 75 真实剩余
  （E 60 + 边界个案 15）；待 6.3 实施 E 后同步主 spec 并归档（6.4）

### D19 · E 实施：24 类声明与 import 分组踩坑

**实施前置**（D14/D16/D10 全部复核通过，无范围收敛）：15 个 service 类被已声明
pojo/dao 反向持有数 0；9 个 pojo 类的字段/构造参数零 controller/service 引用；
9 个 pojo 类经 `isAccessorOrValueQuery` 零被拦方法；24 类全 public、全纯 CRLF。
D18 定稿的「反向 2 个」（`BattleState`←`BattleInfo`、`UnitMovementState`←`GameUnit`）
复核为 **pojo→pojo 同层合法**，不触发 `pojoDoesNotDependOnUpperLayers`（该断言只拦
`InBattleController`/`InBattleService`），故无需登记边界个案。

**5 个已有 implements 的类**追加层次契约到首位（`BattleUserInfoId implements Serializable`、
`DefaultHatePolicy implements HatePolicy`、`BattleRecord implements Serializable`、
`GuideBattleEventRule implements BiPredicate<GameUnit, GameUnit>`、
`BattleTickDispatcher implements LongConsumer`）——空标记接口与既有接口并列，
「恰好一个层次契约」断言仍成立。

**import 分组踩坑**：`BattleMessageContext.java` 原本只有第三方 import
`io.netty.channel.ChannelHandlerContext`，用「package 行后插入」把
`InBattlePojo` 插到了 `io.netty` 之前，破坏 `java|javax,,com.gzc` 三组顺序，
`spotless:check` 报错暴露。修正为第三方在前、本工程在后、组间空一行。
**结论**：无 group3 import 的文件补本工程 import 时，SHALL 先检查是否存在
第三方 import（org / io / lombok / jakarta），存在则须插在第三方组之后；
不能一律用 package 行替换。其余 8 个「第三方在前」的文件经 `spotless:check`
确认分组正确（首批检查脚本曾把正确分组误报为异常，已用工具校验纠正）。

## 批次 E 实施结果（2026-11-08）

- 24 个类补声明：9 pojo + 15 service；`SERVICE_CLASSES` +15（共 164）、
  `POJO_CLASSES` +9（共 44）、import +24（共 242 全 ASCII 升序）；
  `DAO_CLASSES` / `D1_ALLOWED_METHODS` / `VALUE_OBJECT_PRIMITIVES` /
  `isAccessorOrValueQuery` **全部零改动**
- 反射复核 24 类恰好 1 个契约、9 个 pojo 的 39 个方法零被拦；
  `BattleMessageContext` import 分组按 D19 修正
- 定向 13 / 0 / 0；模块全量 1087 / 0 / 0；全模块 `mvn test` BUILD SUCCESS；
  spotless / checkstyle（精确核实改动文件零新增 WARN）/ `git diff --check` /
  `openspec validate` 全部通过；25 文件 / 91 增 / 26 删，全纯 CRLF
- 全库进度：全部 5 个批次（A/B1/B2/C1/C2/D1/D2/E）实施完成；
  剩余 36 个 E 边界个案（23 接口 + 13 根对象/装配）与累计 15 个边界个案按 D18
  **永久不纳入**，属设计定稿而非遗漏；change 仍待 6.4 同步主 spec 并归档
