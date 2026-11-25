## Why

1. `integration-test` 是长期空壳模块：只有 `pom.xml`，无 `src/main`、无 `src/test`、无任何测试代码；
   `scripts/cmd/run-integration-tests.bat` 实际无测试可跑。它仍占据 reactor 的一个 module 位置，
   并被 3 个静态门禁测试、`CODEBUDDY.md`、格式规范、若干历史脚本与文档当作模块列出，属无用负担。
2. 去 Spring Boot 目标态（`remove-spring-boot` / `wire-runtime-assembly` 已归档）落地后，
   `README.md` 与 `docs/` 下大量文档仍写着 Spring Boot 3.x、`application*.yml`、`spring-boot:run`、
   `--spring.profiles.active`、Spring 容器注解、8081–8085 端口、`test-client` 模块等，与代码严重不符。

## What Changes

- 删除 `integration-test/` 模块目录与根 `pom.xml` 的 `<module>integration-test</module>`，reactor 固定为 8 个模块。
- 删除 `scripts/cmd/run-integration-tests.bat`，并从 `start-all.bat`、4 个历史 python 脚本与
  `organize_project.py` 中移除其引用；3 个门禁测试的 `MODULES` 数组同步删除该模块。
- `README.md` 按 2026-11-25 代码实况完整重写为去 Spring Boot 目标态（XML 配置、手写 `main()`、
  Dagger 图、`-exec.jar`、`--mode`、原生 Nacos、真实端口、实测测试分布、已知问题）。
- `docs/` 下 14 个文档（顶层 7 个、`all-in-one` 6 个、`nacos/NACOS_INTEGRATION.md`）在文首追加
  统一的「2026-11-25 现状说明」，删除模块树里的 `integration-test` 条目，并订正关键过时串
  （Spring Boot 版本号、`--spring.profiles.active`、旧 jar 名等）；历史正文按只增不改保留。
- `CODEBUDDY.md` 订正模块清单、测试分布、balance 端口、已知陷阱 1/3/5、A1-A10 与 spec/archive 数量；
  `.codebuddy/rules/Java代码格式规范.md` 订正适用范围与源文件数。
- 历史报告与归档产物（`docs/cppToJava/phase4/*`、`MIGRATION_*`、`openspec/changes/archive/`、
  cppToJava 知识库）按用户裁定**只增不改留档**，并在 README / CODEBUDDY 注明「生效口径以二者与代码为准」。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

（无）

> 纯工程化（删空壳模块）与文档治理，无 spec 级行为契约变更，按项目先例以
> `.openspec.yaml` 的 `skip_specs: true` 声明。

## Impact

- **构建**：reactor 由 9 个模块变为 8 个；`mvn clean install` / `mvn test` 不再构建 `integration-test`。
- **行为**：零行为变更，无协议、线格式、配置键、线程模型、消息 ID 改动；Java 生产源码零改动
  （仅 3 个测试的模块清单常量）。
- **C++ 语义**：**无 C++ 语义变更**。按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，
  不适用「回写对应服务器知识库」，SHALL NOT 派 `doc-syncer`；本轮文档改动集中在 Java 工程自身的
  README / docs / CODEBUDDY。归档说明中注明「无 C++ 语义变更，不同步对应服务器知识库」。
- **架构原则**：A1–A10 均不触及（不新增业务代码）；本轮无新增 Java 类型。
