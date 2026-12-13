# Design

## Context

现状（实测，2026-12-11）：本机 `/d/soft/green/jdk/konaJdk/25` 为 TencentKonaJDK 25.0.4 LTS，`JAVA_HOME` 已指向它，但 `PATH` 中的 `java` 仍是 JDK 11；`mvn -version` 在显式前置 25 的 bin 后报告 `Java version: 25.0.4`，并带 Jansi 的 `--enable-native-access` 警告（非阻断）。工程侧 JDK 21 口径散落在四类位置：

1. **编译级别**：root `pom.xml:13-14` 属性 `maven.compiler.source/target=21`；`pom.xml:450-451`、`common/pom.xml:166-167`、`robot-client/pom.xml:83-84`、`scene-server/pom.xml:121-122` 的 `maven-compiler-plugin` 显式 `<source>/<target>`（实施实测：`all-in-one/pom.xml:137` 并无此覆盖，第 4 处在 scene-server）。
2. **CI / 门禁 / 运维入口**：`.github/workflows/ci.yml` 的 `setup-java` `java-version: '21'`；`scripts/ci/check_all.py` 的 `LOCAL_JDK21_CANDIDATES` / `LASTWAR_JDK21_HOME` / `JDK21_PATTERN`（当前为「≥21 均放行」）；`scripts/lastwar.py` 的 `resolve_java_home()`（`major == 21`）、`require_jdk21()`、`doctor` 输出、`--java-home` help；`scripts/ci/check_lastwar_java_path.py` 的 docstring 口径（其判据只锁 `Path(env["JAVA_HOME"])`，与版本无关）。
3. **生效文档 / agent / spec**：`CODEBUDDY.md`、`README.md`、`.codebuddy/rules/Java代码格式规范.md`、6 个 `.codebuddy/agents/*.md`、`openspec/config.yaml`（context 的 Stack / Hard facts、rules.tasks）、`openspec/specs/lastwar-java-executable/spec.md`、`openspec/specs/task-artifact-verification-rules/spec.md`。
4. **部署镜像**：`scripts/docker/Dockerfile` 与生成器 `scripts/docker/update_docker.py` 的 `FROM openjdk:21-jre-slim`。

约束见 proposal.md 的 Impact：不触碰协议/线格式、三层线程模型、`BattleSession` 职责、四层契约与 DI 图；`docs/` 历史文档与 `openspec/changes/archive/` 归档文字冻结；不新增 Spring 容器注解；只做本地 commit。用户已确认：编译目标完全升到 25、本轮一次覆盖全部范围。

## Goals / Non-Goals

**Goals:**
- 编译产物为 Java 25 级别（class file 69），最低运行 JDK 为 25，构建/测试/CI/运维/部署/生效文档六处口径一致。
- 版本校验为**恰好 25**：非 25 显式报错并给出修正提示，不静默回落。
- 用实测驱动的最小依赖升级解决 JDK 25 兼容问题，全量回归与升级前一致。
- 所有改动可一次回退（无数据迁移、无协议变更）。

**Non-Goals:**
- 不使用 JDK 25 新语言特性改写业务源码；不新增任何 Java 类。
- 不做无关依赖的整体升级、不调整格式/规范配置、不改 surefire `argLine`（除非实测证明其在 25 失效）。
- 不批量回写 `docs/` 历史文档与归档 change 文字；不改 `scripts/ci/docs_baseline.txt`。
- 不引入 JDK 25 专属 JVM 参数作为绕过手段（`--add-opens` / `--enable-native-access`）。

## Decisions

### D1 · 编译目标统一为 25，并收敛到单一来源

把 root `pom.xml` 的 `maven.compiler.source/target` 改为 25，`pluginManagement` 的 `maven-compiler-plugin` 配置改为 25，并删除 `common` / `robot-client` / `scene-server` 三处模块级的 `<source>/<target>` 覆盖（保留各模块插件里 `annotationProcessorPaths` 等其它配置），让 root 成为唯一版本来源，符合 `config-single-source` 的既有口径。

- 备选 A：只换运行时/CI，编译目标保持 21 —— 已被用户否决，且无法吃到 JDK 25 的字节码与语言能力。
- 备选 B：改用 `<release>25</release>` —— 语义更严格，但会替换项目现有的 `source/target` 机制并牵动 4 个 pom 的插件结构，超出最小改动；本轮维持既有机制。
- 备选 C：保留模块级覆盖并逐处改 25 —— 版本口径重新分散到 4 处，易再次分裂，否决。

### D2 · 依赖升级只由实测阻断项驱动

先在 JDK 25 下按**现状**跑一次全量构建与定向测试，把失败项列成清单；再为每个失败项升级到「支持 JDK 25 的最低版本」，并在 `dependencyManagement` / `annotationProcessorPaths` / 插件版本处同步，避免同一库多版本并存。已知高风险项：Lombok 1.18.30（javac 内部 API 注入）、Mockito 5.3.1 的 ByteBuddy（class file 69）、maven-compiler-plugin 3.11.0、spotless 2.43.0 的 Eclipse formatter 4.26、checkstyle 10.17.0、Dagger 2.51.1 注解处理器。注解处理器链的顺序由 `AnnotationProcessorOrderTest` 锁定，升级后必须复跑。实施实测结论：Lombok 1.18.34/1.18.36 在 JDK 25 下仍报 `TypeTag :: UNKNOWN`，1.18.38/1.18.40/1.18.42 通过，故取 1.18.38；Mockito 5.17.0 的 ByteBuddy 不支持 class file 69，5.18.0/5.19.0/5.20.0 通过，故取 5.18.0；其余候选插件（maven-compiler-plugin 3.11.0、spotless 2.43.0、checkstyle 10.17.0、dagger-compiler 2.51.1）实测无需升级。

- 备选：一次性把所有依赖升到最新 —— 否决，改动面与回归风险不可控，违背最小改动。
- 备选：加 JVM 参数绕过兼容问题 —— 否决，属掩盖症状且引入非目标态参数。
- 备选：完全不升依赖 —— 仅在实测证明无阻断时成立；Lombok/Mockito 风险过高，需以实测为准。

### D3 · 版本校验从「≥21 放行」收敛为「恰好 25」

`scripts/lastwar.py` 的 `resolve_java_home()` 改判 `major == 25`、错误文案与 `HINT` 指向 25，`require_jdk21` 重命名为 `require_jdk25` 并同步全部调用点（8 处），`doctor` 输出改为 `JDK 25: OK`，`--java-home` help 改 25。`scripts/ci/check_all.py` 的 `LOCAL_JDK21_CANDIDATES` / `LASTWAR_JDK21_HOME` / `JDK21_PATTERN` / `JDK 21+ required` 文案同步为 25，并把宽松的 `2[1-9]|[3-9][0-9]` 改为精确 25 判据。`scripts/ci/check_lastwar_java_path.py` 的判据不变（`java_executable(env)` 形态），只同步 docstring 口径，其 `--self-test` 真红仍须通过。

- 备选：保留「≥25 均放行」—— 否决，会静默接受 26/27，与 spec 的「唯一版本口径」不符。
- 备选：新增 `require_jdk25` 同时保留 `require_jdk21` 兼容桥接 —— 否决，属不留中间态的过渡桥接，会造成两套入口。

### D4 · Docker 基础镜像换为 `eclipse-temurin:25-jre`

`openjdk:21-jre-slim` 属已废弃的 Docker Hub 官方 openjdk 镜像线，且无 25 tag；改用 `eclipse-temurin:25-jre`，与 CI `distribution: temurin` 同源。Dockerfile 与生成器 `scripts/docker/update_docker.py` 的 `dockerfile_content` 同步，保证 `python scripts/lastwar.py docker` 再生成不回退到 21；`CMD`、5 个 `-exec.jar` 清单、`EXPOSE` 端口不变。

### D5 · 口径文件分层，历史文档冻结

只改「生效口径」文件（CODEBUDDY.md、README.md、config.yaml、`.codebuddy/rules/Java代码格式规范.md`、6 个 agent、2 份主 spec）；`docs/` 下历史文档与 `openspec/changes/archive/` 归档文字按「只增不改留档」不动。本 change **不创建也不编辑 `docs/` 下的 .md**，因此不触发 docs-information-architecture 的 front matter / 00-索引 登记义务，`scripts/ci/check_docs.py` 仍须全绿。主 spec 的 delta 已在 `specs/lastwar-java-executable/spec.md` 与 `specs/task-artifact-verification-rules/spec.md` 给出；实施实测：仅改主 spec 标题会使 `openspec validate` 报 "Archive would refuse this delta ... not found"，故将主 spec 的 Purpose/标题与 delta 的 MODIFIED header 同步改为 25，归档前即保持一致。

### D6 · 发布形态为停服更新，不走 hotfix patch

编译目标变化与依赖版本变化属 A10 的结构性变更范畴，本轮按停服更新发布；`HOTSWAP_PATCH_MODE=1` 的 diff 审查不作为本次发布依据。Java 业务源码零改动，因此 `check_hotswap_shape.py` 与 `check_java_size.py` 的判据不会因新增 Java 文件被触发，但仍纳入全套门禁回归以证明零回归。

## Risks / Trade-offs

- [Lombok 1.18.30 在 JDK 25 的 javac 内部 API 上失败] → 实测最低 1.18.38，按 D2 升到该版本，同时改 `dependencyManagement` 与 4 处 `annotationProcessorPaths`，复跑 `AnnotationProcessorOrderTest` 锁定处理器顺序。
- [Mockito 5.3.1 / ByteBuddy 不认识 class file 69，测试阶段大面积失败] → 实测最低 5.18.0，按 D2 升级 mock 栈，全量 1518 用例作为验收；不允许用跳过测试绕过。
- [spotless 2.43.0 的 Eclipse formatter 4.26 / checkstyle 10.17.0 无法解析 25 级源码] → 只在门禁实测失败时升级，不改 `config/eclipse-java-formatter.xml` 与 `config/checkstyle.xml`。
- [scene-server surefire 的 `argLine=-Djdk.net.URLClassPath.disableClassPathURLCheck=true` 在 25 失效或被拒] → 实测 Windows + JDK 25 下定向测试；确有失效再单独评估，不预先改动。
- [JDK 25 收紧 `sun.misc.Unsafe` / 移除 SecurityManager 等，间接依赖启动失败] → 由实测暴露后逐个评估，优先升级依赖而非加 JVM 参数绕过。
- [Jansi 的 `--enable-native-access` 警告] → 记录为非阻断警告，不改 Maven 启动参数；门禁输出中的 JDK 版本行须为 25.0.4。
- [本机 `PATH` 中 `java` 仍为 JDK 11] → 所有手工 `mvn` / `java` 命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；运维入口继续通过 `java_executable(env)` 绝对路径规避父进程 PATH。
- [口径文件分散，遗漏一处导致「脚本报 25、文档写 21」] → 以 `git grep -n "konaJdk/21\|JDK 21\|Java 21\|java-version: '21'\|jdk21\|JDK21"` 在生效文件集合上做收尾扫描，排除 `docs/` 与归档目录后应零命中。

## Migration Plan

1. **实测基线**（不改代码）：在 JDK 25 下按现状跑 `mvn clean install -DskipTests` 与代表性定向测试，记录全部阻断项，形成 D2 的升级清单。
2. **构建层**：按 D1 改 pom，按 D2 升级依赖，逐项跑定向测试直至全量编译与测试通过。
3. **工具链层**：按 D3 改 `lastwar.py` / `check_all.py` / `check_lastwar_java_path.py` 与 CI workflow，按 D4 改 Docker 镜像与生成器。
4. **口径层**：按 D5 同步生效文档、agent、config.yaml 与两份主 spec，并做收尾扫描。
5. **回归**：全量 `mvn test`（8 模块）、`python scripts/ci/check_all.py`（12 步）、`openspec validate --changes --specs`；验证证据按 `task-artifact-verification-rules` 记录命令、退出码、用例数与 commit hash。
6. **发布**：按 D6 停服更新；本地 commit，不 push（由用户手动执行）。
7. **回滚**：本 change 无数据迁移、无协议变更，回退本地 commit 并把环境切回 JDK 21 即可恢复升级前状态。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 合规说明 |
|---|--------|---------|---------|
| 1 | 类/方法只做一件事（SRP） | 否 | 零新增、零修改 Java 类；仅改构建/脚本/文档口径。 |
| 2 | 新增功能通过扩展而非修改（OCP） | 是（配置层） | 版本口径通过配置/脚本校验点扩展统一，业务代码零改动；未修改既有业务实现。 |
| 3 | 子类可安全替换父类（LSP） | 否 | 无继承关系变化。 |
| 4 | 依赖接口而非实现（DIP） | 是（依赖层） | D2 只升版本，不改 DI 图、不改注入形态；`compile-time-di-graph` 相关门禁复跑。 |
| 5 | 接口足够精简（ISP） | 否 | 无契约接口变化。 |
| 6 | 无不必要的跨层访问（LoD） | 否 | 无 Java 代码跨层调用变化。 |
| 7 | 继承/组合关系合理（CARP） | 否 | 无类结构变化。 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 否 | 不触碰 `BattleSession.java`；三层线程归属与零锁约定不变。 |
| 9 | 业务单例由 DI 图持有、无 Spring 注解/getInstance（A2） | 否 | 不新增单例、不引入任何 Spring 容器注解或容器反查。 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3/A4） | 否 | 异步创建入口不变；JDK 25 只是运行时提供者，`virtual-thread-usage` 门禁复跑。 |
| 11 | 服务发现无静态兜底/静默降级（A4） | 否 | 不为 JDK 升级添加任何环境兜底；Nacos-only 不变。 |
| 12 | 路由按 `(namespace, msgId)` 唯一归属（A5） | 否 | 无路由代码变化。 |
| 13 | 完整复刻 C++ 语义、不抄死代码（A6） | 否 | 非移植类改动，不涉及 C++ 语义；不适用 `移植文档沉淀规则`。 |
| 14 | battle ID 与对外 GUID 一致（A7） | 否 | 无 ID/GUID 逻辑变化。 |
| 15 | 序列化/线格式按既有契约（A8） | 否 | msgpack 0.9.8 与两种线格式不变；R4.2 场景覆盖运行时验证。 |
| 16 | 只读外部源码（A9） | 否 | 不读写 `cpp_lastwar` / `unity_lastwar`；全部产出在 `java_last-war` 内。 |
| 17 | 一文件一主体、禁 lambda/嵌套类/switch（A10） | 否 | 无 Java 文件新增或编辑；仍跑 `check_hotswap_shape.py --all` 证明零回归。 |
| 18 | P1/P5/P6 结构变更与 patch 发布（A10） | 是 | 编译目标与依赖版本变化按 D6 走停服更新，SHALL NOT 作为 hotfix patch 发布；`check_hotswap_structural_diff.py` 结论仅作记录。 |
| 19 | 四层架构卫生 J1~J7（A10 / 4.1.2） | 否 | 无四层类变化；`check_layer_hygiene.py`（第 11 步）仍纳入全套门禁回归。 |
| 20 | 源文件规模 2000/200 有效行 | 否 | 无 Java 文件变化；`check_java_size.py --all`（第 12 步）仍纳入回归。 |

新类落点：本 change 不新增任何 Java 类，故无 `battle/model` / `battle/world` / `battle/system` / `battle/service` / `battle/effect/*Facade` 的落点判定。若 D2 实测发现必须新增 Java 兼容类，SHALL 另开 change 并按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节的目录落点规则重新评审，不在本 change 内顺手加入。
