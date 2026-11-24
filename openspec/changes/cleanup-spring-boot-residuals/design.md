## 背景与范围裁定

本 change 承接归档 change `2026-11-24-wire-runtime-assembly` 的「后续待办」中三项低风险缺口。用户裁定按组分别建 change、本轮只做这一组、每组单独本地 commit、全部组完成前 change 保持活动。其余 5 项（CLUSTER MySQL+Redis、12 个 `CrudRepository` JDBC、107 处 `@Inject`、robot 配置值、all-in-one 真实链路）另开 change，本 change 不纳入。

## 决策 1：过时措辞的甄别口径

全库 `src/main` 命中 Spring 字样的注释分三类，只改第一类：

1. **过时肯定式（改）**：把已删除的容器机制描述为仍生效，例如「handler 仍由 Spring 构造并带 `@Autowired` 依赖」「由 Spring 容器注入（`Xxx` 是 `@Component`）」「在 Spring 容器装配完成后」「多个 Spring ApplicationContext」「独立的 Spring Boot 应用」「无 Spring 上下文的场景」「含 `@Value` 回退」「配置绑定由 BPP 处理」「保持原 Spring 默认 bean 名」「依赖对象仍是 Spring 业务 bean」「标注了 `@Primary`」「`@ComponentScan` 已收窄」。按 `Java代码格式规范.md` 规则 29「注释描述 A、代码做 B」SHALL 立即修正。
2. **正确否定式（不改）**：「SHALL NOT 交给 Spring 容器扫描」「SHALL NOT 向图传入 `ApplicationContext`」「SHALL NOT 依赖 Spring 容器反查」等是现行硬约束，删除它们等于删规则。
3. **缺口登记事实（只换措辞、不删事实）**：各 `Scene*Configuration` 的「登记后续 change 补构造注入」仍成立（G3 未做），但其中的 `@Autowired` / `@Value` / `@Bean` / `@Conditional` / `@Profile` 已随去 Spring 清除、字段现为 `@Inject`，SHALL 改为「字段上的 `@Inject` 无注入来源」，保留缺口登记与「SHALL NOT 引入双轨入口」。
4. **测试字符串/断言（不改）**：`Class.forName("org.springframework.context.ApplicationContext")`、`@PostConstruct` / `@PreDestroy` 断言消息等属反射门禁，按 A10 与决策 13 的 `src/test` 豁免保留。仅 `BattleServiceHeroVarietyBootstrapTest` 的 `@param` 说明「模拟 `@Autowired(required=false)` 未命中」属过时措辞，改为「模拟可选依赖未注入」。
5. **`Nullable.java`（不改）**：其「替代 Spring 的可空注解」是来历说明；且全库实测 `springHandlers` 参数仍存在于 balance / central 的图入口与 `@Component.Builder`，Javadoc「各服务器根组件的 springHandlers 过渡态参数依赖此语义」与代码一致。

`AllInOneImportConfiguration.java` 是空壳类，其整篇 Javadoc 记录的 `spring.factories` / `@EnableJpaRepositories` / `@ComponentScan` / `BeanDefinitionOverrideException` 等机制已全部删除，属典型「注释描述 A、代码做 B」。本轮把类 Javadoc 重写为简短现状说明（本类已无注册职责，待 all-in-one 组清理），SHALL NOT 删除类本身（空壳清理属 G2），SHALL NOT 改动类结构。

## 决策 2：run_test.* 按登记语义删除

两个脚本引用 `mvn spring-boot:run`（`spring-boot-maven-plugin` 已删）与不存在的 `com.gzc.just.play.last.war.robot.client.RobotProtocolClient`（全库仅 `robot-client/simple_test_client.bat` 另有同名引用，同样无对应类），既无法运行也无调用点；门禁 `ExecutableJarPackagingTest.SCRIPTS` 不含它们。按决策 14「历史测试脚本清理」与 A6「不照抄无调用点死代码」SHALL 删除，SHALL NOT 保留改写后的空壳脚本。`simple_test_client.bat` 不在登记范围内，本轮不动。

## 决策 3：端口映射口径与四文件同步

按登记给出的真实端口：gate 40001 / scene 50001 / login 31001 / central 60001 / balance 70001（与 `ServerConfig.xml` 的 `*.server.port` 独立部署值及 `CODEBUDDY.md` 端口表一致）。`EXPOSE` 改为升序 `31001 40001 50001 60001 70001`；compose 的 `ports` 按服务顺序映射为 `40001:40001` / `50001:50001` / `31001:31001` / `60001:60001` / `70001:70001`。

`scripts/python/organize_project.py` 与 `scripts/docker/update_docker.py` 是 Dockerfile / compose 的生成器，沿用决策 14「脚本与生成器全量同步，避免重新生成时写回旧命名」的先例一并改；二者在 `ExecutableJarPackagingTest.SCRIPTS` 内，SHALL NOT 破坏 `-1.0.0-exec.jar` / `--mode=ALL_IN_ONE` / 无 `spring-boot:run` 等既有断言。`docs/` 下的 8081-8085 与 HTTP API 示例属独立文档过时问题，不在登记范围，本轮不动。compose 的启动命令结构属 G2「真实多服链路」，本轮只改端口数字。

## 决策 4：语义锁测试

新建 `common/src/test/java/com/gzc/just/play/last/war/common/di/SpringResidualHygieneTest.java`（`src/test`，按 `JVM热更友好编码规范.md` 豁免 A10 形态门禁）。三个 `@Test` 与 spec delta 的三个 `#### Scenario` 一一对应：

- `scenarioS1_productionCommentsCarryNoStaleSpringClaims`：扫描 9 个模块 `src/main/java` 的注释行，断言决策 1 第 1 类的过时肯定式短语清单零命中；复用 `ProductionSourcesWithoutSpringTest.repoRoot()` 的同构向上定位，用显式 `for` 循环与 `List<String>`，SHALL NOT 用 lambda / 方法引用 / 嵌套类型 / 匿名类 / enum-switch。
- `scenarioS2_legacyTestScriptsAreRemoved`：断言两个历史脚本不存在，且 `scripts/` 下的启动/测试脚本 SHALL NOT 含 `spring-boot:run` 与旧类全限定名。
- `scenarioS3_dockerPortsMatchConfiguredTcpPorts`：断言 4 个文件均含真实端口映射、SHALL NOT 含 `8081`-`8085`。

**真红验证**：分别把任一处改回旧措辞、恢复 `scripts/run_test.bat`、把 `docker-compose.yml` 改回 `8081:8081`，对应 scenario SHALL FAIL；恢复后 GREEN。新类单一顶层类型、无结构变更，生产 Java 无 P1/P5/P6。

## Architecture Principles Compliance

对照 `openspec/architecture-principles.md` 检查清单 1-18 逐条核对：

| # | 判定 | 说明 |
|---|------|------|
| 1 SRP | 满足 | 每文件只改注释文本 / 端口数字 / 删除失效脚本；新测试类只负责残留门禁，单一职责 |
| 2 OCP | 满足 | 通过新增契约测试扩展验收，SHALL NOT 修改既有生产逻辑 |
| 3 LSP | 不适用 | 无继承 / 子类变更 |
| 4 DIP | 不适用 | 无依赖方向变更 |
| 5 ISP | 不适用 | 无接口变更 |
| 6 LoD | 不适用 | 无跨层访问变更 |
| 7 CARP | 不适用 | 无继承关系变更 |
| 8 A1 BattleSession | 满足 | 未新增业务实现；仅订正 `BattleSession.java:304-307` 注释中「容器里的 bean」措辞，不动方法 / 字段 |
| 9 A2 业务单例与 Spring 残留 | 满足 | 本轮正是清理残留肯定式措辞；SHALL NOT 新增 `@Autowired` / `@Bean` / `@Value` / `@Component`、容器反查或 `getInstance()`；配置仍只在构造期从 XML 读取 |
| 10 A3 VirtualExecutors | 不适用 | 无异步代码 |
| 11 A4 Nacos 兜底 | 不适用 | 不触碰服务发现 |
| 12 A5 路由唯一归属 | 不适用 | 不触碰路由 |
| 13 A6 完整复刻与死代码 | 满足 | 无 C++ 移植语义；删除的是无调用点失效脚本；缺口登记事实 SHALL 保留，不把「未实现」记成「已对齐」 |
| 14 A7 battle ID | 不适用 | 不触碰 battle ID |
| 15 A8 线格式 | 不适用 | 不触碰序列化与线格式 |
| 16 A9 只读外部源码 | 满足 | 所有写入落在 `java_last-war/` 内，SHALL NOT 触碰 `cpp_lastwar` / `unity_lastwar` |
| 17 A10 一文件一主体 | 满足 | 新增测试类单一顶层类型，显式 `for` 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch；`src/test` 按规范豁免形态硬门禁，生产 Java 仅注释文本变化 |
| 18 A10 P1/P5/P6 | 满足 | 生产 Java 无方法 / 字段 / 接口 / 枚举常量 / `extends` / `implements` 变更；新增测试类是全新文件、不受 retransform 约束；本次按停服更新处理，无需 patch 阻断 |

## Open Questions

- 无。端口口径、删除语义、措辞甄别三类边界均按归档 change 登记与用户本轮裁定确定。
