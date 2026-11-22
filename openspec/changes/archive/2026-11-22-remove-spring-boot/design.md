## 决策 1：配置 XML 化，复用 C++ 原件与既有解析器

Java 侧已有 `central-server/resources/CSBattleMgr/`、`scene-server/resources/CSBattleMgr/`
下一批从 C++ `conf/CSBattleMgr/` 复制的 XML；`CfgXml.java:16` 的注释已写明
「移植 C++ `boost::property_tree::read_xml` 的等价能力」（JDK DOM + XXE 防护 +
classpath 加载 + 显式默认值），17 个 ConfigManager 在用。**不新建解析框架**，
只把 `CfgXml` 的能力扩展到「服务器级启动配置」。

复制清单（C++ 只读，复制不修改原件；落地时按 UTF-8 无 BOM + LF）：

| C++ 原件 | 目标模块 resources | 承载 |
|---|---|---|
| `conf/SSKernel/SSKernelCfg.xml` | scene-server | CSIP/CSPort/SSID/GSIP/GSPort/GSPWD/ThreadNum/MiniBattleObjNum/BattleFinshProtectTimeSpan/LogAddress/LogPort |
| `conf/CSConfig/CSKernelCfg.xml`（根节点实为 `<GSCfg>`） | central-server | GameWorldID/CSIP/SSPort/GSPort/MaxSSNum/AllSSIndex/redisAddress/redisPort |
| `conf/CSConfig/DBConfig.xml` | central-server / common | `<DB><type><ip><Port><user><pwd><dbname>` |
| `conf/GSKernel/GSCfg.xml` | gate-server | GS 端口与索引 |
| `conf/LSConfig/LSCfg.xml` | login-server | LS 端口 |
| `conf/robot.xml` | robot-client | 机器人参数 |
| `conf/eloggingSetting.xml` | common | 日志 |

文件名与根节点不一致处（如 `CSKernelCfg.xml` 内是 `<GSCfg>`）**保持原件原样**，
由读取侧按实际根节点取值，SHALL NOT 为「对齐命名」改写 C++ 原件。

## 决策 2：69 个配置键的 XML 落点

复用现成 `CfgXml` 读取；`@Value` 一律改为「构造期读一次、经构造器注入」，
SHALL NOT 在业务类里出现配置读取或 Spring 注解。

**A 组 · 映射到 C++ 服务器级 XML（实施时按 C++ 原型核对字段方向）**

`scene.server.port` / `scene.server.host` / `scene.server.id` / `scene.server.password`、
`central.server.host` / `central.server.port` / `central.server.gs-port` /
`central.server.id` / `central.server.name` / `central.server.listen.ip` /
`central.server.listen.port` / `central.server.max.msg.size`、
`gate.server.port` / `gate.server.host` / `gate.server.id`、
`login.server.port` / `login.server.host`、
`db.host` / `db.port` / `db.name` / `redis.host` / `redis.port` /
`log.server.ip` / `log.server.port`、
`spring.datasource.url` / `spring.datasource.username` / `spring.datasource.password` /
`spring.datasource.driver-class-name`（统一收敛到 `DBConfig.xml`）、
`lastwar.battle.mini-battle-obj-num`（`<MiniBattleObjNum>`）、
`lastwar.battle.finish-protect-ms`（`<BattleFinshProtectTimeSpan>`）、
`server.boss-threads` / `server.worker-threads`（`<ThreadNum>`）。

**B 组 · C++ 无对应，Java 新建各模块 `ServerConfig.xml`**

- Nacos：`spring.cloud.nacos.discovery.enabled` / `server-addr` / `namespace` / `group`、
  `lastwar.nacos.wait-timeout-ms`、`nacos.service.register.ip`
  （服务发现语义不变，仍是 Nacos-only，无本地兜底 — A4）
- Netty：`server.host` / `server.idle-time`、`lastwar.netty.auto-start`
- 业务参数：`match.queue.timeout` / `match.team.min.size` / `match.team.max.size` /
  `match.max.teams.per.game` / `battle.max.duration` / `battle.min.players` /
  `battle.max.players` / `battle.room.ttl` / `guild.max.members` / `guild.level.max` /
  `quest.max.active` / `quest.expire.time` / `ranking.update.interval` /
  `ranking.cache.size` / `central.hero.fallback-hero-ids` /
  `central.match.ai-fill-wait-seconds-min` / `central.match.ai-fill-wait-seconds-max` /
  `gate.token.ttl-seconds` / `balance.server.port` / `balance.server.host`
- 战斗阶段与保护：`lastwar.battle.phase.select-hero-seconds` /
  `select-rune-seconds` / `loading-seconds`、`lastwar.battle.offline-check-interval-ms`
- dev DB：`sqlite.database.path` / `sqlite.show-sql` / `sqlite.format-sql`

**C 组 · 直接删除**：`spring.profiles.active`（改由启动参数显式选择，见决策 3）；
13 个 `application*.yml` 全部删除；`spring.factories` 删除。

## 决策 3：两种部署形态显式化（保留既定架构）

`docs/all-in-one/ALL_IN_ONE_IMPLEMENTATION_GUIDE.md:5,24-25` 明确：
all-in-one 单进程 = SQLite + Caffeine；多进程集群 = MySQL + Redis。**两者都保留**，
删除的只是 Spring 的 `@Profile` / `@ConditionalOn*` / `@ConditionalOnMissingBean` /
`@ConditionalOnClass` / `@ConditionalOnBean` / `@Primary` 隐式切换（36 处 / 19 文件）
与 `spring.factories` 的 4 个 AutoConfiguration。

改为启动期由 `ServerConfig.xml` 的 `<DeploymentMode>` 或 `--mode=` 参数显式选择，
经一个显式工厂构造对应实现：

- ALL_IN_ONE → `SQLiteDataAccessService` + `CaffeineCacheService`（**本轮补齐为完整可跑**）
- CLUSTER → `MySQLDataAccessService` + `RedisCacheService`：原 `DataAccessConfig.java:46-74`
  是 TODO 返回 null。按用户裁定本轮不实现，工厂 SHALL **显式抛出带说明的
  `UnsupportedOperationException`** 并登记后续 change，SHALL NOT 静默返回 null 或降级到
  SQLite（A4：不得静默降级）。

2 个 `@Profile` 互斥的 `StatusRepository`（`JdbcStatusRepository` / `JpaStatusRepository`）
与 2 个 `StatusCache` 同样改为按形态显式选择，SHALL NOT 保留 `@Profile`。

## 决策 4：持久层用原生 JDBC

删除 15 个 `JpaRepository` 接口（12 业务 + `BaseRepository` / `CacheableRepository` /
`CachedRepository`）、13 个 `@Entity`、43 处 `@Transactional`（8 文件）、
`@EnableJpaRepositories` ×2、`@EnableTransactionManagement`、`JdbcTemplate` /
`EntityManager`、`DatabaseConfig` / `SQLiteDataSourceConfig` 的 JPA 部分。

改为 `java.sql.*` + `sqlite-jdbc` 手写 `Connection` / `PreparedStatement` /
`ResultSet` 映射；13 个实体降级为普通 POJO（符合贫血化规范）；
43 处声明式事务改为显式 `setAutoCommit(false)` / `commit` / `rollback`，
或经测试论证单连接场景下不需要事务边界。pom 删 `spring-boot-starter-data-jpa` /
`spring-boot-starter-jdbc` / `spring-boot-starter-data-jdbc`。

## 决策 5：装配层平移到编译期 Dagger 图

43 个 `@Configuration` → Dagger `@Module`；180 个 `@Bean` → `@Provides`；
136 个 `@Autowired` / 14 个 `@Qualifier` → `@Inject` 构造参数或显式传参；
43 个生产构造型注解删除；`ExplicitCollectionConfig` 的 `List<T>` 按类型注入
→ 显式集合 / `@IntoSet`。78 项 `@Import` 收束为单一装配入口。

Dagger 图基础设施现成（24 文件 import dagger，`@Inject` 32 / `@Singleton` 47 /
`@Provides`+`@Binds` 91；6 个模块各有 `RootComponent` / `SingletonModule` /
`ProcessSingletonSeed` / `ProcessGraphEntry`），本批是平移不是重写。

## 决策 6：启动壳与生命周期

7 个 `@SpringBootApplication` + `SpringApplication.run` → 手写 `main()`：
读 XML → 构造显式工厂 → 构建 Dagger 图 → 启动 Netty → 注册 shutdown hook。
52 处 `@PostConstruct` / `@PreDestroy`（`jakarta.annotation`，非 Spring 依赖但语义依赖
容器回调）→ 显式 `init()` / `close()` 调用。
`AllInOneStartupListener` 的 `@EventListener(ApplicationReadyEvent.class)`、
`AllInOneRobotConfig` 的 `ApplicationListener`、`RobotClientApplication` 的
`CommandLineRunner` → 图构建完成后的显式回调。

`SecurityConfig` 只用了 `BCryptPasswordEncoder` → 换独立 bcrypt 库；
`spring-boot-starter-log4j2` → 直接 log4j2 依赖；
`spring-boot-maven-plugin` → maven-shade / assembly。

## 决策 7：门禁测试语义改写

16 个 `*AnnotationMigrationTest`、`AllInOneImportCoverageTest`（断言 78 项 `@Import`）、
5 个 `*ProcessGraphSmokeTest`、各模块 `*LayerContractTest` 目前断言的是
「显式 `@Bean` 清单覆盖」与「构造型注解清除」。删掉 `@Bean` 清单后这些测试会整体变红，
SHALL 随各批改写为断言「Dagger 图 / 显式装配清单覆盖」，保持门禁强度不降低。
45 个测试文件里的 `ReflectionTestUtils`（19 处）换成手写反射或包级 setter。

## 决策 8：Nacos 不动

`NacosServiceRegistry` / `NacosServiceDiscovery` 用原生
`com.alibaba.nacos.api.naming.NamingFactory` / `NamingService`，不是 Spring Cloud 的
`DiscoveryClient`。Spring 只提供 `@Value` 读键、`@Component` 注册、`@PreDestroy` 关闭。
本 change 仅把这三样换成 XML 配置 + 显式构造 + 显式 close，并删
`spring-cloud-starter-alibaba-nacos-discovery` 换 `nacos-client`。
服务发现语义、tcpReady 等待、命名空间全部不变（A4、既定架构）。

## 决策 9：规则自举关系（本 change 第 1 批）

`openspec/config.yaml` 的 `rules.tasks` 第 120-122 行禁止任何 task 移除
Spring Boot 启动壳能力，`rules.design` 第 65-69 行允许 `@Value` /
`@PostConstruct` / `@PreDestroy`，A2 规定「Spring Boot 保留为启动壳」。
这些是 8.2c/8.2d 过渡态产物，与本次终态直接冲突。

**第 1 批先修订规则与执行点**（config.yaml / architecture-principles.md A2 + 检查表第 9 项 /
CODEBUDDY.md / `.codebuddy/rules/禁止手写进程级单例.md` /
`.codebuddy/agents/architecture-reviewer.md:60-62` / `.codebuddy/workflows/change-review.js`
的 A2 维度 / `Java代码格式规范.md` 第 94-95 行 / `源码与配置文件编码规则.md` 第 31 行），
把「Spring Boot 仅作启动壳」改为「无 Spring Boot 依赖，配置由 XML、装配由编译期图」，
后续 2~6 批在新规则下生成与评审。这是显式自举，SHALL NOT 静默绕过规则。

## 决策 10：分批与验证

一个大 change 分 6 批，每批独立验证 + 单独本地 commit（不 push），
全部完成才归档并同步主 spec。每批验证固定为：
`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH=...` 后
定向 `mvn -pl <module> -Dtest=XxxTest test` → 全量 `mvn clean test` →
`python scripts/ci/check_all.py` → `python scripts/ci/check_hotswap_shape.py --all`
→ `openspec validate --changes` → `git diff --check`。
全量测试 MUST 与定向测试基于同一 commit，记录命令 / 退出码 / 用例数 / commit hash。

## XML 键映射表

见决策 2 的 A / B / C 三组（69 个去重键全覆盖）。实施时在各模块
`ServerConfig.xml` 内按 C++ 字段命名风格（UpperCamel 标签）书写，Java 特有键沿用现键名。

## Architecture Principles Compliance

| # | 检查项 | 本 change 结论 |
|---|---|---|
| 1 | SRP：类职责单一 | Touched — 显式工厂只做形态选择；JDBC 映射类只做 SQL/映射；配置读取集中在 `CfgXml` 扩展 |
| 2 | OCP：扩展不需改现有类 | Satisfied — 新形态/新 DB 实现经工厂扩展，业务类不感知 |
| 3 | LSP：子类可安全替换父类 | Satisfied — `DataAccessService` / `UnifiedCacheService` 两实现保持接口契约 |
| 4 | DIP：依赖接口而非实现 | Satisfied — 业务类依赖 `DataAccessService` 等接口，实现由工厂/图注入 |
| 5 | ISP：接口精简 | Satisfied — 不新增胖接口；保留既有窄接口 |
| 6 | LoD：无跨层访问 | Satisfied — 配置读取只在启动壳，业务层不碰 XML |
| 7 | CARP：组合优于继承 | Satisfied — 13 个实体降级 POJO，去掉 JPA 继承/代理 |
| 8 | A1 BattleSession 门禁+单行委托 | N/A — 不触碰战斗逻辑与 BattleSession |
| 9 | A2 业务单例由图持有、启动壳不持有 bean | **Touched / 显式偏离并修订** — Spring Boot 不再是启动壳；业务单例全部由编译期图持有，无 `getInstance()` / 容器反查桥接（见决策 9） |
| 10 | A3 虚拟线程走 VirtualExecutors | Satisfied — 不新增线程；既有 `VirtualExecutors` 用法不变，SHALL NOT 出现 `Thread.ofVirtual()` |
| 11 | A4 无静态兜底 / 静默降级 | Satisfied — Nacos 语义不变；CLUSTER 未实现时显式抛异常而非降级到 SQLite |
| 12 | A5 路由按 (namespace,msgId) 唯一归属 | N/A — 不触碰消息路由 |
| 13 | A6 移植完整复刻、不抄死代码 | Satisfied — C++ XML 只读复制且只复制有对应读取点的文件；不新增 Java 自造配置结构 |
| 14 | A7 battle 内 ID 对齐 C++ | N/A — 不触碰战斗 ID |
| 15 | A8 序列化/线格式不变 | N/A — 不触碰协议 |
| 16 | A9 只读外部源码 | Satisfied — `cpp_lastwar` / `unity_lastwar` 仅 Read/Grep/Glob + 复制，SHALL NOT Write/Edit |
| 17 | A10 一文件一主体、无 lambda/匿名类/嵌套类型/enum-switch | Touched — 所有新增/修改 Java 文件声明单一顶层类型；显式工厂用 `if/else` 而非 enum-switch；每批跑 `check_hotswap_shape.py --all` |
| 18 | A10 P1/P5/P6 结构变更与发布方式 | Touched — 本 change 大量增删方法/字段/`implements`，属停服更新范围；SHALL NOT 走 patch 发布，`HOTSWAP_PATCH_MODE=1` 下会被结构 diff 审查阻断 |

## 新类落点（对照 `BattleSession拆分开发规则.md` 4.1 / 4.2）

| 新类族 | 包 / 目录 | 层次契约 | 理由 |
|---|---|---|---|
| `ServerConfigXml` / `ServerConfig` | `common/config/` | `ProcessPojo` / `ProcessDao` | 进程级启动配置读取与值对象，非战斗内 |
| `DeploymentMode` / `DeploymentModeFactory` | `common/config/` | `ProcessPojo` / `ProcessService` | 进程级形态选择，编译期图之外的最小工厂 |
| `*JdbcRepository`（15 个手写实现） | `centralserver/*/repository/`、`common/share/persistence/` | `ProcessDao` | 状态访问（内存/DB 仓储），不引持久化框架 |
| 各模块 `*Module`（由 `@Configuration` 平移） | 各模块 `di/` | `ProcessService` | 进程级装配提供点 |
| 各模块 `*Bootstrap` / 手写 `main` | 各模块启动包 | `ProcessController` | 入站/启动入口 |
| JDBC 映射用的行 DTO | `centralserver/*/model/` | `ProcessPojo` | 纯数据载体 |

SHALL NOT 在 `BattleSession` 内新增任何逻辑；三套契约（`InBattle*` / `Process*` /
`TcpSession*`）互斥，依赖单向 controller → service → dao → pojo。

## A10 文件清单与形态

所有新增 `.java` 各自一个顶层类型、独立文件；禁止 lambda / 方法引用 / 匿名类 /
嵌套类型 / `switch(enum)`。`DeploymentModeFactory` 用 `if/else` 显式分支。
新增文件一律 CRLF（Java 源码），XML / md 一律 UTF-8 无 BOM + LF。

## 对抗验证清单（真红要求）

| 编号 | 验收项 | 破坏哪一行后测试 MUST FAIL |
|---|---|---|
| V1 | XML 配置加载 | 把 `ServerConfig.xml` 里 `scene.server.port` 改值，或让 `ServerConfigXml` 忽略默认值 → `ServerConfigXmlTest#scenarioS1` FAIL |
| V2 | 部署形态显式选择 | 让 `DeploymentModeFactory` 对 ALL_IN_ONE 返回 CLUSTER 实现，或对 CLUSTER 静默返回 null → `DeploymentModeTest#scenarioS2` FAIL |
| V3 | 无 Spring 容器启动 | 在 `main()` 里重新引入 `SpringApplication.run` → `StartupWithoutSpringTest#scenarioS3` FAIL |
| V4 | JDBC 映射等价 | 删掉某仓储 SQL 的 `WHERE` 条件或改错 `ResultSet` 列序 → 对应 `*JdbcRepositoryTest` FAIL |
| V5 | 门禁语义不降低 | 从 Dagger 图里移除一个进程级单例绑定 → 改写后的 `*AnnotationMigrationTest` FAIL |

每个语义锁定测试 SHALL 在 commit 说明里记录「破坏哪一行、期望 FAIL、实际 FAIL」的证据。

## 决策 11：第 2 批实测订正与分批调整（实施前实证）

本决策由第 2 批开工前的全库实证产生，是对决策 1/2/3 与 tasks 2.x 的订正，SHALL 作为 2~5 批实施依据。

### 11.1 C++ conf 全量实测

`Glob conf/**/*.xml`（limit 300）确认决策 1 清单的 7 个服务器级 XML **全部存在**：
`SSKernel/SSKernelCfg.xml`(根 `<SSCfg>`) / `CSConfig/CSKernelCfg.xml`(根 `<GSCfg>`) /
`CSConfig/DBConfig.xml`(根 `<DBCfg>`) / `GSKernel/GSCfg.xml`(根 `<GSCfg>`) /
`LSConfig/LSCfg.xml`(根 `<LSCfg>`) / `robot.xml`(根 `<RobotCfg>`) / `eloggingSetting.xml`(根 `<ELoggingCfg>`)。
另发现 `LGCfg/DBConfig.xml` 与 `CSConfig/DevUnlockCfg.xml`，无对应 Java 读取点，按 A6 不复制。
原件均 UTF-8：`eloggingSetting.xml` 带 BOM、全部 CRLF；复制时去 BOM、转 LF、内容原样（含中文注释）。
早前"design 决策 1 路径不存在"是 `Glob limit=60` 截断造成的误判，已修正。

### 11.2 CfgXml 归属订正

`CfgXml` 实测在 `centralserver.config.cs.CfgXml`，全库引用点 **只有 3 个**（`CsCfgManager` /
`CsSkillCfgManager` / `CsUserCfgManager`，均同包、无 import），决策 1 写"17 个 ConfigManager 在用"是口误。
common 是底座，`common.config.cs` 包已有 32 个配置类且被 central-server import；把 `CfgXml` 上移到
`common.config.cs`（唯一一份，不新建第二套解析器），3 个引用类各补一行 import 即可。
`common/config/` 下另新建 `ServerConfigXml`(ProcessDao) / `ServerConfig`(ProcessPojo)。

### 11.3 分批调整：2.4 / 2.5 合并到第 5 批

tasks 2.4（69 个 `@Value` 改构造期 XML 读取 + 构造器注入）与 2.5（删 `application*.yml` /
`spring.factories` / C 组代码）**从第 2 批移到第 5 批**，与 5.2 装配平移合并。理由：

1. 过渡态（第 2~5 批）Spring 容器仍在，`@Value` 由 Spring Environment 注入。要让业务类"构造期从 XML
   读一次、经构造器注入"，必须先有一个由启动壳构造并沿构造链传递的 `ServerConfig` 对象；手写启动壳
   在第 6 批才有，第 2 批无法在不**新增** Spring 注册（`@Bean`/`@Component`）的前提下提供该对象——
   这与第 1 批已改的规则「新增/修改代码 SHALL NOT 引入 Spring 容器注解」直接冲突。
2. 与第 5 批 `@Autowired`→`@Inject` 构造器注入改造合并可一次成型，避免"第 2 批加 Spring @Bean
   提供 ServerConfig、第 5 批再删"的往返；第 5 批由 Dagger `@Provides ServerConfig` 从 XML 构造注入。
3. 全库 **0 个** `@SpringBootTest` / SpringExtension / `@ContextConfiguration`，全量单元测试不启动
   Spring 容器；删 yml 与 `@Value` 改造对每个批次的验证零影响，分批顺序不改变门禁强度。
4. 过渡态期间 `@Value("${key:default}")` 走代码内默认值（与 `ServerConfig.xml` 固化的值一致），
   行为不变；第 5 批构造注入后完全由 XML 驱动，第 6 批手写 `main()` 删除最后 Spring 依赖。

对应 tasks 订正：2.4→5.6、2.5→5.7；2.1/2.2/2.3/2.6/2.7 仍第 2 批完成。

### 11.4 落点与形态

- 复制的 C++ XML 集中在 `common/src/main/resources/legacy/`：避免 all-in-one 打包时多模块同名冲突；
  由 `ServerConfigXml.loadLegacy(String)` 读取、`ServerConfigXmlTest#scenarioS1` 覆盖，非死资源。
- `common/src/main/resources/ServerConfig.xml`：一份聚合 **68 个键**（69 去重键减去 C 组
  `spring.profiles.active`），值取 `@Value` 默认值主值；标签名直接用原 Spring 键名（`.`/`-` 在 XML
  元素名合法），零二次映射。`scene.server.port` 取独立部署主值 `50001`，all-in-one 的 `51001`
  由第 3 批 `DeploymentMode` / 第 5 批按形态覆盖。
- `ServerConfig`(ProcessPojo)：Lombok `@Getter`、`Map<String,String> values` + 构造器（`Map.copyOf`），
  零手写方法（贫血化规则 4.1.1）。
- `ServerConfigXml`(ProcessDao)：**实例方法**（四层契约禁 static）`load()` / `loadLegacy(String)` /
  `textConfig` / `intConfig` / `longConfig` / `boolConfig`，内部复用 `CfgXml` 静态工具方法；
  显式 `for` 遍历 `NodeList`，SHALL NOT 用 lambda / stream / enum-switch（A10）。
- `ServerConfigXmlTest`（common/src/test）：`scenarioS1` 覆盖 XML 键加载（`scene.server.port=50001`）、
  缺省值、C++ 原件可读（`legacy/SSKernelCfg.xml` 的 `<CSPort>=10001`）、缺失资源显式失败；
  真红 V1：改 `ServerConfig.xml` 端口值或让 `intConfig` 忽略默认值 → 测试 MUST FAIL。

### 11.5 第 2 批验收（调整后）

新增：`common.config.cs.CfgXml`(上移) / `common.config.ServerConfigXml` / `ServerConfig` /
`common/resources/ServerConfig.xml` / `legacy/`×7 / `ServerConfigXmlTest`；
改：3 个 `CsXxxCfgManager` 补 import；删：`centralserver.config.cs.CfgXml`。
不改存量 `@Value`、不删 yml/spring.factories（留 5.6/5.7）。
验证：定向 `ServerConfigXmlTest` → 全量 `mvn clean test`(实施后实测 1481) → `check_all.py`(8 步) →
`check_hotswap_shape.py --all` → `openspec validate --changes` → `git diff --check` →
UTF-8 无 BOM / LF 实测 → 真红 V1 证据 → 单独本地 commit（不 push）。

## 决策 12：第 3 批实证订正——过渡态不删条件注解，聚焦显式形态工厂

本决策由第 3 批开工前的全库实证产生，是对决策 3 与 tasks 3.1 / 3.4 的订正，SHALL 作为 3~6 批实施依据。

### 12.1 条件注解全量实测

`src/main` 条件注解实测（排除注释/文档引用）：`@Profile` 约 15 处（9 文件）、
`@ConditionalOnProperty` 8 处、`@ConditionalOnMissingBean` 7 处、
`@ConditionalOnClass` 4 处、`@ConditionalOnBean` 3 处、`@Primary` 8 处，合计约 45 处，
比决策 3 记的「36 处 / 19 文件」分散。关键文件：
`common/share/config/DataAccessConfig`（4 个 `@Profile` + 4 个 `@Primary`）、
`AllInOneConfig`、`SQLiteDataSourceConfig`、`DevAllInOneAutoConfiguration`、
6 个 `*AutoConfiguration`、`common/share/cache/CacheManager`、
`RedisGateTokenService`、2 个 `@Profile` 互斥 `StatusRepository` / `StatusCache`、
3 个 `@Profile("!test")` scene-server 类。

### 12.2 过渡态全删会破坏 all-in-one 启动（实证）

`DataAccessConfig.java:50-73` 的 `@Profile("prod")` 两个 `@Bean` **返回 null**（TODO），
且 dev/prod 四个 `@Bean` 全带 `@Primary`。`@Profile` 互斥正是 Spring 保证「只注册一个
`DataAccessService` / `UnifiedCacheService`」的机制；`AllInOneImportConfiguration.java:38`
注释明确「`@Import` 不绕过 `@Profile` / `@ConditionalOn*`，条件语义仍由类级注解保留」。
`spring.factories` 的 4 个 AutoConfiguration 经 `AutoConfiguration` 的 `@Import` 链生效，
`AllInOneApplication.java:85` 靠 `System.setProperty("spring.profiles.active", "dev-all-in-one")`
选形态。

过渡态（第 3~5 批 Spring 容器仍在）若全删条件注解：dev 与 prod 的 `@Bean` 会同时注册，
产生双 `@Primary` + null bean（`NoUniqueBeanDefinitionException` / 注入 null），all-in-one 启动失败，
与用户裁定「只保证 all-in-one 可跑」冲突。

### 12.3 订正：3.1 / 3.4 合并到第 5 / 6 批

条件注解、条件装配文件、`spring.factories`、`78 项 @Import` 里条件类部分、
`System.setProperty("spring.profiles.active", ...)` 的删除，**SHALL 随第 5 批装配层平移
（43 个 `@Configuration` → Dagger `@Module`，Spring 配置类消失时注解自然清除）与第 6 批手写
`main()` 启动壳（删 `spring.factories` / profile 设置）一并完成**；`spring.factories` 删除并入
5.7 / 6.5。第 3~4 批运行时装配保持不变，all-in-one 继续可跑（A4：不引入破坏性中间态）。

此订正与决策 11.3（2.4 / 2.5 合并到第 5 批）同构：过渡态 Spring 容器尚在时提前删除
其装配机制会造成往返与启动失败，SHALL NOT 硬做。

### 12.4 第 3 批调整后的交付与验收

新增 `DeploymentMode`（enum，`ProcessPojo`，独立文件）、`DeploymentModeFactory`
（`ProcessService`，实例方法、`if/else` 显式分支，SHALL NOT 用 `switch(enum)`，A10）、
`DeploymentModeTest`（3 例，含 `scenarioS2`）。
形态由 `--mode=ALL_IN_ONE|CLUSTER` 显式选择，无参数默认 ALL_IN_ONE（与 all-in-one 现状一致）；
ALL_IN_ONE 构造 `SQLiteDataAccessService` + `CaffeineCacheService` 完整实现（两类均有无参构造，
与现有 `DataAccessConfig` `new` 法一致）；CLUSTER 显式抛 `UnsupportedOperationException`
（说明「集群实现登记后续 change」），SHALL NOT 返回 null 或静默降级（A4）；
非法 `--mode=` 值显式抛 `IllegalArgumentException`。

真红 V2：V2a 让默认形态误投 CLUSTER → `scenarioS2` FAIL（`expected: <ALL_IN_ONE> but was: <CLUSTER>`）；
V2b 让 CLUSTER 的 `createCache` 返回 null 不抛 → `clusterFailsExplicitly` FAIL
（`Expected UnsupportedOperationException to be thrown, but nothing was thrown`）；恢复后 3 例全绿、
`DeploymentModeFactory.java` 字节级还原。

启动冒烟：进程级启动依赖 Nacos（强制，`NacosAwareConnector` 在
`spring.cloud.nacos.discovery.enabled=false` 时抛异常）与真实端口绑定，过渡态 Spring Boot 启动壳
无法在本批以单元测试形态稳定冒烟。本批以 `mvn clean test`（含 all-in-one 模块编译）+
`check_all.py` 门禁替代；进程级启动冒烟 SHALL 在第 6 批手写 `main()`、去掉 Spring 启动壳后统一执行。

## 决策 13：第 4 批实证订正——原生 JDBC 仓储先建、JPA 删除并入第 5 / 6 批

本决策由第 4 批实施前的全库实证产生，是对决策 4 与 tasks 4.1 / 4.2 / 4.3 / 4.4 的订正，
SHALL 作为 4~6 批实施依据。与决策 11.3 / 12.3 同构。

### 13.1 JPA 使用面全量实测

`src/main` 实测：`JpaRepository` 36 处 / 18 文件（含 `CacheableRepository` /
`CachedRepository` / `BaseRepository` 与 12 个业务仓储接口）、`CrudRepository` 0、
`@Entity` 13 处 / 13 文件、`@Transactional` 43 处 / 8 文件、`EntityManager` 18 处 / 5 文件、
`@EnableJpaRepositories` 2 处（`SQLiteDataSourceConfig` / `DatabaseConfig`）、
`@EnableTransactionManagement` 1 处、`@Repository` 13 处 / 13 文件、
`JdbcTemplate` 7 处 / 2 文件（`JdbcStatusRepository` / `DataSourceConfig`）。
现有 `JdbcStatusRepository` 用的是 Spring `JdbcTemplate`，并非原生 `java.sql.*`；
其 `createSchema()` 已定义 all-in-one SQLite 的 15 张表。

### 13.2 过渡态不能单独删 JPA（实证）

13 个业务仓储接口 `extends JpaRepository`，由 `@EnableJpaRepositories` 扫描生成 Spring bean，
被业务 Service 类 `@Autowired` 注入；13 个 `@Entity` 是 `JpaRepository<T, ID>` 的 domain type，
去掉 `@Entity` 会让 Spring Data 启动报 `Not a managed type`；
`CacheableRepositoryImpl extends SimpleJpaRepository` 依赖 `EntityManager` 与 43 处声明式事务。
过渡态（第 4~5 批 Spring 容器仍在）单独删任一环都会断注入链 / 启动失败，
与决策 12.2 同类，且用户裁定「只保证 all-in-one 可跑」。

### 13.3 订正：4.1 / 4.2 / 4.3 / 4.4 的删除动作并入第 5 / 6 批

「删 15 个 JpaRepository 接口 + 13 个 @Entity 降级 + 43 处 @Transactional 改写 +
删 @EnableJpaRepositories / @EnableTransactionManagement / DatabaseConfig /
SQLiteDataSourceConfig 的 JPA 部分 + pom 删 3 个 starter + 业务类注入切换到手写 JDBC」
SHALL 随第 5 批装配平移（业务仓储改由 Dagger 图显式提供手写 JDBC 实现）与
第 6 批 pom 去 Spring（删 `spring-boot-starter-data-jpa` / `-jdbc` / `-data-jdbc`）一并完成。
第 4 批聚焦「新增原生 JDBC 仓储 + 行模型 + 单测 + 真红 V4」，与存量 JPA 并存、
不切换生产注入、不改 pom，all-in-one 继续可跑（A4：不引入破坏性中间态）。

### 13.4 第 4 批交付（本批实施）

选取 `JdbcStatusRepository.createSchema()` 里真实存在的 3 张表，覆盖三类 SQL 形态：
`game_configs`（唯一键查询 / 删除）、`npc_configs`（9 列多类型映射）、
`player_inventory`（按玩家 WHERE 过滤 + COUNT 聚合）。DDL 列名与 `createSchema()` 完全对齐，
单测用同一套列定义建临时 SQLite 库（`JdbcTestSupport`，省略外键约束以避免依赖 `players` 表）。

新增 6 个 `src/main` 文件（`centralserver.repository` 包，各自单一顶层类型、A10）：
`GameConfigRow` / `NpcConfigRow` / `PlayerInventoryRow`（`ProcessPojo`，Lombok
`@Getter/@Setter` 贫血化）、`GameConfigJdbcRepository` / `NpcConfigJdbcRepository` /
`PlayerInventoryJdbcRepository`（`ProcessDao`，构造器注入 `javax.sql.DataSource`，全实例方法，
手写 `Connection` / `PreparedStatement` / `ResultSet`，SHALL NOT 引入 Spring / JPA 类型）。
新增 4 个 `src/test` 文件：`JdbcTestSupport`（SQLite 夹具）与 3 个 `*JdbcRepositoryTest`（共 6 例）。

落点说明：行 DTO 与仓储同包（而非「新类落点表」的 `centralserver/*/model/`），
理由是与 `StatusRepository` / `UserRowMapper` 等现有同包类型内聚、减少包数量；
它们不是 13 个 `@Entity` 的降级产物，避免与 JPA 实体同名冲突。

### 13.5 真红 V4 与验证

V4a：把 `SELECT_BY_PLAYER` 的 `WHERE player_id = ?` 改成恒真 `WHERE ? IS NOT NULL`
（删过滤、保留参数绑定，避免 spotless 未用 import 抢先阻断）→
`scenarioV4_selectByPlayerHonorsWhereClause` FAIL（`expected: <2> but was: <3>`），exit 1。
V4b：把 `NpcConfigJdbcRepository.mapRow` 的 `getInt("health")` 改成 `getInt("attack")`
（ResultSet 列序错）→ `findByIdMapsEveryColumnInDeclaredOrder` FAIL
（`expected: <500> but was: <80>`），exit 1。恢复后 6 例全绿、两文件字节级还原。

验证：`mvn clean test` 1490 例全绿；`check_all.py` 8 步 ALL CHECKS PASSED
（含第 8 步契约门禁，证明 3 个 `ProcessDao` / 3 个 `ProcessPojo` 形态·唯一·互斥·单向合规）；
`check_hotswap_shape.py --all` scanned=1194 violations=0；`openspec validate --changes` 12 passed；
`git diff --check` OK；新增 Java CRLF / UTF-8 无 BOM。

### 13.6 后续

其余 10 个 `@Entity` / 12 个业务仓储按同一模板在第 5 / 6 批切换到手写 JDBC 时铺开；
本批新建仓储在过渡态暂无生产注入点，单测是唯一调用点，SHALL NOT 写成「已接入生产」。

## 决策 14：第 5 批实证订正——注入注解切换先落地，构造器化 / 装配平移留后续子批

本决策由第 5 批开工前的全库实证 + 编译期实验产生，是对决策 5 与 tasks 5.1~5.7 的订正，
SHALL 作为第 5 / 6 批实施依据。与决策 11.3 / 12.3 / 13.3 同构。

### 14.1 用户裁定与开工前实测

用户一次性裁定三条边界（本批不再打断）：① 拆子批·先切注入（保留 47 个 `@Configuration` /
180 个 `@Bean` 显式清单，门禁不整体变红）；② 保留 `@Bean`·门禁不动；③ JPA / 条件注解 /
yml / `spring.factories` 删除动作留第 6 批。

`src/main` 实测：`@Configuration` 47 处 / 45 文件、`@Bean` 180 处 / 37 文件、
`@Autowired` 136 处（107 裸 + 29 `required = false`）、`@Qualifier` 18 处（14 注入点 +
4 个 Dagger 元注解定义）、Spring 构造型注解 37 个（`@Component` / `@Service` 24 +
`@Repository` 13）、`@Value` 90 处 / 29 文件、`@PostConstruct` 32 / `@PreDestroy` 22。
16 个 `*AnnotationMigrationTest` 全部断言「显式 `@Bean` 清单覆盖 + 构造型注解清除」；
`AllInOneImportCoverageTest.batchClassesShallKeepStereotypes` 明确断言 BATCH_1D1 类
SHALL **保留**类级构造型注解。全库 0 个 `@SpringBootTest`，单测不启动 Spring 容器。

### 14.2 选项内部的三处技术冲突（实证）

1. **「构造器注入」与「保留 `@Bean` 清单」冲突**：180 个 `@Bean` 方法是无参 `new Xxx()`，
   bean 由工厂方法创建，Spring 不会再对其做构造器注入；构造器化必须连 `@Bean` 方法一起改参数，
   与裁定①「清单不动」矛盾。故构造器化属 `@Bean` → Dagger 平移子批（第二子批），本批不做。
2. **「`@Value` → `ServerConfig` 构造注入」缺提供者**：本批不做 Dagger 平移、不新增 Spring
   注册，就没有 `ServerConfig` 可注入；决策 11.3 的约束依旧成立，5.6 随第二子批 / 第 6 批手写
   `main()` 完成。
3. **「删构造型注解」与「门禁不动 / 删除动作留第 6 批」冲突**：实测只有 37 个 Spring 构造型
   注解，其中 13 个是 JPA `@Repository` 接口（裁定③ 留第 6 批）、6 个是 Dagger `@Component`
   （`@Subcomponent` 图根，不是 Spring 注解不可删）；余 18 个中 BATCH_1D1 类被门禁断言保留。
   删除随第 6 批手写启动壳 / 装配平移一并完成。

### 14.3 dagger-compiler 硬约束（编译期实验）

把 Spring `@Autowired` 直接换成 `javax.inject.Inject` **字段注入**后，全库 `mvn test-compile`
报 **142 处 `Dagger does not support injection into private fields`**（46 文件，集中 scene-server，
其余模块因 maven fail-fast 未及编译）。项目既有 32 处 `@Inject` 全是**构造器注入**
（`private final` 字段 + `@Inject` 构造器），故不受影响。

编译期实验（scene-server `BattleCommandExecutor` 两个字段去 `private`）证实：改为包级可见后
Dagger private-field 错误归零、`mvn test-compile` 通过。故本批 JSR-330 字段注入的注入点
SHALL 为包级可见（非 private）——这是 dagger-compiler 的既成约束，由 14.5 门禁锁定。
（`@Inject` 与字段之间可能夹 `@Named(...)` 或空行，处理脚本需跳过。）

### 14.4 本批落地（子批 5.1：注入注解切换）

按裁定①③与 14.2 / 14.3 收敛后的**可全绿落地范围**（不动 `@Bean` 清单、不动门禁、不动
`@Value` / 构造型注解 / JPA / 条件注解 / yml）：

- 107 处裸 `@Autowired` → `javax.inject.Inject`（字段注入形态不变，Spring 与 Dagger 双兼容）；
- 14 处 Spring `@Qualifier(BEAN_NAME)` → `javax.inject.Named(BEAN_NAME)`
  （`BEAN_NAME` 是 `static final String`，Spring `@Bean(BEAN_NAME)` 与 `@Named` 按名消歧语义一致）；
- 4 个 `javax.inject.Qualifier` 元注解定义（`GuideGcMessages` 等）**不切换**（它们本就是 JSR-330）；
- 29 处 `@Autowired(required = false)` **保留**：JSR-330 `@Inject` 无 `required` 等价物，改为
  `@Nullable` / `Optional` 会改变可选依赖语义（如 all-in-one 下 Redis 条件 bean 缺省），随构造器化
  子批显式收敛；本批由门禁锁定数量恒定，SHALL NOT 静默新增；
- 99 处 `@Inject` 注入点字段 `private` → 包级可见（14.3 硬约束，63+4+1 文件分批实测）；
- 保留 16 个文件里的 Spring `@Autowired` import（仅因 `required = false` 存在），门禁断言这些
  import 只出现在含可选依赖的文件。

改动面 85 个 `src/main/java` 文件（脚本按 import 精确判定，注释中的 `{@code @Autowired}` 不动），
`mvn spotless:apply` 统一 import 分组；`@Configuration` / `@Bean` / 门禁 / JPA / 条件注解 / yml
全部零改动。字段可见性变化触发 hotswap structural diff P1 报告（changes=67），属停服更新范围；
本 change 决策 10 已明确大量结构变更 SHALL NOT 走 patch 发布，`HOTSWAP_PATCH_MODE=1` 下会被阻断。

### 14.5 门禁与真红 V5

新增 `common/src/test/.../common/di/InjectionAnnotationMigrationTest.java`（6 例，静态扫描全库
8 个模块 `src/main/java`）：无裸 `@Autowired`、Spring `@Qualifier` import 清零、
`javax.inject.Inject` ≥ 100 文件 / `@Named` ≥ 14 文件、`@Inject` 注入点非 private、
`@Autowired(required = false)` 数量恒为 29、Spring `@Autowired` import 仅存在于含可选依赖的文件。

真红 V5（`_b5_red.py` 闭环，破坏 → 跑 → 恢复 → 复跑）：
* V5a 把一个 `@Inject` 改回裸 `@Autowired` → `bareSpringAutowiredIsFullyMigrated`
  FAIL（`bare @Autowired remains`），exit 1；
* V5b 把一个 `@Inject` 字段改回 `private` → `injectFieldsAreNotPrivate`
  FAIL（`@Inject private fields remain`），exit 1；
* 恢复后 6 例全绿 exit 0，被改文件字节级还原（byte-identical=True）。

### 14.6 后续

- 第二子批：`@Bean` → Dagger `@Provides`、`@Configuration` → `@Module`、`@Import` 收束、
  构造器化 + `@Bean` 方法带参、门禁改写为「Dagger 图覆盖」、5.6 `ServerConfig` 构造注入、
  5.7 删 yml / `spring.factories`；届时 `@Inject` 字段可回归 `private final`（构造器注入）。
- 第 6 批：手写 `main()`、删 Spring 构造型注解 / 条件注解 / JPA / starter、进程级启动冒烟
  （依赖 Nacos，决策 12.4 已登记）。
- 本批不改运行时装配语义：全库 0 个 `@SpringBootTest`，单测不启动 Spring 容器；
  Spring 对 `@Inject` 字段注入与 `@Autowired` 等价，`@Named` 与 `@Qualifier` 等价，
  注册链（`ComponentScan` / `@Import` / `@EnableJpaRepositories`）一字未动。

## 决策 15：第 6 批实证订正——一次性总装到零 Spring 与 classpath 级验收

本决策由第 6 批开工前的全库实证 + 用户一次性裁定产生，是对决策 6 / 7 与 tasks 6.1~6.8 的订正，
SHALL 作为第 6 批实施与归档依据。与决策 11 / 12 / 13 / 14 同构。

### 15.1 用户裁定与开工前实测

用户一次性裁定三条边界（本批不再打断）：① 一次性总装到零 Spring；② 彻底零 springframework
（classpath 无任何 `org.springframework` 类，含 `RedisTemplate` / `@Transactional` / `BCrypt` 等
纯库类型）；③ 编译 + 单测 + 门禁全绿即归档，运行时冒烟（Nacos / TCP 端口）留人工或后续 change。

开工前实测运行时仍是「Spring 容器外层 + Dagger 图内层」嵌套：7 个 `*Application` 走
`SpringApplication.run`，`*ProcessGraphEntry` 在 `@PostConstruct` 中构建 Dagger 图；
`src/main` 共 350 处 `import org.springframework` / 148 文件、`@Bean` 222 处、`@Value` 100 处、
`@SpringBootApplication` 7 处；pom 含 3 个 Spring BOM、8 个 `spring-boot-maven-plugin`、
全套 starter；`common/src/main/resources/META-INF/spring.factories` 仍注册 4 个自动配置类。

### 15.2 总装策略：同名自有等价类 + 只改 import 行

为让 800+ 行行为源码（如 `JdbcStatusRepository`）零改写，P1~P3 采用「同名自有等价类 +
只改 import 行」策略：

- P1 `_strip_spring.py --apply`：剥离生产代码 496 处 Spring 注解 + 272 个 import，138 文件；
  dagger `@Component` 按 import 精确判定不误删。
- P2a 自建 `common/share/data/page/{Page,Pageable,PageImpl}` 与 `CrudRepository`；
  16 个 `JpaRepository` 仓储接口改 `extends CrudRepository`；删 6 个 prod=0/test=0 死代码
  （`BaseRepositoryImpl` / `CacheableRepositoryImpl` / `RepositoryFactory` / `SecurityConfig` /
  `PerformanceConfig` / `AllInOneServerInitializer`）。
- P2b 自建 `common/compat` 顶层具名类：`JdbcTemplate`（真 `java.sql` 实现）、`RowMapper` /
  `PreparedStatementCreator` / `KeyHolder` / `DriverManagerDataSource`、`RedisTemplate` /
  `StringRedisTemplate` / `ValueOperations` / `HashOperations` / 内存实现、`Environment`、
  `ReflectionTestUtils`。全部按 A10 一文件一主体、禁 lambda / 匿名类 / 嵌套类实现。
- P3 7 个启动壳改手写 `main()`：读 `ServerConfig.xml` → `DeploymentModeFactory.resolveMode` →
  命名 shutdown hook；清 `CommandLineRunner` / `ApplicationReadyEvent` / `ApplicationContext` 反查 /
  JPA ORM 死方法。新建 `common.thread.NamedShutdownHook` 顶层类替代各启动壳嵌套 `Runnable`（H1）。
  实测 `src/main` `org.springframework` 计数 = 0。

### 15.3 关键回归：P1 误删 `org.springframework.lang.Nullable` 的两端

P1 剥离注解时把 10 处 `@Nullable`（5 个 `*RootComponent.Builder.springHandlers(@Nullable List)`
与 5 个 `*HandlerModule.provideHandlers(@Nullable List)`）连同 import 一起删掉，导致
Dagger `@BindsInstance` 参数由「可空」变「必填」：`BattleSessions.<clinit>` 调用
`DaggerBattleRootComponent.builder().build()` 抛 `java.util.List must be set`，
连锁 304 个 scene-server 测试 `ExceptionInInitializerError`。

- 修复：自建 `common.annotation.Nullable`（顶层注解，Dagger 按简单名识别），
  在 5 个 `RootComponent` 与 5 个 `HandlerModule` **两端同时**补回 `@Nullable`
  （方法体本就 `handlers == null ? Set.of() : Set.copyOf(handlers)` 处理 null）。
- 门禁真红：`ProductionSourcesWithoutSpringTest` 先扫到 `Nullable.java` 自身 Javadoc 里的
  `org.springframework.lang.Nullable` 字样并 FAIL，改掉描述后转绿，证明「全库源码零 Spring」有效。

### 15.4 P4 测试侧去 Spring 与终态门禁收敛

26 个含 Spring import 的测试文件分两类处置：

- 17 个纯过渡态门禁（16 个 `*AnnotationMigrationTest` + `AllInOneImportCoverageTest`）断言
  `@Bean` 清单覆盖 / `@Component` / `@Import` / `@SpringBootApplication`，终态前提消失，退役删除；
- 9 个有业务价值的文件重写：6 个 `*LayerContractTest` 保留四层契约断言、删 `Component.class` 断言；
  `ExplicitCollectionConfigTest` 改显式工厂调用、去 `AnnotationConfigApplicationContext`；
  `InjectionAnnotationMigrationTest` 收敛为 JSR-330 形态门禁；
  `GateHandlerRegistrationTest` / `SceneProcessGraphAlignmentTest` 去 `Bean.class` / `Autowired.class`。
- 新建 `ProductionSourcesWithoutSpringTest`（全库 `src/main` 零 `org.springframework`、
  `src/test` 零 Spring import、classpath 无 `org.springframework.context.ApplicationContext`）与
  `StartupWithoutSpringTest`（`scenarioS3`，手写 main 链路）。

### 15.5 P5 pom 去 Spring 与 classpath 级验收

- 删 3 个 Spring BOM、全部 `spring-boot-starter*` / `spring-context` / `spring-beans` /
  `spring-cloud-*` 依赖、8 个 `spring-boot-maven-plugin`、11 个 `application*.yml`、
  `spring.factories`；`spring-boot-starter-log4j2` → `log4j-core` + `log4j-slf4j2-impl`；
  `spring-boot-starter-test` → JUnit / Mockito / AssertJ 直接依赖（补 `gate-server` /
  `robot-client` / `all-in-one` 的 `junit-jupiter` + `mockito-core`、`central-server` 的
  `mockito-junit-jupiter`）。
- 删 BOM 后补 3 个 version 管理：`jakarta.annotation-api:2.1.1`、
  `jackson-datatype-jsr310:${jackson.version}`、`log4j-slf4j2-impl:2.23.1`。
- 删 Hikari 死代码 `DatabaseConfig.java`（全库唯一 Hikari 引用、零调用点）。
- `create_main_classes.py` 模板去 `@SpringBootApplication`，改手写 main。
- 实测：10 个 pom 的 `org.springframework` / `spring-boot` / `spring-cloud` 字样 = 0；
  XML 全部有效；`mvn clean test` BUILD SUCCESS、classpath 断言通过
  ⇒ **classpath 零 Spring 达成**。删 starter 后逐轮补齐的缺失依赖：Hikari（删死代码）、
  3 个模块 `mockito-core`（静态导入漏盘）、3 个模块 `junit-jupiter`。

### 15.6 运行时装配接线留后续 change（本轮边界）

手写 `main()` 目前完成「读配置 → 解析形态 → 命名 shutdown hook」，`ServerStateManager.registerServerBean`
等显式注册点已备好，但完整对象图构建、Netty bind、Nacos 注册、各子服务启动尚未接线；
`CLUSTER` 分支按决策 3 显式失败；可执行 jar 打包（原 `spring-boot-maven-plugin`）亦留后续。
用户裁定 Q3 接受「编译 + 单测 + 门禁全绿即归档」，`StartupWithoutSpringTest` 以 classpath 断言
替代运行时拉起。运行时装配接线另开 change 登记，属停服更新范围，SHALL NOT 借本 change 静默补齐。
`jakarta.annotation.@PostConstruct` / `@PreDestroy` 非 springframework，按 Q2 口径保留，
其显式 init/close 回调随运行时接线一并收敛。

### 15.7 验收口径与提交

- 验收：`mvn clean test`（10 模块全绿）、`mvn clean install -DskipTests`、
  `python scripts/ci/check_all.py`（8 步）、`check_hotswap_shape.py --all`、
  `openspec validate --changes/--specs`、`git diff --check`、编码/行尾终检。
- 纯 Java 工程化改造、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- 归档到 `openspec/changes/archive/2026-11-22-remove-spring-boot/`，本地 commit 不 push。
