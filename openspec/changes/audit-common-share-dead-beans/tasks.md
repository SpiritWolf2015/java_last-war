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
