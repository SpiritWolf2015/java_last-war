# Proposal

## Why

本机已安装 TencentKonaJDK 25.0.4 LTS 且 `JAVA_HOME` 已指向 `D:\soft\green\jdk\konaJdk\25`，但工程全链路仍锁死在 JDK 21：`pom.xml` 的 `maven.compiler.source/target=21`、`.github/workflows/ci.yml` 的 `setup-java` `java-version: '21'`、`scripts/lastwar.py` 的 `resolve_java_home()` 硬判 `major == 21`、`scripts/ci/check_all.py` 的本机候选路径与错误提示、6 个 `.codebuddy/agents/*.md` 的 export 前缀、`scripts/docker/Dockerfile` 的 `openjdk:21-jre-slim`，以及 CODEBUDDY.md / README.md / openspec/config.yaml / 两份主 spec 的生效口径。实测在 JDK 25 下 `python scripts/lastwar.py build` 会以 `JAVA_HOME points to JDK 25, expected 21` 直接失败，本机与 CI 的版本口径即将分裂；JDK 25 作为 LTS 带来的虚拟线程改进（JEP 491 解除 synchronized pinning）与后续支持窗口也无法使用。

## What Changes

- **BREAKING**：编译目标由 21 升到 25（产出 class file 69），最低运行 JDK 变为 25；`maven.compiler.source/target` 与 4 个模块中显式 `<source>/<target>` 同步。
- 为在 JDK 25 上完成编译与测试，按实测结果做**最小必要**的依赖/插件版本升级（注解处理器链、测试 mock 栈、格式化与检查工具链等），不借机做无关升级。
- CI 与门禁的版本口径统一到 25：`setup-java`、`scripts/ci/check_all.py` 的 JDK 定位/校验/提示、`scripts/lastwar.py` 的 `require_jdk*` / `doctor` / `--java-home` help 文案。
- 生效文档与 agent 口径统一到 25：`CODEBUDDY.md`、`README.md`、`.codebuddy/rules/Java代码格式规范.md`、6 个 `.codebuddy/agents/*.md`、`openspec/config.yaml` 的 context 与 rules。
- Docker 基础镜像由 `openjdk:21-jre-slim` 换为提供 JDK 25 JRE 的镜像，并同步生成器 `scripts/docker/update_docker.py`，使 `docker` 子命令再生成时不回退到 21。
- 同步两份主 spec 的 JDK 版本口径（`lastwar-java-executable`、`task-artifact-verification-rules`）。
- **不改**：两种线格式与协议契约、三层线程模型与零锁约定、`BattleSession` 职责边界、四层契约与 DI 图、Nacos-only 服务发现、C++/Unity 只读源。`docs/` 下的历史文档与 `openspec/changes/archive/` 归档文字按「只增不改留档」冻结，不因版本口径批量回写。

## Capabilities

### New Capabilities
- `java-toolchain-version`：JDK 版本作为工程单一口径的可观察契约——编译产物级别、各入口的显式版本校验、部署镜像版本，以及升级不得改变对外运行时行为的边界。

### Modified Capabilities
- `lastwar-java-executable`：统一运维入口"已校验 JDK"的版本口径由 21 变为 25，非 25 时 SHALL 显式报错。
- `task-artifact-verification-rules`：验证任务的证据锚点规则中"前置 export JDK 21"口径变为 JDK 25。

## Impact

- 触及 A1（三层线程归属与零锁不变，仅运行时 JDK 变化）、A4（异步仍统一走 `VirtualExecutors`，虚拟线程由 JDK 25 提供）、A10（编译目标与依赖版本变化属结构性变更，SHALL 走停服更新而非热更 patch）、A2（不引入任何 Spring 容器注解）。
- 代码面：4 个 pom、CI workflow、`scripts/lastwar.py`、`scripts/ci/check_all.py`、`scripts/ci/check_lastwar_java_path.py`、`scripts/docker/{Dockerfile,update_docker.py}`、6 个 agent、1 份规则、CODEBUDDY.md / README.md / openspec/config.yaml / 2 份主 spec；Java 业务源码预期零改动。
- 依赖面：Lombok 1.18.30、Mockito 5.3.1（ByteBuddy）、maven-compiler-plugin 3.11.0、spotless 2.43.0 / Eclipse formatter 4.26、checkstyle 10.17.0 等是否与 JDK 25 兼容须逐项实测后再定升级清单。
- 部署面：所有 `-exec.jar` 需在 JDK 25 运行时启动；本次为停服更新，不适用 hotfix patch 发布。
- `git push` 仍由用户手动执行，本 change 只做本地 commit。
