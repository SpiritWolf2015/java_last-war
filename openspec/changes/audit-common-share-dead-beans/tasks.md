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
  → Scenario「清理 SHALL 分批且只作用于条件未激活类」（清理子批）→ 任务 4.1 / 4.2

本 change 第一批为**纯审计**（无语义锁测试）；清理子批（任务 4.x）删的是条件未激活类，
无行为变更可验红，改由「删类后启动无 BeanCreationException / 6 保留类仍实例化」的启动实证承载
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

## 审计批次验证证据（第一批，基于 HEAD `c08f7bd3` 的工作区）

- 启动：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && timeout 60 java -jar all-in-one/target/all-in-one-1.0.0.jar`
  → `RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、
  ` ERROR ` 行 0（日志 `/tmp/audit_beans_run.log`，14029 行）。
- 9 类实例化精确计数与条件评估结论见 design 决策 3；配套 bean 图见 design 决策 3 表格。
- 本轮零 Java / 配置改动，`git status` 仅新增本 change 文档。
- `openspec validate audit-common-share-dead-beans --type change --strict`：valid（exit 0）。
- `openspec validate --changes`：全绿（含本新 change）。
- `git diff --check`：exit 0；4 个 change 文档纯 LF。
