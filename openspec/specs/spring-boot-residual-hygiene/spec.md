# spring-boot-residual-hygiene Specification

> **2026-11-25 现状勘误（生效口径以本段为准，下方 Requirement 正文按只增不改留档）**
> change `adopt-picocli-and-unify-scripts` 已删除 `scripts/python/organize_project.py` 与全部
> `.bat` / `.ps1` / `.sh` 脚本；S3 的部署文件清单现为 `Dockerfile` / `docker-compose.yml` /
> `update_docker.py` 三个，另由 `scripts/lastwar.py` 统一承接运维编排。`-exec.jar` 契约不变，
> 由 `SpringResidualHygieneTest`（DEPLOY_FILES）与 `UnifiedDevScriptsContractTest` 门禁锁定。
> 2026-11-25 批次 6：balance 端口以 `ServerConfig.xml` 的 7001 为单一来源，
> 70001 列为历史脏值；SQLite 库文件名统一为 `dev.db`（`lastwar_dev.db` 为历史脏值）。


## Purpose
定义去 Spring Boot 终态下历史残留的可观察验收口径：生产源码过时注释措辞、失效历史测试脚本与 Docker 端口映射三类残留的收敛状态，供 CI 门禁追溯。

## Requirements

### Requirement: 生产源码注释 SHALL NOT 把已移除的 Spring 容器机制描述为仍在生效

去 Spring Boot 后，`src/main` 的 Java 注释 SHALL NOT 出现把容器扫描、容器注入、容器生命周期、`@Autowired` / `@Value` / `@Component` / `@ComponentScan` / `@Primary` / `ApplicationContext` / `spring.factories` 等已删除机制描述为仍生效的肯定式措辞；描述现行约束的否定式（如「SHALL NOT 依赖 Spring 容器」）与「登记后续 change 补构造注入」的缺口事实 SHALL 保留。

#### Scenario: S1 过时肯定式措辞清零

- **WHEN** 扫描 9 个模块 `src/main/java` 的注释行
- **THEN** 「仍由 Spring 构造」「由 Spring 容器注入」「Spring 容器装配完成后」「多个 Spring ApplicationContext」「独立的 Spring Boot 应用」「无 Spring 上下文的场景」「无 Spring 容器场景」「含 `@Value` 回退」「配置绑定由 BPP 处理」「保持原 Spring 默认 bean 名」「依赖对象仍是 Spring 业务 bean」「标注了 `@Primary`」「`@ComponentScan` 已收窄」等过时肯定式短语 SHALL 零命中
- **AND** 「SHALL NOT 交给 Spring 容器扫描」「SHALL NOT 向图传入 `ApplicationContext`」等否定式约束与缺口登记说明 SHALL 保持不变

### Requirement: 失效历史测试脚本 SHALL 清零

引用 `mvn spring-boot:run` 与不存在的 `com.gzc.just.play.last.war.robot.client.RobotProtocolClient` 旧类的 `scripts/run_test.bat` 与 `scripts/shell/run_test.sh` SHALL 删除；仓库内 SHALL NOT 残留这两个脚本，现存启动 / 测试脚本 SHALL NOT 引用该启动命令或该旧类全限定名。

#### Scenario: S2 历史脚本不存在且无残留引用

- **WHEN** 检查 `scripts/` 下的启动 / 测试脚本
- **THEN** `scripts/run_test.bat` 与 `scripts/shell/run_test.sh` SHALL 不存在
- **AND** 现存脚本 SHALL NOT 含 `spring-boot:run` 或 `com.gzc.just.play.last.war.robot.client.RobotProtocolClient`

### Requirement: Docker 端口映射 SHALL 与 ServerConfig.xml 声明的真实 TCP 端口一致

`scripts/docker/Dockerfile` 的 `EXPOSE` 与 `scripts/docker/docker-compose.yml` 的 `ports` SHALL 使用 31001 / 40001 / 50001 / 60001 / 7001，SHALL NOT 出现 8081-8085 或历史脏值 70001；生成器 `scripts/docker/update_docker.py` SHALL 同步该映射，避免重新生成写回旧端口。

#### Scenario: S3 三个部署文件端口一致

- **WHEN** 检查 `Dockerfile` / `docker-compose.yml` / `update_docker.py`
- **THEN** 三个文件 SHALL 均使用真实端口映射且 SHALL NOT 含 `8081` 至 `8085` 或 `70001`
- **AND** SHALL 保留 `-1.0.0-exec.jar` 与 `--mode=ALL_IN_ONE` 等既有可执行 jar 打包契约
