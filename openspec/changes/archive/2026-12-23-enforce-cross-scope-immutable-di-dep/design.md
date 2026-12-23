# Design

## Context

见 `proposal.md` 的 Why。当前状态与约束（均为本轮全库实测）：

- `check_all.py` 共 13 步，其中第 3 步 `check_thread_ownership_no_lock.py` 只枚举并发保护 API 并交叉校验「自身契约族 vs 包路径」；第 4 步 `check_di_contract_coverage.py` 只按 DI 构造点判契约覆盖；第 11 步 `check_layer_hygiene.py` 的 J5 只管 pojo/dao 层的无契约窄接口、J9 只管 `BattleSession` 字段；第 13 步 `check_cross_thread_dispatch.py` 只扫四个投递调用点。没有任何判据读取「字段 / 构造参数的目标类型属于哪个契约族」。
- 全库 1297 个顶层类型，按契约族：`Process` 155、`TcpSession` 5、`InBattle` 207、无契约 930。跨族 DI 引用 160 处（字段 93、构造参数 67，含泛型参数内层类型展开），方向 `InBattle→Process` 109、`Process→InBattle` 41、`TcpSession→Process` 10；唯一目标类型 55 个，其中 8 个已发布后只读，基线登记 47 个待收口目标。
- 55 个目标里改造前持有裸数组字段的仅 3 个共 10 个字段：`GridNavMap` 3 个、`GameUnit` 4 个、`AStarPathFinder` 3 个。全库 `src/main/java` 裸数组字段共 82 个，其余多为 `common/config/cs/` 的 msgpack 配置 DTO 与网络字节数组，不在本判据范围内。
- `GridNavMap` 的共享链路：`NavMapManager`（`ProcessService`，`@Provides @Singleton`）构造期加载全部 `.map` 后用 `NavMapSnapshot`（`Map.copyOf`）发布不可变快照 → `BattleMapNpcManager#loadMapData` 取 `getNavMap(mapId)` → `space.setNavMap` → `BattleUnitSpaceLookupImpl.navMap` → `GameUnitWriteDao.setNavMap(unit, map)` → `UnitMovementState.navMap`。这是「进程级只读快照按引用广播给多条 battle 线程」，与 `线程归属与零额外加锁规则` 规则 3 第 4 类基线及 `UnitConfigManager` 首个销项样板同构。
- `GameUnit` 的 4 个数组**不是**只读快照：`BattleUnitBehaviorService.java:72-87` 的 `recordDamageTakenForRobotAi` / `clearRecentDamageTakenRecords` 经 Lombok getter 直接写 `unit.getHurtTimesMillis()[idx]` 等，是 battle owner 线程独占的可写环形缓冲。它进入跨族清单只是因为契约作用域错位的存量（声明 `InBattlePojo` 却被 process 包类持有），与 `GridNavMap` 的情形本质不同。
- `AStarPathFinder` 的 `NDX` / `NDY` / `NCOST` 是 `static final` 常量数组，只有三处只读下标访问（`AStarPathFinder.java:105-115`）。

## Goals / Non-Goals

**Goals:**

- 让「跨族引用的目标是否发布后只读」成为结构性、可回归、有真红自测的全库判据，而不是只看 `final`。
- 把 160 处存量依赖变成可查询、只减不增、可逐批销项的清单；本轮不要求清零。
- 让进程级只读快照类型在结构上真正不可变，且查询语义逐点不变。
- 让规范条款有至少五处强制执行点（门禁步骤、规则文档、config、评审工作流、agent 检查表）。

**Non-Goals:**

- 不收口 160 处存量中的其余 45 个目标类型，不改动 `MapFileNavMapLoader` 之外的进程级配置表，不销项 `thread_ownership_contract_scope_allowlist.txt` 的 27 条错位存量。
- 不改 82 个全库裸数组字段中不属于本判据范围的配置 DTO / 网络字节数组。
- 不把 `GameUnit` 的环形缓冲改成不可变集合，不删除其字段或 dao 具名更新入口。
- 不改 `BattleSession`、不改协议 / 线格式、不引入 Spring 容器注解、不放宽任何既有 J1~J9 判据与基线语义。

## Decisions

### D1：用 `List.copyOf` 构造期防御性拷贝，而非 `Collections.unmodifiableList` 或并发容器

`GridNavMap` 三个字段改成 `List<Boolean>` / `List<TriBlockDir>`；构造器接收 `List`，先做长度校验，再把入参逐元素归一化（null 折为 `false` / `TriBlockDir.NONE`）拷入新 `ArrayList`，最后 `List.copyOf` 赋给 `final` 字段。`triCenterBlocked` 同样先构造完整 `ArrayList` 再 `List.copyOf`。`null` 入参仍表示"无阻挡"，与既有 `staticBlocked != null` 分支语义一致。

- 选 `List.copyOf`：返回 JDK immutable collection，无底层可变别名，多 battle 线程只读共享天然安全发布；`check_thread_ownership_no_lock.py` 的 `API_PATTERN` 不含它。
- 弃 `Collections.unmodifiableList`：只是只读视图，底层 `ArrayList` 一旦保留别名仍可写，不满足「结构上不可变」；且需额外论证别名不外泄。
- 弃 `CopyOnWriteArrayList` 等并发容器：`线程归属与零额外加锁规则` 规则 1 明令禁用，且会给只读查询引入写时复制开销。

归一化是必要的：`List.copyOf` 拒绝 null 元素，而 `GridNavMap` 既有 `dir == null || dir == NONE` 与 `getStaticTriBlockDir` 的 null→NONE 兼容语义；逐元素归一化后行为等价，且所有查询方法从 `field[idx]` 改为 `field.get(idx)`，自动拆箱安全。

### D2：`AStarPathFinder` 三个常量数组改 `List.of`，`GameUnit` 四个数组保持数组

`AStarPathFinder` 是 `final class` + `ProcessService`，三个 `static final int[]` 只有只读下标访问，改成 `List.of(...)` 后成为不可变常量，J1 对集合 / 泛型容器豁免，不违规。`GameUnit` 的四个数组有生产写入点且由 battle owner 线程独占，改成不可变集合会破坏 `recordDamageTakenForRobotAi`；按 S5 在清单中标注为「owner 线程独占可写运行态、不适用不可变化」。

- 备选（已弃）：把 `GameUnit` 四数组改成 `Collections.nCopies` 不可变 List 并同步改注释。这会堵死环形缓冲语义、违背 A6 完整移植，且注释明确写着读写在 battle owner 线程内完成。

### D3：新增独立门禁脚本，不扩 `check_layer_hygiene.py`

新增 `scripts/ci/check_cross_scope_dependency.py`（Python，跨平台，符合 `脚本优先跨平台语言`），独立基线 `cross_scope_dependency_allowlist.txt`，接入 `check_all.py` 第 14 步。

- 理由：J1~J9 是「声明契约的类自身形态卫生」，本判据是「跨契约族的依赖边 + 被引用类型的只读性」，属于不同关注点；混进 `check_layer_hygiene.py` 会让纯全量硬门禁脚本重新读基线，破坏 `LayerHygieneContractTest` 锁定的「无基线文件、无基线读取、无销项分支」形态。
- 判据口径：从去注释后的源码解析顶层类型声明、`implements` 契约族（含 `extends` 继承链）、字段类型与构造器参数类型；以契约族而非包路径判定跨族（与用户问题口径一致），`scope_of()` 式的包路径只作交叉统计，不作违规依据。字段解析 SHALL 支持泛型类型（现有 `parse_field` 跳过含 `<>` 的类型，不能复用）。
- 只读性判据（结构性、保守）：`final` 类 / `enum` / `record`、全部实例字段 `final`、无裸数组字段、无「非 `copyOf` / `unmodifiableXxx` / `of` / `nCopies` 初始化」的集合字段、无 `public void` 方法与 `set*`/`add*`/`put*`/`remove*`/`clear*`/`update*`/`bind*`/`attach*`/`register*` 形态写入方法。这是词法保守检测，不是完整 Java 解析器，误报按项目惯例补例外并同步脚本，不放宽门禁。

### D4：基线按目标类型登记计数，而非逐条登记 160 处引用

格式 `<目标类型>|<实测引用数>|<裸数组字段数>|<分类>|<说明>`，47 条。

- 违规判据：`UNDECLARED_CROSS_SCOPE_TARGET`（新目标）、`REFS_INCREASE` 与 `ARRAY_FIELDS_INCREASE`（计数抬高）、`STALE`（已无引用）、`STALE_COUNTS`（实测少于登记须下调）、`READONLY_TARGET_REGISTERED`（已达成发布后只读须销项）、`VIOLATION CROSS_SCOPE_MUTABLE_TARGET`（登记为只读快照分类的目标仍持有裸数组字段）。
- 只减不增语义由「实测 > 登记即违规」+「实测 < 登记须下调」+「只读化即销项」三者共同保证，与 `cross_thread_dispatch_allowlist.txt` 的 `calls` 口径一致。
- 本轮 `GridNavMap` 与 `AStarPathFinder` 改造后从基线销项，`GameUnit` 因非只读留在基线并标注分类，其余 45 个目标登记为待收口。
- 弃「逐条登记 142 处引用」：条目粒度太细、STALE 判定依赖持有者文件名，可读性差且不利于按目标类型分批收口。

### D5：执行点与文档同步

`check_all.py` 步骤编号改为 `[1/14]`…`[14/14]`，新增第 14 步；`BattleSession拆分开发规则.md` 4.1.2 增 J10 条款（或独立判据小节）；`openspec/config.yaml` 的 context 与 design/tasks rules 增注入；`.codebuddy/workflows/change-review.js` 增 `cross-scope-di` 评审维度；`architecture-reviewer` / `rule-compliance-reviewer` / `java-implementer` / `hotswap-reviewer` 四个 agent 检查表增检查项；`openspec/architecture-principles.md` 检查项增一条。新增语义锁测试锁定接线与判据形态（项目惯例：`*ContractTest`）。

### D6：结构变更与发布方式

`GridNavMap` 字段类型、构造器签名与 `MapFileNavMapLoader` 的派生函数签名变化属 P1 结构变更，按 `JVM热更友好编码规范` 3.2，本次发布 SHALL 走停服更新；`HOTSWAP_PATCH_MODE=1` 下应被 `check_hotswap_structural_diff.py` 阻断。日常开发不受限，不改 `implements` / 继承结构。

## Architecture Principles Compliance

| 检查项 | 触及 | 说明 |
|---|---|---|
| 1 SRP | 是 | 只读快照的不可变性由 `GridNavMap` 自身结构承担；跨族依赖判据独立成脚本，不塞进 `check_layer_hygiene.py` |
| 2 OCP | 是 | 新判据通过新增脚本与基线扩展，既有 13 步门禁判据与基线语义一字不改 |
| 3 LSP | 否 | 无继承体系变化，无子类替换语义变化 |
| 4 DIP | 否 | 不新增接口 / 实现关系；只读集合是 JDK 值类型，不改变注入抽象 |
| 5 ISP | 否 | 不新增或修改契约接口；四层契约仍为空标记接口 |
| 6 LoD | 是 | 本 change 正是把「不必要的跨层 / 跨族访问」变成可判定判据，但不禁止已论证的进程级只读快照共享 |
| 7 CARP | 否 | 无继承 / 组合关系调整 |
| 8 A1 | 否 | 不触碰 `BattleSession`，不新增线程门禁模板 |
| 9 A2 | 否 | 不新增手写单例 / `getInstance()` / Spring 注解；`NavMapManager` 仍由 `@Provides @Singleton` 提供 |
| 10 A3 | 否 | 不起虚拟线程，不涉及 `VirtualExecutors` |
| 11 A4 | 否 | 不改服务发现，不加静态兜底 |
| 12 A5 | 否 | 不改消息路由归属 |
| 13 A6 | 是 | 不改 C++ 移植语义；`GameUnit` 环形缓冲按实测生产写入点保留，不照抄成不可变死结构 |
| 14 A7 | 否 | 不触碰 ID 生成与下发 |
| 15 A8 | 否 | 不改线格式与序列化 |
| 16 A9 | 否 | 不写 `cpp_lastwar` / `unity_lastwar`；仅只读检索 |
| 17 A10 | 是 | 新增 Python 脚本与 1 个测试类，不新增 Java 业务类；改动的 Java 文件仍一文件一主体，无嵌套类型 / lambda / 方法引用 / switch |
| 18 A10 | 是 | `GridNavMap` 字段与构造器签名变化属 P1；见 D6，走停服更新 |
| 19 A10/4.1.2 | 是 | 新增 J10 判据；既有 J1~J9 不受影响：`List.copyOf` 集合字段不触发 J1（容器豁免），`GridNavMap` 仍只声明 `ProcessDao` 一个契约（J2/J3），不加 transient（J4）、不持有无契约窄接口（J5）、不涉实体引用 / setter（J6/J7）、不是 Utils（J8）、不持有 `BattleSession`（J9） |
| 20 规模规范 | 是 | 改动的 Java 文件均远小于 2000 / 200 有效行；验证含 `check_java_size.py --all` |

## Risks / Trade-offs

- [静态词法判据会漏报折行字段声明 / 深层泛型] → 与项目既有门禁同口径（保守检测）；`--self-test` 锁定核心判据，误报补例外并同步脚本，SHALL NOT 放宽门禁。
- [`List.copyOf` 拒绝 null 元素，与既有 null→NONE 兼容语义有差异] → 构造期逐元素归一化，语义等价；定向测试覆盖 tri-block 全 NONE / null 两类构造。
- [数组改 List 后 14 处测试构造点需同步，且 `boolean[]` 与 `List<Boolean>` 的装箱开销进入寻路热路径] → 只读查询走 `List.get`，构造期一次性装箱；验收用既有 `NavigationServiceTest` / `TriBlockAStarApproximationTest` 等定向回归比对行为，不做性能基准（无 JMH 基线）。
- [47 条基线较大，可能被当作永久后门] → 只减不增计数 + `READONLY_TARGET_REGISTERED` / `STALE` 强制销项 + 评审维度检查项，与 `thread_ownership_allowlist.txt` 87 条逐批销项先例一致。
- [本轮销项后若有人把 `GridNavMap` 退回数组] → 新目标未登记即 `UNDECLARED_CROSS_SCOPE_TARGET`，且裸数组字段触发 `CROSS_SCOPE_MUTABLE_TARGET`；语义锁测试锁定接线。
- [改造 `GridNavMap` 构造器签名会影响 `GridNavMapFactory` 与 `NavMapFallbackCoverageTest` 的反射调用] → 任务中列出全部 14 个 `new GridNavMap(` 构造点与 1 处 `invokeLoadFromFile` 反射，逐点复核。

## Migration Plan

1. 先落门禁脚本、基线、语义锁测试与执行点（`check_all.py` 第 14 步），此时基线登记改造前的 160 处 / 55 目标 / 10 个裸数组字段，门禁全绿。
2. 改造 `GridNavMap` 与 `AStarPathFinder`，同步 `MapFileNavMapLoader`、`GridNavMapFactory` 与全部测试构造点；`GameUnit` 四数组仅登记分类、不改代码。
3. 跑定向测试与 `check_all.py` 全 14 步；按实测下调基线计数并销掉已只读化的目标类型条目。
4. 产出 `--report` 全量清单作为本轮交付物；本地 commit（不 push）。
5. 回滚：基线为纯文本、脚本独立成步，回退 commit 即恢复 13 步门禁；`GridNavMap` 的字段类型变更随停服更新一起回滚，无数据迁移、无持久化格式变化。
