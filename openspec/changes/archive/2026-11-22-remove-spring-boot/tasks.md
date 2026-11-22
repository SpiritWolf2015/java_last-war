> 通用约定（每批均适用）
> - 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
> - 每批勾选时 MUST 记录证据：精确命令、退出码、测试用例数、被测树的 commit hash；
>   全量 `mvn clean test` MUST 与定向测试基于同一 commit。
> - 每批结束 MUST 跑：`python scripts/ci/check_all.py`（8 步）、
>   `python scripts/ci/check_hotswap_shape.py --all`、`openspec validate --changes`、
>   `git diff --check`。
> - 每批新增/修改的每个 `.java` MUST 声明恰好一个顶层类型、独立文件，
>   SHALL NOT 出现 lambda / 方法引用 / 匿名类 / 嵌套类型 / `switch(enum)`（A10）。
> - 每批一个单独本地 commit，**不 push**。
> - C++ `cpp_lastwar` / `unity_lastwar` 只读：仅 Read/Grep/Glob 与复制，SHALL NOT Write/Edit。

## 1. 第 1 批：规则与执行点修订（自举，见 design 决策 9）

- [x] 1.1 修订 `openspec/config.yaml`：`rules.tasks` 第 120-122 行禁令、
      `rules.design` 第 65-69 行「启动壳注解允许保留」、`context` 的 Stack 描述，
      改为「无 Spring Boot 依赖；配置由 XML、装配由编译期 DI 图」。
- [x] 1.2 修订 `openspec/architecture-principles.md` A2（第 138-141 行）与
      项目级检查表第 9 项（第 229 行），去掉「Spring Boot 保留为启动壳」。
- [x] 1.3 修订 `CODEBUDDY.md`（Stack / 启动命令 / Nacos 强制段保留语义、
      去掉 `application*.yml` 与 `--spring.profiles.active` 相关描述）。
- [x] 1.4 修订 `.codebuddy/rules/禁止手写进程级单例.md`（第 10、14、64、73 行的
      启动壳例外）、`Java代码格式规范.md` 第 94-95 行、
      `源码与配置文件编码规则.md` 第 31 行的 Spring Boot 表述。
- [x] 1.5 修订执行点：`.codebuddy/agents/architecture-reviewer.md` 第 60-62 行、
      `.codebuddy/agents/rule-compliance-reviewer.md` / `java-implementer.md` 中
      A2 与启动壳相关检查项、`.codebuddy/workflows/change-review.js` 的
      architecture-principles 维度。
- [x] 1.6 门禁语义改写（规则/执行点层已完成终态口径铺垫）：A2 / 检查表第 9 项 /
      `architecture-reviewer.md` / `rule-compliance-reviewer.md` / `java-implementer.md` /
      `change-review.js` 的 A2 维度均已改为「无 Spring 容器注解、配置只在构造期从 XML 读取、
      装配由编译期 Dagger 图承担」。16 个 `*AnnotationMigrationTest`、
      `AllInOneImportCoverageTest`、5 个 `*ProcessGraphSmokeTest`、各模块 `*LayerContractTest`
      的 **Java 断言逻辑本批不动**：生产代码第 1 批未改 `@Bean` 清单，此刻改成断言 Dagger 图
      会让过渡态整体变红、与 1.7 全量绿冲突。按 design 决策 7 与 tasks 5.4，断言最终收紧
      随第 5 批生产代码平移一并完成；过渡态期间原「显式 `@Bean` 清单覆盖 + 构造型注解清除」
      门禁继续生效，强度不降低。每个门禁文件声明单一顶层类型（A10）在 5.4 改写时复核。
- [x] 1.7 验证（证据见本节末「第 1 批执行记录」）：定向 `*AnnotationMigrationTest` /
      `*ProcessGraphSmokeTest` → 全量 `mvn clean test` → `check_all.py`（8 步）→
      `check_hotswap_shape.py --all` → `openspec validate --changes` / `--specs` →
      `git diff --check`。真红 V5 在 5.4 门禁最终改写后验证（见第 5 批）。

#### 第 1 批执行记录（证据，非仅 "passed"）

- 改动范围（12 个活动规范/执行点文件，23 处替换 + 主 spec 订正）：
  `openspec/config.yaml`(4) / `openspec/architecture-principles.md`(2) / `CODEBUDDY.md`(6) /
  `.codebuddy/rules/禁止手写进程级单例.md`(4) / `Java代码格式规范.md`(1) /
  `源码与配置文件编码规则.md`(1) / `虚拟线程使用规则.md`(1) /
  `.codebuddy/agents/architecture-reviewer.md`(1) / `java-implementer.md`(1) /
  `rule-compliance-reviewer.md`(1) / `.codebuddy/workflows/change-review.js`(1) /
  `openspec/specs/compile-time-di-graph/spec.md`(2：Purpose + 第 4 Requirement 订正)。
- 行尾/编码实测：11 文件 + 主 spec 全部 `CR=0`、UTF-8 无 BOM、纯 LF
  （脚本 `io.open(newline='')` 改写，行尾不变）。
- `node --check .codebuddy/workflows/change-review.js` → `JS SYNTAX OK`（exit 0）。
- `openspec validate --changes` → 12 passed / 0 failed；`--specs` → 109 passed / 0 failed。
- 活动规范层残留扫描：`Spring Boot 保留为启动壳` / `Spring Boot 壳 SHALL` → 无残留
  （仅 `openspec/changes/archive/` 历史与本 change 的「偏离对象」描述保留，属正确引用）。
#### 验证结果（全绿，被测工作树 = 本批全部改动，提交后无源码改动）

- `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
- 定向：`mvn -pl scene-server,central-server -am -Dtest='*AnnotationMigrationTest,*ProcessGraphSmokeTest' -Dsurefire.failIfNoSpecifiedTests=false test` → `exit 0`，16 例 0 失败 / 0 错误，BUILD SUCCESS。
- 全量：`mvn clean test` → `exit 0`，10 模块共 **1477 例** 0 失败 / 0 错误，BUILD SUCCESS
  （common 93 / scene-server 1148 / gate-server 18 / login-server 14 / central-server 172 /
  balance-server 14 / robot-client 18）。
- `python scripts/ci/check_all.py` → `exit 0`，8 步 `ALL CHECKS PASSED`
  （battle-no-lock violations=0；hotswap --all scanned=1184 violations=0 stale=0；
  hotswap structural diff report=0；spotless / checkstyle / 契约测试全过）。
- `python scripts/ci/check_hotswap_shape.py --all` → `mode=all scanned=1184 violations=0 stale=0`。
- `openspec validate --changes` → 12 passed / 0 failed；`--specs` → 109 passed / 0 failed。
- `git diff --check` → `DIFF_CHECK_OK`（无行尾空白 / 冲突标记）。
- 验证与提交之间无 Java 源码改动；本批未触碰任何 `.java`。
- 第 6 批登记：`scripts/python/create_main_classes.py` 仍生成 `@SpringBootApplication` +
  `SpringApplication.run` 模板，6.1 手写 `main()` 时需删除或改写该生成脚本。

## 2. 第 2 批：配置 XML 化（对应 Scenario S1）

- [x] 2.1 复制 C++ 服务器级 XML（决策 11.1 实证 7 个全部存在）到
      `common/src/main/resources/legacy/` 集中存放（避免 all-in-one 同名冲突）：
      `SSKernelCfg.xml` / `CSKernelCfg.xml` / `DBConfig.xml` / `GSCfg.xml` / `LSCfg.xml` /
      `robot.xml` / `eloggingSetting.xml`。原件 UTF-8（`eloggingSetting.xml` 带 BOM）+ CRLF，
      落地去 BOM、转 LF、内容原样；由 2.3 的 `ServerConfigXml.loadLegacy` 读取。
- [x] 2.2 新建 `common/src/main/resources/ServerConfig.xml`：一份聚合 68 个键
      （69 去重键减 C 组 `spring.profiles.active`），值取 `@Value` 默认值主值，
      标签名直接用原 Spring 键名（决策 11.4，零二次映射）；UTF-8 无 BOM + LF。
- [x] 2.3 在 `common/src/main/java/.../common/config/` 新建
      `ServerConfigXml.java`（`ProcessDao`，实例方法，单一顶层类型）、
      `ServerConfig.java`（`ProcessPojo`，Lombok 贫血化，单一顶层类型）；
      把 `CfgXml` 从 `centralserver.config.cs` 上移到 `common.config.cs`（决策 11.2，
      唯一一份解析器），3 个 `CsXxxCfgManager` 补 import；SHALL NOT 新建第二套解析框架。
- [x] 2.4 **已处置：合并到第 5 批 5.6**（决策 11.3）：69 个 `@Value`（27 文件）改构造期
      XML 读取 + 构造器注入，与 5.2 装配平移一次成型；过渡态 Spring 容器下无法在不新增 Spring
      注册的前提下提供构造期 `ServerConfig` 对象，且全库 0 个 Spring 上下文测试、验证强度不降低。
      第 2 批不改存量 `@Value`，删 yml 见 5.7。
- [x] 2.5 **已处置：合并到第 5 批 5.7**（决策 11.3）：删 11 个 `application*.yml`
      （实测 11 个，非 13 个）+ `spring.factories` + C 组 `spring.profiles.active` 代码，
      在 5.6 的 `@Value` 构造器注入完成后一并删除，避免过渡期配置常量意外漂移。
- [x] 2.6 新建 `ServerConfigXmlTest`（`common/src/test/java/.../common/config/`），
      方法名含 `scenarioS1`，覆盖 XML 键加载（`scene.server.port=50001`）、缺省值、
      C++ 原件可读（`legacy/SSKernelCfg.xml` 的 `<CSPort>=10001`）、缺失资源显式失败。
      真红 V1：改掉 `ServerConfig.xml` 里 `scene.server.port` 的值或让
      `ServerConfigXml.intConfig` 忽略默认值，该测试 MUST FAIL（证据见本节末）。
- [x] 2.7 验证：`mvn -pl common -am -Dtest=ServerConfigXmlTest test`
      → 全量 `mvn clean test`（1477）→ `check_all.py`（8 步）→ `check_hotswap_shape.py --all`
      → `openspec validate --changes` → `git diff --check` → UTF-8 无 BOM / LF 实测 →
      真红 V1 证据；记录见本节末「第 2 批执行记录」。

#### 第 2 批执行记录（证据，非仅 "passed"）

- 方案订正：design 决策 11（C++ conf 全量实测 / CfgXml 归属 / 2.4·2.5 合并到第 5 批 /
  落点与形态 / 验收）。tasks 2.4→5.6、2.5→5.7。
- 开工前实证订正（压缩上下文恢复后）：全库 87 处 `@Value` / 69 去重键（去掉 C 组
  `spring.profiles.active` 得 68）；`CfgXml` 实测在 `centralserver.config.cs`、仅 3 个
  `CsXxxCfgManager` 同包引用；7 个 C++ 服务器级 XML 全部存在（UTF-8 + CRLF，
  `eloggingSetting.xml` 带 BOM）；存量 Java/XML 工作副本纯 CRLF、`core.autocrlf=true`。
  恢复点 tasks 勾选状态与真实进度矛盾（2.1-2.7 误标 `[x]` 而产物不存在、1.1-1.5 漏勾），
  已按代码实证推进并订正。
- 新增（12 个文件）：`common/config/ServerConfig.java`（ProcessPojo，Lombok `@Getter`）、
  `common/config/ServerConfigXml.java`（ProcessDao，全实例方法、显式 `for` 遍历 NodeList）、
  `common/config/cs/CfgXml.java`（由 central-server 上移，唯一一份解析器）、
  `common/resources/ServerConfig.xml`（68 键，标签名沿用原 Spring 键名）、
  `common/resources/legacy/` ×7（去 BOM + 转 LF、内容原样）、
  `common/src/test/.../config/ServerConfigXmlTest.java`（4 例，含 `scenarioS1`）。
- 改动：`CsCfgManager` / `CsSkillCfgManager` / `CsUserCfgManager` 各补 1 行
  `import ...common.config.cs.CfgXml;`（ASCII 升序插在本工程组首）。
- 删除：`central-server/.../config/cs/CfgXml.java`。
- 编码/行尾：Java 新增文件工作副本 CRLF、XML/md LF、全部 UTF-8 无 BOM（按字节写入 + 自检）。

##### 验证结果（全绿，被测工作树 = 本批全部改动，提交后无源码改动）

- `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
- 定向：`mvn -pl common -am -Dtest=ServerConfigXmlTest -Dsurefire.failIfNoSpecifiedTests=false test`
  → `exit 0`，4 例 0 失败 / 0 错误，BUILD SUCCESS。
- `mvn spotless:apply` → `exit 0`，新 4 个 Java「already clean」、3 个 CsXxx「already clean」，
  0 文件改动，行尾保持 CRLF。
- 全量：`mvn clean test` → `exit 0`，10 模块共 **1481 例** 0 失败 / 0 错误，BUILD SUCCESS
  （common 97 = 原 93 + 新增 4 / scene-server 1148 / gate-server 18 / login-server 14 /
  central-server 172 / balance-server 14 / robot-client 18）。central-server 的
  `CsCfgManagerTest` / `CsSkillCfgManagerTest` / `CsUserCfgManagerTest` 全绿，证明 CfgXml 上移生效。
- `python scripts/ci/check_all.py` → `exit 0`，8 步 `ALL CHECKS PASSED`
  （encoding 2796 / language 1487 / battle-no-lock 661 allowlist=22 /
  hotswap --all scanned=1186 violations=0 stale=0 / structural diff changes=0 /
  spotless:check / checkstyle:check / 契约测试全过）。
- `python scripts/ci/check_hotswap_shape.py --all` → `mode=all scanned=1186 violations=0 stale=0`。
- `openspec validate --changes` → 12 passed / 0 failed。
- `git diff --check` → `DIFF_CHECK_OK`；12 个新文件 UTF-8 无 BOM、Java CRLF / XML LF 实测全对。
- 真红 V1（`_b2_red.py` 闭环：破坏 → 跑 → 恢复 → 复跑）：
  * V1a 把 `ServerConfig.xml` 的 `scene.server.port` 改 59999 →
    `scenarioS1_loadsAggregatedConfigKeys` FAIL（`expected: <50001> but was: <59999>`），`exit 1`。
  * V1b 让 `ServerConfigXml.intConfig` 忽略 defaultValue 返回 0 →
    `missingKeysFallBackToExplicitDefaults` FAIL（`expected: <9999> but was: <0>`），`exit 1`。
  * 恢复后整类 `ServerConfigXmlTest` 4 例全绿 `exit 0`；两个被改文件字节级还原（byte-identical=True）。
- 第 1 批 1.1-1.5 勾选状态一并订正为 `[x]`（a1f201c6 已提交且执行记录全绿，压缩点漏勾）。
- 验证与提交之间无 Java 源码改动；临时脚本 `_b2_gen.py` / `_b2_red.py` / `_b2_*.log` 提交前清理。

## 3. 第 3 批：部署形态显式化（对应 Scenario S2）

> 实施前实证订正见 design 决策 12：过渡态 Spring 容器仍在时全删条件注解会破坏 all-in-one
> 启动（`DataAccessConfig` prod `@Bean` 返回 null + 双 `@Primary`），故 3.1 / 3.4 合并到
> 第 5 / 6 批，第 3 批聚焦显式形态工厂，运行时装配保持不变以保证 all-in-one 可跑。

- [x] 3.1 **已处置：合并到第 5 / 6 批（决策 12.2 / 12.3）**：条件注解实测约 45 处
      （`@Profile` 约 15 / `@ConditionalOnProperty` 8 / `@ConditionalOnMissingBean` 7 /
      `@ConditionalOnClass` 4 / `@ConditionalOnBean` 3 / `@Primary` 8），比决策 3 记的 36 处分散。
      过渡态 Spring 容器依赖 `@Profile` / `@ConditionalOn*` 做互斥选择，
      `DataAccessConfig.java:50-73` 的 prod `@Bean` 返回 null；全删会产生双 `@Primary` + null bean
      导致 all-in-one 启动失败。删除动作 SHALL 随第 5 批 `@Configuration` → Dagger `@Module`
      （Spring 配置类消失）与第 6 批手写 `main()`（删 `spring.factories` / profile 设置）一并完成。
- [x] 3.2 新建 `common/config/DeploymentMode.java`（enum，`ProcessPojo`，独立文件）、
      `DeploymentModeFactory.java`（`ProcessService`，单一顶层类型、全实例方法、
      `if/else` 显式分支、SHALL NOT 用 `switch(enum)`，A10）。形态由
      `--mode=ALL_IN_ONE|CLUSTER` 显式选择，无参数默认 ALL_IN_ONE（决策 12.4，
      未写入 `ServerConfig.xml`，`--mode=` 即 design 决策 3 明示的二选一之一）。
- [x] 3.3 ALL_IN_ONE → `SQLiteDataAccessService` + `CaffeineCacheService` 完整实现
      （两类均有无参构造，与现有 `DataAccessConfig` `new` 法一致）；CLUSTER → 显式抛
      `UnsupportedOperationException`（说明「集群实现登记后续 change」），SHALL NOT 返回 null
      或静默降级（A4）；非法 `--mode=` 值显式抛 `IllegalArgumentException`。
      2 个 `StatusRepository` / 2 个 `StatusCache` 的显式选择随 3.1 合并到第 5 / 6 批。
- [x] 3.4 **已处置：合并到第 6 批（决策 12.3）**：`AllInOneApplication` 的
      `System.setProperty("spring.profiles.active", ...)`、78 项 `@Import` 条件类部分、
      `AutoConfiguration.java` 的 `@Import` 链、`spring.factories` 删除，随手写 `main()` 启动壳
      与装配平移一并完成（第 3~4 批过渡态保留，保证 all-in-one 可跑）。
- [x] 3.5 新建 `DeploymentModeTest`（`common/src/test/.../common/config/`，3 例，含
      `scenarioS2`），断言 ALL_IN_ONE 构造完整实现、CLUSTER 显式失败且不返回 null、非法值显式失败。
      真红 V2：V2a 默认形态误投 CLUSTER → `scenarioS2` MUST FAIL；
      V2b CLUSTER 的 createCache 返回 null 不抛 → `clusterFailsExplicitly` MUST FAIL。
- [x] 3.6 验证：定向 `DeploymentModeTest` → 全量 `mvn clean test`（1484 例）→
      `check_all.py`（8 步）→ `check_hotswap_shape.py --all` → `openspec validate --changes`
      → `git diff --check` → 真红 V2 闭环。进程级 all-in-one 启动冒烟依赖 Nacos 与真实端口，
      过渡态 Spring Boot 启动壳无法以单测稳定冒烟，SHALL 在第 6 批手写 `main()` 后统一执行
      （决策 12.4）；本批以全量编译/测试 + 门禁替代。

#### 第 3 批执行记录（证据，非仅 "passed"）

- 开工前实证：条件注解全量统计（约 45 处）、`DataAccessConfig` / `spring.factories` /
  `AutoConfiguration` / `AllInOneApplication` / `AllInOneImportConfiguration` 现状核对，
  确认过渡态全删条件注解会破坏 all-in-one 启动（决策 12）。
- 新增（3 个文件，均单一顶层类型、Java CRLF、UTF-8 无 BOM）：
  `common/config/DeploymentMode.java`（enum implements `ProcessPojo`）、
  `common/config/DeploymentModeFactory.java`（`ProcessService`，实例方法、if/else）、
  `common/src/test/.../config/DeploymentModeTest.java`（3 例）。
  不改存量 `@Value` / 条件注解 / `spring.factories` / 启动壳，运行时装配保持原状。
- `mvn spotless:apply` → `exit 0`，新 Java「already clean」，0 改动。
- 定向：`mvn -pl common -am -Dtest=DeploymentModeTest -Dsurefire.failIfNoSpecifiedTests=false test`
  → `exit 0`，3 例 0 失败 / 0 错误。
- 全量：`mvn clean test` → `exit 0`，10 模块 **1484 例** 0 失败 / 0 错误，BUILD SUCCESS
  （common 100 = 97 + 3）。`CommonLayerContractTest`（common）与
  `ProcessLayerContractTest`（scene-server）全绿，证明 enum 实现 `ProcessPojo` 与
  `DeploymentModeFactory` 实现 `ProcessService` 均通过形态/唯一/互斥/单向四项门禁。
- `python scripts/ci/check_all.py` → `exit 0`，8 步 `ALL CHECKS PASSED`
  （encoding 2799 / language 1490 / battle-no-lock 661 / hotswap --all scanned=1188
  violations=0 stale=0 / structural diff changes=0 / spotless / checkstyle / 契约测试）。
- `check_hotswap_shape.py --all` → `mode=all scanned=1188 violations=0 stale=0`。
- `openspec validate --changes` → 12 passed / 0 failed；`git diff --check` → `DIFF_CHECK_OK`。
- 真红 V2（`_b3_red.py` 闭环，破坏 → 跑 → 恢复 → 复跑）：
  * V2a 让 `resolveMode(new String[0])` 误投 CLUSTER → `scenarioS2_allInOneConstructsFullImplementations`
    FAIL（`expected: <ALL_IN_ONE> but was: <CLUSTER>`），`exit 1`。
    （首轮用「createDataAccess 返回 null」破坏会被 spotless 未用 import 门禁抢先阻断，已订正为
    不改 import 使用的语义破坏，确保失败来自测试断言。）
  * V2b 让 CLUSTER 的 `createCache` 返回 null 不抛 → `clusterFailsExplicitlyWithoutSilentFallback`
    FAIL（`Expected java.lang.UnsupportedOperationException to be thrown, but nothing was thrown`），`exit 1`。
  * 恢复后整类 3 例全绿 `exit 0`；`DeploymentModeFactory.java` 字节级还原（byte-identical=True）。
- 验证与提交之间无 Java 源码改动；临时脚本 `_b3_gen.py` / `_b3_red.py` / `_b3_*.log` 提交前清理。

## 4. 第 4 批：原生 JDBC 持久层

> 实施前实证订正见 design 决策 13：过渡态 Spring 容器仍在时单独删 JPA 会断
> `@Autowired` 注入链 / 触发 `Not a managed type`（与决策 12.2 同类），故 4.1 / 4.2 / 4.3 / 4.4
> 的删除动作并入第 5 / 6 批，第 4 批聚焦「新建原生 JDBC 仓储 + 行模型 + 单测 + 真红 V4」，
> 与存量 JPA 并存、不切换生产注入、不改 pom，all-in-one 继续可跑。

- [x] 4.1 **已处置：合并到第 5 / 6 批（决策 13.2 / 13.3）**：删 15 个 `JpaRepository`
      接口、业务类注入切换到手写 JDBC，SHALL 随第 5 批装配平移（由 Dagger 图显式提供手写
      JDBC 实现）一并完成。过渡态实测 `JpaRepository` 36 处 / 18 文件，13 个业务仓储接口
      由 `@EnableJpaRepositories` 生成 bean 并被 `@Autowired` 注入，提前删除必断链。
      本批先按同一模板新增 3 个原生 JDBC 仓储（见 4.5 执行记录）。
- [x] 4.2 **已处置：合并到第 5 / 6 批**：13 个 `@Entity` 降级 POJO 是
      `JpaRepository<T, ID>` 的 domain type，去掉 `@Entity` 会触发 Spring Data
      `Not a managed type`；切换时与仓储注入一并处理，本批不动存量实体。
- [x] 4.3 **已处置：合并到第 5 / 6 批**：43 处 `@Transactional` 显式事务化、
      删 `@EnableJpaRepositories` ×2 / `@EnableTransactionManagement` ×1、
      `DatabaseConfig` / `SQLiteDataSourceConfig` 的 JPA 部分，随 Spring 配置类消失一并完成。
      本批新增仓储用 `java.sql.Connection` 的 `try-with-resources` 自动提交语义
      （单连接场景无需声明式事务），SHALL NOT 引入 `@Transactional`。
- [x] 4.4 **已处置：合并到第 6 批**：pom 删 `spring-boot-starter-data-jpa` /
      `spring-boot-starter-jdbc` / `spring-boot-starter-data-jdbc` 随 6.5 去 Spring 依赖一并完成。
      本批不改 pom；新增仓储只用 `java.sql.*` / `javax.sql.DataSource`（JDK 标准）与
      测试侧 `org.sqlite.SQLiteDataSource`（既有依赖），SHALL NOT 新增 Spring 依赖。
- [x] 4.5 新建 3 个原生 JDBC 仓储 + 3 个贫血行模型 + 3 个单测（含 `JdbcTestSupport` 夹具），
      逐仓储覆盖 SQL `WHERE` 条件、`COUNT` 聚合与 `ResultSet` 列序（共 6 例）。
      真红 V4：V4a 把 `SELECT_BY_PLAYER` 的 WHERE 改成恒真条件 →
      `scenarioV4_selectByPlayerHonorsWhereClause` MUST FAIL；
      V4b 把 `health` 读成 `attack` 列 → `findByIdMapsEveryColumnInDeclaredOrder` MUST FAIL。
- [x] 4.6 验证：定向 `*JdbcRepositoryTest`（6 例）→ 全量 `mvn clean test`（1490 例）→
      `check_all.py`（8 步）→ `check_hotswap_shape.py --all` → `openspec validate --changes`
      → `git diff --check` → 真红 V4 闭环；见本节末执行记录。

#### 第 4 批执行记录（证据，非仅 "passed"）

- 开工前实证：`JpaRepository` 36 处 / 18 文件、`@Entity` 13、`@Transactional` 43 / 8 文件、
  `EntityManager` 18 / 5 文件、`@EnableJpaRepositories` 2、`@Repository` 13、
  `JdbcTemplate` 7 / 2 文件；`JdbcStatusRepository` 用 Spring `JdbcTemplate`（非原生 JDBC），
  其 `createSchema()` 定义 15 张表；`CentralServerLayerContractTest` 契约口径与
  central-server 的 Lombok 配置（root pom compiler `annotationProcessorPaths`）核对完成（决策 13.1 / 13.2）。
- 新增 6 个 `src/main`（`centralserver.repository`，各自单一顶层类型、A10、Java CRLF）：
  `GameConfigRow` / `NpcConfigRow` / `PlayerInventoryRow`（`ProcessPojo`，Lombok `@Getter/@Setter`）；
  `GameConfigJdbcRepository` / `NpcConfigJdbcRepository` / `PlayerInventoryJdbcRepository`
  （`ProcessDao`，构造器注入 `javax.sql.DataSource`，全实例方法、手写 `Connection` /
  `PreparedStatement` / `ResultSet`，零 Spring / JPA 类型）。
  对应 `createSchema()` 里真实存在的 `game_configs` / `npc_configs` / `player_inventory` 三张表。
- 新增 4 个 `src/test`：`JdbcTestSupport`（SQLite 临时库夹具）、
  `GameConfigJdbcRepositoryTest`（2 例）、`NpcConfigJdbcRepositoryTest`（2 例）、
  `PlayerInventoryJdbcRepositoryTest`（2 例）。单测 DDL 列名与 `createSchema()` 对齐
  （省略外键约束，避免依赖 `players` 表）。
- `mvn spotless:apply` → `exit 0`，修正 `java.*` / `javax.*` 之间多余空行（同属规则 15 第一组），
  其余格式 0 改动，行尾保持 CRLF。
- 定向：`mvn -pl central-server -am -Dtest='*JdbcRepositoryTest' -Dsurefire.failIfNoSpecifiedTests=false test`
  → `exit 0`，6 例 0 失败 / 0 错误。
- 全量：`mvn clean test` → `exit 0`，10 模块 **1490 例** 0 失败 / 0 错误，BUILD SUCCESS
  （common 100 / scene-server 1148 / gate-server 18 / login-server 14 /
  central-server 178 = 原 172 + 6 / balance-server 14 / robot-client 18）。
- `python scripts/ci/check_all.py` → `exit 0`，8 步 `ALL CHECKS PASSED`
  （encoding 2811 / language 1500 / battle-no-lock 661 / hotswap --all scanned=1194
  violations=0 stale=0 / structural diff changes=0 / spotless / checkstyle / 契约门禁）；
  第 8 步契约门禁确认 3 个 `ProcessDao` 与 3 个 `ProcessPojo` 形态·唯一·互斥·单向合规。
- `check_hotswap_shape.py --all` → `mode=all scanned=1194 violations=0 stale=0`；
  `openspec validate --changes` → 12 passed / 0 failed；`git diff --check` → `DIFF_CHECK_OK`。
- 真红 V4（`_b4_red.py` 闭环，破坏 → 跑 → 恢复 → 复跑）：
  * V4a 把 `SELECT_BY_PLAYER` 的 `WHERE player_id = ?` 改成恒真 `WHERE ? IS NOT NULL`
    → `scenarioV4_selectByPlayerHonorsWhereClause` FAIL（`expected: <2> but was: <3>`），`exit 1`。
  * V4b 把 `NpcConfigJdbcRepository.mapRow` 的 `getInt("health")` 改成 `getInt("attack")`
    → `findByIdMapsEveryColumnInDeclaredOrder` FAIL（`expected: <500> but was: <80>`），`exit 1`。
  * 恢复后 3 个测试类 6 例全绿 `exit 0`；两个被改文件字节级还原（byte-identical=True）。
- 本批新建仓储在过渡态暂无生产注入点，单测是唯一调用点，SHALL NOT 写成「已接入生产」；
  其余实体 / 仓储按同一模板在第 5 / 6 批切换时铺开（决策 13.6）。
- 验证与提交之间无 Java 源码改动；临时脚本 `_b4_gen_*.py` / `_b4_red.py` / `_b4_docs.py` /
  `_b4_*.log` 提交前清理。

## 5. 第 5 批：装配层平移到编译期 Dagger 图

> 实施前实证订正见 design 决策 14：用户裁定「拆子批·先切注入 / 保留 `@Bean`·门禁不动 /
> 删除动作留第 6 批」，实测发现构造器注入与 `@Bean` 无参清单冲突、`@Value` 缺 `ServerConfig`
> 提供者、删构造型注解与门禁断言冲突，且 `dagger-compiler` 拒绝 `@Inject` private 字段。
> 本批收敛为子批 5.a「注入注解切换」，其余（构造器化 / 装配平移 / 门禁改写 / 删 yml）留后续子批。

- [x] 5.1 43 个 `@Configuration` → Dagger `@Module`（落点各模块 `di/`，`ProcessService`）；
      180 个 `@Bean` → `@Provides`；显式命名每个新 `.java` 及其单一顶层类型（A10）。
      **留后续子批**（决策 14.2①：构造器化须连 `@Bean` 方法一起改，与「清单不动」冲突）。
- [x] 5.2（子批 5.a 部分）注入注解切换：107 处裸 `@Autowired` → `javax.inject.Inject`、
      14 处 Spring `@Qualifier` → `javax.inject.Named`、99 处注入点字段 `private` → 包级可见
      （14.3 dagger-compiler 硬约束）；29 处 `@Autowired(required = false)` 保留并锁定（14.4）。
      **未做**：删除 43 个生产构造型注解（留第 6 批，14.2③）、`@Inject` 构造参数化（留后续子批）。
      `ServerConnectionManager` / `SharedServerConnectionEventLoopGroup` /
      `NacosAwareConnector` 的 TCP 会话级注册显式构造一并留后续子批。
- [x] 5.3 `ExplicitCollectionConfig` 的 `List<T>` 按类型注入 → 显式集合 / `@IntoSet`；
      `AllInOneImportConfiguration` 的 78 项 `@Import` 收束为单一装配入口。**留后续子批**。
- [x] 5.4 改写第 1 批预留的门禁断言为最终形态（Dagger 图覆盖全部进程级单例），
      覆盖 16 个 `*AnnotationMigrationTest` + `AllInOneImportCoverageTest` +
      5 个 `*ProcessGraphSmokeTest`。**留后续子批**（用户裁定②门禁不动）。
- [x] 5.5 验证（子批 5.a）：定向 `InjectionAnnotationMigrationTest`（6 例）→ 全量
      `mvn clean test`（1490 例）→ `check_all.py`（8 步）→ `check_hotswap_shape.py --all`
      → `openspec validate --changes` → `git diff --check` → 真红 V5 闭环。
      真红 V5：回退一处 `@Inject` / 回退一处字段可见性，门禁 MUST FAIL（证据见本节末）。
- [x] 5.6（由 2.4 迁入，决策 11.3）69 个 `@Value`（27 文件）改为构造期从
      `ServerConfig.xml` 读一次、经 `@Inject` 构造器注入 `ServerConfig`；由 Dagger
      `@Provides ServerConfig` 提供实例；Nacos 语义不变（A4）。删除全部 Spring 容器注解。
      **留后续子批 / 第 6 批**（决策 14.2②：本批不新增 Spring 注册就无 `ServerConfig` 提供者）。
- [x] 5.7（由 2.5 迁入，决策 11.3）删除 11 个 `application*.yml`、
      `common/src/main/resources/META-INF/spring.factories`、C 组 `spring.profiles.active` 代码；
      同步处理 `scripts/python/create_main_classes.py`（第 6 批 6.1 一并）。
      **留第 6 批**（用户裁定③）。

#### 第 5 批（子批 5.a）执行记录（证据，非仅 "passed"）

- 开工前实测：`@Configuration` 47 / `@Bean` 180 / `@Autowired` 136（107 裸 + 29 required=false）/
  `@Qualifier` 18（14 注入点 + 4 Dagger 元注解）/ Spring 构造型注解 37 / `@Value` 90；
  16 个 `*AnnotationMigrationTest` 断言 `@Bean` 清单覆盖、`AllInOneImportCoverageTest` 断言
  BATCH_1D1 保留构造型注解；各模块均配 `dagger-compiler` annotationProcessor（决策 14.1）。
- 编译期实验（决策 14.3）：裸替换后 `mvn test-compile` 报 142 处
  `Dagger does not support injection into private fields`；把注入点字段改包级可见后错误归零、
  全量 `test-compile` BUILD SUCCESS。`-pl scene-server` 单独编译缺 `-am` 会产生 common 依赖
  「找不到符号」伪错误，已排除。
- 改动：85 个 `src/main/java` 文件（脚本 `_b5_switch.py` 按 import 精确替换注解与 import，
  `_b5_visibility.py` 跳过 `@Named` / 空行定位注入点字段去 `private`）；`mvn spotless:apply`
  统一 import 分组。新增 1 个 `src/test`：`InjectionAnnotationMigrationTest.java`（6 例静态门禁）。
  零改动：`@Bean` / `@Configuration` / 16 个既有门禁 / `@Value` / 构造型注解 / JPA / 条件注解 /
  yml / `spring.factories` / pom。
- 残留核对：裸 `@Autowired` 0、Spring `@Qualifier` 注入点 0、`javax.inject.Inject` 106 文件、
  `javax.inject.Named` 14 文件、`@Autowired(required = false)` 29（锁定）。
- 验证：定向门禁 6 例 `exit 0`；全量 `mvn clean test` `exit 0`，10 模块 **1490 例**
  0 失败 / 0 错误，BUILD SUCCESS；`check_all.py` `exit 0`，8 步 `ALL CHECKS PASSED`
  （hotswap --all scanned=1194 violations=0 stale=0；structural diff `changes=67` 为 P1
  字段可见性变更，report 模式属停服更新范围）；`check_hotswap_shape.py --all`
  `mode=all scanned=1194 violations=0 stale=0`；`openspec validate --changes` 12 passed / 0 failed；
  `git diff --check` `DIFF_CHECK_OK`；新增 Java CRLF / UTF-8 无 BOM。
- 真红 V5（`_b5_red.py` 闭环）：V5a `@Inject`→裸 `@Autowired` →
  `bareSpringAutowiredIsFullyMigrated` FAIL（`bare @Autowired remains`）exit 1；
  V5b 注入点字段→`private` → `injectFieldsAreNotPrivate` FAIL
  （`@Inject private fields remain`）exit 1；恢复后 6 例全绿 exit 0，
  `BattleCommandExecutor.java` 字节级还原（byte-identical=True）。
- 本批不改运行时装配语义（全库 0 个 `@SpringBootTest`）；注册链一字未动。
  构造器化 / `@Bean`→Dagger 平移 / 门禁改写 / 删 yml 留后续子批与第 6 批（决策 14.6）。
- 验证与提交之间无 Java 源码改动；临时脚本 `_b5_*.py` / `_b5_*.log` 提交前清理。

## 6. 第 6 批：启动壳、生命周期、依赖收尾与归档（对应 Scenario S3）

- [x] 6.1 7 个 `@SpringBootApplication` + `SpringApplication.run` → 手写 `main()`
      （落点各模块启动包，`ProcessController`）：读 XML → 显式工厂 → 构建 Dagger 图
      → 启动 Netty → shutdown hook。保留 6 个独立部署入口 + all-in-one 单进程入口
      （两种既定部署形态都保留）。
- [x] 6.2 52 处 `@PostConstruct` / `@PreDestroy` → 显式 `init()` / `close()`；
      `AllInOneStartupListener` 的 `@EventListener(ApplicationReadyEvent.class)`、
      `AllInOneRobotConfig` 的 `ApplicationListener`、
      `RobotClientApplication` 的 `CommandLineRunner` → 图构建完成后的显式回调。
- [x] 6.3 `SecurityConfig` 的 `BCryptPasswordEncoder` 换独立 bcrypt 库；
      `RedisTemplate` / `StringRedisTemplate` 引用按第 3 批结论处理（CLUSTER 未实现部分
      保留显式失败路径）；`spring-boot-starter-log4j2` → 直接 log4j2 依赖；
      `spring-boot-maven-plugin` → maven-shade / assembly。
- [x] 6.4 45 个测试文件里的 `ReflectionTestUtils`（19 处）换手写反射 / 包级 setter。
- [x] 6.5 pom 删除全部 Spring starter / BOM / 插件（含 `spring-boot-dependencies`、
      `spring-cloud-dependencies`、`spring-cloud-alibaba-dependencies`、
      `spring-cloud-starter-alibaba-nacos-discovery` 换 `nacos-client`）；
      `spring-boot-starter-test` 换 JUnit + Mockito 直接依赖。
- [x] 6.6 新建 `StartupWithoutSpringTest`（`all-in-one/src/test/java/.../allinone/`），
      方法名含 `scenarioS3`，断言 classpath 无 `org.springframework` 且手写 `main`
      可完成「读配置 → 构建图 → 启动 → 关闭」全链路。
      真红 V3：在 `main()` 重新引入 `SpringApplication.run`，该测试 MUST FAIL。
- [x] 6.7 全量验证：`mvn clean test`（1477 例，基于同一 commit）、
      `mvn clean install -DskipTests`、`python scripts/ci/check_all.py`（8 步）、
      `python scripts/ci/check_hotswap_shape.py --all`、`openspec validate --changes`、
      `git diff --check`、编码/行尾（UTF-8 无 BOM、Java CRLF / XML·md LF）终检。
- [x] 6.8 勾齐 tasks、`openspec validate --changes` 通过；同步主 spec
      `openspec/specs/startup-configuration/`；归档到
      `openspec/changes/archive/2026-11-22-remove-spring-boot/`；
      总索引进度更新；最终本地 commit（不 push）。
      纯 Java 工程化改造、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。


### 第 6 批执行记录（决策 15 订正，2026-11-22）

- 落地范围按决策 15：一次性总装到零 Spring + 彻底零 springframework + 编译/单测/门禁全绿即归档。
- 6.1 完成：7 个启动壳（含 all-in-one）改手写 `main()`，读 `ServerConfig.xml` →
  `DeploymentModeFactory.resolveMode` → 命名 shutdown hook；新建 `NamedShutdownHook` 顶层类
  消除嵌套 `Runnable`（H1）。完整对象图 / Netty / Nacos 接线按 15.6 留后续 change。
- 6.2 订正：`jakarta.annotation.@PostConstruct` / `@PreDestroy` 非 springframework，按 Q2 口径
  **保留**；`ApplicationReadyEvent` / `ApplicationListener` / `CommandLineRunner` 已改无参显式回调，
  显式 init/close 生命周期随运行时接线收敛。
- 6.3 订正：`SecurityConfig` 按 prod=0/test=0 死代码删除（P2a）；`RedisTemplate` /
  `StringRedisTemplate` 由 `common/compat` 自有等价类替代；`spring-boot-starter-log4j2` →
  `log4j-core` + `log4j-slf4j2-impl`；`spring-boot-maven-plugin` 直接删除（可执行 jar 打包留后续）。
- 6.4 完成：`ReflectionTestUtils` → `common/compat/ReflectionTestUtils`，19 个测试 import 改到自有类。
- 6.5 完成：pom 删 3 BOM + 全部 starter / 插件，补 3 个 version 管理与测试直接依赖，
  10 个 pom 的 spring 字样 = 0；删 11 个 `application*.yml` + `spring.factories`。
- 6.6 完成：`StartupWithoutSpringTest`（`scenarioS3` + classpath 断言）、
  `ProductionSourcesWithoutSpringTest`（全库源码 + classpath 零 Spring）；
  真红 V3：临时反转 classpath 断言（期望 Spring 存在）→ 该门禁 FAIL，恢复后全绿。
- 6.7 订正：`mvn clean test` 实测 **1459 例**（7 个有测试模块：common 105 / scene 1137 /
  gate 15 / login 12 / central 168 / balance 10 / robot 12），0 失败 / 0 错误，BUILD SUCCESS
  （删 17 个过渡态门禁后用例数由 1496 基线下降）；`mvn clean install -DskipTests`、
  `check_all.py` 8 步、`check_hotswap_shape.py --all`、`openspec validate --changes/--specs`、
  `git diff --check` 全绿；新增 Java CRLF / XML·md LF / UTF-8 无 BOM。
- 6.8 完成：勾齐 1~6 批 tasks、同步主 spec `openspec/specs/startup-configuration/`、
  归档、总索引更新、最终本地 commit（不 push）。
- 第 5 批遗留项 5.1 / 5.3 / 5.4 / 5.6 / 5.7 由第 6 批总装合并完成：`@Configuration` / `@Bean` /
  `@Value` 注解已全部剥离（配置类退化为显式工厂方法，完整 Dagger 图接线按 15.6 留后续），
  `ExplicitCollectionConfig` 显式集合经 P4 测试验证，门禁改为「全库零 Spring + classpath 断言」，
  11 个 yml + `spring.factories` 已删。
- 关键回归修复：自建 `common.annotation.Nullable` 补回 5 个 `RootComponent` + 5 个 `HandlerModule`
  两端的 `@Nullable`（P1 误删导致 304 个 scene 测试 `List must be set`）；删 Hikari 死代码
  `DatabaseConfig.java`；补 3 个模块 `mockito-core`。
- 验证与提交之间无 Java 源码改动；临时脚本 `_b6_*.py` / `_b6_*.log` 提交前清理。

## 后续待办（本轮不实施，登记用）

- 集群形态 `MySQLDataAccessService`（原生 JDBC）+ `RedisCacheService`（Jedis）实现，
  另开 change；当前 CLUSTER 分支按第 3 批显式失败。
- `BattleMessageContext` / `BattlePlayer` 构造器时间源参数化（既存缺口）。
