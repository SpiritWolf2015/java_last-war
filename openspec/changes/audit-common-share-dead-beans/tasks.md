# Tasks

## 1. 运行时实证（只读，不改代码）

- [x] 1.1 【Scenario: 逐个类确认实例化与条件激活状态】用当前 jar（`c08f7bd3`，本轮零 Java 改动）
      原配置启动 `java -jar all-in-one/target/all-in-one-1.0.0.jar`，抓专属日志
      `/tmp/audit_beans_run.log`；确认 `Started AllInOneApplication` 1、五服按序就绪 1、
      ` ERROR ` 行 0。落点：无（只读实证）。
- [x] 1.2 【Scenario: 逐个类确认实例化与条件激活状态】按
      `Creating shared instance of singleton bean '<FQN>'` 精确计数，逐个确认 9 类是否实例化：
      6 类是（GameService / MessageService / LoadBalancer / AsyncTaskExecutor / PerformanceAspect /
      DataAccessManager）、3 类否（MessageBus / DistributedLock / ServerRegistry）。
      证据：`RUN_EXIT=124`、日志 14029 行、9 类精确计数见 design 决策 3。
- [x] 1.3 【Scenario: 区分条件未激活与被实例化的类】查 CONDITIONS EVALUATION REPORT：
      3 个未实例化类与 `common.share.cache.CacheManager` 均
      `Did not match: @ConditionalOnProperty (allinone.enable-redis=true) found different value`
      + `Matched: @ConditionalOnClass RedisConnectionFactory`；
      bean 名 `messageBus` / `distributedLock` / `serverRegistry` 出现 0 次。
      `DataAccessManager` 打 INFO 初始化日志证明 bean 图运转到业务方法。

## 2. 连带 bean 图与框架隐式消费核对

- [x] 2.1 【Scenario: 构造器注入与 AOP 切面纳入连带评估】枚举配套 bean 图
      （ServerRegistryService / PerformanceMonitor / VirtualThreadManager / SQLiteDataAccessService /
      CacheConfig 等）同样被实例化；确认 `LoadBalancer` ← ServerRegistryService、
      `AsyncTaskExecutor` ← PerformanceMonitor + VirtualThreadManager、
      `PerformanceAspect` ← PerformanceMonitor（`@Aspect`，`Found AspectJ method`）、
      `DataAccessManager` ← DataAccessService / UnifiedCacheService / EnvironmentDetector。
      记录 `PerformanceAspect` 为 AOP 隐式消费、`AsyncTaskExecutor` 持有 2 个 VirtualExecutors
      执行器（A3）。
- [x] 2.2 【Scenario: 本轮只登记不删除】全库 Grep 复核：9 类 + 配套类文件与
      `AllInOneImportConfiguration` 的 `@Import` 清单项**全部保持不变**，无删除、无注解清除；
      `git status` 确认本轮仅新增 change 文档，无 Java / 配置改动。

## 3. 结论登记与验证

- [x] 3.1 【Scenario: 本轮只登记不删除】在 design 决策 3/4 与 follow-up 显式登记
      「9 个疑似死代码」实证后的准确分类（6 被实例化自成 bean 图 / 3 条件未激活），
      修正 `scene-global-actor-and-di-migration` 8.2d-2-2 的笼统判定（该 change 本轮不改，
      状态联动留其归档收口时按裁定处理）；列出后续清理门槛。
- [x] 3.2 验证：`openspec validate audit-common-share-dead-beans --type change --strict` valid、
      `openspec validate --changes` 全绿、`git diff --check` 通过；
      勾选时记录命令 / exit code / 测试树 commit。
- [ ] 3.3 单独本地 `git commit`（不 push）；3.3 保持未勾选（提交后状态）。

## 追溯链核对（config.yaml A/B/C）

- Requirement「无外部消费者 bean 图的清理 SHALL 先经运行时实证」
  → Scenario「逐个类确认实例化与条件激活状态」→ 任务 1.1 / 1.2（日志实证）
  → Scenario「区分条件未激活与被实例化的类」→ 任务 1.3（条件评估报告）
- Requirement「清理 SHALL 连带评估 bean 注入图与框架隐式消费」
  → Scenario「构造器注入与 AOP 切面纳入连带评估」→ 任务 2.1
  → Scenario「本轮只登记不删除」（审计批次，已由 75576617 完成）→ 任务 2.2 / 3.1
  → Scenario「清理 SHALL 分批且按实证逐类裁定」（清理子批一 4.x / 子批二 5.x / 子批三 6.x；
    6.x 对应 scenario 正文新增的「不在清单的纯 DTO 闭包 SHALL NOT 改动清单与断言、
    SHALL 按全限定名精确删」判定）
- Requirement「按接口注入的活类 SHALL 先裁定形态再决定是否迁移」（B 簇裁定，任务 7.x）
  → Scenario「带条件或框架层注入的活类 SHALL 登记为永久例外」→ 任务 7.1 / 7.2（四维实证 +
    永久例外裁定登记，纯文档、零 Java 改动，无行为变更可验红，改由全库 Grep 实证 +
    `openspec validate` + `git diff --check` 承载）
- Requirement「同名类 SHALL 按全限定名复核后再登记或清理」（C 簇复核，任务 8.x）
  → Scenario「同名类的导错包与运行时注册冲突 SHALL 逐项复核」→ 任务 8.1 / 8.2（6 FQN 实证 +
    权威清单订正，纯文档、零业务 Java 改动，无行为变更可验红，改由全库 Grep 实证 +
    启动日志 bean 名核对 + `openspec validate` + `git diff --check` 承载）

本 change 第一批为**纯审计**（无语义锁测试）；清理子批（任务 4.x / 5.x / 6.x）删的是
无外部消费者 / 条件未激活 / 非 bean 图纯 DTO 类，无行为变更可验红，改由「删类后启动
无 BeanCreationException / 保留类仍实例化或共享链仍注册」的启动实证承载
（C 规则：命令 / exit / 用例数 / commit）。

## 4. 清理子批一：删除 3 个条件未激活类（用户裁定「先删 3 个条件类」）

- [x] 4.1 【Scenario: 清理 SHALL 分批且只作用于条件未激活类】实证核对删除影响面：
      3 类（MessageBus / DistributedLock / ServerRegistry）C++ 零对应、无外部业务消费者、
      条件评估报告 `Did not match`（allinone.enable-redis 值不同）、未被实例化；
      同包 / common 包内零被引用（删后无悬空编译引用）；
      `communication` 包 9 个配套类 + `distributed.ServerInstance` 包外 FQN import 全 0，
      但本批 SHALL NOT 动它们（留整包闭包分析）。
      落点：`common/src/main/java/.../common/share/{communication,distributed}/`（删除 3 文件）。
- [x] 4.2 【Scenario: 清理 SHALL 分批且只作用于条件未激活类】`git rm` 3 类文件；
      `AllInOneImportConfiguration.java` 移除 3 个 `@Import` 项（78 → 75）+ 订正 1c-B-3 注释；
      `AllInOneImportCoverageTest.java` 的 `assertEquals(78, ...)` → `assertEquals(75, ...)`。
      **6 个被实例化类与共享 bean 图保持不动**；B 簇 / C 簇本批不动。
      两文件保持 CRLF，`mvn spotless:apply` 后 spotless:check 通过。
- [x] 4.3 验证：`mvn clean test` 与 `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS；
      用删类后新 jar 原配置启动（`RUN_EXIT=124`、`Started` 1、五服按序就绪 1、
      `BeanCreationException` / `NoSuchBeanDefinitionException` / `UnsatisfiedDependencyException` /
      `ClassNotFoundException` / `NoClassDefFoundError` / `BindException` / `[CONFIG ERROR]` / ERROR 行全 0）；
      6 个保留类仍全部被实例化（各 = 1）、3 类在启动日志零残留。
      `openspec validate audit-common-share-dead-beans --type change --strict` valid、
      全库 `validate --changes` 17 passed / 0 failed、`git diff --check` exit 0。
      **说明**：`all-in-one/pom.xml` 的 surefire 硬编码 `skipTests=true`（已知），
      `AllInOneImportCoverageTest` 只作编译期 / 文档约束，SHALL NOT 声称「门禁跑绿」；
      75 项断言在全量 `mvn clean test` 的 testCompile 阶段编译通过。

### 清理子批一验证证据（基于 HEAD `75576617` 的工作区，提交前）

- 删除清单：`git rm` 3 文件（MessageBus 294 行 / DistributedLock 262 行 / ServerRegistry 371 行）；
  `@Import` 清单 78 → 75（精确 Grep `.class` 条目 = 75）；coverage 断言 78 → 75。
- 全量 `mvn clean test`：10 模块 BUILD SUCCESS（exit 0）；`mvn clean install -DskipTests`：BUILD SUCCESS（exit 0）。
- 启动实证日志 `/tmp/del3_run.log`：RUN_EXIT=124、Started 1、五服按序就绪 1、上述异常与 ERROR 行全 0；
  6 保留类 `Creating shared instance` 各 = 1；3 删除类零残留。
- `openspec validate ... --strict` valid、`openspec validate --changes` 17/0、`git diff --check` exit 0。
- 2 个改动文件 CRLF 保持（146/146 与 141/141），4 个 change 文档纯 LF。

## 5. 清理子批二：删除 6 个实例化类 + 3 个专属配套类（用户裁定「6 类全删」）

- [x] 5.1 【Scenario: 清理 SHALL 分批且按实证逐类裁定】实证核对 6 个实例化类
      （GameService / MessageService / LoadBalancer / AsyncTaskExecutor / PerformanceAspect /
      DataAccessManager）在配套 bean 图之外零消费者；`PerformanceAspect` 的
      `@Around("@annotation(monitored)")` 切点对应的 `@Monitored` 注解全库仅自身文件 1 处使用
      （切面空转、不织入业务）；`AsyncTaskExecutor` 的 `@PreDestroy` 只 shutdown 自有执行器。
      落点：`common/src/main/java/.../common/{service,share}/`（删除 9 文件）。
- [x] 5.2 【Scenario: 清理 SHALL 分批且按实证逐类裁定】核对 3 个专属配套类
      `ServerRegistryService` / `PerformanceMonitor` / `VirtualThreadManager` 只被 6 类 +
      `@Import` 清单引用（闭包闭合），可连带删；
      **保留** `DataAccessService` / `UnifiedCacheService` / `EnvironmentDetector` 及其提供者
      `DataAccessConfig` / `DevAllInOneAutoConfiguration` / `AllInOneConfig`（被 `RepositoryFactory`
      等共享数据源装配链使用，SHALL NOT 连带删，spec scenario 已据此修订）。
- [x] 5.3 `git rm` 9 类文件；`AllInOneImportConfiguration` 移除 9 个 `@Import` 项（75 → 66）+
      订正 1c-B-3 注释；`AllInOneImportCoverageTest` 移除 BATCH 清单 3 项
      （GameService / MessageService / ServerRegistryService）、`assertEquals(75, ...)` → 66。
      两文件保持 CRLF，`mvn spotless:apply` 后 spotless:check 通过。
- [x] 5.4 验证：`mvn clean test` 与 `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS
      （无 `cannot find symbol` / 无悬空同包引用）；用删类后新 jar 原配置启动
      （`RUN_EXIT=124`、`Started` 1、五服按序就绪 1、
      `BeanCreationException` / `NoSuchBeanDefinitionException` / `UnsatisfiedDependencyException` /
      `ClassNotFoundException` / `NoClassDefFoundError` / `BindException` / `[CONFIG ERROR]` / ERROR 行全 0）；
      **保留的数据源链 5 个 bean 仍全部被创建**（DataAccessConfig / DevAllInOneAutoConfiguration /
      SQLiteDataSourceConfig / SQLiteDataAccessService / AllInOneConfig 各 = 1）、
      `sqliteDataAccessService` / `caffeineCacheService` 两个 `@Bean` 仍注册（= 2）、
      9 删除类启动日志零残留（残留的 `LoadBalancer` 字样为 Spring Cloud 框架类，非本项目类）。
      `openspec validate ... --strict` valid、全库 `validate --changes` 17/0、`git diff --check` exit 0。
      `all-in-one` surefire `skipTests=true` 已知，coverage 门禁只作编译期约束（66 项断言随 testCompile 通过），
      SHALL NOT 声称「门禁跑绿」。

### 清理子批二验证证据（基于 HEAD `731258e6` 的工作区，提交前）

- 删除清单：`git rm` 9 文件（6 实例化类 + 3 专属配套类，合计 1991 行）；
  `@Import` 清单 75 → 66（精确 Grep `.class` 条目 = 66）；coverage 断言 75 → 66、BATCH -3 项。
- 全量 `mvn clean test`：10 模块 BUILD SUCCESS（exit 0）；`mvn clean install -DskipTests`：BUILD SUCCESS（exit 0）。
- 启动实证日志 `/tmp/del9_run.log`：RUN_EXIT=124、Started 1、五服按序就绪 1、上述异常与 ERROR 行全 0；
  保留数据源链 5 bean 各 = 1、2 个 `@Bean` 仍注册、9 删除类零残留。
- `openspec validate audit-common-share-dead-beans --type change --strict` valid、
  `openspec validate --changes` 17 passed / 0 failed、`git diff --check` exit 0。
- 2 个 Java 文件 CRLF 保持、3 个 change 文档纯 LF。

## 审计批次验证证据（第一批，基于 HEAD `c08f7bd3` 的工作区）

- 启动：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && timeout 60 java -jar all-in-one/target/all-in-one-1.0.0.jar`
  → `RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、
  ` ERROR ` 行 0（日志 `/tmp/audit_beans_run.log`，14029 行）。
- 9 类实例化精确计数与条件评估结论见 design 决策 3；配套 bean 图见 design 决策 3 表格。
- 本轮零 Java / 配置改动，`git status` 仅新增本 change 文档。
- `openspec validate audit-common-share-dead-beans --type change --strict`：valid（exit 0）。
- `openspec validate --changes`：全绿（含本新 change）。
- `git diff --check`：exit 0；4 个 change 文档纯 LF。

## 6. 清理子批三：删除 communication 9 类 + ServerInstance（用户裁定「登记并清理 10 类」）

- [x] 6.1 【Scenario: 清理 SHALL 分批且按实证逐类裁定】四维全库实证（只读，不改代码）：
      `import ...common.share.communication` / `...common.share.distributed` = 0；
      10 类均不在 `AllInOneImportConfiguration` 的 `@Import` 清单（66 项）与 coverage 断言中；
      无 Spring 构造型注解且收窄后的 `@ComponentScan` 只扫 `allinone` 包（运行时不实例化）；
      FQN 字符串 / `Class.forName` / 反射 / 配置引用 = 0（yml `internal-communication` 只是无关配置值）；
      全库 `src/test` 引用 = 0；无同包跨模块声明；包内仅 4 处接口→DTO / Registry→接口闭环。
      C++ 全库命中均为第三方库（Ice / protobuf / json / LuaPlus）与无关通用词，无对应移植语义。
      **三条同名类红线**：`common.distributed.ServiceInstance`（Nacos，11 import +
      `NacosServiceRegistry` 真实方法签名）/ `common.registry.MessageHandlerRegistry`（`ProcessDao`，
      被 Scanner / Config / 2 测试引用）/ `ServerToServerMessageDecoder.ServerMessage`（编解码内部类）
      SHALL 全部保留。落点：无（只读实证）。
- [x] 6.2 【Scenario: 清理 SHALL 分批且按实证逐类裁定】按全限定名精确 `git rm` 10 文件：
      `common.share.communication` 9 类（Message / MessageHandler / MessageHandlerRegistry /
      GameEvent / GameEventHandler / GameEventHandlerRegistry / ErrorMessage / ResponseMessage /
      ServerMessage）+ `common.share.distributed.ServerInstance`。
      SHALL NOT 按简单类名批量删除、SHALL NOT 误删 6.1 三条红线里的活跃同名类。
      `AllInOneImportConfiguration` 的 `@Import` 清单（66 项）与 `AllInOneImportCoverageTest` 的
      `assertEquals(66, ...)` SHALL 保持零改动（这 10 类本就不在清单 / bean 图）。
      落点：`common/src/main/java/.../common/share/{communication,distributed}/`（删除 10 文件）。
- [x] 6.3 验证证据（命令 / exit code / 用例数 / commit，见下方证据块）：全量 `mvn clean test` 与
      `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS；删类后新 jar 原配置启动实证无异常；
      `mvn spotless:check` / `git diff --check` exit 0；
      `openspec validate audit-common-share-dead-beans --type change --strict` valid、
      `openspec validate --changes` 全绿。本批为纯删除、无行为变更可验红，按 spec scenario 既定
      做法改由「全量回归 + 启动实证 + 删除清单实证」承载，SHALL NOT 声称有语义锁测试。
- [ ] 6.4 单独本地 `git commit`（不 push）；6.4 保持未勾选（提交后状态）。

### 清理子批三验证证据（基于 HEAD `4d0a63bf` 的工作区，提交前）

- 删除清单：`git rm` 10 文件（`common.share.communication` 9 + `common.share.distributed.ServerInstance`）；
  删后包外 `import ...share.communication|distributed` = 0、两目录已空（Glob 无文件）；
  `git status --short` 仅 10 个 `D`、无其它改动。
- 装配零改动：精确 Grep `AllInOneImportConfiguration.java` 的 `.class` 条目 = 66、
  `AllInOneImportCoverageTest.java` 的 `assertEquals(66, ...)` = 66；两文件 `git status` 为空。
- 保全实证：`common.distributed.ServiceInstance` / `common.registry.MessageHandlerRegistry` /
  `common.connection.ServerToServerMessageDecoder` 三文件 `test -f` 均为 OK。
- 全量回归：`mvn clean test` exit 0（`/tmp/audit_comm_test.log`，各模块 Tests run 汇总
  Failures/Errors 全 0，10 模块 BUILD SUCCESS）；`mvn clean install -DskipTests` exit 0
  （`/tmp/audit_comm_install.log`，无 `cannot find symbol` / 缺类异常）。
- 启动实证：`timeout 60 java -jar all-in-one/target/all-in-one-1.0.0.jar`，
  `/tmp/del10_run.log` 13979 行，`RUN_EXIT=124`、`Started AllInOneApplication` 1、
  `All 5 core servers verified in dependency order` 1、
  `BeanCreationException` / `NoSuchBeanDefinitionException` / `UnsatisfiedDependencyException` /
  `ClassNotFoundException` / `NoClassDefFoundError` / `[CONFIG ERROR]` / ` ERROR ` 行全 0；
  被删 10 类启动日志零残留（`common.share.communication` / `ServerInstance` 计数 0）。
- `mvn spotless:check` exit 0（`/tmp/audit_comm_spotless.log`）、`git diff --check` exit 0。
- `openspec validate audit-common-share-dead-beans --type change --strict` valid、
  `openspec validate --changes` 全绿。
- 3 个 change 文档（design / tasks / spec）保持纯 LF。

## 7. B 簇裁定：5 个按接口注入活类（用户裁定「登记结论 + 永久例外裁定」）

- [x] 7.1 【Scenario: 带条件或框架层注入的活类 SHALL 登记为永久例外】四维全库实证（只读，
      零代码改动）：确认确切名单为 `InMemoryGateTokenService` / `RedisGateTokenService` /
      `ServerHeartbeatDeserializerConfig` / `NacosServiceDiscovery` / `NacosServiceRegistry`
      （源自 `scene-global-actor-and-di-migration/design.md:843-848` 的 4 接口 5 实现类 +
      历史会话点名）；逐个 Read 注解形态、Grep `@Import` 清单 / coverage `BATCH_1D1` /
      `batchClassesShallKeepStereotypes()` 语义锁 / 4 接口注入点；确认编译期 Dagger 图对 4 接口
      零绑定、5 类仍是 Spring bean、均有真实业务消费者（gate 令牌 / Nacos 注册发现 / 心跳反序列化）、
      C++ 全库无对应移植语义。落点：无（只读实证）。
- [x] 7.2 【Scenario: 带条件或框架层注入的活类 SHALL 登记为永久例外】裁定登记：4 类
      （InMemory / Redis / NacosDiscovery / NacosRegistry）因 coverage 语义锁、条件 bean 语义、
      框架层反查注入、跨边界桥梁 4 个约束 SHALL 保持「Spring bean + 按接口注入」形态，登记为
      8.2d 注解清除永久例外，SHALL NOT 清注解 / 改清单 / 迁移入图；`ServerHeartbeatDeserializerConfig`
      记为已完成的迁移样板（8.2b-2 / 8.2d-2-4c）。结论收口 `scene-global-actor-and-di-migration`
      8.2d-2-2 follow-up 的「5 个按接口注入活类需裁定」，该 change 本轮不改、状态联动留其归档收口。
      **纯文档**：仅 design / tasks / spec 三个 change 文档，SHALL NOT 改任何 Java 代码、
      `@Import` 清单或 `AllInOneImportCoverageTest` 语义锁。
- [x] 7.3 验证：`openspec validate audit-common-share-dead-beans --type change --strict` valid、
      `openspec validate --changes` 全绿、`git diff --check` exit 0；
      `git status --short` 仅 3 个 change 文档 `M`、零 Java / 配置改动；
      4 个 change 文档保持纯 LF。本批为纯裁定登记、无行为变更可验红，无语义锁测试，
      改由「全库 Grep 实证 + spec validate + 空白检查」承载。
- [ ] 7.4 单独本地 `git commit`（不 push）；7.4 保持未勾选（提交后状态）。

### B 簇裁定验证证据（基于 HEAD `2859ba49` 的工作区，提交前）

- 名单实证：`scene-global-actor-and-di-migration/design.md:844-846` 列 4 接口
  `GateTokenService`(7) / `DeserializerConfigSource`(12) / `ServiceDiscovery`(16) /
  `ServiceRegistry`(2)；历史会话点名 5 实现类，与当前 Grep `implements (4 接口)` 结果吻合
  （GateTokenService 2 实现、DeserializerConfigSource common 侧 1、Discovery/Registry 各 1）。
- 形态实证：Read 5 类注解统计（InMemory `@Component`+`@Value` / Redis `@Service`+`@Primary`+
  `@ConditionalOnBean`+`@Value` / ServerHeartbeat 仅 2×`@MessageDeserializer` 无构造型 /
  Discovery `@Component`+`@Autowired`+`@Value`×5+`@PreDestroy` / Registry `@Component`+`@Value`×4+
  `@PreDestroy`）；`ExplicitCollectionConfigTest:152` 断言 ServerHeartbeat 零 `@Component`。
- 注册实证：`AllInOneImportConfiguration.java:115/116/125/126` 导入 4 类；
  `AllInOneImportCoverageTest.java:45/46/55/56` 的 `BATCH_1D1` 含 4 类、`:79` 的
  `batchClassesShallKeepStereotypes()` 断言保留构造型注解（永久例外硬约束）。
- 消费者实证：`GateTokenService` balance `BalanceLoginHandler`/`BalanceServerConfiguration`、
  gate `SimpleLoginHandler`/`GateServerConfiguration`/`GateNettyServer`；`ServiceDiscovery`
  balance `ServerManager`/图入口/seed、login 图入口、`BalanceSingletonModule.provideServerManager`；
  `ServiceRegistry` `VirtualThreadNettyServer:73` 框架基类 `@Autowired` + `:313` Nacos 强制显式失败；
  `DeserializerConfigSource` `ExplicitCollectionConfig` / `MessageDeserializerScanner` / 装配点。
- 编译期图：全库 `di` / `bootstrap` 包 Grep 4 接口零 `@Provides` / `@Binds` / `new Nacos*` 绑定，
  确认 5 类仍是 Spring bean（非图构造）。
- 语义锁 / 条件 / C++：`RedisGateTokenService` `@ConditionalOnBean(StringRedisTemplate.class)`；
  `SceneServerApplication.java:14-19` excludeFilter 排除 `RedisGateTokenService` 与 `common.share.*`；
  C++ 全库 Grep「ServerInstance / ServiceInstance / ResponseMessage / GameEventHandler」命中均为
  第三方库（Ice / protobuf / json / LuaPlus）与无关通用词，无对应移植语义。
- 验证：`openspec validate ... --strict` valid、`--changes` 全绿、`git diff --check` exit 0；
  `git status --short` 仅 3 个 change 文档 `M`。

## 8. C 簇复核：3 组同名类全限定名（用户裁定「登记结论 + 订正权威清单」）

- [x] 8.1 【Scenario: 同名类的导错包与运行时注册冲突 SHALL 逐项复核】四维全库实证（只读，
      零业务 Java 改动）：定位 3 组同名类的 6 个 FQN（`common.inventory.InventoryManager` /
      `common.quest.QuestManager` / `common.share.cache.CacheManager` 与
      `centralserver.inventory.InventoryManager` / `centralserver.quest.QuestManager` /
      `centralserver.cache.CacheManager`）；逐个 Read 注解形态、`@Import` 清单与 coverage
      `BATCH_1D1`、`CentralMiscConfiguration` 的 `@Bean("central-*")`、4 组接口/类引用点；
      核对启动日志 bean 名（FQN vs `central-*`）、`BeanDefinitionOverrideException` /
      `ConflictingBeanDefinitionException` = 0、6 类零 `@Entity`/`@Table`/`@Repository`；
      确认 central 模块所有短名引用 import 的都是 central 侧 FQN（Inv 5 / Quest 8）、
      common 侧 3 FQN 全库零 import、`CentralActorExecutor:12` 短名是 Javadoc 文字。
      C++ 全库无对应移植语义。落点：无（只读实证）。
- [x] 8.2 【Scenario: 同名类的导错包与运行时注册冲突 SHALL 逐项复核】结论登记 + 权威清单
      订正：把「6 FQN / 无导错包 / bean 名错开 / 无 JPA 冲突 / 两 CacheManager 条件未激活」
      写入 design；把 `.codebuddy/rules/Java代码格式规范.md:155-163` 的 3 行过时描述订正为
      「central 侧注解已清、由 `@Bean("central-*")` 注册；common 侧按类 `@Import`、bean 名为 FQN」
      并补注无 `@Entity`/`@Table`、零导错包、条件未激活。**待裁定点显式登记**：common 侧
      `InventoryManager`/`QuestManager` 零业务消费者、自成实例化 bean 图，与 A 簇子批二已删
      6 类同构，SHALL 另开子批逐类裁定，SHALL NOT 本轮顺手删、SHALL NOT 凭零 import 判死代码。
      **纯文档 / 规则**：仅 3 个 change 文档 + 1 个 `.codebuddy/rules/` 规则文件，
      SHALL NOT 改业务 Java 代码 / `@Import` 清单 / coverage / `CentralMiscConfiguration`。
- [x] 8.3 验证：`openspec validate audit-common-share-dead-beans --type change --strict` valid、
      `openspec validate --changes` 全绿、`git diff --check` exit 0；
      `git status --short` 仅 4 个文档 `M`（3 change + 1 规则）、零业务 Java 改动；
      4 个 change 文档与 `Java代码格式规范.md` 均保持纯 LF。本批纯复核、无行为变更可验红，
      无语义锁测试，改由「全库 Grep 实证 + 启动日志核对 + spec validate + 空白检查」承载。
- [ ] 8.4 单独本地 `git commit`（不 push）；8.4 保持未勾选（提交后状态）。

### C 簇复核验证证据（基于 HEAD `47b0d96b` 的工作区，提交前）

- 6 FQN 定位：Grep `(class|interface|enum) (InventoryManager|QuestManager|CacheManager)` 全库
  6 命中，common 3 + central 3，分属 6 个不同包。
- 注解 / 注册实证：common Inv/Quest = `@Component`（无显式名）、`CacheManager` =
  `@Component("redisCacheManager")` + 2 个 `@Conditional`；central Inv/Quest 头部仅
  `@Slf4j` + `@RequiredArgsConstructor`（构造型注解已清），由 `CentralMiscConfiguration:66/95`
  的 `@Bean("central-questManager")` / `@Bean("central-inventoryManager")` 注册，
  `CacheManager` = `@Component("central-cacheManager")` + 3 个 `@Conditional`；
  `@Import` 清单 `:101/105/123/124` 导入 common 3 类 + central CacheManager，
  coverage `BATCH_1D1:36/53/54`。
- 实例化实证（`/tmp/del10_run.log`）：按 FQN 名 common Inv/Quest 各 =1、
  `central-questManager` / `central-inventoryManager` 各 =1、4 个短 bean 名 =0；
  两 CacheManager 条件未激活 =0；`BeanDefinitionOverrideException` = 0、
  `ConflictingBeanDefinitionException` = 0。
- 导错包实证：python 精确统计 common 侧 3 FQN 的 `import ...;` 命中数 = 0/0/0；
  central 侧 `InventoryManager`/`QuestManager` 的 import 全部为 `centralserver.*` FQN
  （5 / 8 文件，含图入口 / 配置 / 业务 / 测试）；`CacheableRepositoryImpl` 的 `CacheManager`
  为同包短名（无 import）；`CentralActorExecutor:12` 为 Javadoc `{@code}` 文字。
- 冲突 / JPA：6 类 `@Entity` / `@Table` / `extends JpaRepository` / `@Repository` 命中全 0；
  无 `getBean(...)` / `@Qualifier` 反查这 3 类；`@Bean` 显式名与 FQN 名互异。
- 规则订正：`.codebuddy/rules/Java代码格式规范.md:161-163` 原写 central `@Service(...)`、
  common「默认短名」，与实证不符，按当前形态订正（详见任务 8.2）。
- 验证：`openspec validate ... --strict` valid、`--changes` 全绿、`git diff --check` exit 0；
  `git status --short` 仅 4 个文档 `M`。
