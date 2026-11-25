## Context

2026-11-25 全库实测：

- `integration-test/` 仅含 `pom.xml`（tracked）与未跟踪的空 `src/`、构建产物 `target/`；
  无任何 Java 源文件与测试代码。根 `pom.xml` 的 `<modules>` 列 9 个模块；
  其它模块 pom **无**对 `integration-test` 的依赖。
- `integration-test` 字符串共 26 个文件命中，其中真正需要联动的：根 pom、3 个门禁测试
  （`NoContainerLifecycleAnnotationsTest` / `ProductionSourcesWithoutSpringTest` /
  `SpringResidualHygieneTest` 的 `MODULES` 数组）、`.codebuddy/rules/Java代码格式规范.md`、
  `CODEBUDDY.md`、`README.md`、`scripts/cmd/run-integration-tests.bat`、
  `scripts/cmd/start-all.bat`、5 个历史 python 脚本、6 个 docs 顶层/知识库文档。
  另有 `BattleStateIntegrationTest.java` 里的 `"integration-test"` 字符串字面量（battleName 参数），
  与模块无关，SHALL NOT 改动；`.idea/` 未被 git 跟踪，不动。
- 项目目标态实测：Java 21 / Netty 4.1.115.Final / Dagger 2.51.1 / protobuf 3.6.1 /
  原生 Nacos `NamingService`；配置只有 `common/src/main/resources/ServerConfig.xml`
  （`ServerConfigXml` 读取）；可执行 jar 为 `<模块>-1.0.0-exec.jar`（shade classifier=exec）；
  启动 `--mode=ALL_IN_ONE|CLUSTER`；端口 login 31001 / gate 40001 / scene 50001 /
  central 60001 / balance 7001（`ServerType.getPort()` 与 XML 一致）；
  测试分布 1518 用例 / 300 测试类（scene 1147、central 174、common 117、其余 13–18）。
- 文档过时面：`README.md` 17 处、`docs/QUICK_START_GUIDE.md` 10 处、
  `docs/all-in-one/` 6 个文档共 79 处、`docs/nacos/NACOS_INTEGRATION.md` 7 处等。
  `Dockerfile` / `docker-compose.yml` / `scripts/shell/start-all.sh` 已同步为 `-exec.jar` +
  `--mode=ALL_IN_ONE` + 真实端口（CODEBUDDY 旧「已知陷阱 3」已不成立）；
  仅根目录 `run-all-in-one.bat` 仍失效。

## Goals / Non-Goals

**Goals:**

- 删掉空壳模块并把 reactor 收敛为 8 个，清除生产/测试/脚本里对该模块的引用。
- 让 README.md 与 `docs/` 文档的「第一眼口径」与当前代码一致；CODEBUDDY.md 恢复为可信的项目指引。
- 不破坏历史记录：早期 Spring Boot 形态的描述按只增不改留档，用文首现状说明给出换算关系。

**Non-Goals:**

- 不新增/改名任何 Java 类型，不改协议、配置键、端口、线程模型。
- 不改写 `docs/cppToJava/phase4/*`、`MIGRATION_*` 报告、`openspec/changes/archive/`、
  cppToJava 知识库等历史/归档产物（用户裁定只增不改留档）。
- 不修 `run-all-in-one.bat`、`start-login-server-simple.bat`、exec-maven-plugin 旧 mainClass
  等既有失效项（仅在 README「已知问题」如实登记）。
- 不删 `test-client`（历史脚本里的名字），只在现状说明中澄清实际为 `robot-client`。

## Decisions

**决策 1：整个删除 `integration-test/` 而不是保留空壳。**
四维核查（import / 同包 / 全限定名字符串 / 反射）确认无任何模块依赖它、无测试代码、无生产调用点；
按 `.codebuddy/rules/移植文档沉淀规则.md` 与项目「禁止保留无调用点死代码」的一贯取向，直接删。

**决策 2：历史文档只增不改，统一在文首插入「2026-11-25 现状说明」。**
这些文档记录的是当时形态，整段改写会伪造历史；用户明确裁定留档。文首说明给出目标态全量口径
（技术栈、XML 配置、启动命令、端口、模块清单）与「旧写法 → 新写法」换算，读者第一眼即可得到正确信息。

**决策 3：README.md 完整重写，CODEBUDDY.md 精确订正。**
二者是项目门面与 AI 指引，不能靠免责声明兜底；按实测逐项改正（含旧「已知陷阱 1/3/5」、
模块数、测试分布、balance 端口、A1-A10、spec/archive 数量），并保留「历史文档留档」的说明。

**决策 4：用 Python 脚本批量处理 14 个文档，逐文件按原行尾写回。**
实测这些文档全为纯 CRLF；脚本按 `eol` 逐文件拼接、只做精确串替换与模块树行删除，
避免 Edit 工具对 CRLF/混合行尾文件的规范化风险；执行后逐文件复核 `CR == LF`、无 BOM、末尾换行，
临时脚本随即删除。

## Risks / Trade-offs

- **[删模块后 reactor 变化]** → 缓解：`mvn clean install` / `mvn test` 全量验证 8 模块；
  `check_all.py` 的 `*ContractTest` 门禁依赖模块清单，已同步 3 个测试。
- **[文档批量替换误伤历史描述]** → 缓解：替换串保守（仅版本行与明确旧参数），
  模块树行按行首形态判定；脚本对每个文件报告 dropped / replaced 数量；写后 `git diff --check` 与
  行尾复核；历史报告/归档产物完全不进处理列表。
- **[README 与 CODEBUDDY 的 balance 端口口径]** → 实测 XML 与 `ServerType` 均为 7001，
  二者统一写 7001；Docker compose 的 `70001:70001` 作为宿主映射差异在 README「已知问题」登记。
- **[权衡] 历史指南正文仍含 Spring Boot 旧命令** → 由文首换算关系覆盖，避免大规模改写伪造历史。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 不触及 | 无业务类改动 |
| 2 | 扩展而非修改（OCP） | 不触及 | 无扩展点变更 |
| 3 | 子类可替换（LSP） | 不触及 | 无继承结构 |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 无依赖方向变更 |
| 5 | 接口精简（ISP） | 不触及 | 无接口变更 |
| 6 | 跨层访问（LoD） | 不触及 | 无调用链变更 |
| 7 | 组合优于继承（CARP） | 不触及 | 无继承/组合变更 |
| 8 | `BattleSession` 只做门禁 + 单行委托（A1） | 不触及 | 未改 `BattleSession` |
| 9 | 无 `static INSTANCE` / `getInstance()`（A2） | 不触及 | 不涉及单例 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | 不新起线程 |
| 11 | 服务发现无静态兜底（A4） | 不触及 | 未改服务发现 |
| 12 | 路由唯一归属（A5） | 不触及 | 未改消息路由 |
| 13 | 完整复刻 C++ 语义（A6） | 不触及 | 纯工程化/文档，无 C++ 语义变更 |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | — |
| 16 | 只读外部源码（A9） | 不触及 | 未读写 C++ / Unity 原件 |
| 17 | 一文件一主体 / 禁 lambda（A10） | 不触及 | 本轮无新增 Java 类型 |
| 18 | 四层契约（4.1 / 4.2） | 不触及 | 未新增层次契约实现 |

## Migration Plan

无数据 / 协议 / 配置迁移；删模块后 `mvn clean install` 重新生成 8 模块 reactor 即可。
回滚方式为整 change revert。`skip_specs: true`，归档不产生主 spec。
