## 1. 订正 Spring 过时 Javadoc 措辞（决策 1）

> 本组所有 `.java` 均为 `src/main` 既有文件，SHALL 只改注释文本，SHALL NOT 改动字段 / 方法 / 签名 / 继承 / import；每个文件仍声明其原有单一顶层类型，A10 形态不变。验证含 `python scripts/ci/check_hotswap_shape.py`。

- [x] 1.1 `common/.../handler/VirtualThreadNettyServer.java`、`common/.../auth/GateTokenService.java`、`common/.../auth/InMemoryGateTokenService.java`：去掉「Spring 容器启动时」「独立的 Spring Boot 应用」「多个 Spring ApplicationContext」「标注了 `@Primary`」等过时措辞，改为「由启动壳」「独立进程」「同一 JVM 内多个服务实例」等现状表述。
- [x] 1.2 `login-server/.../bootstrap/LoginProcessGraphEntry.java`、`login-server/.../di/LoginHandlerModule.java`、`gate-server/.../di/GateHandlerModule.java`、`central-server/.../di/CentralHandlerModule.java`：把「在 Spring 容器装配完成后」「handler 仍由 Spring 构造并带 `@Autowired` 依赖」改为「由手写 `main()` 在启动期」「由启动壳显式构造的 handler 集合经 `@BindsInstance` 传入图」；保留 `SHALL NOT 向图传入 ApplicationContext` 等否定式。
- [x] 1.3 `central-server/.../config/CentralMiscConfiguration.java`、`robot-client/.../config/RobotServerConfiguration.java`、`robot-client/.../di/RobotHandlerModule.java`：去掉「含 `@Value` 回退」「`@Component` 已清除」「配置绑定由 BPP 处理」「零 `@Autowired` 依赖」等过时措辞；`RobotServerConfiguration` 的配置值说明统一为「由 `RobotRuntimeBootstrap` 从 `ServerConfig.xml` 显式读取注入」。
- [x] 1.4 `scene-server/.../battle/service/BattleService.java`（2 处）、`battle/di/BattleAssembler.java`、`battle/di/SceneHandlerModule.java`、`battle/manager/BattleSession.java`：去掉「由 Spring 容器注入（`Xxx` 是 `@Component`）」「无 Spring 容器场景」「无 Spring 上下文的场景」「30 个带 `@Autowired` 依赖，依赖对象仍是 Spring 业务 bean」，改为「由装配入口显式注入」「单测直接 new 本类时」「由启动壳显式构造」。
- [x] 1.5 `scene-server/.../config/SceneServiceConfiguration.java`、`SceneRuntimeConfiguration.java`、`SceneMiscConfiguration.java`、`SceneHandlerConfiguration.java`、`SceneConfigManagerConfiguration.java`、`bootstrap/SceneProcessConfig.java`：把「去 Spring 后 `@Autowired` / `@Value` 字段无注入来源」改为「字段上的 `@Inject` 无注入来源」，去掉 `@Bean` / `@Conditional` / `@Profile` / `@Component` 等已删除机制名，保留「登记后续 change 补构造注入（见决策 10）」与「SHALL NOT 引入双轨入口」；`SceneMiscConfiguration` 的「保持原 Spring 默认 bean 名」改为「沿用既有显式 bean 名」；`SceneProcessConfig` 的「SHALL NOT 由业务类直接读 Spring 配置」改为「读启动配置」。
- [x] 1.6 `all-in-one/.../config/AllInOneImportConfiguration.java`：整篇类 Javadoc 重写为现状说明（空壳、无注册职责、待 all-in-one 组清理），SHALL NOT 删除类、SHALL NOT 改类结构。
- [x] 1.7 `scene-server/src/test/.../BattleServiceHeroVarietyBootstrapTest.java`：`@param assigner` 的「模拟 `@Autowired(required=false)` 未命中」改为「模拟可选依赖未注入」；`src/test` 其余反射断言字符串按 A10 / 决策 13 豁免保留。
- [x] 1.8 复核：`src/main` 中「SHALL NOT 依赖 Spring 容器」等否定式约束、各服 `RuntimeWiringTest` 的 `@PostConstruct` / `@PreDestroy` 断言消息、`ProductionSourcesWithoutSpringTest` 的 `Class.forName` 字符串、`Nullable.java` 的来历说明与 `springHandlers` 参数说明均 SHALL 保持不变。

## 2. 清零失效历史测试脚本（决策 2，spec Scenario S2）

- [x] 2.1 删除 `scripts/run_test.bat` 与 `scripts/shell/run_test.sh`（引用 `mvn spring-boot:run` 与不存在的 `com.gzc.just.play.last.war.robot.client.RobotProtocolClient`，无调用点，不在 `ExecutableJarPackagingTest.SCRIPTS` 内）。
- [x] 2.2 复核全库 `scripts/` 下现存启动 / 测试脚本 SHALL NOT 含 `spring-boot:run` 与该旧类全限定名；`robot-client/simple_test_client.bat` 不在登记范围，本轮不动。

## 3. 对齐 Docker 端口映射（决策 3，spec Scenario S3）

- [x] 3.1 `scripts/docker/Dockerfile`：`EXPOSE 8081 8082 8083 8084 8085` 改为 `EXPOSE 31001 40001 50001 60001 70001`。
- [x] 3.2 `scripts/docker/docker-compose.yml`：gate 8081→40001、scene 8082→50001、login 8083→31001、central 8084→60001、balance 8085→70001。
- [x] 3.3 `scripts/python/organize_project.py`、`scripts/docker/update_docker.py`：同步 `EXPOSE` 与 5 处 `ports`，避免重新生成写回旧端口；SHALL NOT 破坏 `-1.0.0-exec.jar` / `--mode=ALL_IN_ONE` 等既有打包契约断言。

## 4. 语义锁测试（决策 4，spec Scenario S1 / S2 / S3）

- [x] 4.1 新建 `common/src/test/java/com/gzc/just/play/last/war/common/di/SpringResidualHygieneTest.java`：单一顶层类型 `SpringResidualHygieneTest`，显式 `for` 循环 + `List<String>`，SHALL NOT 出现 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；`src/test` 按 `JVM热更友好编码规范.md` 豁免 A10 形态硬门禁。三个 `@Test` 分别命名 `scenarioS1_productionCommentsCarryNoStaleSpringClaims`、`scenarioS2_legacyTestScriptsAreRemoved`、`scenarioS3_dockerPortsMatchConfiguredTcpPorts`，方法 Javadoc 或短注释写明对应 requirement 标题，保证 requirement → scenario → test 可追溯。
- [x] 4.2 `scenarioS1` 扫描 9 个模块 `src/main/java` 注释行，断言决策 1 第 1 类过时肯定式短语清单零命中；SHALL NOT 把否定式约束短语列入清单（避免误报）。
- [x] 4.3 **真红验证**：分别把任一处改回旧措辞、恢复 `scripts/run_test.bat`、把 `docker-compose.yml` 改回 `8081:8081`，对应 scenario SHALL FAIL，恢复后 GREEN。记录每次的命令、exit code 与失败用例名。

## 5. 验证（每个勾选须记录证据：命令、exit code、用例数、被测树 commit hash）

- [x] 5.1 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"` 后跑 `mvn -pl common -Dtest=SpringResidualHygieneTest,ExecutableJarPackagingTest test`。
- [x] 5.2 `python scripts/ci/check_all.py`（8 步全通过）、`python scripts/ci/check_hotswap_shape.py --all`（violations=0、stale=0）。
- [x] 5.3 `openspec validate --changes`、`openspec validate --specs`；`git diff --check`。
- [x] 5.4 改动文件编码 / 行尾终检：Java 保持 CRLF、md 保持 LF、UTF-8 无 BOM；`git diff --stat` SHALL NOT 出现整文件重写的假改动。

## 6. 提交

- [x] 6.1 `git add` + 本地 `git commit`（不 push），报告 commit hash 并注明「未推送，由你推送」；change 保持活动（8 项缺口全部收口前不归档）。
- [x] 6.2 归档说明预留：无 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节不同步对应服务器知识库。

## 验证证据（2026-11-24，Java 21）

被验证树基线 HEAD=192e65d83feee45c1d11256986f4fe5c8a102748；本批 commit hash 见最终提交。

- 定向：`mvn -pl common -Dtest=SpringResidualHygieneTest,ExecutableJarPackagingTest test` → exit 0，
  BUILD SUCCESS，Tests run: 6 / Failures: 0 / Errors: 0 / Skipped: 0
  （新 `SpringResidualHygieneTest` 3 例 + 既有 `ExecutableJarPackagingTest` 3 例）。
- 真红：同时恢复旧措辞 / `scripts/run_test.bat` / `8081:8081`，
  `mvn -pl common -Dtest=SpringResidualHygieneTest test` → exit 1，Tests run: 3 / Failures: 3，
  三个失败分别落在 `scenarioS1`（stale Spring claims）、`scenarioS2`（run_test.bat must be removed）、
  `scenarioS3`（missing port 40001 / still uses 8081）；恢复后同命令 → exit 0，Tests run: 3 / Failures: 0。
- `python scripts/ci/check_all.py` → exit 0，8 步全通过：encoding 2834 / language 1529 /
  battle-no-lock 662 / hotswap-shape 1227 均 0 违规；第 5 步 structural diff files=21 changes=0；
  spotless:check / checkstyle:check / 契约测试全通过。
- `python scripts/ci/check_hotswap_shape.py --all` → exit 0，scanned=1227，violations=0，stale=0。
- `openspec validate --changes` → exit 0，12 passed / 0 failed（含本 change）；
  `openspec validate --specs` → exit 0，110 passed / 0 failed（既有 Purpose 占位 WARNING 非本轮引入）；
  `git diff --check` → exit 0。
- 编码 / 行尾终检：27 个改动文件全部 UTF-8 无 BOM、无 NUL；22 个生产 Java + 1 个新测试类 +
  4 个部署文件保持 CRLF，4 个新建 md 为 LF；`git diff --stat` 28 files / 75+ / 171-，无整文件重写。
