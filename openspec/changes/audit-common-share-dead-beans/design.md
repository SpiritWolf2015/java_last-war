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

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查表 1-16 逐项（本轮为纯审计，不改代码）：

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
