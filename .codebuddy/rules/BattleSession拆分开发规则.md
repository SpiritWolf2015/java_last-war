## `BattleSession` 拆分开发规则（长期执行）

### 1. 目标与适用范围
- **目标**：保证后续 C++ 场景服务器移植过程中，`BattleSession.java` 维持“线程边界 + 系统装配 + 对外 facade”角色，不再回退为超级类。
- **适用范围**：`scene-server` 下所有涉及战斗逻辑的新增/改造代码，尤其是从 C++ `CSSBattle`、`CSSGameUnit`、`CSSEffectMgr`、`Guide` 相关逻辑迁移时。

---

### 2. `BattleSession` 职责白名单（只允许做这些）
`BattleSession` 仅允许承担以下职责：
- **线程边界**：battle 外线程写入收口（`enqueueWriteIfNeeded(...)` / `submitCommand(...)`）。
- **系统装配**：持有并装配 `Battle*Service` / `Battle*System`。
- **phase 编排 facade**：`processUnitTick/processPassiveTick/...` 这类薄转发。
- **对外 API facade**：保持签名稳定，对外转发到对应 service/system。
- **少量兼容桥接**：仅用于兼容历史测试反射/旧调用（必须有注释标明“兼容桥接”）。

---

### 3. `BattleSession` 禁止项（红线）
以下内容**禁止**直接写入 `BattleSession`：
- **业务状态容器新增**：禁止新增复杂运行态 Map/List/状态机字段（应下沉到 `world/service/system/model`）。
- **大段业务算法**：禁止直接实现出生、伤害、技能链、AOI、引导规则等核心算法。
- **跨模块流程编排细节**：禁止在 `BattleSession` 写长链路 switch/if 分支承载业务策略。
- **重复线程门禁模板**：禁止新增 `shouldEnqueueToBattleThread()+submitCommand(...)` 重复样板，跨线程只走 actor 命令通道。

---

### 4. 新逻辑落点规则（强制）
新增逻辑必须按职责落到以下目录：
- **运行态与数据模型**：`battle/model`、`battle/world`
- **battle 主循环阶段**：`battle/system/*TickSystem`
- **非 tick 的业务服务**：`battle/system/*Service` 或 `battle/world/*Service`
- **复杂适配层**（兼容/门禁/深度控制）：`battle/effect/*Facade`（或同类 facade）

若新增能力无法归类，先补一层独立 service/facade，再由 `BattleSession` 单行委托。

### 4.1 战斗内四层契约（controller / service / dao / pojo）

战斗内代码 SHALL 按 controller / service / dao / pojo 四层组织，与本节目录落点的对应关系：

| 层次 | 契约接口 | 对应目录 | 职责 |
|---|---|---|---|
| controller | `InBattleController` | `battle/processor/`、`battle/processor/handler/` | 入站消息入口、分发、协议适配 |
| service | `InBattleService` | `battle/system/*Service`、`*AppService`、`battle/world/*Service` | 非 tick 业务编排 |
| dao | `InBattleDao` | `battle/world/*Registry`、状态仓储 | 战斗状态访问与变更入口唯一收口（内存仓储，不引持久化 DAO） |
| pojo | `InBattlePojo` | `battle/model/`、`gameobject/` | 纯数据载体 |

- 四个契约接口位于 `battle/layer/`，按 ISP 永久保持为空标记接口，不声明任何方法：
  战斗内类形态差异大，强迫实现公共方法会引入用不到的契约；层间能力方法由角色子接口
  （如 `BattleMessageHandler`、`battle/world` 能力域窄接口）承载，
  「重构完成后补充方法」候选已定稿关闭，四个接口只负责标识层次。
- 战斗内新增或重构触及的类 SHALL 实现且只实现一个层次契约接口；进程级 Spring 入口类（`service/`、`util/` 包）不纳入。
- 依赖 SHALL 沿 controller → service → dao → pojo 单向，SHALL NOT 反向依赖或跨层穿透。
- 层次契约 SHALL NOT 提供跨战斗全局反查入口；战斗级实例由 `@BattleScope` 对象图持有。
- 战斗内 controller / service / dao 三类实例 SHALL 由 `@BattleScope` 编译期图构造并经构造器注入，
  SHALL NOT 由 `new` 产生、SHALL NOT 经手写装配器构造（change `2026-12-16-battle-single-track-di` 单轨目标态）；
  门禁按**被构造类型**的契约族（含继承链）判定，值对象 / POJO / JDK 类型的运行期创建不受约束，
  执行点为 `scripts/ci/check_di_contract_coverage.py`（`check_all.py` 第 4 步）的纯全量硬门禁。
- 本规则由三处强制执行：`openspec/config.yaml` 的 design rules、
  `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、
  `.codebuddy/agents/architecture-reviewer.md` 检查表。

### 4.1.1 POJO 严格判据（Lombok，长期执行）

战斗内 pojo 层实现类 SHALL 用 Lombok 注解（`@Getter` / `@Setter` / `@Data` / `@ToString`）
生成状态访问器，源码 SHALL 只保留字段、构造器与注解，**SHALL NOT 声明任何手写方法**
（含 getter/setter、值查询、值对象原语与 `toString`）；带逻辑的方法 SHALL 迁到 service / dao。
判据是结构性的：POJO 里还能看到手写函数，就说明没迁干净。

- 执行点：`BattleLayerContractTest.pojoClassesHoldNoHandwrittenMethods`（按类扫描
  `InBattlePojo` 源码，未登记类含手写方法即失败），由 `check_all.py` 的 `*ContractTest` 门禁统一跑。
- 存量 36 个类按 `KNOWN_POJO_HANDWRITTEN_CLASSES` 渐进登记，后续批次每完成一个类的
  Lombok 化 SHALL 同步销项；stale 登记由 `knownPojoHandwrittenClassesAreStillImpure` 拦截。
- 首批试点 `AStarPathResult`（3 个纯 getter → `@Getter`，调用点零改动）；
  逻辑方法迁出示例如 `UserNetInfo.isValid()`、`GameUnit.setSummonTotalLife` 留后续批次。
- 与既有 `hasBusinessFeature` 方法体判据互补：前者管「有没有手写方法」，后者管
  「手写方法体里有没有业务逻辑」，SHALL NOT 互相替代。

### 4.1.2 四层架构卫生（J1~J8，长期执行）

三套契约族（`InBattle*` / `Process*` / `TcpSession*`）的实现类 SHALL 同时满足八项卫生判据；
判据由 `scripts/ci/check_layer_hygiene.py` 全量扫描，接入 `check_all.py` 第 11 步，
存量已由 change `enforce-layer-hygiene` 逐批清零；J1~J4 为纯全量硬门禁（无基线、无豁免）。J5 为本轮新增判据，
1 处存量由 `scripts/ci/layer_hygiene_allowlist.txt` 以 `fields=N` 临时登记（字段数只减不增、STALE 强制销项），
随 change `eliminate-pojo-service-backrefs` 的代码层批次逐批销项至 0。
J6 / J7 由 change `consolidate-battle-state-datasource` 新增，同为纯全量硬门禁（无基线、无豁免）：
实体类型集合由 `InBattleEntity` 身份契约声明推导，setter 名由实体字段名按 Lombok 规则推导
（生成的方法源码不可见），骨架阶段无实体声明时两项判据不误报存量，实体接入后自动生效。
J8 由 change `relocate-battle-utils-to-four-layers` 新增：`*Utils` SHALL 只承载与游戏业务逻辑无关的
通用工具；`scene-server/.../sceneserver/` 包树内的业务 `*Utils` 与其它模块命中耦合信号的 `*Utils`
一律由 J8 检出。44 条存量业务 Utils 已逐批归位到四层并声明恰好一个契约，归位时 SHALL 一并
收口到 dao 具名更新入口以消除 J7。J8 现为纯全量硬门禁（无基线文件、无基线读取、无 STALE
销项分支）：任何业务 `*Utils` 直接报 VIOLATION 并以非零码阻断；`--self-test` 的 J8 具名真红与
`LayerHygieneContractTest` 源码锁 SHALL 锁定无基线形态。
J9 由 change `decouple-battle-services-from-root` 新增：声明 `InBattle*` 四层契约（含继承链）
的类 SHALL NOT 以字段持有 `BattleSession` 根对象。战斗内 service / dao 之间 SHALL 经编译期
DI 图注入实际依赖（子域服务或只读窄接口），SHALL NOT 注入根对象后经 accessor 转发。
实测 16 条存量 = 8 个 app/message/协调 service（97 处根对象调用）与 8 个 `battle/world`
早构造句柄（6 个 `*Impl` + 2 个 `*Handle`，150 处调用）；后者是刻意的早构造设计，
`BattleAssembler` 靠两次 `attachServices` 做延迟解析，`BattleCapabilityBundle` 又委托回句柄，
解耦 SHALL 用后置 bind 收敛装配时序，SHALL NOT 靠换字段类型绕过 J9。
存量已由 change `decouple-battle-services-from-root` 逐批销项至 0，`scripts/ci/layer_hygiene_j9_allowlist.txt`
随之删除；J9 现为纯全量硬门禁（无基线文件、无基线读取、无 STALE 销项分支）：任何声明
`InBattle*` 契约的类持有 `BattleSession` 字段 SHALL 直接报 VIOLATION 并以非零码阻断。
`--self-test` 的 J9 具名真红与 `LayerHygieneContractTest` 源码锁 SHALL 锁定无基线形态与执行点。

| 判据 | 规则 | 反面样本 |
|---|---|---|
| J1 静态常量位置 | 声明契约的类 SHALL NOT 声明 `static final` 基本类型 / String 常量（Logger、`serialVersionUID`、数组 / 集合 / 泛型容器、类名以 `Consts` / `Constants` / `Config` 结尾者豁免）；常量 SHALL 集中到各游戏逻辑模块的 `XxxConsts` 顶层类 | `Hero`（`InBattlePojo`）里混排 14 个复活 / Fury / 物品常量 |
| J2 契约声明覆盖 | 类名带 `Controller` / `Service` / `Dao` / `Pojo` / `Facade` / `Registry` / `Manager` / `Repository` 后缀却未声明任何契约 SHALL 报违规（装配类、框架类、`*Utils` 与 `BattleSession` facade 按脚本豁免）；继承基类契约的子类 SHALL 视为已声明且 SHALL NOT 重复声明 | `HeroAiController` 无 `implements`、27 个手写方法，绕过全部 POJO 贫血判据 |
| J3 类名后缀一致 | `Controller` 后缀须声明 `*Controller` 契约，`Service` / `Dao` 后缀同理；带上述后缀却声明 `*Pojo` 亦报；状态载体 SHALL 用 `State` / `Info` / `Snapshot` 等后缀，SHALL NOT 用 `Controller` | `HeroRobotAiController implements InBattleService`（后缀与层次不符） |
| J4 transient 有效性 | 未实现 `Serializable` / `Externalizable`（含继承链）的类上 SHALL NOT 出现 `transient` 字段；无 Java 原生序列化路径时该修饰符无效果且误导读者，注释里的「不参与序列化」SHALL NOT 作为保留理由 | `Hero#heroAi`、`GameUnit` 十余字段、`UnitMovementState` 7 字段 |
| J5 隐性反向依赖 | 声明 `InBattlePojo` / `InBattleDao`（含继承链）的类 SHALL NOT 以字段引用「本身无契约、且实现类声明 `Service` / `Controller` 契约」的层间窄接口；依赖方向按实现类层次判定，SHALL NOT 以接口未带契约标记为由放行，SHALL NOT 提供可扩充的豁免清单 | `GameUnit`（`InBattlePojo`）16 个 `*Access` / `*Gateway` / `*Lookup` 字段、`UnitMovementState#moveHolder` |
| J6 实体间只存主键 | 声明 `InBattleEntity`（含继承链）的类 SHALL NOT 以字段持有任何实体类型；跨实体引用 SHALL 只用基本类型主键，取值经数据源按主键解析，被注销实体 SHALL NOT 残留悬垂对象引用 | `GameUnit#currentTarget` 以 `GameUnit` 为类型，而 `lockedTargetObjGuid` 已是正确的 long 主键形态 |
| J7 变更入口收口 | `controller` / `service` 层源码 SHALL NOT 出现实体 setter 调用；状态变更 SHALL 经 dao 层以主键定位的具名更新入口，SHALL NOT 接受函数式参数 / lambda / 匿名类（A10） | service 里 `unit.setCurrentHealth(v)` 应改为 `unitTable.updateVitals(id, ...)` |
| J8 `*Utils` 职责边界 | `*Utils` SHALL 只承载与游戏业务逻辑无关的通用工具；引用游戏领域类型、持有业务运行态字段或位于战斗核心包树内的 `*Utils` SHALL 归位四层并声明恰好一个契约 | `BattleGoodsRuleUtils` 带 3 个能力域字段与 20+ 处实体 setter 调用，却因 `Utils` 后缀豁免游离在契约体系外 |
| J9 子域不得持有战斗根对象 | 声明 `InBattle*` 契约（含继承链）的类 SHALL NOT 以字段持有 `BattleSession`；依赖 SHALL 经编译期 DI 图注入子域服务或只读窄接口，SHALL NOT 经根对象 accessor 转发；判据只按契约族判定，SHALL NOT 按包路径开豁免口 | `BattleGoodsService`（`InBattleService`）注入 `BattleSession` 后经 `getGoodsRuleService()` / `notifyService()` / `getCapabilityBundle()` 取子服务 |
| J10 跨契约族依赖只读性 | 跨契约族以字段 / 构造参数引用的目标类型 SHALL 为发布后只读（`final` 类、全 `final` 字段、无裸数组、无非不可变集合、无写入方法）；进程级只读快照 SHALL 经 JDK `List.copyOf` / `Map.copyOf` 或 Guava `ImmutableList.copyOf` / `ImmutableMap.copyOf` 构造期防御性拷贝，SHALL NOT 只靠 `final` 修饰数组字段；owner 线程独占的可写运行态 SHALL 显式标注不适用不可变化 | `GridNavMap`（`ProcessDao`）三个 `final boolean[]` 字段被 `BattleMapNpcManager`（`InBattleService`）持有，`final` 只保证引用不可变、数组内容仍可被别名改写 |

Why：
1. 两套既有门禁都按「声明 / 构造点即纳入」——`BattleLayerContractTest.initLayerClasses()` 只纳入
   已声明契约的类，`check_di_contract_coverage.py` 只按 DI 构造点 + `BUSINESS_SUFFIXES` 后缀纳入
   （`Controller` 后缀被排除）。4.2 自己承认「覆盖率 SHALL NOT 判定『按职责应声明却未声明』的类」，
   J2 是补这个已承认缺口的独立判据。
2. `fourLayerClassesHoldNoCrossBattleState()` 只拦静态**可变**字段，`static final` 常量被 `continue`
   放行；`pojoClassesHoldNoHandwrittenMethods()` 只查手写方法，常量是字段不违规。
3. POJO 贫血（4.1.1）管「手写方法」，规范里没有任何条款管常量位置、类名语义与 `transient`，
   三者都是规范空白而非被漏报的违规。
4. `BattleLayerContractTest.pojoDoesNotDependOnUpperLayers()` 只按 `InBattleService.isAssignableFrom(字段类型)`
   判定层次，能力域窄接口不带契约标记即被放行；`BattleCapabilityBundle` 还曾被显式豁免。J5 补的是
   「经窄接口间接引用上层实现类」这一已承认缺口，与 DIP 的抽象层归属无关。
5. `enforce-cross-thread-dispatch-only` 的 proposal 已明确要求批 2「由编译期 Dagger 图注入实际依赖
   （窄接口 / 子域服务），SHALL NOT 注入或传递 `BattleSession` 根对象」，但批 2 落地时把 session 从
   `runXxx` 方法参数上提为构造器字段，原有 `session.getXxx()` 转发一字未改。根因是装配双轨：
   `BattleGoodsRuleService` / `BattleNotifyService` / `BattleCapabilityBundle` 由 `BattleAssembler`
   手工 new 后 `attachServices` 塞进根对象，没有 `@Inject` / `@Provides`，图内子域 service 唯一可达的
   注入点就是根对象。J9 把这条已写进 proposal 却未执行的约束变成可判定门禁，避免收口时再次回退。

How to apply：
- 新增 / 改造四层类：常量放 `XxxConsts`、按职责声明恰好一个契约、类名后缀与层次一致、
  不写无序列化语义的 `transient`、pojo / dao 不持有由上层实现类承担的层间窄接口字段。
- 新写代码即被门禁阻断：J1~J4 / J6 / J7 / J8 / J9 纯全量硬门禁无基线可扩，新写业务 `*Utils` 与持有根对象的子域类一律阻断；仅 J5 基线 SHALL NOT 追加新条目或抬高 `fields=N`。
- 归位业务 `*Utils` 时 SHALL 按「Service 编排 + DAO 具名入口」收口：service 只传主键，状态写经 dao 以主键定位的具名更新入口；SHALL NOT 靠加契约 / 改名绕过 J7。
- 收口 J9 存量时 SHALL 先把所需承载者纳入 `@BattleScope` 的编译期图，再改子域 service 为注入子域服务 / 只读窄接口；`BattleCapabilityBundle` 构造依赖一批 `new XxxImpl(session)`，直接搬会形成 `BattleContextModule.java:51-53` 写明的 `[Dagger/DependencyCycle]`，须先解掉这批适配层对根对象的反向构造依赖。基线已删除，SHALL NOT 回添基线读取或销项分支放行。
- 执行点（五处，全部随仓库分发）：`openspec/config.yaml` 的 context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 的 architecture-principles 维度、
  `.codebuddy/agents/{architecture-reviewer,rule-compliance-reviewer,java-implementer,hotswap-reviewer}.md`
  检查表、`openspec/architecture-principles.md` A10 检查项、
  `scripts/ci/check_all.py` 第 11 步（含 `--self-test` 真红与 `LayerHygieneContractTest` 源码锁）。

### 4.1.3 跨契约族 DI 依赖只读性（J10，长期执行）

`scripts/ci/check_cross_scope_dependency.py` 以「被引用目标类型」为单位，按 `implements` 契约族（含 `extends` 继承链）检出 `InBattle*` / `Process*` / `TcpSession*` 三族之间的字段与构造参数跨族引用，判定目标是否为发布后只读，并与 `scripts/ci/cross_scope_dependency_allowlist.txt` 的只减不增基线比对。

- 目标分类：`readonly-snapshot`（进程级只读快照，SHALL 结构上不可变）、`owner-thread-writable`（owner 线程独占可写运行态，不适用不可变化）、`process-shared` / `battle-owned` / `tcpsession-shared`（待逐批收口存量）。
- 违规判据：`UNDECLARED_CROSS_SCOPE_TARGET`（附 `CROSS_SCOPE_MUTABLE_TARGET`）、`REFS_INCREASE`、`ARRAY_FIELDS_INCREASE`、`STALE_COUNTS`、`STALE`、`READONLY_TARGET_REGISTERED`。计数只减不增，达成发布后只读后 SHALL 销项；SHALL NOT 通过给持有者加锁、换并发容器或新增基线放行。
- 执行点（六处，全部随仓库分发）：`openspec/config.yaml` 的 context / design / tasks rules、`.codebuddy/workflows/change-review.js` 的 `cross-scope-di` 维度、四个 agent 检查表、`openspec/architecture-principles.md` 检查项、`scripts/ci/check_all.py` 第 14 步、`common/.../CrossScopeDependencyContractTest.java` 源码锁。脚本 `--self-test` 含具名真红、`--report` 输出全量跨族依赖清单。

Why：既有 J1~J9 与 `BattleLayerContractTest` 都只判定「声明契约的类自身形态」或「同一契约族内的层次方向」，`check_di_contract_coverage.py` 只看 DI 构造点的被构造类型，`check_thread_ownership_no_lock.py` 只枚举并发保护 API 并交叉校验「自身契约族 vs 包路径」；没有任何判据读取「字段 / 构造参数的目标类型属于哪个契约族」，也没有判据区分「发布后只读快照」与「共享可变对象」。J10 补的是这个跨族依赖边上的已承认缺口。

How to apply：新增跨族依赖时先判定目标是否发布后只读；进程级只读快照 SHALL 用 JDK `List.copyOf` / `Map.copyOf` / `List.of` 或 Guava `ImmutableList.copyOf` / `ImmutableMap.copyOf` / `ImmutableList.of` 构造期防御性拷贝，SHALL NOT 用裸数组或 `Collections.unmodifiableList` 只读视图；owner 线程独占的可写运行态 SHALL 在基线条目中标注分类，SHALL NOT 改成不可变集合；非只读目标 SHALL 走 command 通道收口并逐批销项。

### 4.2 进程级与 TCP 会话四层契约（与 4.1 并存）

进程级 DI 处理与每 TCP 连接会话 SHALL 与战斗内同等地按四层架构严格处理，另建两套空标记契约：

| 作用域 | 契约接口 | 位置 | 覆盖对象 |
|---|---|---|---|
| 进程级 | `ProcessController` / `ProcessService` / `ProcessDao` / `ProcessPojo` | `common/layer/process/` | 进程全局 actor、图入口、注册表、命令与配置值对象 |
| TCP 会话 | `TcpSessionController` / `TcpSessionService` / `TcpSessionDao` / `TcpSessionPojo` | `common/layer/tcpsession/` | 每连接虚拟线程上的会话、协议适配、会话状态与数据载体 |

- 八个接口 SHALL 按 ISP 永久保持为空标记接口，SHALL NOT 声明方法或字段、SHALL NOT 相互继承。
- 三套契约（`InBattle*` / `Process*` / `TcpSession*`）作用域互斥：实现类 SHALL 恰好实现
  其中一套的一个契约，SHALL NOT 混用在同一类上。
- 依赖 SHALL 沿 controller → service → dao → pojo 单向，下层 SHALL NOT 反向引用上层实现类型。
- 每个模块 SHALL 提供静态门禁测试（参见 `ProcessLayerContractTest`），扫描本模块与 common 包，
  声明契约即自动纳入，SHALL NOT 手工登记；门禁 SHALL 校验形态、唯一、互斥、单向四项。
- **覆盖率是独立判据**：上述门禁按「声明即纳入」只覆盖已声明契约的类，SHALL NOT 用它判定
  「按职责应声明却未声明」的类。DI 图构造对象（`*SingletonModule` / Seed / `@BindsInstance` /
  `@Inject` 构造器）SHALL 由 `scripts/ci/check_di_contract_coverage.py` 以构造点为锚点静态解析，
  恰好实现且只实现 `Process*` / `TcpSession*` / `InBattle*` 三套作用域契约之一，作用域 SHALL
  与 DI 作用域匹配；装配类 / 第三方 / JDK / 集合 / protobuf 生成类 / 纯接口按脚本豁免，
  存量由 `di_contract_allowlist.txt` 以 `origin/main` ratchet + STALE 销项逐批收缩。
- 执行点同 4.1：`openspec/config.yaml` 的 design rules、`change-review.js` 的
  architecture-principles 维度、`architecture-reviewer.md` 检查表；覆盖率门禁由
  `scripts/ci/check_all.py` 第 4 步强制（新写代码即合规，改动过的文件不放行）。

---

### 4.2.1 进程级调用级单向与类 DB 增删改查访问模式（长期执行）

进程级（`ProcessController` / `ProcessService` / `ProcessDao` / `ProcessPojo`）SHALL
与战斗内同构地满足调用级约束，由 `scripts/ci/check_process_layer_access.py`
（`check_all.py` 第 15 步）以 P1~P4 四类判据强制：

| 判据 | 规则 |
|---|---|
| P1 调用级单向 | controller SHALL NOT 在运行期调用 dao 业务方法；service SHALL NOT 反向调用 controller；dao SHALL NOT 调用 service / controller |
| P2 pojo 访问收口 | controller / service 源码 SHALL NOT 对 ProcessPojo 类型接收者调用 `setXxx` / `addXxx` / `putXxx` / `clear` / `remove` 等状态变更方法；状态变更 SHALL 走 dao 按主键定位的具名增删改查入口 |
| P3 pojo 贫血 | ProcessPojo（非 enum / record）SHALL 用 Lombok `@Getter` / `@Setter` / `@Data` 生成访问器，源码只保留字段、构造器与注解，SHALL NOT 声明手写方法；record 由编译器生成不可变访问器，SHALL NOT 因无 Lombok 注解误报，但仍 SHALL NOT 声明手写方法（由 `P3_RECORD_GREEN` / `P3_RECORD_HANDWRITTEN_TRUE_RED` 具名真红锁定） |
| P4 具名入口形态 | dao 层方法签名 SHALL NOT 出现 `Consumer` / `Function` / `Supplier` / `Runnable` 等函数式接口参数（A10） |

- **装配期例外（D1）**：手写启动壳在 `start()` 等装配方法里 `new XxxDao(...)` 并把 dao
  作为参数传给 `configure(...)` 属目标态「读配置 → 显式装配 → 启动 → 关闭」，
  SHALL 视为合法装配，SHALL NOT 被 P1 误判为越层；判据只统计 `<daoVar>.<method>(`
  形态的运行期调用。SHALL NOT 通过把启动壳改成非 controller 或加豁免清单绕过。
- **框架命令通道例外**：`ProcessGlobalActorRuntime` → `ProcessGlobalInbox` 的
  `offer` / `poll` / `size` 调用是规则 3 第 1 类框架 command 通道骨架（与 `BattleInbox`
  同构），SHALL 记为唯一具名例外，SHALL NOT 扩成可扩充豁免清单。
- **纯全量硬门禁**：存量曾由 `process_layer_access_allowlist.txt` 只减不增逐批销项，
  清零后基线文件已删除，脚本无基线读取 / 无销项分支，任何违规直接报 `VIOLATION` 阻断；
  该形态由 `ProcessLayerAccessContractTest` 与 `--self-test` 具名真红共同锁定。
- **语句式命名（change `semanticize-process-query-daos`）**：`scene-server/.../process/dao/`
  下声明 `ProcessDao` 的具名入口承载类，其 `public` 方法名 SHALL 以
  `query` / `update` / `insert` / `delete` / `create` 开头；构造器、私有辅助方法与接口声明
  不纳入判定面，判据 SHALL NOT 检查方法体或 `InBattleDao` / `TcpSessionDao` 的构造入口。
  由 `scripts/ci/check_dao_statement_naming.py`（`check_all.py` 第 20 步）以纯全量硬门禁强制；已迁移到 `battle/world/` 的具名入口承载者由 `MIGRATED_QUERY_DAOS` 有限具名集合登记（封版后只减不增）。
- 执行点六处：`openspec/config.yaml` 的 context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 的 `process-layer-access` 维度、
  四个 agent 检查表、`check_all.py` 第 15 步与 `ProcessLayerAccessContractTest` 源码语义锁。

### 4.2.2 TCP 会话级调用级单向、dao 完全拥有 pojo 所有权与类 DB 语句式增删改查（长期执行）

TCP 会话级（`TcpSessionController` / `TcpSessionService` / `TcpSessionDao` /
`TcpSessionPojo`）SHALL 与进程级同构并进一步加强 pojo 所有权，由
`scripts/ci/check_tcpsession_layer_access.py`（`check_all.py` 第 16 步）以 T1~T4 四类判据强制：

| 判据 | 规则 |
|---|---|
| T1 调用级单向 | controller SHALL NOT 在运行期调用 dao / pojo 业务方法；service 调 dao SHALL 只经语句式入口，SHALL NOT 反向依赖 controller；dao SHALL NOT 依赖上层 |
| T2 pojo 所有权 | pojo SHALL 完全由 dao 拥有：只有 dao 可以创建、持有与读取 pojo；controller / service 源码 SHALL NOT `new` pojo、SHALL NOT 持有 pojo 字段、SHALL NOT 调用 pojo 类型接收者的任何方法；dao 方法签名 SHALL NOT 返回 pojo 类型给上层 |
| T3 pojo 贫血 | TcpSessionPojo（非 enum）SHALL 用 Lombok `@Getter` / `@Setter` / `@Data` 生成访问器，源码只保留字段、构造器与注解，SHALL NOT 声明手写方法 |
| T4 语句式入口 | dao 层 SHALL 具备按主键定位的具名 `insert*` / `update*` / `delete*` / `query*` 入口（类 DB 语句式增删改查），方法签名 SHALL NOT 出现 `Consumer` / `Function` / `Supplier` / `Runnable` 等函数式接口参数（A10） |

- **装配期例外（D1）**：`ASSEMBLY_CALLS` 内的 `new XxxDao(...)` 与 `configure(...)` 注入
  SHALL 视为合法装配，SHALL NOT 被 T1 误判为越层；SHALL NOT 通过把启动壳改成非 controller
  或加豁免清单绕过。跨族引用由第 14 步与规则 7 管，本判据 SHALL NOT 重复判定。
- **作用域约束**：新 service / dao / pojo 类 SHALL 落在 `/session/`（或 `/tcpsession/`）包，
  使 `scope_of()` 判 tcpsession，SHALL NOT 新增契约作用域错位条目。
- **纯全量硬门禁**：存量曾由 `tcpsession_layer_access_allowlist.txt` 只减不增逐批销项，
  清零后基线文件已删除，脚本无基线读取 / 无销项分支，任何违规直接报 `VIOLATION` 阻断；
  该形态由 `TcpSessionLayerAccessContractTest` 与 `--self-test` 具名真红共同锁定。
- 执行点六处：`openspec/config.yaml` 的 context / design / tasks rules、
  `.codebuddy/workflows/change-review.js` 的 `tcpsession-layer-access` 维度、
  四个 agent 检查表、`check_all.py` 第 16 步与 `TcpSessionLayerAccessContractTest` 源码语义锁。

### 4.2.3 三族交叉 pojo 所有权（长期执行）

`InBattle*` / `Process*` / `TcpSession*` 三族之间 SHALL 与族内同等强度地由 dao 独占 pojo
所有权，由 `scripts/ci/check_cross_family_pojo_access.py`（`check_all.py` 第 17 步）
以 X1~X3 判据强制：

| 判据 | 规则 |
|---|---|
| X1 所有权外泄 | dao 的 `public` / `protected` 方法签名 SHALL NOT 返回**异族** pojo 类型给上层；`private` 内部辅助方法与同族数据源形态合法；需要给数据 SHALL 返回基本类型或不可变快照 |
| X2 上层写 pojo | controller / service SHALL NOT `new` pojo、SHALL NOT 持有 pojo **类级字段**（按 FQN 解析、enum 类型豁免，M1-3b D1）、SHALL NOT 对本族 pojo 接收者调用状态变更方法；方法内局部变量声明属同族只读数据流，不计入 X2，但其上的状态变更调用仍拦（M1-3 D1） |
| X3 跨族碰 pojo | controller / service SHALL NOT 对异族 pojo 接收者调用任何方法（含 getter），SHALL NOT `new` 异族 pojo |

- **合法形态**：dao 内部构造 / 持有 / 更新 pojo（`SessionTable` 范例）、同族只读 getter
  作为数据流、状态读写经 dao 按主键定位的具名增删改查入口。
- **作用域约束**：`scene-server/process/` 的 `ProcessService` 因 `scope_of()` 判 process，
  SHALL NOT 靠改契约声明或移包绕过（会新增契约作用域错位，规则 7 SHALL NOT 扩基线）；
  唯一合规路径是把 pojo 访问收口到 dao 具名入口。
- **只减不增基线**：`scripts/ci/cross_family_pojo_access_allowlist.txt` 以
  `<rel_key>|<judge>|<calls>|<reason>` 登记存量（同一文件多个 judge 允许多行）；
  未登记违规 / 调用数增加 / `STALE` 均阻断。销项至零后 SHALL 删除基线并转纯全量硬门禁，
  由 `CrossFamilyPojoAccessContractTest` 锁定形态。
- **判据精确化（里程碑 `milestone-cross-family-pojo-semantic-closure`）**：
  `declared_vars` SHALL 按方法 / 作用域逐行建立变量类型映射（控制语句与 for-each 变量正确解析），
  `return existing;` 型语句 SHALL NOT 被解析为字段声明；Lombok 访问器推导 SHALL 覆盖
  带空白的泛型字段（`Map<Long, X>`）与 boolean `isXxx` 字段。修复期曾临时回添只减不增基线
  登记判据精确化后暴露的 19 文件 / 224 处真实存量，已逐批收口到 dao 具名入口、基线删除，
  第 17 步现为纯全量硬门禁（无基线读取、无销项分支）。
- 执行点六处：`openspec/config.yaml`、`.codebuddy/workflows/change-review.js` 维度、
  四个 agent 检查表、`check_all.py` 第 17 步与 `CrossFamilyPojoAccessContractTest` 源码语义锁。

### 5. 线程边界规则（强制）
- battle 逻辑层由每场战斗的单虚拟线程 actor 独占运行态；能力域承载者直接委托 service，
  SHALL NOT 在 `BattleSession` 内复制线程门禁模板或 `shouldEnqueueToBattleThread()` 判定。
- 跨线程 SHALL 只经并发队列投递命令（`BattleThreadContext.offerCommand` /
  `BattleSession.offerCommand` / `BattleActorRuntime` 的 actor 命令通道），
  SHALL NOT 共享可变对象、加锁或用并发容器兜底。同一 owner 线程内的调用 SHALL 直接调用业务方法，
  SHALL NOT 经命令通道绕行；命令通道对外 API SHALL 只表达「跨线程入队」，
  SHALL NOT 提供同线程内联执行分支（由 `scripts/ci/check_cross_thread_dispatch.py` 第 13 步门禁强制）。
- 战斗命令入口 SHALL 由 `battle/world/BattleCommandAccessImpl` 单一承载者承接，经
  `BattleCapabilityBundle` 的 `BattleCommandAccess` 窄接口发布；根对象只保留 DI 根、
  生命周期、线程边界、装配 getter 与少量兼容桥接。
- 门禁 helper（`BattleThreadGateHelper`）与 33 个门禁 `*Command` 类已退场，
  SHALL NOT 回添；`guardVoid` 的 `shouldSkip` 参数校验仍须逐字保留在承载者方法体内。

---

### 6. 兼容桥接规则（反射/历史调用）
- 对被测试或历史逻辑通过反射调用的方法（如 `process*`）可保留**私有桥接壳**。
- 桥接壳必须满足：
  - 仅做参数兜底 + 单行委托；
  - 注释写明“兼容历史反射入口”；
  - 不承载新业务逻辑。

---

### 7. 变更门禁（MR/PR 必查）
每次涉及 `BattleSession` 的提交，必须同时满足：
- **门禁 1**：`BattleSession` 新增代码以 facade/bridge 为主，不新增大段业务实现。
- **门禁 2**：新增业务逻辑必须存在对应 service/system/model 文件变更。
- **门禁 3**：不得回添线程门禁 helper / 门禁命令类 / 重复线程判定模板。
- **门禁 4**：相关定向测试通过（至少覆盖本次触达模块）。

建议把以下命令作为最小回归集：
- `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- 若触达 spawn/guide：
  - `mvn -pl scene-server "-Dtest=GuideBornSoldierSpawnTest,CommonWildMonsterConfigApplyTest,AltarBornSoldierSpawnTest" test`
- 若触达 effect chain：
  - `mvn -pl scene-server "-Dtest=BattleEffectChainServiceTest,RangeEffectTest,PassiveSkillSystemTest" test`

---

### 8. C++ 移植落地流程（标准 SOP）
1. **先定职责**：确认该 C++ 逻辑属于 state / tick phase / service / facade 哪一层。
2. **先建承载类**：在目标目录创建或扩展对应 service/system/model。
3. **再接 facade**：`BattleSession` 只加参数校验、线程边界与单行委托；命令入口落在承载者。
4. **补兼容桥接**：若存在反射或旧入口依赖，增加最薄桥接壳。
5. **跑定向回归**：按触达模块执行最小测试集。
6. **最后审查**：按“变更门禁”四条逐项打勾。

---

### 9. 例外处理
若必须在 `BattleSession` 暂存逻辑（紧急修复/止血）：
- 需在注释中标记 `TODO(refactor):` 和迁出目标类；
- 同一需求内必须给出后续迁出计划；
- 后续迭代优先清理，不得长期保留。

---

### 10. 与现有文档关系
本规则与以下文档配套执行：
- `docs/cppToJava/battle/refactor/BattleSession拆分实施方案.md`

当实施方案有新阶段时，本规则优先保证职责边界不回退；若两者冲突，以“`BattleSession` 不承载业务实现”原则为最高优先级。

## 11. 四层类禁 static 方法（长期执行）

四层作用域内的实例 SHALL 由编译期 DI 图构造并经构造器注入，SHALL NOT 用
`static` 方法跳过 DI。

### 规则（强制）

- `InBattle*` / `Process*` / `TcpSession*` 的 controller / service / dao 类
  SHALL NOT 声明 `static` 方法（`static` 字段 / `static final` 常量由 J1 管，
  `static` 嵌套类型由 H1 管，不在本节判定面）。
- 新增或改造四层方法 SHALL 为实例方法，调用方 SHALL 经 `@Inject` 构造器 /
  `@Provides` 取得实例；SHALL NOT 把调用点改成 `ClassName.method(...)` 静态形式。
- `scripts/ci/check_static_layer_methods.py`（`check_all.py` 第 19 步）现为
  纯全量硬门禁：存量基线已清零删除，任何命中直接报
  `VIOLATION STATIC_LAYER_METHODS` 并以非零码阻断，无销项分支、无豁免清单。
- 形态由 `StaticLayerMethodContractTest` 与 `--self-test` 九组具名真红锁定；
  执行点六处：`openspec/config.yaml`、`.codebuddy/workflows/change-review.js` 的
  `no-static-layer-methods` 维度、四个 agent 检查表、
  `openspec/architecture-principles.md` 检查项、`check_all.py` 第 19 步。

### Why

`static` 方法让调用方无需持有图内实例，等价于绕开编译期 DI：无法替换实现、
无法表达作用域（进程级 / TCP 会话级 / 战斗级）、也无法被 `check_di_contract_coverage.py`
的构造点与第 18 步单轨门禁校验。`BattleValueFactoryDao`、
各 `Process*QueryDao` / `*WriteDao` 与 `InBattle*Service` 的静态入口是
C++ 移植过程中「贫血化 / dao 具名入口」改造留下的历史形态，
与里程碑 `milestone-process-tcpsession-single-track-di` 的
「作用域内实例由 DI 图构造」目标态冲突。
