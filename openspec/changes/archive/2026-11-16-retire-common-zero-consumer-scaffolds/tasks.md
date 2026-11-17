# Tasks

## 1. 清理前四维实证（只读，不改代码）

- [x] 1.1 【Scenario: 逐个类产出四维证据】逐个类全库实证（只读）：
      `common.inventory.InventoryManager` / `common.quest.QuestManager` 均为纯 `@Component`
      （193 / 182 行，含内部类）；FQN `import ...;` 全库命中均 = 0；专属业务方法
      （`getPlayerInventory`/`addItem`/`removeItem`/`useItem`/`hasItem` 与
      `getPlayerQuests`/`addQuest`/`completeQuest`/`abandonQuest`）全库调用点均 = 0；
      两包内仅自身文件、`common/src/test` 无对应测试；`getName`/`getId`/`getStatus`
      等短名命中逐项核为其它类型的调用、非本两类消费者。落点：无（只读实证）。
- [x] 1.2 【Scenario: 逐个类产出四维证据】运行时实例化实证：沿用 C 簇复核的
      `/tmp/del10_run.log`（两类 FQN bean 名 `Creating shared instance` 各 = 1），
      且两目录自子批三以来 `git log` 无 Java 改动 → 运行时证据对当前 HEAD `085a83b3` 有效；
      C++ 全库无对应移植语义（Java/Spring 通用管理器脚手架）。落点：无（只读实证）。
- [x] 1.3 【Scenario: 两条注册路径同时纳入实证】核实两条注册路径：all-in-one 靠
      `AllInOneImportConfiguration.java:123/124` 按类 `@Import`；scene-server 独立部署
      `SceneServerApplication.java:11-19` 的 `@ComponentScan` 扫 `common` 包。确认其余独立模块
      不扫 `common`。落点：无（只读实证）。

## 2. 删除与连带改动

- [x] 2.1 【Scenario: 清单与断言随删除同步收敛】`git rm` 2 个文件：
      `common/src/main/java/.../common/inventory/InventoryManager.java`、
      `common/src/main/java/.../common/quest/QuestManager.java`。落点：
      `common/src/main/java/.../common/{inventory,quest}/`（删除 2 文件）。
- [x] 2.2 【Scenario: 清单与断言随删除同步收敛】`AllInOneImportConfiguration.java`
      移除 `:123/:124` 两个 `@Import` 项（66 → 64）+ 订正 L114 失效注释（去掉已删两类的
      「无 @Bean 落点」说明）；`AllInOneImportCoverageTest.java` 的 `BATCH_1D1` 移除
      `:53/:54` 两项（26 → 24 项）、`assertEquals(66, ...)` → 64、两处 `@DisplayName`
      的过时硬编码「29 个 / 78 项」改为按数组表述（SHALL NOT 换新硬编码数字继续过时）。
      两文件保持纯 CRLF。落点：`all-in-one/src/{main,test}/java/.../allinone/config/`。

## 3. 验证

- [x] 3.1 【Scenario: 删类后运行时无悬空依赖】全量回归（`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`
      前置）：`mvn clean test` 与 `mvn clean install -DskipTests` 10 模块 BUILD SUCCESS
      （无 `cannot find symbol` / 缺类异常）；`mvn spotless:check` exit 0。
      勾选时记录命令 / exit code / 用例数 / 测试树 commit。
- [x] 3.2 【Scenario: 删类后运行时无悬空依赖】用删类后新 jar 原配置启动：
      `RUN_EXIT=124`、`Started AllInOneApplication` 1、五服按序就绪 1、
      `BeanCreationException` / `NoSuchBeanDefinitionException` /
      `UnsatisfiedDependencyException` / `ClassNotFoundException` / `NoClassDefFoundError` /
      `BindException` / `[CONFIG ERROR]` / ` ERROR ` 行全 0；共享装配链仍注册、
      被删两类启动日志零残留。勾选时记录日志路径与行数。
- [x] 3.3 `openspec validate retire-common-zero-consumer-scaffolds --type change --strict` valid、
      `openspec validate --changes` 全绿、`git diff --check` exit 0；
      4 个 change 文档纯 LF、2 个 Java 文件纯 CRLF。
- [ ] 3.4 单独本地 `git commit`（不 push）；3.4 保持未勾选（提交后状态）。

### 验证证据（基于 HEAD `085a83b3` 的工作区，提交前）

- **全量回归（任务 3.1）**：`mvn -q spotless:check` exit 0（`/tmp/retire_spotless.log`）；
  `mvn clean test` exit 0（`/tmp/retire_test.log`，10 模块 BUILD SUCCESS，各模块 Tests run
  汇总 Failures/Errors 全 0，scene 160 / balance 14 / robot 18 等，无 `cannot find symbol` /
  `COMPILATION ERROR` / `ClassNotFoundException` / `NoClassDefFoundError`）；
  `mvn clean install -DskipTests` exit 0（`/tmp/retire_install.log`，10 模块 BUILD SUCCESS）。
  三者与定向同基于同一工作区 / 同一 HEAD `085a83b3`。
- **启动实证（任务 3.2）**：第一次 `/tmp/retire_run.log`（timeout 60）`RUN_EXIT=124` 但
  `Started` 0、`BeanCreationException` 6 / ` ERROR ` 14 —— 排查根因为
  `NacosException: gRPC Request/request TimeoutException 3000ms` →
  `Failed to register LoginServer to Nacos` → `BeanCreationException: loginNettyServer`，
  属 Nacos 瞬时 gRPC 超时（环境竞态）；日志中 `ClassNotFoundException` /
  `NoClassDefFoundError` / `NoSuchBeanDefinitionException` / `UnsatisfiedDependencyException`
  全 0、被删两类 FQN 零残留，无一是删类导致的悬空依赖。核查 Nacos 进程 34120 在跑、
  8848 / 9848 / 9849 全 LISTENING、`/nacos/v1/console/health/readiness` 返回 HTTP 200，
  环境健康 → 复跑（**不静默放过失败**）。
  第二次 `/tmp/retire_run2.log`（timeout 75）`RUN_EXIT=124`（持续运行）、
  `Started AllInOneApplication` 1、`All 5 core servers verified in dependency order` 1、
  13997 行、`BeanCreationException` / `NoSuchBeanDefinitionException` /
  `UnsatisfiedDependencyException` / `ClassNotFoundException` / `NoClassDefFoundError` /
  `BindException` / `[CONFIG ERROR]` / `NacosException` / ` ERROR ` 行全 0；
  被删两类（`common.inventory.InventoryManager` / `common.quest.QuestManager`）启动日志零残留、
  共享装配链 `central-questManager` / `central-inventoryManager` 各 =1、
  `Creating shared instance` 456 行（历史成功日志 `del10_run.log` 为 458，同量级）。
- **校验（任务 3.3）**：`openspec validate retire-common-zero-consumer-scaffolds --type change
  --strict` valid（exit 0）、`openspec validate --changes` 13 passed / 0 failed（exit 0）、
  `git diff --check` exit 0；4 个 change 文档纯 LF、2 个 Java 文件纯 CRLF
  （137→135 / 138→136，各减 2 行，行尾未变）。
- **改动清单**：`git rm` 2 文件；`@Import` 清单精确 Grep `.class` = 64；coverage
  `assertEquals(64, ...)`、`BATCH_1D1` 24 项且不含两类 FQN；全库两类 FQN 零残留。

### 追溯链核对（config.yaml A/B/C）

- Requirement「零消费者脚手架的清理 SHALL 先经四维运行时实证」
  → Scenario「逐个类产出四维实证证据」→ 任务 1.1 / 1.2（FQN import / 方法调用点 /
    测试 / 运行时实例化四维证据）
  → Scenario「两条注册路径同时纳入实证」→ 任务 1.3（`@Import` 清单 + `@ComponentScan`）
- Requirement「脚手架清理 SHALL 连带收敛装配清单与覆盖度断言」
  → Scenario「清单与断言随删除同步收敛」→ 任务 2.1 / 2.2（删 2 文件 + 清单 66→64 +
    coverage 数组/断言同步）
  → Scenario「删类后运行时无悬空依赖」→ 任务 3.1 / 3.2（全量回归 + 启动实证）

本 change 为纯删除、无行为变更可验红，无语义锁测试，按 config.yaml 的 C 规则与 B 规则
「不可测项留白」改由「删类后启动无 BeanCreationException / 共享链仍注册 / 被删类日志零残留」
的启动实证 + 全量回归承载，SHALL NOT 声称有语义锁测试。
`all-in-one` 的 surefire 硬编码 `skipTests=true`（已知），coverage 门禁只作编译期 / 文档约束，
64 项断言随全量 `mvn clean test` 的 testCompile 编译通过，SHALL NOT 声称「门禁跑绿」。
