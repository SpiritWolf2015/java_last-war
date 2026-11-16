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
  → Scenario「本轮只登记不删除」→ 任务 2.2 / 3.1

本 change 为**纯审计**，无语义锁测试（无代码行为变更），config.yaml 的「验红」规则不适用；
可观测行为为「运行日志实证结论」，由任务 1.x 的日志证据承载（C 规则：命令 / exit / commit）。

## 验证证据（本批，基于 HEAD `c08f7bd3` 的工作区）

- 启动：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && timeout 60 java -jar all-in-one/target/all-in-one-1.0.0.jar`
  → `RUN_EXIT=124`、`Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、
  ` ERROR ` 行 0（日志 `/tmp/audit_beans_run.log`，14029 行）。
- 9 类实例化精确计数与条件评估结论见 design 决策 3；配套 bean 图见 design 决策 3 表格。
- 本轮零 Java / 配置改动，`git status` 仅新增本 change 文档。
- `openspec validate audit-common-share-dead-beans --type change --strict`：valid（exit 0）。
- `openspec validate --changes`：全绿（含本新 change）。
- `git diff --check`：exit 0；4 个 change 文档纯 LF。
