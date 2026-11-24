## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md:562-581` 把 8 项工程化缺口逐项登记为「另开 change」。其中 3 项属「低风险收口」——不新增 Java 结构、不触碰运行期装配、不依赖外部中间件，适合单独成批：

1. 全库 20+ 处 Spring 相关 Javadoc 过时措辞（决策 13 登记）：`@ComponentScan` / `@Autowired` / `@Value` / `ApplicationContext` /「Spring 上下文」等仍把已删除的容器机制描述为生效，与代码矛盾，违反 `Java代码格式规范.md` 规则 29。
2. `scripts/run_test.bat` / `scripts/shell/run_test.sh`（决策 14 登记）：仍用 `mvn spring-boot:run`，且引用不存在的 `com.gzc.just.play.last.war.robot.client.RobotProtocolClient`（实际包为 `robotclient`），完全失效。
3. `Dockerfile` / `docker-compose.yml` 的 8081-8085 端口映射（决策 12 同源）：与各服真实 TCP 端口（31001 / 40001 / 50001 / 60001 / 70001）不符；两个历史 Python 生成器 `organize_project.py` / `update_docker.py` 仍会写回旧端口。

开工前全库实测：scene-server 的 `@Inject` 为 107 处 / 82 文件、central 的 `CrudRepository` 子接口为 12 个（登记写 9 个）、CLUSTER 分支 6 个 `RuntimeBootstrap` 显式失败、pom 已具备 mysql-connector 8.0.33 与 jedis 5.0.2、`ServerConfig.xml` 已有 `db.*` / `redis.*` 键。这些属大工程组，用户裁定本轮不纳入。

用户裁定（2026-11-24）：① 8 项缺口按组分别建 change，本轮只做低风险收口组；② 每组单独验证、单独本地 commit，全部组完成前 change 保持活动；③ 大工程组技术口径定为「完整实现 + 可控门禁」，本轮不涉及。

## What Changes

- **注释订正**：把分散在 all-in-one / gate / login / robot / common / scene 六模块 `src/main` 的过时肯定式 Spring 措辞改为符合无 Spring 目标态的表述；保留「SHALL NOT 依赖 Spring 容器」等否定式约束与「登记后续 change 补构造注入」的缺口事实。
- **失效脚本清零**：删除两个引用已删除启动命令与不存在旧类的历史测试脚本。
- **端口映射对齐**：Dockerfile 的 `EXPOSE`、docker-compose 的 `ports` 及两个生成脚本改用真实端口，SHALL NOT 出现 8081-8085。
- **语义锁**：新增 `SpringResidualHygieneTest` 三个 scenario，锁住上述三项，防止回退。
- **不做**：CLUSTER MySQL+Redis、12 个 `CrudRepository` 原生 JDBC、107 处 `@Inject` 构造注入、robot 配置值、all-in-one 真实多服链路，以及 `BattleMessageContext` / `BattlePlayer` 时间源参数化与 `configure` 构造器化（均另开 change）；push。

## Capabilities

### New Capabilities

- `spring-boot-residual-hygiene`：去 Spring Boot 后残留措辞、失效脚本与部署端口映射的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（残留 Spring 容器注解/措辞清零，配置仍只在构造期从 XML 读取）、A9（未触碰只读外部源码）、A10（新增测试类在 `src/test`，按规范豁免；生产 Java 无结构变更，无 P1/P5/P6）。A1 / A3 / A4 / A5 / A6 / A7 / A8 不触碰：战斗逻辑、异步、服务发现、路由、移植语义、ID 与线格式均无变化。
- **显式偏离**：无。本 change 是归档 change 已登记的后续项，方向与 `openspec/config.yaml` 的目标态描述一致。
- **代码**：20+ 个生产 Java 文件只改注释文本、2 个脚本删除、4 个部署/生成器文件改端口、1 个新测试类；无新增生产类、无字段/方法/签名/继承变更。
- **C++ 语义**：无变更，纯 Java 工程化与文档清理；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **门禁**：定向 `mvn -pl common -Dtest=SpringResidualHygieneTest,ExecutableJarPackagingTest test`、`python scripts/ci/check_all.py`（8 步）、`check_hotswap_shape.py --all`、`openspec validate --changes/--specs`、`git diff --check`；新语义锁测试须给出真红验证。
- **提交**：单独本地 commit（不 push），change 保持活动直至 8 项缺口全部收口。
