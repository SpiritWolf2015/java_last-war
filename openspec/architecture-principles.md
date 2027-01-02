# 架构设计原则 (Architecture Design Principles)

> 本文档作为代码设计与架构决策的指导原则。所有新增代码、重构和代码评审均应参照以下原则执行。
>
> 本文档**不是装饰性文档**，已在三处被强制执行（2026-10-29 接入）：
> 1. `openspec/config.yaml` 的 `context` / `rules` —— `openspec propose` / `apply` 生成 proposal 与 design 时作为约束注入；
> 2. `.codebuddy/workflows/change-review.js` 的 `architecture-principles` 评审维度；
> 3. `.codebuddy/agents/architecture-reviewer.md` —— 按本文检查表逐条核对的只读评审员。
>
> 与 `.codebuddy/rules/` 的关系：`.codebuddy/rules/` 是**可执行细则**（含 Why 与操作步骤），
> 本文是**原则层**（说明为什么、以及评审时如何判定）。两者冲突时以 `.codebuddy/rules/` 为准，
> 但本文覆盖的通用设计问题仍按本文判定。

---

## 1. 单一职责原则 (SRP - Single Responsibility Principle)

**定义**：一个类或模块应该有且只有一个引起它变化的原因。

**实践要求**：
- 每个类只负责一项职责，避免"上帝类"（God Class）
- 当一个类承担了多个不相关的功能时，必须进行拆分
- 方法应只做一件事，方法名应能准确描述其唯一职责

**违反信号**：
- 类名中出现 `Manager`、`Handler`、`Processor` 等泛化命名且代码量庞大
- 修改一个功能时需要同时改动该类中不相关的代码
- 类的成员变量分属不同的业务领域

---

## 2. 开闭原则 (OCP - Open/Closed Principle)

**定义**：软件实体（类、模块、函数等）应对扩展开放，对修改关闭。

**实践要求**：
- 新增功能时，优先通过扩展（继承、实现接口、组合）来实现，而非修改已有代码
- 使用策略模式、模板方法模式等设计模式来预留扩展点
- 配置化、插件化优于硬编码分支逻辑

**违反信号**：
- 每次新增功能都需要在原有类中添加 `if-else` / `switch-case` 分支
- 新功能的引入导致已有单元测试失败
- 修改一处功能导致多处不相关的代码需要联动修改

---

## 3. 里氏替换原则 (LSP - Liskov Substitution Principle)

**定义**：子类对象必须能够替换掉所有父类对象，且不影响程序的正确性。

**实践要求**：
- 子类不应改变父类方法的预期行为（前置条件不能加强，后置条件不能削弱）
- 子类可以扩展父类的功能，但不能改变父类原有的功能语义
- 避免在子类中抛出父类未声明的异常

**违反信号**：
- 子类重写了父类方法后，调用方需要通过 `instanceof` 判断具体类型
- 子类的某个方法实现为空或直接抛出 `UnsupportedOperationException`
- 使用父类引用调用方法时，行为与预期不一致

---

## 4. 依赖倒置原则 (DIP - Dependency Inversion Principle)

**定义**：要依赖于抽象（接口或抽象类），不要依赖于具体实现。

**实践要求**：
- 高层模块不应依赖低层模块，两者都应依赖抽象
- 抽象不应依赖细节，细节应依赖抽象
- 通过依赖注入（构造器注入、方法注入）传递依赖，而非内部直接实例化

**违反信号**：
- 高层业务逻辑类中直接 `new` 低层实现类
- 模块之间通过具体类而非接口进行交互
- 替换一个底层组件时需要修改大量上层代码

---

## 5. 接口隔离原则 (ISP - Interface Segregation Principle)

**定义**：不应强迫客户端依赖它们不使用的方法，应将大接口拆分为更小、更具体的接口。

**实践要求**：
- 接口应按角色/用途拆分，保持精简，每个接口只服务于一类客户端
- 一个类可以实现多个小接口，而非一个臃肿的大接口
- 客户端只需知道与其相关的方法

**违反信号**：
- 实现类中存在大量空方法实现或 `throw new UnsupportedOperationException()`
- 接口中方法数量过多（通常超过 5-7 个应考虑拆分）
- 不同的调用方只使用接口中少数几个不重叠的方法

---

## 6. 迪米特法则 (LoD - Law of Demeter)

**定义**：也称"最少知道原则"，一个对象应当对其他对象有尽可能少的了解，降低类间耦合。

**实践要求**：
- 只与直接的朋友通信（成员变量、方法参数、方法返回值、自身创建的对象）
- 避免链式调用穿透多层对象（如 `a.getB().getC().doSomething()`）
- 通过封装中间方法来隐藏内部结构

**违反信号**：
- 代码中出现多层 `.get().get().get()` 链式调用
- 一个类需要了解其依赖对象的内部结构才能完成工作
- 修改一个类的内部结构导致大量不直接依赖它的类需要修改

---

## 7. 组合/聚合复用原则 (CARP - Composite/Aggregate Reuse Principle)

**定义**：尽量使用组合或聚合，少用继承来达到复用的目的。

**实践要求**：
- 优先使用"Has-A"（组合）而非"Is-A"（继承）关系来复用代码
- 继承仅用于表达真正的类型层次关系（"是一种"的语义）
- 通过将功能委托给组合对象来实现代码复用

**违反信号**：
- 继承层次过深（通常超过 3 层应审视合理性）
- 子类只为复用父类的少量方法而继承，而非真正的类型关系
- 父类修改后频繁导致子类行为异常（脆弱基类问题）

---

## 8. 项目级架构约束（本项目硬红线）

以下条目是上述原则在本仓库的**具体落地形态**。它们是评审时的判定依据，
"历史代码就这样"、"C++ 原件就这么写"不构成豁免理由（C++ 是移植来源，不是规范来源）。

**A1 · 线程边界与职责边界不得下沉**（SRP）
`BattleSession` 只承担线程边界、系统装配、phase 编排与 facade 转发；
业务状态容器、核心算法、长链路分支一律下沉到 `battle/world|system|model|service`。
细则：`.codebuddy/rules/BattleSession拆分开发规则.md`

**A2 · 进程级业务单例只由编译期 DI 图持有**（DIP）
禁止 `private static final X INSTANCE` + `getInstance()`；进程内一份的**业务**类一律由编译期 DI 图
根组件构造并持有，使用方经构造器注入取得，SHALL NOT 从运行时容器按类型反查。
工程**不依赖 Spring Boot**：启动配置由 XML（复制自 C++ `conf/` 的服务器级 XML + 各模块
`ServerConfig.xml`，经 `common/config/CfgXml` 读取）在构造期读一次后经构造器注入；装配由编译期
DI 图承担，入口是各模块手写 `main()`，不经过 `SpringApplication.run`。新增/修改代码 SHALL NOT
引入 Spring 容器注解（`@Value` / `@Autowired` / `@Bean` / `@Configuration` / `@Component` /
`@Service` / `@PostConstruct` / `@PreDestroy`）或容器反查，SHALL NOT 向图传入 `ApplicationContext`。
存量 Spring 用法已由 change `remove-spring-boot`（6 批）清理完毕，classpath 零 `org.springframework`；运行时装配接线与生命周期显式 `init()` / `close()` 回调按该 change 决策 15.6 留后续，`jakarta.annotation` 生命周期注解按 Q2 口径保留。
服务发现仍走原生 `NamingService`、语义不变（见 A4）。
禁止为"少改调用点"保留 `getInstance()` 过渡桥接或容器反查桥接（两套入口会互相打架）。
**战斗级单例同理**：`InBattleController` / `InBattleService` / `InBattleDao` 三类实例 SHALL 由每场战斗的
`@BattleScope` 子组件构造并经构造器注入，SHALL NOT 由 `new` 产生、SHALL NOT 经手写装配器构造；
门禁按被构造类型的契约族判定，值对象 / POJO / JDK 类型的运行期创建不受约束。
细则：`.codebuddy/rules/禁止手写进程级单例.md`、`openspec/changes/2026-12-16-battle-single-track-di/design.md`

**A3 · 异步与并发统一走 `VirtualExecutors`**（可观测性 > 便利性）
业务代码禁止 `Thread.ofVirtual()` / `startVirtualThread`；必须带业务语义名、异常兜底与关闭路径。
细则：`.codebuddy/rules/虚拟线程使用规则.md`

**A4 · 服务发现只认 Nacos，禁止本地兜底**（DIP）
不得为了"对齐 C++ 的静态配置"或"方便本地调试"而增加静态 host/port 回退、缩短注册等待、
或在 `spring.cloud.nacos.discovery.enabled=false` 时静默降级。缺依赖要**显式失败**。
依据：`docs/topics/nacos/01-服务发现-Nacos集成.md`

**A5 · 共享实例/连接的路由必须唯一归属**（OCP + 确定性）
共用 `ServerSession` / 共用连接的消息路由，必须按 `(namespace, msgId)` 判定唯一归属；
归属有歧义时**报错**，不得采用"首个认领者"责任链，避免消息被误投到其它服务。
依据：`openspec/specs/message-peer-routing/spec.md`

**A6 · 移植以完整复刻 C++ 语义为目标**（正确性 > 一切）
不接受"最小可验证闭环"式移植；同时禁止把 C++ 侧查不到调用点的死代码照抄过来。
移植收尾必须回写 `docs/cppToJava/servers/scene/`。
细则：`.codebuddy/rules/移植文档沉淀规则.md`

**A7 · 对外下发的实体 GUID 必须与客户端实体标识一致（对齐 C++）**
battle 内 ID 一律对齐 C++ `CSSBattle`：静态建筑的 objguid 就是地图配置的 `objIdx`，
动态单位是 battle 内递增序号（起点 `MiniBattleObjNum`，必须大于静态 objIdx 最大值），
效果实例 ID 是另一个独立的 battle 内 INT32 序号。

因此**内部值与对外下发值相同**，不再需要「剥离高位」的转换层：任何把 `battleId`
或其它跨战斗前缀编码进 objguid 的做法都 SHALL NOT——既会撞 long 符号位（曾导致整个
世界 units=0），也会让客户端按 `objIdx` 建好的建筑实体再建一份（双模型 / 丢表现）。
依据：`openspec/specs/battle-object-id-allocation/spec.md`

**A8 · 协议与序列化格式按既有契约，不自行升级**
CS↔SS 配置下发走 msgpack 且锁 0.9.8；客户端↔服务器与服务器↔服务器两种线格式不得混用
（前者是小端 LengthField 帧 + `[msgId][payload]`，后者是 `ServerMessage` 包装）。
依据：`openspec/specs/cs-ss-config-sync/spec.md`

**A9 · 外部源码只读**（可信源保护）
`cpp_lastwar` 与 `unity_lastwar` 只可读不可写，不受本仓库 Git 管理，误写无法回滚。
引用一律用绝对路径。细则：`CODEBUDDY.md`

**A10 · JVM 热更友好结构**（发布形态约束）
Java 源码 SHALL 一个 `.java` 文件只声明一个顶层类型，SHALL NOT 声明嵌套类型、
匿名内部类、lambda / 方法引用与任何 `switch` 语法——这些语法糖会生成 `Outer$Inner`、
`lambda$xxx$N` 合成方法与 `$SwitchMap$` 映射内部类，使 retransform 失败或静默错乱。
增删方法/字段/接口、枚举值增删、`extends`/`implements` 变更 SHALL 仅随停服更新发布，
patch 发布前 SHALL 经 diff 审查阻断。细则：`.codebuddy/rules/JVM热更友好编码规范.md`；
执行点：`scripts/ci/check_hotswap_shape.py`、`check_hotswap_structural_diff.py`、
`.codebuddy/agents/hotswap-reviewer.md` 与 `change-review.js` 的 hotswap 维度。
存量形态违规已全量清零，门禁现为 --all 全量硬门禁，见规则文档第 5 节。

四层架构卫生（J1~J5：静态常量归位、契约声明覆盖、类名后缀一致、无序列化语义的
`transient`）是独立于热更的源码形态约束，SHALL 由 `scripts/ci/check_layer_hygiene.py`
作为 `check_all.py` 第 11 步全量强制，细则见
`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.2。

Java 源文件规模（单个类 SHALL NOT 超过 2000 有效行、单个方法 SHALL NOT 超过 200 有效行，
有效行只剔除注释与空行）是另一项独立的源码形态约束，SHALL 由
`scripts/ci/check_java_size.py` 作为 `check_all.py` 第 12 步全量强制，细则见
`.codebuddy/rules/Java源文件规模规范.md`。

---

## 原则应用优先级

在实际开发中，当原则之间产生冲突时，参考以下优先级：

1. **正确性** > 所有原则（代码首先要能正确运行）
2. **可读性** > 过度抽象（不要为了原则而原则）
3. **项目级架构约束（A1-A10）** ≈ **SRP** ≈ **OCP** > **DIP** > **ISP** > **LSP** > **LoD** > **CARP**

> ⚠️ 这些原则是指导方针而非教条。在性能敏感、代码量极小或原型验证等场景下，可以适度放宽，
> 但需在代码注释中说明原因；**A1-A10 中的 A4 / A5 / A9 为绝对红线，任何场景不得放宽**。

---

## 代码评审检查清单

## 代码评审检查清单

在 Code Review 时，可对照以下问题快速检查：

| # | 检查项 | 对应原则 |
|---|--------|---------|
| 1 | 这个类/方法是否只做一件事？ | SRP |
| 2 | 新增功能是通过扩展还是修改实现的？ | OCP |
| 3 | 子类是否可以安全替换父类？ | LSP |
| 4 | 依赖的是接口还是具体实现？ | DIP |
| 5 | 接口是否足够精简？ | ISP |
| 6 | 是否存在不必要的跨层访问？ | LoD |
| 7 | 继承关系是否合理，能否用组合替代？ | CARP |

### 项目级约束检查清单

| # | 检查项 | 对应约束 |
|---|--------|---------|
| 8 | `BattleSession` 是否只加了门禁与单行委托，没有塞业务实现？ | A1 |
| 9 | 业务单例是否由编译期 DI 图单一入口持有？战斗内 controller/service/dao 是否由 `@BattleScope` 图构造并注入、未出现 `new` 这三类契约实例或手写装配器？是否新增 `static INSTANCE` / `getInstance()` / 容器反查桥接，或残留 Spring 容器注解（`@Autowired` / `@Bean` / `@Value` / `@Component` 等）与 Spring Boot 启动壳？配置是否只在构造期从 XML 读取？ | A2 |
| 10 | 起虚拟线程是否走 `VirtualExecutors` 且带业务名与异常兜底？ | A3 |
| 11 | 是否为服务发现/配置缺失加了静态兜底或静默降级？ | A4 |
| 12 | 共享连接的路由是否按 `(namespace, msgId)` 判唯一归属，歧义是否报错？ | A5 |
| 13 | 移植是否完整复刻语义，且没有照抄无调用点的死代码？ | A6 |
| 14 | battle 内 ID 是否对齐 C++（建筑=配置 `objIdx`、动态=战斗内序号、effectId=独立 INT32），且对外下发值与内部值一致、不含 `battleId` 前缀？ | A7 |
| 15 | 序列化格式/线格式是否与既有契约一致（msgpack 0.9.8、两种线格式不混用）？ | A8 |
| 16 | 是否触碰了 `cpp_lastwar` / `unity_lastwar` 以外的只读源码？ | A9 |
| 17 | 新增/修改的 Java 文件是否一文件一主体，未引入嵌套类型、匿名内部类、lambda / 方法引用、`switch` 语法？ | A10 |
| 18 | 变更是否引入 P1/P5/P6 结构变更（增删方法/字段/接口、枚举值增删、`extends`/`implements` 变更）？本次若走 patch 发布是否已被 diff 审查阻断并改为停服更新？ | A10 |
| 19 | 四层架构卫生 J1~J9 是否合规：声明契约的类是否仍混排 `static final` 常量（应迁 `XxxConsts`）、带四层后缀的业务类是否声明恰好一个契约、类名后缀是否与契约层次一致、无 `Serializable` 语义是否仍写 `transient`、声明 `InBattleEntity` 的类是否只以基本类型主键做跨实体引用（J6）、controller/service 源码是否未出现实体 setter 调用且状态变更走 dao 具名更新入口（J7）、`*Utils` 是否只承载与游戏业务逻辑无关的通用工具且业务 Utils 已归位四层（J8 为纯全量硬门禁，无基线文件、无销项分支，注入业务 `*Utils` 即报 VIOLATION）、声明 `InBattle*` 契约的类是否仍以字段持有 `BattleSession` 根对象并经 accessor 转发（J9：依赖 SHALL 经编译期 DI 图注入子域服务 / 只读窄接口，存量已逐批销项至 0、基线文件已删除，现为纯全量硬门禁，无基线读取、无销项分支，新违规即报 VIOLATION）？ | A10 / 4.1.2 |
| 20 | 新增/修改的手写业务 Java 文件是否超出单类 2000 / 单方法 200 有效行（只剔除注释与空行），且未把新违规加进基线放行？ | A10 / 规模规范 |
| 21 | 跨契约族（J10）以字段 / 构造参数引用的目标类型是否为发布后只读（`final` 类、全 `final` 字段、无裸数组、无非不可变集合、无写入方法）？进程级只读快照是否经 JDK `List.copyOf` / `Map.copyOf` 或 Guava `ImmutableList.copyOf` / `ImmutableMap.copyOf` 构造期防御性拷贝而非只靠 `final` 修饰数组；owner 线程独占的可写运行态是否已标注不适用不可变化；是否未通过新增基线条目 / 抬高计数 / 加锁 / 换并发容器放行新增跨族依赖？由 `scripts/ci/check_cross_scope_dependency.py`（`check_all.py` 第 14 步）与 `cross_scope_dependency_allowlist.txt` 强制，细则见 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1.3 | A10 / 4.1.3 |
| 22 | 进程级 Process* 四层是否满足调用级单向（P1）、pojo 只允许由 dao 以按主键具名增删改查入口访问（P2）、pojo Lombok 贫血（P3）、dao 方法签名不带函数式参数（P4）？由 `scripts/ci/check_process_layer_access.py`（`check_all.py` 第 15 步）与 `ProcessLayerAccessContractTest` 强制，装配期构造/注入与框架命令通道骨架按 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.1 的两个具名例外处理 | A2 / 4.2.1 |
| 23 | TCP 会话级 TcpSession* 四层是否满足调用级单向（T1）、dao 完全拥有 pojo 所有权（T2）、pojo Lombok 贫血（T3）、dao 具备语句式增删改查入口且方法签名不带函数式参数（T4）？由 `scripts/ci/check_tcpsession_layer_access.py`（`check_all.py` 第 16 步）与 `TcpSessionLayerAccessContractTest` 强制，装配期构造/注入与作用域约束见 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.2 | A2 / 4.2.2 |
| 24 | 三族交叉 pojo 所有权是否满足 X1（dao 方法不返回 pojo）、X2（上层不 new / 持有 / 写本族 pojo）、X3（上层不碰异族 pojo）？由 `scripts/ci/check_cross_family_pojo_access.py`（`check_all.py` 第 17 步）与 `CrossFamilyPojoAccessContractTest` 强制，作用域约束见 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.2.3 | A2 / 4.2.3 |
| 25 | Process*/TcpSession* 的 controller/service/dao 是否由编译期 Dagger 图构造（或具名 owner 承载者），未出现未登记的手写 `new` 构造边？由 `scripts/ci/check_di_single_track.py`（`check_all.py` 第 18 步）与`DiSingleTrackContractTest` 强制，第 4 步 InBattle 纯全量硬门禁不变，细则见 `.codebuddy/rules/禁止手写进程级单例.md` 6.1 | A2 / 6.1 |
| 26 | 进程级 dao 具名入口是否为语句式命名（public 方法名 SHALL 以 query/update/insert/delete/create 开头）？由 `scripts/ci/check_dao_statement_naming.py`（`check_all.py` 第 20 步）与 `DaoStatementNamingContractTest` 强制，判据面限定 `scene-server/.../process/dao/` 下声明 `ProcessDao` 的承载类；已迁移到 `battle/world/` 的具名入口承载者由 `MIGRATED_QUERY_DAOS` 有限具名集合登记（封版后只减不增）。 | A2 / 4.2.1 |

### 三套四层契约

`InBattle*`（`sceneserver/battle/layer/`）、`Process*` 与 `TcpSession*`
（`common/layer/process/`、`common/layer/tcpsession/`）三套空标记契约并存，
分别对应战斗内 / 进程级 / TCP 会话作用域；实现类 SHALL 恰好声明一套中的一个契约，
依赖单向 controller → service → dao → pojo，三套作用域互斥。
细则见 `.codebuddy/rules/BattleSession拆分开发规则.md` 4.1 / 4.2，
由各模块静态门禁测试强制执行。

### 四层类 SHALL NOT 用 static 方法跳过 DI

`InBattle*` / `Process*` / `TcpSession*` 的 controller / service / dao 类
SHALL NOT 声明 `static` 方法；作用域内的实例 SHALL 由编译期 DI 图构造并
经构造器注入，调用方 SHALL 持有注入的实例。由
`scripts/ci/check_static_layer_methods.py`（`check_all.py` 第 19 步）以
纯全量硬门禁直接阻断（基线已清零删除），细则见
`.codebuddy/rules/BattleSession拆分开发规则.md` 第 11 节。
