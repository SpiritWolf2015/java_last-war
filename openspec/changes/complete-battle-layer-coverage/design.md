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
