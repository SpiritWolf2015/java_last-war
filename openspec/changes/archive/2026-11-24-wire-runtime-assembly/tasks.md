# 运行时装配接线（承接 remove-spring-boot §15.6）

> 本 change 承接归档 change `2026-11-22-remove-spring-boot` `design.md §15.6`，分 6 个子批。
> 用户裁定（2026-11-22）：本轮只做子批 1（login-server 纵向试点）；可控门禁验收（不真连 Nacos / 不真 bind）；
> 可执行 jar 打包纳入子批 5、`CLUSTER` 不纳入。change 保持活动直到 6 个子批全部完成才同步主 spec 并归档。
> 每个子批独立验证 + 单独本地 commit（不 push）。

## 子批 1：login-server 纵向试点（本轮实施）

- [x] 1.1 common 层补显式配置注入点（决策 3）。
  - 文件（均 `common/src/main/java/.../`）：
    - `common/handler/VirtualThreadNettyServer.java`：新增 `configure(ServerConfig, int port, String host, MessageHandlerScanner, MessageDeserializerScanner, ServiceRegistry)`；
      新增 `protected int port` 字段；`getNettyPort()` 由 abstract 改为返回 `port`；删 `start()` / `stop()` 的 `@PostConstruct` / `@PreDestroy`。
    - `common/registry/nacos/NacosServiceRegistry.java`：新增 `configure(ServerConfig)`；删 `close()` 的 `@PreDestroy`。
    - `common/registry/nacos/NacosServiceDiscovery.java`：新增 `configure(ServerConfig)`；删 `close()` 的 `@PreDestroy`。
    - `common/scanner/MessageHandlerScanner.java`：删 `scanAndRegister()` 的 `@PostConstruct`，方法保留。
  - 配置键从 `ServerConfig.xml` 读：`server.boss-threads`、`server.worker-threads`、`server.idle-time`、
    `spring.cloud.nacos.discovery.enabled` / `server-addr` / `namespace` / `group`、
    `nacos.service.register.ip`、`lastwar.netty.auto-start`；一律用 `ServerConfigXml` 的显式默认值，SHALL NOT 静默兜底。
  - 落点：common 是进程级基础设施（`common/handler` / `common/registry/nacos` / `common/scanner`），
    不改包结构。四个文件各声明单一顶层类型（`VirtualThreadNettyServer` / `NacosServiceRegistry` /
    `NacosServiceDiscovery` / `MessageHandlerScanner`），A10 合规：无新增嵌套类型 / lambda / 方法引用 / enum-switch。
  - Nacos-only 语义、tcpReady 等待、命名空间不变（A4、决策 8）；`CLUSTER` 仍显式失败（决策 6）。

- [x] 1.2 login-server 生命周期注解收敛与字段注入点（决策 4）。
  - 文件（均 `login-server/src/main/java/.../loginserver/`）：
    - `config/SDKConfig.java`、`service/AuthService.java`、`sdk/SDKConnector.java`、
      `handler/LoginMessageHandler.java`、`bootstrap/LoginProcessGraphEntry.java`：
      删除 7 处 `@PostConstruct` / `@PreDestroy`，方法（`init` / `destroy` / `shutdownBsAddrExecutor` /
      `initializeGraph` / `shutdownGraph`）全部保留，改由 `LoginRuntimeBootstrap` 显式调用。
    - `sdk/SDKConnector.java` 新增 `configure(SDKConfig)`；`handler/LoginMessageHandler.java` 新增
      `configure(AuthService, ServiceDiscovery, long nacosWaitTimeoutMs)`；
      `handler/LogoutMessageHandler.java` / `PasswordResetHandler.java` / `RegisterMessageHandler.java` /
      `TokenValidationHandler.java` 各新增 `configure(AuthService)`。
      保留无参构造（兼容 `LoginMessageHandlerExecutorTest` 的 `new LoginMessageHandler()`）。
    - `LoginNettyServer.java`：删除 private `loginServerPort` / `loginServerHost` 与
      `getNettyPort()` / `getNettyHost()` 重写，改用基类 `port` / `serverHost`（决策 3）。
    - `config/LoginServerConfiguration.java` / `config/LoginGraphEntryConfiguration.java`：保留既有显式工厂方法，
      由 `LoginRuntimeBootstrap` 复用；仅订正类注释中「仍由 Spring 对 @Bean 返回对象处理」等已过时描述
      （`Java代码格式规范.md` 规则 29）。
  - 落点：login-server 现有各包，不新增包。每个文件声明单一顶层类型，A10 合规。
  - 构造器化（把 `configure` 升级为构造器注入）按归档 change 决策 14.2 留后续子批，本轮不做。

- [x] 1.3 新建 login-server 唯一显式装配入口（决策 2）。
  - 新文件 `login-server/src/main/java/.../loginserver/bootstrap/LoginRuntimeBootstrap.java`：
    声明唯一顶层类型 `LoginRuntimeBootstrap`，实现 `common.layer.process.ProcessController`；
    `start(ServerConfig, DeploymentMode)` 按 design 决策 2 的固定 6 步顺序装配，`close()` 严格逆序；
    提供包级查询方法供 `LoginRuntimeWiringTest` 断言装配状态。
  - 新文件 `login-server/src/main/java/.../loginserver/bootstrap/LoginShutdownTask.java`：
    声明唯一顶层类型 `LoginShutdownTask`（implements `Runnable`），持有 bootstrap，`run()` 调 `close()`；
    替代 lambda（A10），不声明四层契约。
  - 落点：`loginserver/bootstrap/`（进程级 controller，与既有 `LoginProcessGraphEntry` 同包）；
    依赖单向向下（引用 service / dao 实现类，SHALL NOT 引用上层契约实现类型，满足 `LoginServerLayerContractTest#dependenciesAreOneWay`）。
  - A10：两个文件各单一顶层类型，无嵌套类 / 匿名类 / lambda / 方法引用 / enum-switch。

- [x] 1.4 `LoginServerApplication.main()` 接线（决策 2）。
  - 文件 `login-server/src/main/java/.../loginserver/LoginServerApplication.java`：
    「读 `ServerConfig.xml` → `DeploymentModeFactory.resolveMode(args)` → `new LoginRuntimeBootstrap().start(config, mode)`
    → 注册 `Thread.ofVirtual().name("LoginServer-shutdown").unstarted(new LoginShutdownTask(bootstrap))`」。
    删除现有 `NamedShutdownHook` 打日志空壳；失败时 `LOGGER.error` + `System.exit(1)` 保持不变。
  - 落点：`loginserver/` 启动壳；单一顶层类型 `LoginServerApplication`，A10 合规。
  - SHALL NOT 引入 `SpringApplication.run` / 容器反查（真红 V4 沿用归档 change 的 classpath 门禁）。

- [x] 1.5 新建验收门禁并订正既有测试描述（决策 5，scenario → test 追溯）。
  - 新文件 `login-server/src/test/java/.../loginserver/bootstrap/LoginRuntimeWiringTest.java`，三个测试方法名带 scenario 引用：
    - `scenarioS4_startAndCloseBuildsFullGraph`（→ spec delta S4）：断言 `start()` 后图入口全局 actor 非空且 running，
      `close()` 后不再 running；真红 V1：让 `LoginRuntimeBootstrap.start()` 跳过 `initializeGraph()`，该测试 MUST FAIL。
    - `scenarioS5_noContainerLifecycleAnnotations`（→ spec delta S5）：静态扫描子批 1 触及的 11 个类源码，
      断言 `@PostConstruct` / `@PreDestroy` 计数为 0；真红 V2：给 `SDKConfig.init()` 恢复 `@PostConstruct`，该测试 MUST FAIL。
    - `scenarioS6_autoStartDisabledDoesNotBind`（→ spec delta S6）：以 `lastwar.netty.auto-start=false` 的
      `ServerConfig` 快照跑完整 `start()` + `close()`，断言无异常且 `VirtualThreadNettyServer.serverChannel` 仍为 null；
      真红 V3：让 `VirtualThreadNettyServer.start()` 忽略 `nettyAutoStart` 直接 bind，该测试 MUST FAIL。
  - 既有 `login-server/src/test/java/.../loginserver/bootstrap/LoginProcessGraphSmokeTest.java`：
    `@DisplayName("图入口 SHALL 在 @PostConstruct 启动、@PreDestroy 停止全局 actor")` 改为
    「显式 init / close」（规则 29）；断言逻辑不变（本来就是显式调用 `initializeGraph()` / `shutdownGraph()`）。
  - 落点：`loginserver/bootstrap/` 测试包；单一顶层类型，A10 对 `src/test` 默认豁免但本轮仍按形态编写。
  - 每个 scenario 均有具名测试方法，测试方法名带同一 scenario 引用（config.yaml rules.tasks 第 106-110 行）。

- [x] 1.6 真红实测（语义锁，config.yaml rules.tasks 第 112-115 行）。
  - 逐条实测并记录：V1（跳过 `initializeGraph`）、V2（恢复 `@PostConstruct`）、
    V3（忽略 `nettyAutoStart`）、V4（`main()` 重新引入 `SpringApplication.run` → classpath 门禁 FAIL）、
    V5（`configure` 只读配置不赋值字段 → 装配断言 FAIL）。
  - 每条记录：破坏的生产行、复现命令、测试 FAIL 输出摘要、恢复后的 GREEN 结果。
  - 只写「通过」不算完成；真红未逐条实测 SHALL NOT 勾选本项。

- [x] 1.7 子批 1 验证（记录证据，不写「通过」了事）。
  - 前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
  - 定向：`mvn -pl login-server -am "-Dtest=LoginRuntimeWiringTest,LoginProcessGraphSmokeTest,LoginServerLayerContractTest,LoginMessageHandlerExecutorTest" test`。
  - 全量：`mvn clean test`（与定向同一 commit）、`mvn clean install -DskipTests`。
  - 门禁：`python scripts/ci/check_all.py`（8 步，含 `check_hotswap_shape.py --all`）、
    `python scripts/ci/check_hotswap_shape.py --all`、`openspec validate --changes`、
    `openspec validate --specs`、`git diff --check`、编码/行尾终检（UTF-8 无 BOM、Java CRLF、XML·md LF）。
  - 勾选时逐条记录：完整命令、退出码、用例数、被验证树的 commit hash。

- [x] 1.8 勾齐子批 1 全部 tasks、`openspec validate --changes` 通过；
  单独本地 commit（不 push），commit message 注明 `wire-runtime-assembly` 子批 1；
  change 保持活动（不归档、不同步主 spec）。
  纯 Java 工程化改造、无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。

## 子批 2：逐服推广（本轮 balance-server，其余四服后续）

- [x] 2.1a balance-server 纵向试点（本轮，见下方执行记录）。
- [x] 2.1b gate-server：按子批 1 / 2a 模板建 `GateRuntimeBootstrap` + `GateShutdownTask`，
      收敛 5 处生命周期注解，`main()` 接线；`GateTokenService` 按 ALL_IN_ONE 用内存实现。
- [x] 2.1c central-server：双端口 `CentralNettyServer` / `CentralGsNettyServer` 按角色显式注入，
      收敛 17 处生命周期注解，装配入口 + `main()` 接线（见下方执行记录）。
- [x] 2.1d scene-server：收敛 9 处生命周期注解，装配入口 + `main()` 接线（见下方执行记录）。
- [x] 2.1e robot-client：收敛 2 处生命周期注解，装配入口 + `main()` 接线（见下方执行记录）。
- [x] 2.2 收敛六服各自的 `@PostConstruct` / `@PreDestroy`（login 7 + balance 3 + gate 5 +
      central 17 + scene 9 + robot 2 共 43 处）为显式 init/close，与各自的装配入口成对落地。
- [x] 2.3 每服独立跑定向 + 全量验证 + 真红，单独 commit（不 push）；六服全部完成，可进入子批 3。

### 子批 2a（balance-server）执行记录（2026-11-23）

- 落地范围：按决策 7 完成 balance-server 纵向试点；收敛 3 处容器生命周期注解；
  新建 `BalanceRuntimeBootstrap`（ProcessController）/ `BalanceShutdownTask` / `BalanceRuntimeWiringTest`；
  `BalanceNettyServer` 改用基类 `configure` 注入，`BalanceServerApplication.main()` 接线。
- 循环依赖破环：先建图取回图持有的 `ServerManager` → 再构造 4 个依赖它的 handler →
  `ExplicitHandlerCollection` 显式集合注册；未改 seed / Dagger module / 4 个 handler 业务类。
- 定向：`mvn -pl balance-server -am "-Dtest=BalanceRuntimeWiringTest,BalanceProcessGraphSmokeTest,BalanceServerLayerContractTest,BalanceLoginHandlerExecutorTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 13，Failures: 0，Errors: 0。
- 真红 V1~V5 逐条实测（破坏 → 跑门禁 → 恢复 → 复跑 GREEN）：
  - V1 跳过 `initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `BalanceProcessGraphEntry.initializeGraph()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 `VirtualThreadNettyServer.start()` 忽略开关：`scenarioS6` FAIL（TCP channel 已绑定 7001）✓
  - V4 balance main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 装配入口把 port 置 0：`scenarioS6` FAIL（expected 7001 but was 0）✓
  - 恢复后 `BalanceRuntimeWiringTest` 3 例 GREEN、`ProductionSourcesWithoutSpringTest` 3 例 GREEN。
- 全量验证：定向 13 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1465（较子批 1 +3），
  Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0，10 模块 SUCCESS；
  `python scripts/ci/check_all.py` → exit 0，8 步全通过（第 5 步报告 3 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1218，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  11 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、UTF-8 无 BOM）。
  被验证树基线 HEAD=ad0b4f61；本批 commit hash 见最终提交。

### 子批 2b（gate-server）执行记录（2026-11-23）

- 落地范围：按决策 8 完成 gate-server 纵向试点；用户指明的 5 处容器生命周期注解全部收敛；
  新建 `GateRuntimeBootstrap`（ProcessController）/ `GateShutdownTask` / `GateRuntimeWiringTest`；
  `GateNettyServer` 改用基类 `configure` 注入，`GateServerApplication.main()` 接线。
- 共享连接管理器：`SharedServerConnectionEventLoopGroup` → `ServerConnectionManager` 单实例
  供连接器 / Netty / 图入口共用；`close()` 显式 `destroy()` 事件循环组。
- 定向：`mvn -pl gate-server -am "-Dtest=GateRuntimeWiringTest,GateProcessGraphSmokeTest,GateServerLayerContractTest,GateHandlerRegistrationTest,AskPingSSHandlerTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 18，Failures: 0，Errors: 0。
- 真红 V1~V5 逐条实测（破坏 → 跑门禁 → 恢复 → 复跑 GREEN）：
  - V1 跳过 `initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `GateProcessGraphEntry.initializeGraph()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 `VirtualThreadNettyServer.start()` 忽略开关：`scenarioS6` FAIL（TCP channel 已绑定 40001）✓
  - V4 gate main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 装配入口把 port 置 0：`scenarioS6` FAIL（expected 40001 but was 0）✓
  - 恢复后 `GateRuntimeWiringTest` 3 例 GREEN、`ProductionSourcesWithoutSpringTest` 3 例 GREEN。
- 全量验证：定向 18 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1468（较子批 2a +3），
  Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0，10 模块 SUCCESS；
  `python scripts/ci/check_all.py` → exit 0，8 步全通过（第 5 步按预期报告 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1220，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  14 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、UTF-8 无 BOM）。
  实证复核：gate-server `src/main` 的 `@PostConstruct` / `@PreDestroy` 计数由 5 → 0。
  被验证树基线 HEAD=9f216d23；本批 commit hash 见最终提交。

### 子批 2c（central-server）执行记录（2026-11-23）

- 落地范围：按决策 9 以「骨架 + 登记缺口」完成 central-server 纵向试点；
  17 处容器生命周期注解全部收敛（实证：`@PostConstruct` 13 + `@PreDestroy` 4 + 17 处 import 删除，
  4 处 Javadoc 措辞由「@PostConstruct 触发」订正为「显式调用」，新增注解 0）；
  新建 `CentralRuntimeBootstrap`（ProcessController）/ `CentralShutdownTask` / `CentralRuntimeWiringTest`；
  双端口 `CentralNettyServer`（60001）/ `CentralGsNettyServer`（60002）改用基类 `configure` 注入，
  `CentralServerApplication.main()` 接线；5 个 handler 与 `CentralServerConnector` 补 `configure(...)`。
- 持久层缺口登记：9 个 `CrudRepository` 子接口去 JPA 后无实现，按用户裁定以 null 占位；
  `CentralMiscConfiguration` / `CentralRuntimeBootstrap` 类 Javadoc 显式登记，
  SHALL 另开 change 补原生 JDBC 实现；运行期触发相关业务可能 NPE，如实登记不作静默兜底。
- 可控门禁：装配入口提供包级构造器注入 mock 客户端；SQLite 走 `target/central-runtime-wiring.db`
  临时文件库（`:memory:` 会因 `JdbcTemplate` 每操作新开连接而丢表，已订正）。
- 定向：`mvn -pl central-server -am "-Dtest=CentralRuntimeWiringTest,CentralProcessGraphSmokeTest,CentralServerLayerContractTest,ReportGCMsgHandlerMatchTeamListTest,CentralHeartbeatHandlersTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 22，Failures: 0，Errors: 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 复跑校验；
  每条 changed / restored / testFail 均真，均为 `AssertionFailedError` 而非编译失败）：
  - V1 跳过 `graphEntry.initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `CentralProcessGraphEntry.initializeGraph()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 `VirtualThreadNettyServer.start()` 忽略开关：`scenarioS6` FAIL（TCP channel 已绑定 60001）✓
  - V4 central main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 装配入口把 `mainPort` 置 0：`scenarioS6` FAIL（expected 60001 but was 0）✓
  - 恢复后 GREEN：`CentralRuntimeWiringTest` 3 例 + `ProductionSourcesWithoutSpringTest` 3 例全绿。
- 全量验证：定向 22 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1471（较子批 2b +3），
  Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0，BUILD SUCCESS；
  `python scripts/ci/check_all.py` → exit 0，8 步全通过（encoding 2821 / language 1518 /
  battle-no-lock 660 / hotswap-shape 1222 均 0 违规；第 5 步报告 10 项 P1 结构变更，停服更新范围，
  非热更 patch）；`python scripts/ci/check_hotswap_shape.py --all` → scanned=1222，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed（2 个既有 Purpose 占位 WARNING 非本轮引入）；
  `git diff --check` exit 0；33 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、UTF-8 无 BOM）。
  实证复核：central-server `src/main` 的 `@PostConstruct` / `@PreDestroy` 计数由 17 → 0。
  被验证树基线 HEAD=2a6fff14；本批 commit hash 见最终提交。

### 子批 2d（scene-server）执行记录（2026-11-23）

- 落地范围：按决策 10 以「骨架 + 登记缺口」完成 scene-server 纵向试点（全库实测后用户裁定）；
  9 处容器生命周期注解全部收敛（实证：`git diff` 删除 9 处注解行 + 9 处 import，新增注解 0，
  `scene-server/src/main` 残留 `@PostConstruct` / `@PreDestroy` / `jakarta.annotation` 计数 0），
  分布在 `ProcessGraphEntry` / `SceneServerConnector` / `SceneCfgSyncService` /
  `SsLocalCfgManager` / `GateServerManager` 5 个文件；另有 4 处 Javadoc 过时措辞
  （「仍由 Spring 对 @Bean 返回对象处理」）按规则 29 订正为「登记后续 change」。
- 新建 `SceneRuntimeBootstrap`（ProcessController）/ `SceneShutdownTask` / `SceneRuntimeWiringTest`；
  `SceneServerApplication.main()` 由空壳接线；`SceneNettyServer` 删除 private port/host 与
  `getNettyPort()` / `getNettyHost()` 重写，改用基类 `configure` 注入。
- 装配链：复用 7 个 `Scene*Configuration` 显式工厂构造 `ProcessGraphEntry` 的 24 个构造参数，
  `List<SimpleMessageHandler>` 由 34 个 handler 工厂 + `GateServerHandler` 组成；
  9 处 init/close（`SsLocalCfgManager` / `GateServerManager` / `SceneServerConnector` /
  `SceneCfgSyncService` / `ProcessGraphEntry`）由装配入口按启动顺序 / 逆序显式调用。
  装配链必需的注入点补 `configure(...)`：`GateServerManager(port, password)`、
  `SceneServerConnector(nacosEnabled, ServiceDiscovery)`、`SceneNettyServer(GateServerManager)`；
  `SceneCfgSyncService` 的 6 参（ssid/host/port/userpwd）与 Netty 端口/host 从 `ServerConfig.xml`
  的 `scene.server.*` 显式读取。
- 缺口登记（决策 10）：约 90 个类、100+ 处 `@Inject` 字段无注入来源、
  `SceneProcessConfig.miniBattleObjNum` 保持默认 0，登记后续 change 补构造注入与配置值精确化，
  运行期触发相关业务可能 NPE，如实标注不作静默兜底。
- 可控门禁：`NacosAwareConnector` 在 `nacosEnabled=false` 时抛异常（非跳过），故门禁保持
  `spring.cloud.nacos.discovery.enabled=true` + mock `ServiceDiscovery` 隔离，
  `lastwar.netty.auto-start=false` 避免 bind。
- 定向：`mvn -pl scene-server -am "-Dtest=SceneRuntimeWiringTest,ProcessLayerContractTest,BattleDiSmokeTest,BattleLayerContractTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 51，Failures/Errors 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail 均真）：
  - V1 跳过 `graphEntry.initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `ProcessGraphEntry.initializeGraph()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 `VirtualThreadNettyServer.start()` 忽略开关：`scenarioS6` FAIL（Errors: 1，真 bind 路径异常）✓
  - V4 scene main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 装配入口把 port 置 0：`scenarioS6` FAIL（expected 50001 but was 0）✓
  - 恢复后 GREEN：`SceneRuntimeWiringTest` 3 例 + `SceneProcessGraphAlignmentTest` 6 例 +
    `ProductionSourcesWithoutSpringTest` 3 例全绿。
- 返工记录：首次 `mvn clean test` 暴露既有 `SceneProcessGraphAlignmentTest.
  graphEntryShallNotConstructorInjectGlobalActor` 仍断言 `shutdownGraph()` 带 `@PreDestroy`
  （`assertNotNull` 失败，scene 1140 例 1 Failure）。按规则 29 把该过时期望订正为
  `assertNull`（由启动壳显式调用），同步订正 DisplayName 与类 Javadoc（「23 参」→「24 参」），
  复跑全量后 1140 例全绿。
- 全量验证：定向 51 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1474（较子批 2c +3），
  Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0，BUILD SUCCESS；
  `python scripts/ci/check_all.py` → exit 0，8 步全通过（encoding 2824 / language 1521 /
  battle-no-lock 662 / hotswap-shape 1224 均 0 违规；第 5 步报告 4 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1224，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  20 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、UTF-8 无 BOM）。
  被验证树基线 HEAD=e5215e67；本批 commit hash 见最终提交。

### 子批 2e（robot-client）执行记录（2026-11-23）

- 落地范围：按决策 11 完成逐服推广最后一服（客户端形态，用户裁定本轮只做这一块）；
  2 处容器生命周期注解全部收敛（实证：`git diff` 删除 2 处注解行 + 2 处 import，新增注解 0，
  `robot-client/src/main` 残留 `@PostConstruct` / `@PreDestroy` / `jakarta.annotation` 计数 0），
  集中在 `RobotProcessGraphEntry.initializeGraph()` / `shutdownGraph()`；
  4 处 Javadoc / DisplayName 过时措辞（「在 Spring 容器装配完成后」「@PostConstruct 启动」等）
  按规则 29 订正。
- 新建 `RobotRuntimeBootstrap`（ProcessController）/ `RobotRuntimeWiringTest`；
  `RobotClientApplication.main()` 由纯空壳接线，旧 `run(String...)`（零调用点、带 2 个 `@Inject`
  字段）按死代码删除；已有顶层 `RobotShutdownHook` 复用改造为持有装配入口、调 `close()`。
- 装配链：复用 `RobotServerConfiguration`（3 个无参工厂）与
  `RobotGraphEntryConfiguration.robotProcessGraphEntry(...)`（3 参），
  经 `ExplicitCollectionConfig` 注册 `MessageHandlerScanner` / `MessageDeserializerScanner`；
  装配链必需的 5 处 `@Inject` 字段（`RobotClientManager` 4 + `NacosServiceWatcher` 1）
  由 `configure(...)` 显式注入，另 2 处随 `run()` 删除消除，不额外登记大缺口。
- **auto-connect 开关（客户端形态关键）**：`RobotClientManager.initialize()` 会订阅 Nacos 并
  `awaitTcpReady(..., 60s)` 阻塞，可控门禁不能调用。新增 `lastwar.robot.auto-connect`、
  `robot.client.enabled`、`robot.client.service-wait-timeout-ms` 3 个 XML 键；
  开关 true 时按原启动链路 `manager.initialize()` + 创建初始机器人，false 时只构建装配图、
  不发起任何 Nacos 订阅 / TCP 连接。
- 可控门禁 S6：以 `auto-connect=false` 下 `RobotClientManager.isRunning()==false`、
  `getRobotCount()==0`、`RobotClientProperties.isEnabled()==true` 替代前几服「不 bind」断言；
  mock `ServiceDiscovery` 隔离 Nacos，`service-wait-timeout-ms=0` 使真红 V3 误触真连时
  经 `awaitTcpReady` 的 `timeoutMs<=0` 快速失败（不阻塞 60s）。
- 缺口登记（决策 11）：完整 `robot.client.*` 配置值（初始机器人数量、登录/网关地址、
  默认账号等）暂沿用 `RobotClientProperties` 默认值，登记后续 change 从 XML 精确注入。
- 定向：`mvn -pl robot-client -am "-Dtest=RobotRuntimeWiringTest,RobotProcessGraphSmokeTest,RobotHandlerCollectionTest,RobotClientLayerContractTest,ProductionSourcesWithoutSpringTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 15，Failures/Errors 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail 均真）：
  - V1 跳过 `graphEntry.initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `RobotProcessGraphEntry.initializeGraph()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 忽略 `auto-connect` 开关无条件 `manager.initialize()`：`scenarioS6` FAIL
    （Errors: 1，`IllegalStateException` → `timeoutMs must be > 0`，快速失败）✓
  - V4 robot main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 `properties.setEnabled` 不赋值：`scenarioS6` FAIL（expected true but was false）✓
  - 恢复后 GREEN：`RobotRuntimeWiringTest` 3 例 + 既有 SmokeTest / HandlerCollection /
    LayerContract / `ServerConfigXmlTest` / `ProductionSourcesWithoutSpringTest` 全绿。
- 返工记录：首次 `mvn clean test` 暴露既有 `ServerConfigXmlTest.scenarioS1_loadsAggregatedConfigKeys`
  硬编码键数 68，新增 3 个 XML 键后变 71（`expected: <68> but was: <71>`）。按规则 29 把期望
  订正为 71 并同步注释，复跑全量后 common 105 例全绿。
- 全量验证：定向 15 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1477（较子批 2d +3），
  Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0，BUILD SUCCESS；
  `mvn spotless:apply` → exit 0；`python scripts/ci/check_all.py` → exit 0，8 步全通过
  （encoding 2826 / language 1523 / battle-no-lock 662 / hotswap-shape 1225 均 0 违规；
  第 5 步报告 4 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1225，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  14 个改动文件编码/行尾终检 0 问题（Java CRLF、XML·md LF、UTF-8 无 BOM）。
- 逐服推广收尾：2.1e / 2.2 / 2.3 勾齐——六服（login 7 + balance 3 + gate 5 + central 17 +
  scene 9 + robot 2 共 43 处）生命周期注解全部收敛、各自独立验证 + 单独 commit，可进入子批 3。
  被验证树基线 HEAD=432ee9cf；本批 commit hash 见最终提交。

## 子批 3：all-in-one 编排（后续，登记用）

- [x] 3.1 用 `ServerDependencyGraph.getStartupOrder()` 驱动 5 个子服显式装配入口，
  `ServerStateManager` 状态流转与 `registerServerBean`，`ServerHealthChecker` 显式 init/close
  （见下方执行记录）。
- [x] 3.2 `AllInOneApplication.main()` 接线；按 `--mode` 显式选择，CLUSTER 维持显式失败。
- [x] 3.3 全量验证、单独 commit。

### 子批 3（all-in-one 编排）执行记录（2026-11-23）

- 落地范围：按决策 12 以「骨架 + 登记缺口」完成编排层接线（全库实测后用户裁定）；
  4 处容器生命周期注解全部收敛（实证：`git diff` 删除 4 处注解行 + 4 处 import，新增注解 0，
  `all-in-one/src/main` 残留 `@PostConstruct` / `@PreDestroy` / `jakarta.annotation` 计数 0），
  分布在 `ServerStateManager.initialize()`、`ServerHealthChecker.init()/destroy()`、
  `AllInOneRobotConfig.shutdownRobotInitExecutor()`；4 处 Javadoc / 日志过时措辞
  （`@ComponentScan`、`ApplicationContext` 按名查找、去 Web 后仍打印「HTTP Server on port 8088」）
  按规则 29 订正。
- 新建 `AllInOneRuntimeBootstrap`（`bootstrap/` 包，ProcessController）/ `AllInOneShutdownTask` /
  `AllInOneRuntimeWiringTest`；`AllInOneApplication.main()` 由空壳接线，`--mode` 显式选择、
  CLUSTER 显式失败。
- 编排链：复用 `AllInOneConfiguration` 4 个显式工厂构造依赖图 / 状态管理器 / 健康检查器 /
  启动监听器；按 `ServerDependencyGraph.getStartupOrder()` 拓扑序构造 5 个 `XxxRuntimeBootstrap`
  （各服 public 构造器，可控门禁只构造不 start）、`ServerStateManager.registerServerBean(...)`
  注册、按状态机合法转换推进到 RUNNING，最后 `AllInOneStartupListener.onApplicationReady()`
  校验「拓扑序完整 + 依赖先就绪 + 五服 bean 已注册」。`ServerType` 分派用 `if-else` 链（A10）。
  装配链必需的 `ServerHealthChecker` 2 处 `@Inject` 与 `AllInOneRobotConfig` 2 个字段
  由 `configure(...)` 显式注入。
- **skipTests 门禁（关键）**：`all-in-one/pom.xml` surefire 硬编码 `skipTests=true`，实测连
  `-Dtest` 定向都显示 `Tests are skipped.`。本轮去掉该配置，3 个既有测试 + 新门禁首次纳入
  全量 surefire；`AllInOneLayerContractTest` / `AllInOneStartupListenerTest` 的「默认跳过」
  Javadoc 按规则 29 订正。
- 可控门禁：`lastwar.netty.auto-start=false` 时只构造并注册装配入口，不 bind / 不订阅 Nacos /
  不起健康巡检；S4 断言 5 服状态 RUNNING + bean 已注册，S6 断言 autoStart=false +
  `ServerHealthChecker.isRunning()==false` + 5 个 bean 已注册。
- 缺口登记（决策 12）：5 个子服 public 构造器创建真实 Nacos 客户端、包级 mock 构造器跨模块
  不可见；all-in-one 端口映射（central 6001 等）、真实多服启动链路、robot 集成、
  `AllInOneImportConfiguration` 空壳清理登记后续 change。
- 定向：`mvn -pl all-in-one -am "-Dtest=AllInOneRuntimeWiringTest,AllInOneStartupListenerTest,AllInOneLayerContractTest,StartupWithoutSpringTest,ProductionSourcesWithoutSpringTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 16（3 common + 13 all-in-one），Failures/Errors 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail 均真）：
  - V1 跳过 `stateManager.initialize()`：`scenarioS4` FAIL（login must reach RUNNING，was null）✓
  - V2 给 `ServerStateManager.initialize()` 恢复 `@PostConstruct`：`scenarioS5` FAIL ✓
  - V3 忽略 `autoStart` 开关无条件 `healthChecker.init()`：`scenarioS6` FAIL
    （health checker must not run，was true）✓
  - V4 all-in-one main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 跳过 `advanceToRunning(type)`：`scenarioS4` FAIL（login 停在 UNINITIALIZED）✓
- 返工记录：
  - 首次定向 GREEN 暴露 `AllInOneStartupListenerTest.dependencyNotReadyFirstShallFail`
    （去掉 skipTests 后既有测试首次执行）mock `ServerStateManager` 缺 `getServerBean` 桩，
    先抛 "Server bean missing for login" 而非预期的依赖顺序失败；补桩后 5 例全绿。
  - 真红首轮 V2 因自检脚本 `build()` 对含 `{eol}` 占位的新串做了两次换行替换、
    写入多余 CR 字符导致编译期 BUILD FAILURE（非断言失败）；修正为「`{eol}` 占位先转普通换行、
    再统一按目标文件行尾转换」并单独重跑 V2，
    `ServerStateManager#initialize must not depend on @PostConstruct` FAIL，5 条全 PASS。
- 全量验证：定向 16 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1490（较子批 2e +13，
  all-in-one 13 例首次纳入），Failures/Errors/Skipped 均 0；`mvn clean install -DskipTests` → exit 0；
  `mvn spotless:apply` → exit 0；`python scripts/ci/check_all.py` → exit 0，8 步全通过
  （encoding 2829 / language 1526 / battle-no-lock 662 / hotswap-shape 1227 均 0 违规；
  第 5 步报告 1 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1227，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  10 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、pom.xml 存量 CRLF 按规则 3 保持）。
  被验证树基线 HEAD=7cfe4c54；本批 commit hash 见最终提交。

## 子批 4：common 层生命周期全量收敛（后续，登记用）

- [x] 4.1 全库剩余 `@PostConstruct` / `@PreDestroy` 清零，统一为显式 init/close；
  与子批 2/3 的装配入口对齐，SHALL NOT 残留容器回调依赖。
- [x] 4.2 静态门禁升级为「声明 `@PostConstruct` / `@PreDestroy` 即失败」并配真红验证。
- [x] 4.3 全量验证、单独 commit。

### 子批 4（common 层生命周期全量收敛）执行记录（2026-11-24）

- 落地范围：按用户裁定本轮只做子批 4。开工前全库实测 `src/main` 的生命周期注解只剩
  2 处真实注解（`SharedServerConnectionEventLoopGroup.destroy()` /
  `ServerConnectionManager.destroy()` 的全限定名 `@jakarta.annotation.PreDestroy`）与
  4 处 central-server Javadoc 过时措辞；六服 43 处在子批 1/2、all-in-one 4 处在子批 3 已收敛。
- 2 处注解清零：`destroy()` 方法名与行为保留，删注解后由装配入口显式调用。实证
  `NacosAwareConnector.shutdownConnections()` 只做 Nacos 退订、不覆盖
  `ServerConnectionManager.shutdown()`（停心跳 / 关调度器 / 关连接池），故必须补显式调用，
  否则运行期资源泄漏。
- 显式关闭收口：`GateRuntimeBootstrap` / `CentralRuntimeBootstrap` 把 `start()` 里的
  `connectionManager` 局部变量提升为字段（scene 已有字段），3 个 `close()` 在
  `sharedEventLoopGroup.destroy()` 之前按逆序显式调用 `connectionManager.destroy()`；
  login / balance / robot / all-in-one 编排层不持有连接管理器，无需改动。
- Javadoc 订正（规则 29）：4 处 central 的「`@PostConstruct` 建图后调用 / `@Value` 与
  `@PostConstruct` 由容器处理」改为「显式调用」；另订正本轮触及的
  `ServerConnectionManager` 类 Javadoc（`@Component` / Spring 上下文 / `@Bean`）与
  `SharedServerConnectionEventLoopGroup` 的「本 bean」措辞。改后全库 `src/main` 的
  `PostConstruct|PreDestroy|jakarta.annotation` 实测 0 命中。
- 静态门禁升级（4.2）：新建 `common/.../di/NoContainerLifecycleAnnotationsTest`，按
  `ProductionSourcesWithoutSpringTest.repoRoot()` 全库扫描模式，两个 scenarioS5 方法：
  `scenarioS5_productionSourcesDeclareNoLifecycleAnnotations`（9 模块 `src/main/java`，
  注解行含全限定名与生命周期注解 import 一律判失败，不限各服 `RuntimeWiringTest` 的局部类清单）；
  `scenarioS5_connectionManagersAreClosedExplicitly`（扫描所有 `*RuntimeBootstrap.java`，
  引用 `ServerConnectionManager` 却未显式 `connectionManager.destroy()` 即失败）。
  A10：单一顶层类型、显式迭代器循环，无 lambda / 匿名类 / 嵌套类型 / enum-switch。
- 定向：`mvn -pl common,gate-server,central-server,scene-server -am "-Dtest=NoContainerLifecycleAnnotationsTest,ProductionSourcesWithoutSpringTest,GateRuntimeWiringTest,CentralRuntimeWiringTest,SceneRuntimeWiringTest,SceneProcessGraphAlignmentTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，common 5 / scene 9 / gate 3 / central 3，Failures/Errors 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail / hasAssertion 均真，均为 `AssertionFailedError` 而非编译失败）：
  - V1 恢复 `SharedServerConnectionEventLoopGroup` 的 `@PreDestroy`：`scenarioS5` 注解门禁 FAIL ✓
  - V2 恢复 `ServerConnectionManager` 的 `@PreDestroy`：`scenarioS5` 注解门禁 FAIL ✓
  - V3 在 `CentralServiceConfiguration.matchmakingService()` 新增 `@PostConstruct` 注解行：`scenarioS5` 注解门禁 FAIL ✓
  - V4 删除 gate `connectionManager.destroy()`：`scenarioS5` 显式关闭门禁 FAIL ✓
  - V5 删除 scene `connectionManager.destroy()`：`scenarioS5` 显式关闭门禁 FAIL ✓
  - 恢复后 `NoContainerLifecycleAnnotationsTest` 2 例 GREEN。
- 全量验证：定向 20 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1492
  （较子批 3 +2，新门禁 2 例；common 107 / scene 1140 / gate 18 / login 15 /
  central 171 / balance 13 / robot 15 / all-in-one 13），Failures/Errors/Skipped 均 0；
  `mvn clean install -DskipTests` → exit 0，BUILD SUCCESS；
  `mvn spotless:apply` → exit 0；`python scripts/ci/check_all.py` → exit 0，8 步全通过
  （encoding 2830 / language 1527 / battle-no-lock 662 / hotswap-shape 1227 均 0 违规；
  第 5 步报告 2 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1227，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed（既有 Purpose 占位 WARNING 非本轮引入）；
  `git diff --check` exit 0；10 个改动文件编码/行尾终检 0 问题（Java CRLF、md LF、UTF-8 无 BOM）。
- 登记缺口（本 change 不实施）：全库另有 20+ 处 Spring 相关 Javadoc 过时措辞
  （`@ComponentScan` / `@Autowired` / `@Value` / `ApplicationContext` /「Spring 上下文」等），
  分散在 all-in-one / gate / login / robot / common / scene 各模块，属「去 Spring 措辞清理」
  独立主题，SHALL 另开 change 或随子批 6 处理，本轮不扩散。
  静态门禁只覆盖 `src/main`，`src/test` 里的 `jakarta.annotation` import 属测试反射断言、
  按 A10 豁免保留。被验证树基线 HEAD=1279062e；本批 commit hash 见最终提交。

## 子批 5：可执行 jar 打包（后续，登记用）

- [x] 5.1 用 maven-shade-plugin / assembly 补回可执行 jar，替代已删的 `spring-boot-maven-plugin`；
  核对 `scripts/cmd/start-*.bat`、`scripts/shell/start-all.sh`、`scripts/docker/Dockerfile`、
  `docker-compose.yml` 的 `-exec.jar` 命名陷阱（CODEBUDDY.md 已知陷阱 3）。
- [x] 5.2 `mvn clean install -DskipTests` 产物冒烟（`java -jar ... --mode=ALL_IN_ONE`，Nacos 依赖留人工）。
- [x] 5.3 全量验证、单独 commit。

### 子批 5（可执行 jar 打包）执行记录（2026-11-24）

- 落地范围：按用户裁定「shade + `-exec.jar`」+「脚本/生成器全量同步」。开工前实测
  `spring-boot-maven-plugin` / `<classifier>exec</classifier>` 已不存在，等于从零补可执行 jar；
  7 个 `*Application.java` 均有 `main()`；5 个 `start-*.bat` 仍是 `mvn spring-boot:run`，
  shell / Docker / 两个 Python 生成器约 50 处写旧 jar 命名与 `--spring.profiles.active=dev`。
- root `pom.xml` 的 `pluginManagement` 加 `maven-shade-plugin` 3.6.0：`shadedArtifactAttached` +
  `shadedClassifierName=exec` + `createDependencyReducedPom=false`，
  `ManifestResourceTransformer` 用 `${exec.mainClass}`、`ServicesResourceTransformer` 合并
  `META-INF/services`、filter 排除签名文件与 `module-info.class`；产物 `-exec.jar` 不覆盖普通 jar。
- 7 个模块（login / balance / gate / central / scene / robot / all-in-one）各加
  `<exec.mainClass>` 属性与 shade 插件声明；修正 `scene-server/pom.xml` 的
  `exec-maven-plugin` 旧包名 `...scene.server.SceneServerApplication`（已知陷阱 4）。
  properties 块统一置于 `<dependencies>` 之前，保持 POM 元素顺序。
- 脚本全量同步：7 个 `scripts/cmd/start-*.bat` 改为
  `java -jar target\xxx-1.0.0-exec.jar --mode=ALL_IN_ONE`（去掉 `e:/learn/...` 硬编码路径与
  `com.lastwar.*` 旧类）；`start-all.sh` / `stop-all.sh` / `Dockerfile` / `docker-compose.yml` /
  `organize_project.py` / `update_docker.py` 的 jar 命名改 `-exec.jar`、
  `--spring.profiles.active=dev` 改 `--mode=ALL_IN_ONE`，生成器内嵌 compose 模板补显式 mode。
  `stop-all.sh` 的 `pkill -f` 精确匹配同步为 `-exec.jar`。
- 打包契约门禁：新建 `common/.../di/ExecutableJarPackagingTest`（3 个 scenarioS4 方法），
  检查 root/7 模块打包配置、13 个脚本的旧命名与 Spring 残留、启动命令的显式 mode。
- 产物实证：`mvn clean install -DskipTests` → exit 0，生成 7 个 `-exec.jar`；
  逐个读 MANIFEST（按 72 字节续行拼接）确认 `Main-Class` 与 7 个 FQN 一致，
  `java -jar ... --mode=CLUSTER` 7/7 均 rc=1、显式抛
  `CLUSTER deployment mode (MySQL + Redis) is not implemented yet`、输出无 Spring 字样
  （证明 Main-Class 可加载、fat jar classpath 完整、决策 3 显式失败、不连 Nacos / 不 bind）。
  `--mode=ALL_IN_ONE` 的真实 Nacos/TCP 冒烟留人工。
- 定向：`mvn -pl common "-Dtest=ExecutableJarPackagingTest,NoContainerLifecycleAnnotationsTest,ProductionSourcesWithoutSpringTest" test`
  → exit 0，Tests run: 8，Failures/Errors 0。
- 真红 V1~V5 逐条实测（自检脚本：破坏 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail / hasAssertion 均真，均为 `AssertionFailedError`）：
  - V1 删除 root `<shadedClassifierName>exec</shadedClassifierName>`：`scenarioS4` 配置门禁 FAIL ✓
  - V2 改错 login `<exec.mainClass>`：`scenarioS4` 配置门禁 FAIL ✓
  - V3 `start-all.sh` 恢复旧 jar 命名：`scenarioS4` 脚本门禁 FAIL ✓
  - V4 bat 去掉 `--mode=ALL_IN_ONE`：`scenarioS4` 启动命令门禁 FAIL ✓
  - V5 bat 恢复 `mvn spring-boot:run`：`scenarioS4` 脚本门禁 FAIL ✓
  - 恢复后 `ExecutableJarPackagingTest` 3 例 GREEN。
- 全量验证：定向 8 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1495
  （较子批 4 +3，新门禁 3 例；common 110 / scene 1140 / gate 18 / login 15 /
  central 171 / balance 13 / robot 15 / all-in-one 13），Failures/Errors/Skipped 均 0；
  `mvn clean install -DskipTests` → exit 0，7 个 `-exec.jar`；`mvn spotless:apply` → exit 0；
  `python scripts/ci/check_all.py` → exit 0，8 步 ALL PASSED（encoding 2831 / language 1528 /
  battle-no-lock 662 / hotswap-shape 1227 均 0 违规；第 5 步报告 2 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1227，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  新增行 168 条 trailing-ws 0、新 Java 文件 CRLF/UTF-8 无 BOM/末尾换行均合规。
  全文件扫描报 153 处 trailing-ws / 无末尾换行均为**未改动的存量行**，本轮未新增
  （`git diff --check` 与新增行扫描均可证），按增量门禁不清理。
  被验证树基线 HEAD=123e6327；本批 commit hash 见最终提交。
- 登记缺口（本 change 不实施）：`scripts/run_test.bat` / `scripts/shell/run_test.sh` 仍用
  `mvn spring-boot:run` 与不存在的 `com.lastwar.*` / `robot.client.*` 旧类（历史测试脚本，
  不在用户裁定的全量清单）；`Dockerfile` / `docker-compose.yml` 的 8081-8085 端口映射与
  真实端口不符（决策 12 登记的端口映射缺口）。SHALL 另开 change。

## 子批 6：验收升级与归档（后续，登记用）

- [x] 6.1 `all-in-one` 的 `StartupWithoutSpringTest` 由 classpath 断言升级为
  「读配置 → 构建装配图 → 启动 → 关闭」全链路可控门禁，保留 `scenarioS3` 引用并补 S4/S5/S6 追溯。
- [x] 6.2 全部 tasks 勾齐、`openspec validate --changes` / `--specs` 通过；
  delta spec 同步到主 spec `openspec/specs/startup-configuration/`；总索引进度更新；
  归档到 `openspec/changes/archive/2026-11-24-wire-runtime-assembly/`；最终本地 commit（不 push）。
- [x] 6.3 归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。

### 子批 6（验收升级与归档）执行记录（2026-11-24）

- 落地范围：把 `all-in-one` 的 `StartupWithoutSpringTest` 由 classpath 断言升级为
  「读配置 → 构建装配图 → 启动 → 关闭」全链路可控门禁：保留 `scenarioS3` 引用，
  以 `lastwar.netty.auto-start=false` 的可控快照真正调用
  `AllInOneRuntimeBootstrap.start(config, mode)` / `close()`，
  断言 XML 配置已加载、5 个子服 runtime 已注册到装配图、classpath 零 Spring、显式关闭完成。
  类 Javadoc 补 S4 / S5 / S6 的门禁追溯（分别指向
  `AllInOneRuntimeWiringTest#scenarioS4`、`NoContainerLifecycleAnnotationsTest#scenarioS5_*`、
  `AllInOneRuntimeWiringTest#scenarioS6` 与 `ExecutableJarPackagingTest#scenarioS4_*`），
  SHALL NOT 重复造断言。
- 真红 V1~V5 逐条实测（自检脚本：破坏生产行 → 跑单方法门禁 → 立即恢复 → 自检，
  每条 changed / restored / testFail / hasAssertion 均真）：
  - V1 删除 `runtimeBootstraps.put(...)`：`StartupWithoutSpringTest#scenarioS3` FAIL ✓
  - V2 跳过 `advanceToRunning(type)`：`AllInOneRuntimeWiringTest#scenarioS4` FAIL ✓
  - V3 忽略 `autoStart` 无条件 `healthChecker.init()`：`AllInOneRuntimeWiringTest#scenarioS6` FAIL ✓
  - V4 恢复 `ServerStateManager.initialize()` 的 `@PostConstruct`：
    `NoContainerLifecycleAnnotationsTest#scenarioS5` FAIL ✓
  - V5 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - 恢复后 common / all-in-one 两组门禁 GREEN。
- 全量验证：定向 4 例；`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1495
  （common 110 / scene 1140 / gate 18 / login 15 / central 171 / balance 13 /
  robot 15 / all-in-one 13），Failures/Errors/Skipped 均 0；
  `mvn clean install -DskipTests` → exit 0；`python scripts/ci/check_all.py` → exit 0，
  8 步 ALL PASSED（encoding 2831 / language 1528 / battle-no-lock 662 / hotswap-shape 1227
  均 0 违规；第 5 步报告 2 项 P1 结构变更，停服更新范围）；
  `python scripts/ci/check_hotswap_shape.py --all` → scanned=1227，violations=0，stale=0；
  `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0；
  新增行 0 trailing-ws、改动文件编码/行尾 0 问题。
- 收尾动作：勾齐全部 6 个子批 tasks；delta spec（S4 / S5 / S6）同步到主 spec
  `openspec/specs/startup-configuration/`；`CODEBUDDY.md` 开头「去 Spring Boot 目标态」
  总索引进度更新（补 `wire-runtime-assembly` 已归档、全链路与 `-exec.jar` 表述）；
  归档到 `openspec/changes/archive/2026-11-24-wire-runtime-assembly/`；最终本地 commit（不 push）。
- 归档目录命名：`openspec archive` 按归档日生成 `2026-11-24-wire-runtime-assembly/`，
  与子批 1 计划中写的 `2026-11-22-` 前缀不同；CODEBUDDY.md 与本 tasks 的引用已同步订正，
  SHALL NOT 留悬空路径。
- 归档说明：本 change 为纯 Java 工程化改造、无 C++ 语义变更，按 `移植文档沉淀规则.md`
  第 4 节不派 doc-syncer、不同步对应服务器知识库。

## 子批 1 执行记录（2026-11-23）

- 落地范围：按决策 2~5 完成 login-server 纵向试点；common 层补 4 个显式配置注入点；
  login-server 收敛 7 处生命周期注解、补 6 个 `configure` 注入方法、新建 2 个装配类与 1 个门禁测试。
- 新建/修改 Java 文件均声明单一顶层类型，A10 合规（`check_hotswap_shape.py --all` 0 违规）；
  新增 Java 文件 CRLF、md/XML LF、UTF-8 无 BOM（22 个改动文件终检 0 问题）。
- 定向：`mvn -pl login-server -am "-Dtest=LoginRuntimeWiringTest,LoginProcessGraphSmokeTest,LoginServerLayerContractTest,LoginMessageHandlerExecutorTest" -Dsurefire.failIfNoSpecifiedTests=false test`
  → exit 0，Tests run: 15，Failures: 0，Errors: 0。
- 全量：`mvn clean test` → exit 0，BUILD SUCCESS，Tests run: 1462，Failures: 0，Errors: 0，Skipped: 0
  （balance 10 / central 168 / common 105 / gate 15 / login 15 / robot 12 / scene 1137）。
- `mvn clean install -DskipTests` → exit 0，BUILD SUCCESS（10 模块）。
- `python scripts/ci/check_all.py` → exit 0，8 步全通过；第 5 步按预期报告 11 项 P1 结构变更
  （mode=report，本 change 属停服更新范围，SHALL NOT 作为热更 patch 发布）。
- `python scripts/ci/check_hotswap_shape.py --all` → exit 0，scanned=1216，violations=0，stale=0。
- `openspec validate --changes` 12 passed / `--specs` 110 passed；`git diff --check` exit 0。
- 真红 V1~V5 逐条实测（破坏生产行 → 跑门禁 → 恢复 → 复跑 GREEN）：
  - V1 跳过 `initializeGraph()`：`scenarioS4` FAIL（global actor must be provided by the graph）✓
  - V2 给 `SDKConfig.init()` 恢复 `@PostConstruct`：`scenarioS5` FAIL（must not depend on @PostConstruct）✓
  - V3 `start()` 忽略 `nettyAutoStart`：2 errors（真实 bind / Nacos 路径）→ FAIL ✓
  - V4 login main 注入 `org.springframework` 字样：`ProductionSourcesWithoutSpringTest` FAIL ✓
  - V5 `configure` 不赋值 `port`：`scenarioS6` FAIL（expected 31001 but was 0）✓
  - 恢复后 `LoginRuntimeWiringTest` 3 例 GREEN、`ProductionSourcesWithoutSpringTest` 3 例 GREEN。
- 订正：`scenarioS5` 由 design 的「源码静态扫描」改为反射检查方法上的生命周期注解
  （语义等价、不依赖 surefire 工作目录）；`scenarioS6` 增补 `port` 装配断言以覆盖 V5。
- 验证与提交之间无 Java 源码改动；被验证树基线 HEAD=603f67e7fcd18c99ab748ce2c3eab3911ed609a2；本批 commit hash 见最终提交。


## 后续待办（本 change 不实施，登记用）

- 集群形态 `MySQLDataAccessService`（原生 JDBC）+ `RedisCacheService`（Jedis）实现，另开 change；
  当前 `CLUSTER` 分支按决策 3 显式失败。
- `BattleMessageContext` / `BattlePlayer` 构造器时间源参数化（归档 change 另一后续项）。
- 构造器注入化（`configure` 升级为构造器参数），按归档 change 决策 14.2 留后续子批。
- central-server 9 个 `CrudRepository` 子接口的原生 JDBC 实现（决策 9 登记的缺口，另开 change）。
- scene-server 约 90 个类、100+ 处 `@Inject` 字段补构造注入，以及 `SceneProcessConfig.miniBattleObjNum`
  等配置值精确化（决策 10 登记的骨架缺口，另开 change，运行期触发相关业务可能 NPE）。
- robot-client 完整 `robot.client.*` 配置值（初始机器人数量、登录/网关地址、默认账号等）
  从 XML 精确注入（决策 11 登记的缺口，另开 change）。
- all-in-one 真实多服启动链路（调各 `RuntimeBootstrap.start`）、端口映射精确化
  （central 6001 等）、robot 集成精确化与 `AllInOneImportConfiguration` 空壳清理
  （决策 12 登记的骨架缺口，另开 change）。
- 全库 20+ 处 Spring 相关 Javadoc 过时措辞清理（`@ComponentScan` / `@Autowired` /
  `@Value` / `ApplicationContext` /「Spring 上下文」等，决策 13 登记的独立主题，另开 change）。
- `scripts/run_test.bat` / `scripts/shell/run_test.sh` 的历史测试脚本清理（`mvn spring-boot:run`
  与不存在的 `com.lastwar.*` / `robot.client.*` 旧类，决策 14 登记，另开 change）。
- `Dockerfile` / `docker-compose.yml` 的 8081-8085 端口映射改为真实端口
  （31001 / 40001 / 50001 / 60001 / 70001），与决策 12 的 all-in-one 端口映射缺口同源，另开 change。
