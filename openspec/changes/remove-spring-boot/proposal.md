## Why

8.2c/8.2d 系列整改只把业务类的 `@Component` / `@Service` 收拢成显式 `@Bean` 清单，
字段注入、Spring 装配层、Spring Data JPA、profile/条件装配、配置注入与生命周期回调
全部保留。全库实测仍有 254 个文件 import `org.springframework.*`（main 209 / test 45）、
43 个 `@Configuration` / 180 个 `@Bean` / 136 个 `@Autowired` / 87 个 `@Value` /
52 处 `@PostConstruct`+`@PreDestroy` / 43 处 `@Transactional` / 36 处 `@Profile`+`@ConditionalOn*` /
7 个 `@SpringBootApplication`。用户要求彻底去掉 Spring Boot，让进程级与 TCP 会话级装配
全部由编译期 Dagger 图与手写启动入口承担。

三条既定裁定：

1. 配置改用 XML，优先直接复制 C++ `cpp_lastwar/conf/` 下的服务器级 XML；
   Java 特有的 69 个配置键在各模块新建 `ServerConfig.xml`。
2. 去掉 Spring 的 `@Profile` / `@ConditionalOn*` 条件装配机制，但**保留两种部署形态**
   （`docs/all-in-one/ALL_IN_ONE_IMPLEMENTATION_GUIDE.md:5,24-25` 既定架构）：
   all-in-one 单进程 = SQLite + Caffeine；多进程集群 = MySQL + Redis。
   形态改由启动参数显式选择。
3. 持久层不用 JPA，改用原生 JDBC 驱动手写 SQL 映射。

## What Changes

- **配置来源**：由 13 个 `application*.yml` 改为 XML —— 复制 C++ 服务器级 XML，
  Java 特有键按模块新建 `ServerConfig.xml`；删除 `spring.factories`。
- **部署形态选择**：删除 Spring 条件装配，改为启动期显式选择；两种既定形态都保留。
  本轮保证 all-in-one 完整可跑；集群形态的 MySQL/Redis 实现原为 TODO，按用户裁定
  登记后续 change，并在选中时显式失败而非静默返回 null。
- **持久层**：Spring Data JPA 仓储与声明式事务改为原生 JDBC 手写映射，实体降级为普通 POJO。
- **装配与启动**：进程级 bean 装配、7 个启动入口、生命周期回调不再依赖 Spring 容器；
  统一由编译期 Dagger 图与手写 `main()` 承担。
- **依赖与门禁**：pom 移除全部 Spring starter / BOM / 插件；同步修订与之冲突的
  规则文档与门禁测试语义；日志与可执行 jar 打包方式改为直接依赖。

## Capabilities

### Modified Capabilities

- `startup-configuration`：新增「服务启动 SHALL 由 XML 配置与显式装配驱动、
  SHALL NOT 依赖 Spring 容器、部署形态 SHALL 显式选择」验收。

## Impact

- **架构原则**：触碰 A2（业务单例由编译期 DI 图持有，且 Spring Boot 不再是启动壳）、
  A3（异步仍走 `VirtualExecutors`）、A4（Nacos-only，不因去 Spring 加本地兜底或降级）、
  A9（C++ XML 只读复制，不改原件）、A10（新增/修改 Java 文件一文件一主体）。
  A1 / A5 / A6 / A7 / A8 不触碰：战斗逻辑、路由归属、移植语义、ID 与线格式均无变化。
- **显式偏离**：本 change 修订 `openspec/config.yaml` 的 `rules.tasks` 第 120-122 行
  「禁止移除 Spring Boot 启动壳能力」、`rules.design` 第 65-69 行，以及
  `openspec/architecture-principles.md` A2「Spring Boot 保留为启动壳」。
  理由：这些是 8.2c/8.2d 过渡态产物，与用户裁定的终态冲突。
  第 1 批即为规则修订，后续批次在新规则下合规（自举关系见 design.md 决策 9）。
  同步修订 `CODEBUDDY.md`、`.codebuddy/rules/禁止手写进程级单例.md`、
  `.codebuddy/agents/architecture-reviewer.md`、检查表第 9 项等执行点。
- **代码**：预计 200~230 个文件；实质重写约 25~30 个（JDBC 映射层、启动壳、显式工厂）。
  测试层不依赖容器（`@SpringBootTest` 0 命中），仅 45 个文件 import Spring 工具。
- **门禁**：16 个 `*AnnotationMigrationTest`、`AllInOneImportCoverageTest`、
  5 个 `*ProcessGraphSmokeTest`、各模块 `*LayerContractTest` 需同步改写为
  断言「Dagger 图 / 显式装配清单覆盖」；每批跑全量 `mvn clean test`（1477 例）
  + `python scripts/ci/check_all.py` 8 步 + `check_hotswap_shape.py --all`。
- **C++ 语义**：无变更，纯 Java 工程化改造；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **不做**：集群形态 MySQL/Redis 实现（登记后续 change）；构造器时间/随机源参数化；push。
