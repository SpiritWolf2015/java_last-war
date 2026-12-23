# Design

## Context

见 `proposal.md` 的 Why。当前状态与约束（本轮实测）：

- `pom.xml:74-75` 与 `pom.xml:409-410` 已声明 `com.google.guava:guava:33.0.0-jre` 为 root pom 的 compile 依赖，注释写明「Dagger 编译期生成代码引用 ImmutableSet；须作为 compile 依赖打进各 -exec.jar」；本地仓库有该 jar。8 个模块继承、fat jar 已含，业务源码里目前零 `com.google.common` import。
- Spotless `importOrder` 为 `java|javax,,com.gzc.just.play.last.war`（`pom.xml:553`），`com.google.common.collect.ImmutableList` 落在中间第三方组，符合 `Java代码格式规范.md` 规则 15 的三组顺序，无需改配置。
- 既有门禁不含 `Immutable` / `guava` 关键字：`check_thread_ownership_no_lock.py` 的 `API_PATTERN`、`check_layer_hygiene.py` 的 J1~J9（J1 对集合 / 泛型容器豁免）、`check_hotswap_shape.py` 均不误伤。
- `check_cross_scope_dependency.py:52` 的 `COLLECTION_RE = \b(?:Map|List|Set|Collection|Deque|Queue)\s*<` 与 `:53` 的 `IMMUTABLE_INIT_RE` 都依赖单词边界或固定前缀。`ImmutableList<Boolean>`、`ArrayList<Boolean>`、`HashMap<...>` 里的 `List<` / `Map<` 前面是单词字符，`\b` 不成立；`ImmutableList.copyOf` 也不匹配 `\b(?:List|Map|Set)\.copyOf\(`。结果是这两类字段既不被判为集合、也不被判为不可变初始化，`readonly_reasons` 静默放行——门禁全绿但判据没看见字段，日后退回可变实现同样抓不到。
- 当前形态：`GridNavMap` 3 个 `private final List<Boolean>` / `List<TriBlockDir>` 字段，构造器入参为 `List<Boolean>` / `List<TriBlockDir>`，经 `immutableBooleans` / `immutableTriBlocks` 归一化后 `List.copyOf` 赋值；`triCenterBlocked` 由构造期 `ArrayList` 填满后 `List.copyOf`。`AStarPathFinder` 3 个 `static final List<Integer>` 常量由 `List.of(...)` 初始化。`NavMapSnapshot`（`InBattlePojo`，基线里的 `readonly-snapshot` 目标）的 `byMapId` 由 `Map.copyOf` 初始化，`NavMapSnapshotService.get` 只做 `.get(mapId)`。
- 14 个 `new GridNavMap(` 测试构造点传的是 `List<Boolean>` / `List<TriBlockDir>`（多为 `new ArrayList<>(Collections.nCopies(...))`）。

## Goals / Non-Goals

**Goals:**

- 让"发布后只读"在字段类型上自证：读到 `ImmutableList<Boolean>` 无需追到构造器即可确认不可变。
- 补齐 `check_cross_scope_dependency.py` 的集合识别盲区，使 Guava 不可变集合被正确计入、常见可变实现被正确拦截，并以真红自测与语义锁锁定。
- 三处只读快照载体类型风格一致；现行规则文档与执行点措辞同步。
- 保持 14 个测试构造点零改动、既有 13 步门禁语义不变；两份基线各销 1 条（见 D7）。

**Non-Goals:**

- 不新增任何依赖、不改 pom、不动 Guava 版本。
- 不改 46 条待收口目标、不改 `GameUnit` 等 owner 线程独占可写运行态、不改 `UnitConfigManager` 等配置表的 HashMap 快照形态。
- 不改 `check_all.py` 步骤编号与其它门禁脚本，不放宽 J10 与既有 J1~J9 判据。
- 不改 `BattleSession`、不改协议 / 线格式、不新增 Spring 容器注解。
- 归档 change 的 `design.md` / `proposal.md` 按只增不改留档不动。

## Decisions

### D1：用 Guava `Immutable*` 而非继续 JDK 接口或自造包装

字段类型改为 `ImmutableList<Boolean>` / `ImmutableList<TriBlockDir>` / `ImmutableList<Integer>` / `ImmutableMap<Integer, GridNavMap>`；构造期用 `ImmutableList.copyOf` / `ImmutableList.of` / `ImmutableMap.copyOf`。

- 选 Guava：已是 compile 依赖、零新增成本；类型名直接表达不可变（可读性诉求）；`ImmutableList.copyOf` 与 `List.copyOf` 同样拒绝 null 元素并做防御性拷贝，语义等价；`ImmutableList` 无底层可变别名。
- 弃「继续 `List` + 靠注释/命名约定」：正是本次要解决的问题。
- 弃 `Collections.unmodifiableList` 只读视图：底层 `ArrayList` 一旦保留别名仍可写，不满足结构上不可变，且 J10 现行 How to apply 已明确 SHALL NOT 使用。
- 弃自造 `XxxSnapshot` 包装类：为一次表达需求引入新类型是过度设计，且违反 A10 一文件一主体的简洁取向。

### D2：构造器入参保留 `List` / `Map` 接口类型，字段用 `Immutable*`

`GridNavMap` 构造器签名仍为 `List<Boolean> staticBlocked, List<TriBlockDir> staticTriBlocks`；`immutableBooleans` / `immutableTriBlocks` 返回 `ImmutableList<...>`（内部归一化 `ArrayList` 后 `ImmutableList.copyOf`），`triCenterBlocked` 同样由构造期 `ArrayList` 转 `ImmutableList.copyOf`。

- 理由：14 个测试构造点传的是 `ArrayList` / `nCopies` 结果，保留接口入参使**测试零改动**、调用面不扩散；不可变性由字段类型与拷贝实现双重保证，入参仍可写不影响发布后只读。
- J2/J3 不涉及（类名后缀不变、契约不变）；`immutableBooleans` / `immutableTriBlocks` 返回类型变化属 P1 方法签名变更，见 D6。

### D3：三处只读快照一致改造

`GridNavMap`（3 字段 + import）、`AStarPathFinder`（3 个 `static final` 常量改 `ImmutableList.of(...)`，`NDX.get(i)` 等访问不变）、`NavMapSnapshot`（`byMapId` 改 `ImmutableMap<Integer, GridNavMap>` + `ImmutableMap.copyOf`）。

- `NavMapSnapshotService.get` / `size` 经 Lombok getter 拿 `ImmutableMap` 后调用 `.get` / `.size()`，语义不变。
- `AStarPathFinder` 的 `static final ImmutableList<Integer>` 属 J1 豁免的泛型容器，不会报静态常量违规。
- 弃「只改 `GridNavMap`」：三处同为"跨族共享只读快照"，类型风格不统一会让 J10 口径再次分裂。

### D4：扩展门禁判据并补真红

`check_cross_scope_dependency.py`：
- 集合字段识别改为按「大写开头的类型名 + 集合后缀」匹配，例如 `\b[A-Za-z_]\w*(?:List|Set|Map|Collection|Deque|Queue)\s*<`，使 `ImmutableList` / `ArrayList` / `HashMap` / `ImmutableMap` 都被计入，同时 SHALL NOT 把 `List` 之外的无关标识符误判为集合。
- 不可变初始化识别增加 `Immutable(?:List|Set|Map)\.(?:copyOf|of)\(`，与既有 `List.copyOf` / `Map.copyOf` / `Set.copyOf` / `List.of` / `Collections.unmodifiableXxx` / `Collections.nCopies` 并列。
- `--self-test` 增具名真红：`IMMUTABLE_LIST_RECOGNIZED_TRUE_RED`（`ImmutableList` + `ImmutableList.copyOf` 判只读）、`MUTABLE_ARRAYLIST_TRUE_RED`（`ArrayList` 字段且无不可变初始化报 `mutable-collection-field`）、`OLD_PREFIX_REGEX_TRUE_RED`（把集合识别改回旧正则后自测 FAIL）。
- `CrossScopeDependencyContractTest` 的 S4 断言增 `Immutable(?:List|Set|Map)` 与 `ImmutableList.copyOf` 锁定；新增 `scenarioS11` / `scenarioS12` 方法名带相同引用，与 delta spec 的 S11 / S12 对齐。

### D5：现行文档与执行点措辞同步

`openspec/config.yaml` 的 context / design / tasks rules 4 处、`.codebuddy/rules/BattleSession拆分开发规则.md` J10 表格行与 4.1.3 How to apply、`.codebuddy/rules/线程归属与零额外加锁规则.md` How to apply、`.codebuddy/workflows/change-review.js` 的 `cross-scope-di` 维度、4 个 agent 检查表、`openspec/architecture-principles.md` 检查项 21：把「`List.copyOf` / `Map.copyOf`」扩为「JDK `List.copyOf` / `Map.copyOf` 或 Guava `ImmutableList.copyOf` / `ImmutableMap.copyOf`」等并列措辞，SHALL NOT 删除既有 JDK 口径。归档的 change 文档冻结不动。

### D7：`NavMapSnapshot` 契约声明对齐（实施期发现的连锁）

`NavMapSnapshot` 声明 `InBattlePojo` 但位于 `move/astar/`（process 包），登记在
`thread_ownership_contract_scope_allowlist.txt:28`，该基线规则是「已登记文件一旦被改动，
SHALL 对齐契约声明并销项」。本轮改其字段类型后第 3 步报 `CONTRACT_SCOPE_CHANGED`，
且 `BattleLayerContractTest.batchC2DtosShallBeCleanAndUnregistered` 硬断言它仍被
`InBattlePojo` 扫描到。经用户确认按门禁要求对齐：

- `InBattlePojo` → `ProcessPojo`（更符合进程级只读快照角色），Javadoc 的 `Map#copyOf` 同步改为 `ImmutableMap#copyOf`。
- `BattleLayerContractTest` 的 `batchC2` 列表由 4 个 DTO 改为 3 个，就近 service 语义断言保留。
- 销 `thread_ownership_contract_scope_allowlist.txt` 1 条（27→26）与
  `cross_scope_dependency_allowlist.txt` 1 条（47→46）；`NavMapManager` / `NavMapSnapshot` /
  `GridNavMap` 三个 Process 族类型之间的引用不再计为跨族，实测 `refs=157 targets=54`。
- 弃「加 `adapter` 标记绕过」：那是「调用方适配期」例外，本次是字段类型改造，属误用。

### D6：结构变更与发布方式

字段类型、`immutableBooleans` / `immutableTriBlocks` 返回类型、`NavMapSnapshot#getByMapId` 返回类型变化属 P1 结构变更，按 `JVM热更友好编码规范` 3.2 走停服更新；`HOTSWAP_PATCH_MODE=1` 下 SHALL 被 `check_hotswap_structural_diff.py` 阻断。日常开发不受限，不改 `implements` / 继承结构、不增删字段。

## Architecture Principles Compliance

| 检查项 | 触及 | 说明 |
|---|---|---|
| 1 SRP | 否 | 只读快照仍由自身结构承担不可变性，判据仍集中在独立脚本 |
| 2 OCP | 是 | 通过扩展判据正则与规则措辞支持新集合实现，既有 13 步门禁与基线语义一字不改（计数按 D7 连锁销项） |
| 3 LSP | 否 | 无继承体系变化；`ImmutableList` 实现 `List`，调用面语义等价 |
| 4 DIP | 否 | 不新增接口 / 实现关系；字段依赖的是第三方具体不可变类型，非本项目层次抽象 |
| 5 ISP | 否 | 不新增或修改契约接口 |
| 6 LoD | 否 | 不新增跨层访问 |
| 7 CARP | 否 | 无继承 / 组合关系调整 |
| 8 A1 | 否 | 不触碰 `BattleSession`，不新增线程门禁模板 |
| 9 A2 | 否 | 不新增手写单例 / `getInstance()` / Spring 注解；Guava 是库类型，不是进程级业务单例 |
| 10 A3 | 否 | 不起虚拟线程 |
| 11 A4 | 否 | 不改服务发现，不加静态兜底 |
| 12 A5 | 否 | 不改消息路由归属 |
| 13 A6 | 否 | 无 C++ 语义移植 |
| 14 A7 | 否 | 不触碰 ID 生成与下发 |
| 15 A8 | 否 | 不改线格式与序列化 |
| 16 A9 | 否 | 不写 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 | 是 | 改动 3 个既有 Java 文件仍一文件一主体；新增 import 无 lambda / 方法引用 / 匿名类 / switch |
| 18 A10 | 是 | 字段与方法返回类型变化属 P1，见 D6，走停服更新 |
| 19 A10/4.1.2、4.1.3 | 是 | J10 扩口径；`static final ImmutableList` 属 J1 泛型容器豁免，J2/J3 契约与后缀不变，J4~J9 不受影响 |
| 20 规模规范 | 是 | 3 个文件均远小于 2000 / 200 有效行，验证含 `check_java_size.py --all` |
| 21 跨契约族 J10 | 是 | 判据识别范围扩展后，8 个已只读目标仍判只读、待收口目标计数随 D7 契约对齐由 47 降至 46 |

## Risks / Trade-offs

- [Guava 版本 33.0.0-jre 的 `ImmutableList.copyOf` 与 `List.copyOf` 对 null 元素行为一致但异常类型不同] → 构造期已逐元素归一化（null→`false` / `TriBlockDir.NONE`），生产路径不会传 null 元素；定向回归覆盖 tri-block 全 NONE 与全方向两类构造。
- [`ImmutableList.copyOf` 对已是 `ImmutableList` 的入参返回同一实例] → 该实例本身不可变，不产生共享可变别名，安全。
- [`NavMapSnapshot` 契约对齐牵动两份基线与既有语义锁测试] → 按 D7 一次性销项并实测 `check_all.py` 全 14 步；归档的 change 文档不动。
- [集合识别正则放宽后可能把 `BattleMap` / `SomeListHolder` 之类非集合类型误判为集合字段] → 正则限定「集合后缀 + `<`」的泛型形态；`--self-test` 增同族绿例，且 `readonly_reasons` 只在字段 `final` 且类内无不可变初始化时才报 `mutable-collection-field`，误报面可控。
- [字段类型变化会让 `check_hotswap_structural_diff.py` 在日常 report 模式列出 P1] → 预期行为，日常停服更新不受限；patch 模式下阻断并改为停服更新。
- [规则措辞同步遗漏某处执行点] → 语义锁 `CrossScopeDependencyContractTest` 的 S9 断言覆盖 `check_all.py`、`config.yaml`、change-review、规则文档；任务逐处列出 6 类执行点并复核。
- [归档 change 的 design 仍写 `List.copyOf`，与现行实现不一致] → 按「归档历史文字冻结不改」约定只增不改留档，现行口径以规则文档、config.yaml 与主 spec 为准。

## Migration Plan

1. 先扩门禁判据、真红自测与语义锁断言，此时代码仍是 JDK 集合，判据应把 `List<...>` 正确计入并保持绿灯。
2. 改造 3 个 Java 文件的字段类型与构造期拷贝，构造器入参不变，测试构造点零改动。
3. 同步现行规则文档与 6 类执行点措辞。
4. 跑定向回归与 `check_all.py` 全 14 步；`openspec validate --changes --strict` 与 `--specs` 通过。
5. 本地 commit（不 push）。
6. 回滚：单 commit 可逆，无数据迁移、无持久化格式变化；Guava 依赖本就存在，无需回退 pom。
