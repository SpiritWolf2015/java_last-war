# Design

## Context

承接 `scene-global-actor-and-di-migration` 8.2d-2-2 / 1c-B-3 遗留。
当前（HEAD `c08f7bd3`）状态：`@ComponentScan` 已于 8.2c-8b-1d-2 收窄为只扫 `allinone` 包，
common 下这些类**不再靠扫描注册**，而是由 `AllInOneImportConfiguration` 显式按类 `@Import`
（8.2c-8b-1d-3 为 9 类补齐落点）。因此「删不删」的判断基准必须是运行时 bean 图，
而非静态 Java 引用。

## Goals / Non-Goals

- Goals：以运行日志逐个确认 9 类的实例化 / 条件 / 消费者状态；修正「疑似死代码」笼统判定；
  为后续清理建立约束
- Non-Goals：不删任何类、不改 `@Import` 清单、不改配置、不动 B 簇（5 个按接口注入活类）与
  C 簇（3 个同名类）、不执行归档

## Decisions

### 决策 1：以「被创建单例实例」为实例化判据

运行日志中 `DefaultListableBeanFactory - Creating shared instance of singleton bean '<FQN>'`
是 Spring 真正实例化该 bean 的直接证据；条件评估报告（CONDITIONS EVALUATION REPORT）
的 `Did not match` / `Matched` 是条件激活与否的直接证据。二者结合，SHALL NOT 以
「日志里出现类名」当作「被实例化」（类名可能只出现在条件评估或 bean 名清单里）。

### 决策 2：本轮专属实证基线

用当前 jar（`c08f7bd3` 对应，本轮零 Java 改动）原配置启动
`java -jar all-in-one-1.0.0.jar`（默认 dev-all-in-one、登录服 31001），
日志 `/tmp/audit_beans_run.log`：
`RUN_EXIT=124`（持续运行被 timeout 终止）、`Started AllInOneApplication` 1、
`All 5 core servers verified in dependency order` 1、` ERROR ` 行 0。

### 决策 3：9 类实证分类（核心结论）

| 类 | 被实例化 | 条件 / 消费者 |
|---|---|---|
| `GameService` | 是 | 无外部生产者/消费者，自成状态容器 |
| `MessageService` | 是 | 同上 |
| `LoadBalancer` | 是 | 构造器注入 `ServerRegistryService` |
| `AsyncTaskExecutor` | 是 | 构造器注入 `PerformanceMonitor` + `VirtualThreadManager`，持有 2 个 `VirtualExecutors` 执行器 |
| `PerformanceAspect` | 是 | `@Aspect` 切面（日志 `Found AspectJ method`），AOP 框架隐式消费 |
| `DataAccessManager` | 是 | 构造器注入 `DataAccessService` / `UnifiedCacheService` / `EnvironmentDetector`；打 INFO `Data access manager initialized successfully` / `Data access service type: SQLITE` / `Cache service type: CAFFEINE` |
| `MessageBus` | 否 | `@ConditionalOnProperty(allinone.enable-redis=true)` → `Did not match`（值不同） |
| `DistributedLock` | 否 | 同上 |
| `ServerRegistry` | 否 | 同上 |

**条件未激活佐证**：条件评估报告里 `MessageBus` / `DistributedLock` / `ServerRegistry` /
`common.share.cache.CacheManager` 均为
`Did not match: @ConditionalOnProperty (allinone.enable-redis=true) found different value in property`
+ `Matched: @ConditionalOnClass found required class RedisConnectionFactory`
（类在 classpath，但属性条件不满足 → 未注册/未实例化；all-in-one 已排除 Redis 自动配置）。

**配套 bean 图（同样被实例化）**：`ServerRegistryService` / `PerformanceMonitor` /
`VirtualThreadManager` / `SQLiteDataAccessService` / `CacheConfig` / `AllInOneConfig` /
`DataAccessConfig` / `DevAllInOneAutoConfiguration` / `SQLiteDataSourceConfig`。

### 决策 4：修正既有判定，给出后续清理门槛

「9 个疑似死代码」不是准确的分类，实证后应为：
- **6 个「被实例化、零外部业务消费者、自成 bean 图」类**：不能凭静态引用删；
  删除 SHALL 连带评估构造器依赖、`@Aspect` 织入、初始化副作用与配套 bean
- **3 个「条件未激活、未实例化」类**：删除风险相对低，但仍 SHALL 核对
  `@Import` 清单项、条件注解与「若开启 Redis 是否需要它们」的语义

后续清理子批 SHALL：逐类裁定「删 / 留 / 降级为条件 bean」→ 连带修改 `@Import` 清单与
配套 bean 图 → 全量回归 + 启动实证（确认无 `BeanCreationException` / 无悬空依赖）→ 单独提交。
本轮 SHALL NOT 执行这些动作。

## Risks / Trade-offs

- 实证基于 all-in-one + dev-all-in-one profile 的一次启动；其它 profile（尤其启用 Redis 时）
  条件类的激活状态可能不同，SHALL 在后续清理子批补对应 profile 的实证，不静默外推
- `PerformanceAspect` 的 AOP 织入是框架隐式消费，静态引用扫描天然看不到，
  SHALL NOT 因此判为「无消费者」
- `AsyncTaskExecutor` / `VirtualThreadManager` 持有 `VirtualExecutors` 执行器，
  涉及 A3；删除时 SHALL 确认无后台任务依赖，SHALL NOT 留下未 shutdown 的执行器

## 清理子批一补充（用户裁定「先删 3 个条件类」）

> **范围收敛**：第一批（75576617）实证后，按用户裁定只删「条件未激活、未实例化」的 3 类
> `MessageBus` / `DistributedLock` / `ServerRegistry`，不动 6 个实例化类与共享 bean 图。
> 删除前精确核对：3 类 C++ 零对应、无外部业务消费者、同包 / common 包内零被引用
> （删后无悬空编译引用）；`communication` 包 9 个配套类 + `distributed.ServerInstance`
> 包外 FQN import 全 0，但本批 SHALL NOT 动（留整包闭包分析，避免误删共享抽象类）。
>
> **改动**：`git rm` 3 文件；`AllInOneImportConfiguration` 移除 3 个 `@Import` 项（78 → 75）+
> 订正 1c-B-3 注释；`AllInOneImportCoverageTest` 的 `assertEquals(78, ...)` → 75。
> 6 个被实例化的类、`ServerRegistryService` / `PerformanceMonitor` / `VirtualThreadManager` /
> `SQLiteDataAccessService` / `CacheConfig` 等配套 bean、B 簇 / C 簇全部保持不动。
>
> **实证**：全量 `mvn clean test` / `install -DskipTests` 10 模块 BUILD SUCCESS；
> 删类后新 jar 原配置启动 `Started` 1 / 五服按序就绪 1 /
> `BeanCreationException` / `NoSuchBeanDefinitionException` / 缺类异常 / ERROR 行全 0；
> **6 个保留类仍全部被实例化（各 = 1）、3 类启动日志零残留** —— 证明删除精准、无连带破坏。
> `all-in-one` surefire `skipTests=true` 为已知硬编码，coverage 门禁只作编译期约束，
> 75 项断言随 testCompile 通过，SHALL NOT 声称「门禁跑绿」。
>
> **剩余（留后续子批 / 另开 change）**：6 个实例化类的「删 / 留 / 降级条件 bean」逐类裁定；
> `communication` 整包（9 配套类）+ `distributed.ServerInstance` 的闭包分析与清理；
> B 簇（5 个按接口注入活类迁移形态）、C 簇（3 个同名类 FQN 复核）。
> 本 change 的 spec delta「清理 SHALL 分批且只作用于条件未激活类」已按本批事实修订。

## 清理子批二补充（用户裁定「6 类全删」）

> **实证**：6 个实例化类在配套 bean 图之外零消费者；`PerformanceAspect` 的 `@Monitored`
> 注解全库仅自身使用（`@Around("@annotation(monitored)")` 切面空转，不织入业务）；
> `AsyncTaskExecutor` 的 `@PreDestroy` 只 shutdown 自有 `VirtualExecutors` 执行器；
> `DataAccessManager` 的初始化副作用仅是 INFO 日志与健康检查查询。
>
> **可删闭包**：6 类 + 3 个专属配套类 `ServerRegistryService` / `PerformanceMonitor` /
> `VirtualThreadManager`（只被 6 类与 `@Import` 清单引用）= 9 个文件。
>
> **SHALL NOT 删的共享链**：`DataAccessService` / `UnifiedCacheService` / `EnvironmentDetector`
> 及提供者 `DataAccessConfig` / `DevAllInOneAutoConfiguration` / `AllInOneConfig` ——
> 被 `RepositoryFactory` 与 `sqliteDataAccessService` / `caffeineCacheService` 两个 `@Bean`
> 使用，是数据源装配链的一部分（与 6 类无专属关系）。spec scenario 已按此修订为
> 「清理 SHALL 分批且按实证逐类裁定」。
>
> **改动**：`git rm` 9 文件；`@Import` 清单 75 → 66；coverage 断言 75 → 66、BATCH -3 项。
> B 簇（5 按接口注入活类）、C 簇（3 同名类）、`communication` 整包配套类、
> `distributed.ServerInstance` 本批仍不动（留后续闭包分析）。
>
> **实证**：全量 test / install 10 模块 BUILD SUCCESS；删类后新 jar 启动 `Started` 1 /
> 五服就绪 1 / 全部异常与 ERROR 行 0；**保留数据源链 5 bean 仍全部实例化、2 个 `@Bean` 仍注册**、
> 9 删除类零残留 —— 证明删除未破坏共享装配链。
>
> **A 簇收口状态**：9 个「疑似死代码」类已按两批全部删除（子批一 3 条件类 + 子批二 6 实例化类 +
> 3 专属配套）。剩余独立主题：`communication` 整包（9 配套类）+ `distributed.ServerInstance`
> 的闭包分析、B 簇、C 簇，SHALL 另开 change 或后续子批处理，不静默放过。

## 清理子批三补充（用户裁定「登记并清理 10 类」）

**范围**：`common.share.communication` 整包 9 类（`Message` / `MessageHandler` /
`MessageHandlerRegistry` / `GameEvent` / `GameEventHandler` / `GameEventHandlerRegistry` /
`ErrorMessage` / `ResponseMessage` / `ServerMessage`）+ `common.share.distributed.ServerInstance`，
共 10 个文件。全部为纯 DTO / 接口 / 静态 `ConcurrentHashMap` 注册表，无任何 Spring 构造型注解，
即决策 4 留作「整包闭包分析」的剩余独立主题。

**四维全库实测（证据，非推测）**：

| 维度 | 结果 |
|---|---|
| 包外 `import ...share.communication` / `...share.distributed` | 0 |
| `@Import` 清单（66 项）/ coverage 断言 | 10 类均不在其中 |
| Spring 注解 / `@ComponentScan`（收窄后只扫 `allinone` 包） | 无注解、不在扫描范围 → 运行时不实例化 |
| FQN 字符串 / `Class.forName` / 反射 / 配置 | 0（yml 的 `internal-communication` 只是无关配置值） |
| 测试引用（含全库 `src/test`） | 0 |
| 同包跨模块声明 | 无 |
| 包内闭环 | 仅 4 处接口→DTO / Registry→接口；5 个纯 DTO 与 2 个 Registry 无任何消费者 |

归档 change `2026-10-31-resolve-duplicate-class-names` 已标注
`common.share.communication.MessageHandler（0 引用）`。C++ 全库命中均为第三方库
（Ice / protobuf / json / LuaPlus）与无关通用词，**无对应移植语义** → 这批是 Java 自造、
未接线的消息总线 / 事件总线 / 服务注册脚手架，A6 无复刻义务。

**与 A 簇（子批一 / 二）的根本区别**：A 簇是被 `@Import` 注册、被 Spring 实例化的 bean，
删除需同步改清单（78→75→66）、coverage 断言与启动实例化计数；这 10 类**不在 bean 图、
不在 `@Import` 清单、无注解**，删除 SHALL NOT 改动清单与 coverage 断言（66 保持）、
不影响运行时 bean 图，风险更低。

**三条同名类红线（按全限定名精确删，SHALL NOT 按简单名批量删）**：

| 删除 | 必须保留的活跃同名 / 近名类 |
|---|---|
| `share.communication.MessageHandlerRegistry` | `common.registry.MessageHandlerRegistry`（`ProcessDao`，被 `MessageHandlerScanner` / `ExplicitCollectionConfig` / 2 个测试引用） |
| `share.communication.MessageHandler` / `ServerMessage` | `common.message` / `common.annotation.MessageHandler`、`common.handler.SimpleMessageHandler`；`common.connection.ServerToServerMessageDecoder.ServerMessage`（编解码内部类） |
| `share.distributed.ServerInstance` | `common.distributed.ServiceInstance`（Nacos 注册 / 发现核心，11 处 import + `NacosServiceRegistry` 真实方法签名） |

**改动与验证证据（基于 HEAD `4d0a63bf` 的工作区，提交前）**：

- 删除：`git rm` 10 文件；`AllInOneImportConfiguration` / `AllInOneImportCoverageTest` **零改动**
  （精确 Grep `.class` 清单项 = 66、`assertEquals(66, ...)` = 66）；删后包外 import = 0、
  两目录已空；3 个活跃同名类文件 `test -f` 均存在。
- 全量 `mvn clean test` exit 0、`mvn clean install -DskipTests` exit 0，10 模块 BUILD SUCCESS、
  无 `cannot find symbol` / 缺类异常（`/tmp/audit_comm_test.log` / `/tmp/audit_comm_install.log`）。
- 启动实证 `/tmp/del10_run.log`：`RUN_EXIT=124`、`Started AllInOneApplication` 1、五服按序就绪 1、
  `BeanCreationException` / `NoSuchBeanDefinitionException` / `UnsatisfiedDependencyException` /
  `ClassNotFoundException` / `NoClassDefFoundError` / `[CONFIG ERROR]` / ` ERROR ` 行全 0；
  被删 10 类启动日志零残留（13979 行）。
- `mvn spotless:check` exit 0、`git diff --check` exit 0；`openspec validate ... --strict` valid、
  `--changes` 全绿（见任务 6.3）。
- 本批为纯删除、无行为变更可验红，按 spec scenario 既定做法改由「全量回归 + 启动实证 +
  删除清单实证」承载，SHALL NOT 声称有语义锁测试。

**本批架构原则核对（增量，1-16 见下节）**：

- A2：被删的是无状态 DTO / 接口 / 静态注册表，非进程级业务单例；删除不影响图根组件持有的实例 → 合规
- A3：这 10 类不持有执行器、不起虚拟线程 → 不涉及
- A6：C++ 无对应语义，删除自造未接线脚手架正是 A6 允许的「不抄死代码」，且已先做四维实证
  而非凭零引用删 → 核心约束
- A9：仅只读 Grep C++，未写入外部源码 → 合规
- 三套四层契约：被删类均不实现任一契约接口，删除不影响门禁扫描结果 → 不涉及
- SOLID 1-7 / A1 / A4 / A5 / A8：纯数据 / 接口删除，不改变存活类的职责与依赖方向 → 不适用

## B 簇裁定补充（用户裁定「登记结论 + 永久例外裁定」）

承接 `scene-global-actor-and-di-migration` 8.2d-2-2 follow-up 遗留的「5 个按接口注入活类需裁定」。
本轮为**纯文档裁定**：登记分析结论、把 4 个活类定为永久例外、1 个记为已迁移样板；SHALL NOT
改 Java 代码、SHALL NOT 改 `@Import` 清单、SHALL NOT 改 coverage 语义锁、SHALL NOT 执行迁移。
C++ 全库无对应移植语义（Nacos 服务发现 / gate 登录令牌 / 声明式反序列化配置均为 Java 侧刻意架构），
按 `.codebuddy/rules/移植文档沉淀规则.md` 第 1 节不触发 SceneServerAnalysis 回写。

**名单来源**：8.2d-2-2 前置实证（该 change `design.md:843-848`）登记「5 个活类均经接口注入」，
列出 4 个接口 `GateTokenService`(7) / `DeserializerConfigSource`(12) / `ServiceDiscovery`(16) /
`ServiceRegistry`(2)（括号内为当时的引用点计数）；`GateTokenService` 有 2 个实现类，故 4 接口对应
5 个具体类。历史会话点名的确切名单：
`InMemoryGateTokenService` / `RedisGateTokenService` / `ServerHeartbeatDeserializerConfig` /
`NacosServiceDiscovery` / `NacosServiceRegistry`。

**当前形态实证（全库 Grep / Read，非历史快照推断）**：

| 类 | 构造型注解 | 注册位置 | 接口 / 真实消费者 |
|---|---|---|---|
| `ServerHeartbeatDeserializerConfig` | 无（8.2d-2-4c 已清） | `CommonDeserializerConfigContribution` 显式 `new` | `DeserializerConfigSource`；心跳反序列化，`ExplicitCollectionConfigTest:152` 语义锁验红 |
| `InMemoryGateTokenService` | `@Component` + 构造器 `@Value` | `@Import` 清单 + coverage `BATCH_1D1` | `GateTokenService` 兜底实现；gate/balance 登录令牌 |
| `RedisGateTokenService` | `@Service` + `@Primary` + `@ConditionalOnBean` + `@Value` | 同上 | `GateTokenService` 生产实现；`SceneServerApplication` excludeFilter 排除 |
| `NacosServiceDiscovery` | `@Component` + 字段 `@Autowired`/`@Value`×5/`@PreDestroy` | 同上 | `ServiceDiscovery`；balance `ServerManager`/图入口/seed、login 图入口构造器注入 |
| `NacosServiceRegistry` | `@Component` + 字段 `@Value`×4/`@PreDestroy` | 同上 | `ServiceRegistry`；`VirtualThreadNettyServer:73` 框架基类 `@Autowired` |

4 个接口全库引用点密集：`GateTokenService` balance/gate、`ServiceDiscovery` balance/login/编译期图 seed、
`ServiceRegistry` common 框架基类、`DeserializerConfigSource` 装配点。**这 5 类均有真实业务消费者，
与 A 簇（9 个死代码）根本不同，SHALL NOT 删除、SHALL NOT 误判为死代码**；编译期 Dagger 图里
4 个接口零 `@Provides`/`@Binds` 绑定，它们仍是 Spring bean，靠 `@Import` 清单 + 独立模块
`@SpringBootApplication` 全包扫描注册，通过接口注入到各业务模块。

**「迁移形态」的 4 个技术约束（永久例外裁定依据）**：

1. **coverage 语义锁钉死**：`AllInOneImportCoverageTest.batchClassesShallKeepStereotypes()` 遍历
   `BATCH_1D1`（含 InMemory / Redis / NacosDiscovery / NacosRegistry 四项）断言必须保留
   `@Component`/`@Service`/`@Repository` → 清注解会直接让门禁失败。
2. **条件 bean 语义**：`GateTokenService` 双实现 + `@Primary` +
   `@ConditionalOnBean(StringRedisTemplate.class)`，条件在 bean 定义注册阶段判定、按类型注入需
   优先级消歧；改 `@Bean` 清单或图构造会丢条件语义（同该 change `design.md:981-984` central
   条件类永久例外之理，但那 5 个是 `StatusCache`/`StatusRepository`，与本 B 簇不是同一组）。
3. **框架层反查注入**：`ServiceRegistry` 被 `common` 层 `VirtualThreadNettyServer` 以
   `@Autowired` 字段注入，属框架基类、各模块编译期图入口覆盖不到；两个 Nacos 类还带
   `@Value`/`@PreDestroy` 生命周期绑定与 Nacos 连接建立/关闭副作用。
4. **跨边界桥梁**：`ServiceDiscovery`/`GateTokenService` 是「Spring 容器提供 bean → 各模块编译期
   图入口/seed 按接口构造器注入消费」的桥梁，改由图提供需在每个模块 `RootComponent` 加接口绑定
   并处理 Redis 条件，改动面大且超出「common 剩余类」收口范围。

**裁定结论**：`InMemoryGateTokenService` / `RedisGateTokenService` / `NacosServiceDiscovery` /
`NacosServiceRegistry` 4 类 SHALL **保持「Spring bean + 按接口注入」形态，登记为 8.2d 注解清除目标
的永久例外**，SHALL NOT 清构造型注解、SHALL NOT 改 `@Import` 清单与 coverage 断言、SHALL NOT 迁移
入编译期图；`ServerHeartbeatDeserializerConfig` 已在 8.2b-2 / 8.2d-2-4c 完成迁移（去 `@Component`、
由 `DeserializerConfigContribution` 显式集合提供），记为**已完成的迁移样板**。
此裁定收口 `scene-global-actor-and-di-migration` 8.2d-2-2 follow-up 的「5 个按接口注入活类需裁定」；
该 change 本轮仍不改（沿用其归档前状态收口裁定），状态联动留它归档时按本裁定处理。

**本批架构原则核对（增量，1-16 见下节）**：

- A2（进程级单例由图持有）：本轮零代码改动，4 类仍是启动壳 bean，裁定为「条件 bean / 框架层注入 /
  跨边界桥梁」永久例外，SHALL NOT 强行入图 → 记录不改
- A3（VirtualExecutors）：5 类均不持有执行器、不起虚拟线程 → 不涉及
- A4（Nacos 强制）：`NacosServiceDiscovery` / `NacosServiceRegistry` 是 Nacos 注册/发现核心，
  保持形态正是维护 A4，SHALL NOT 加本地兜底 → 合规
- A6（完整复刻 C++ / 不抄死代码）：先做四维实证再定「非死代码 / 永久例外」，SHALL NOT 凭零引用删
  → 核心约束
- A9（外部源码只读）：仅只读 Grep C++ → 合规
- 三套四层契约：5 类均不实现 `InBattle*` / `Process*` / `TcpSession*`，裁定不改其形态 → 不涉及
- SOLID 1-7 / A1 / A5 / A8：纯文档裁定、零代码改动 → 不适用

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐项（第一批为纯审计；清理子批三 / B 簇裁定的增量核对见上文各自「本批架构原则核对」）：

1. SRP：未触碰类职责 → 不适用
2. OCP：不涉及扩展 → 不适用
3. LSP：不涉及继承 → 不适用
4. DIP：本轮不改依赖方向 → 不适用（后续清理需复核）
5. ISP：不涉及接口 → 不适用
6. LoD：不涉及交互 → 不适用
7. CARP：不涉及复用 → 不适用
8. A1（BattleSession 边界）：不涉及 → 不适用
9. A2（进程级单例由图持有）：被审计类当前靠显式 `@Import` 注册（启动壳），
   本轮不动；后续清理 SHALL 遵守 A2 → 本轮记录、不改
10. 三套四层契约：不涉及 → 不适用
11. A3（VirtualExecutors）：`AsyncTaskExecutor` / `VirtualThreadManager` / `MessageBus` /
    `ServerRegistry` 使用 `VirtualExecutors`，本轮只登记；后续删除 SHALL 确认执行器 shutdown → 本轮记录、不改
12. A4（Nacos）：不涉及 → 不适用
13. A5（路由唯一归属）：不涉及 → 不适用
14. A6（完整复刻 C++ / 不抄死代码）：本轮实证正是为「死代码清理」提供 A6 依据，
    SHALL NOT 凭零引用删 → 核心约束
15. A8（线格式）：不涉及 → 不适用
16. A9（外部源码只读）：本轮不读 C++/Unity → 不适用

新增类落点：本轮零新增类、零代码改动；仅新增 openspec change 文档与实证日志证据。
