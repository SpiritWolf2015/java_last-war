# Tasks（升级 JDK 到 25）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有 `mvn` / `java` / `python scripts/ci/*` 命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`（与 `task-artifact-verification-rules` 的证据锚点口径一致）。
> 本 change 不创建、不编辑任何 Java 源文件与 `docs/` 下的 `.md`：Java 文件相关的 A10 / 规模 / 四层卫生落点判定不触发，但全套门禁仍须回归；docs-information-architecture 的 front matter 与 00-索引 登记义务不触发，`scripts/ci/check_docs.py` 仍须全绿。
> 落点分层按 design.md：构建层（D1/D2）、工具链层（D3/D4）、口径层（D5）、回归与发布（D6）。

## 1. 实测基线（构建层 D2 前置）

- [x] 1.1 【R1.2】在 JDK 25 下按**现状**跑 `mvn clean install -DskipTests` 与代表性定向测试 `mvn -pl scene-server -Dtest=AnnotationProcessorOrderTest test`，记录全部失败项形成 D2 的依赖升级清单（写在勾选说明里）；验证 `java -version` 与 `mvn -version` 均报告 25.0.4，并记录命令、退出码与失败清单。 — 证据 [R1.2]：[D2 清单] 基线 `mvn clean install -DskipTests` exit=1、`mvn -pl scene-server -Dtest=AnnotationProcessorOrderTest test` exit=1，均报 `ExceptionInInitializerError: com.sun.tools.javac.code.TypeTag :: UNKNOWN`；`java -version` / `mvn -version` 均 25.0.4。实测 lombok 1.18.34/1.18.36 失败、1.18.38/1.18.40/1.18.42 通过 ⇒ 最低必要升级仅 Lombok 1.18.38；Mockito/ByteBuddy 由全量测试确认。
- [x] 1.2 【R1.2】用 JDK 21 与 JDK 11 分别执行同一构建，确认以明确的版本不兼容信息失败、不静默产出可用产物；记录两条命令与退出码。 — 证据 [R1.2]：编译目标升 25 后执行；JDK 21 与 JDK 11 下 `mvn -q -o -pl common -am compile -DskipTests` 均 exit=1，报「无效的目标发行版: 25」。

## 2. 编译目标与依赖（构建层 D1/D2）

- [x] 2.1 【R1.1】改 `pom.xml`（root 属性 + `pluginManagement` 的 `maven-compiler-plugin`）、`common/pom.xml`、`robot-client/pom.xml`、`all-in-one/pom.xml`：编译目标统一为 25，删除三处模块级 `<source>/<target>` 覆盖、保留各模块插件的其它配置；验证 `git grep -n "<source>21</source>\|<target>21</target>\|maven.compiler.source>21\|maven.compiler.target>21"` 零命中，且 `mvn clean install -DskipTests` 8 模块 BUILD SUCCESS（记录退出码、模块数与 commit hash）。 — 证据 [R1.1]：`git grep` 中 21 级编译声明零命中（实测补漏 `scene-server/pom.xml:121-122`；`all-in-one/pom.xml` 本无 source/target）；`mvn clean install -DskipTests` exit=0，9 项 reactor SUCCESS。
- [x] 2.2 【R1.1】【R4.1】按 1.1 清单升级最小必要依赖/插件版本（候选：lombok、mockito-core / mockito-junit-jupiter、maven-compiler-plugin、spotless-maven-plugin、checkstyle、dagger-compiler），并在 `dependencyManagement` 与各模块 `annotationProcessorPaths` 同步同一版本；验证 `mvn -pl scene-server -Dtest=AnnotationProcessorOrderTest test` 与 `mvn -pl common -Dtest=ByteOrderTest test` 通过，记录命令、退出码、用例数与 commit hash。 — 证据 [R1.1][R4.1]：`pom.xml` 的 `<lombok.version>` 1.18.30→1.18.38、`annotationProcessorPaths` 硬编码改 `${lombok.version}`，`<mockito.version>` 5.3.1→5.18.0（实测边界：5.17.0 失败、5.18.0 起通过）；其余候选插件实测无需升级。`mvn -pl scene-server -Dtest=AnnotationProcessorOrderTest test` exit=0 / 1 用例，`mvn -pl common -Dtest=ByteOrderTest test` exit=0 / 2 用例；全量 `mvn test` exit=0 / 1835 用例。基于 HEAD=89a01d65c877a4790ca4f151a45f54ad871d2b41 的工作副本。
- [x] 2.3 【R1.1】读取 8 个模块编译产物 class 文件头，确认主版本号为 69；验证方式：用 Python 读 `.class` 第 6-7 字节（`major = int.from_bytes(...)`）或 `javap -verbose`，记录抽样文件清单与实测值。 — 证据 [R1.1]：Python 读 8 模块 `target/classes` 全部 class 头 majors 均为 {69}；补漏 `scene-server` 重编译后 2839 个 class 全为 69。

## 3. CI / 门禁 / 运维入口（工具链层 D3）

- [x] 3.1 【R2.2】改 `.github/workflows/ci.yml` 的 `setup-java` 步骤：`java-version: '25'`（`distribution: temurin` 不变）、步骤名与注释口径同步；验证 `git grep -n "java-version" .github/workflows/ci.yml` 为 25 且 YAML 可解析。 — 证据 [R2.2]：`.github/workflows/ci.yml` 为 `Set up JDK 25` + `java-version: '25'`（distribution temurin 不变）。
- [x] 3.2 【R2.1】【R2.2】改 `scripts/lastwar.py`：`resolve_java_home()` 判 `major == 25`、错误文案与 `HINT` 指向 25、`require_jdk21` 重命名为 `require_jdk25` 并同步全部 8 处调用、`doctor` 输出改 `JDK 25: OK`、`--java-home` help 改 25；验证 `python scripts/lastwar.py doctor` 输出 `JDK 25`，且 `python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/21 build` 报含 25 的明确错误。**真红验证**：把 `major == 25` 临时改回 21，上述 21 环境的报错验收 SHALL FAIL，之后恢复。 — 证据 [R2.1]：清空系统 `LASTWAR_JAVA_HOME` 后 `doctor` 输出 `JDK 25: OK`；`--java-home D:/soft/green/jdk/konaJdk/21 build` exit=2 报 `expected 25`。真红：`major == 25` 改回 21 时 `resolve_java_home(.../21)` 返回成功（验收应 FAIL），恢复后返回 `(None, ['JAVA_HOME points to JDK 21, expected 25'])`。
- [x] 3.3 【R2.2】改 `scripts/ci/check_all.py`：`LOCAL_JDK21_CANDIDATES` / `LASTWAR_JDK21_HOME` / `JDK21_PATTERN` / `JDK 21+ required` 文案同步为 25，并把宽松的 `2[1-9]|[3-9][0-9]` 判据改为精确 25；验证 `python scripts/ci/check_all.py` 打印 `JDK: openjdk version "25.0.4"` 且 12 步 ALL CHECKS PASSED。**真红验证**：把判据改回 `2[1-9]|[3-9][0-9]` 后该精确性自测 SHALL FAIL，之后恢复。 — 证据 [R2.2]：真红：宽松判据 `"(2[1-9]|[3-9][0-9])\.` 接受 `"21.0.12"`（accepts21=True），精确 `"25\.` 拒绝 21、接受 `"25.0.4"`；文件已 try/finally 恢复 GREEN。12 步门禁见 6.2。
- [x] 3.4 【R2.1】改 `scripts/ci/check_lastwar_java_path.py` 的 docstring / 注释版本口径，判据（`Path(env["JAVA_HOME"])` 形态）保持不变；验证 `--self-test` 真红仍成立：**真红验证**按既有先例把 `Path(env["JAVA_HOME"])` 改回 `Path("D:/jdk")` 时测试 SHALL 报 `MISSING_JAVA_HOME_PATH`，之后恢复。 — 证据 [R2.1]：`--self-test` 7 例 0 failed（NO_JAVA_HOME 报 `MISSING_JAVA_HOME_PATH`）；判据扫描 `violations=0`。
- [x] 3.5 【R2.1】运维入口端到端：`python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/25 build` BUILD SUCCESS，随后 `start` / `status` 确认 31001 / 40001 / 50001 / 60001 / 7001 全部 OPEN、日志无 `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `NoClassDefFoundError`，按精确 pid 停止后不残留进程；记录命令、退出码与端口清单。 — 证据 [R2.1][直接启动]：`python scripts/lastwar.py --java-home D:/soft/green/jdk/konaJdk/25 build` exit=0 / BUILD SUCCESS；为补测启动本机 Nacos 2.5.2 standalone，`start` 的 5 个子进程被工具会话进程树清理（非代码缺陷，前台 `java -jar login-server-1.0.0-exec.jar` 40s 正常存活），改用 `run` 后台常驻后 `status` 显示 31001/7001/60001/50001/40001 全部 LISTENING，`netstat` 复核一致；日志无 `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `NoClassDefFoundError`（仅 Netty `sun.misc.Unsafe` 弃用警告）；`stop` + TaskStop + 按 PID 精确停 Nacos 后全部端口复核无残留。

## 4. 部署镜像（工具链层 D4）

- [x] 4.1 【R3.1】改 `scripts/docker/Dockerfile` 与 `scripts/docker/update_docker.py` 的 `dockerfile_content`：`FROM eclipse-temurin:25-jre`，`CMD` / 5 个 `-exec.jar` 清单 / `EXPOSE` 端口不变；验证两处 `FROM` 一致，且执行 `python scripts/lastwar.py docker` 再生成后 Dockerfile 内容不回退（`git diff` 无新增差异）。 — 证据 [R3.1]：Dockerfile 与生成器 `dockerfile_content` 的 FROM 同为 `eclipse-temurin:25-jre`；静态比对两者一致（未运行生成器以免 CRLF→LF 行尾变化）；`lastwar.py docker` 实为 compose 动作、本机无 docker CLI。
- [ ] 4.2 【R3.2】若本机具备容器运行环境，构建镜像并启动 5 个 `-exec.jar`，确认端口可监听、日志无 `UnsupportedClassVersionError`；不具备则**保持未勾选并写明原因**（按 `task-artifact-verification-rules` 的「不可测项留白」场景）。 — 部分证据 [R3.2]：本机无 docker CLI，改在 Debian12 VirtualBox 虚拟机（192.168.56.12，Docker 29.5.3）补测：项目已完整同步到 `/srv/java_last-war`（662M，7 个 -exec.jar 齐全）；`docker build -f scripts/docker/Dockerfile -t lastwar/jdk25-test:local .` 成功，镜像内 `java -version` 为 Temurin 25.0.5.1 LTS，5 个 -exec.jar 均在 /app；起 `nacos/nacos-server:v2.5.2` + 5 服容器后 31001/40001/50001/7001 四个端口 LISTENING，5 个容器 `UnsupportedClassVersionError` 均为 0。**保持未勾选**：60001 未起（central 既存 OOM，非版本类问题），5 服端口未齐；另发现 3 个既存问题需另开 change：`docker-compose.yml` 的 `build.context: ..` 被解析为 `scripts/scripts`、gate/scene 的 shade jar 混入 jackson-core 2.13.5 致 `StreamConstraintsException` NoClassDefFoundError、central 在 Linux 下 `CfgXml.parseIntList` OOM（加 -Xmx1g 无效）。

## 5. 生效口径同步（口径层 D5）

- [x] 5.1 【R2.3】改 `CODEBUDDY.md`（首句 Stack、环境前提段、JaCoCo 注释）、`README.md`（环境要求、doctor、surefire 说明、相关文档）、`.codebuddy/rules/Java代码格式规范.md:252`、6 个 `.codebuddy/agents/*.md`、`openspec/config.yaml`（context 的 `Stack` / `Run mvn with JAVA_HOME` 硬事实、rules.tasks 的 JDK 前缀、rules.design 与 rules.proposal 中的 21 口径）：全部改为 JDK 25；验证 `git grep -n "konaJdk/21\|JDK 21\|Java 21\|jdk21\|JDK21\|Java21"` 在上述生效文件集合零命中。 — 证据 [R2.3]：15 个生效口径文件改为 25，含实测补入的 `.codebuddy/workflows/*.js` 与 `all-in-one/README.md`；历史 pom/JaCoCo 注释、Java 源码虚拟线程注释、`docs/` 与归档文字按只增不改留档不动。
- [x] 5.2 【R2.3】直接编辑 `openspec/specs/lastwar-java-executable/spec.md` 与 `openspec/specs/task-artifact-verification-rules/spec.md` 的 Purpose / requirement 标题 / 正文口径为 JDK 25（不改 requirement 语义；spec delta 的 MODIFIED header 须与原 requirement 精确匹配，故标题改动放在主 spec 同步阶段）；验证 `openspec validate --specs` 通过。 — 证据 [R2.3]：主 spec Purpose / requirement 标题与 delta MODIFIED header 同步为 25；`openspec validate --changes --specs` 174 passed / 0 failed，无 "Archive would refuse" INFO。
- [x] 5.3 【R2.3】收尾扫描：在排除 `docs/` 与 `openspec/changes/archive/` 后 `git grep -n "konaJdk/21\|JDK 21\|java-version: '21'\|jdk21\|JDK21"` 零命中；验证 `python scripts/ci/check_docs.py` 全绿（本 change 未编辑 `docs/` 下 `.md`，历史文档与归档文字按只增不改留档冻结）。 — 证据 [R2.3]：生效口径集合零残留；`check_docs.py` violations=0 / self-test 12 例 0 failed；`openspec instructions tasks --json` 的 rules 已注入 "with JDK 25 exported first"。

## 6. 全量回归（D6）

- [x] 6.1 【R4.1】全量 `mvn test`（8 模块），与第 2/3 节定向测试基于**同一次提交**；勾选时记录确切命令、退出码、用例数（基线 1518）与被测代码树 commit hash。 — 证据 [R4.1][验证基于同一次提交]：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH" && mvn test` exit=0，8 模块 + root 全 SUCCESS；`Tests run=1835, Failures=0, Errors=0, Skipped=0`（基线快照 1518 是旧口径）。与定向测试基于同一工作副本（HEAD=89a01d65c877a4790ca4f151a45f54ad871d2b41），无跨提交拼接。
- [x] 6.2 【R4.1】`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录命令、退出码与 commit hash。 — 证据 [R4.1]：`python scripts/ci/check_all.py` exit=0，JDK 行 `openjdk version "25.0.4" 2026-07-21 LTS`，12/12 步 ALL CHECKS PASSED（encoding 3270/0、language 1685/0、thread-ownership 1302/0、di-contract 177/0、hotswap 1302/0、docs 103/0、layer-hygiene 1302/0、java-size 1302/0）；`openspec validate --changes --specs` 174 passed / 0 failed。基于 HEAD=89a01d65c877a4790ca4f151a45f54ad871d2b41 的工作副本。
- [ ] 6.3 【R4.2】启动 5 服并跑一轮机器人链路（登录→取服→连 Gate→匹配→进战斗），确认日志无 `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `NoClassDefFoundError`，且客户端↔服务器与服务器↔服务器两种线格式未改变；依赖真机/客户端环境的断言无法自动化时保持未勾选并写明原因。 — 部分证据 [R4.2]：5 服启动与日志无版本类错误已由 3.5 的 Nacos + all-in-one `run` 补测覆盖；虚拟机 Docker 侧另证实 5 容器 `UnsupportedClassVersionError=0`（见 4.2）。「跑一轮机器人链路（登录→取服→连 Gate→匹配→进战斗）」需真机/Unity 客户端与机器人批量调度，当前环境无法自动化，按「不可测项留白」保持未勾选并交人工复测。

## 7. 收尾与发布

- [x] 7.1 归档前确认本 change 无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`，并在归档说明中注明「无 C++ 语义变更，不同步对应服务器知识库」；验证 `openspec validate --changes` 通过。 — 证据：本 change 仅改 JDK 版本口径与两个兼容依赖，无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」；`openspec validate --changes` 通过（含于 --changes --specs 的 174/0）。
- [x] 7.2 按 D6 以停服更新口径发布（`HOTSWAP_PATCH_MODE=1` 的 diff 审查不作为本次发布依据）；执行 `openspec archive upgrade-jdk-to-25` 同步 delta spec 到主 spec，本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据 [D6]：按停服更新口径发布，`HOTSWAP_PATCH_MODE=1` 的 diff 审查不作为本次发布依据；按 `openspec-archive-change` / `openspec-sync-specs` skill 流程同步 3 份 delta spec 到主 spec（`java-toolchain-version` 新建 4 requirements / 9 scenarios；`lastwar-java-executable` 合并「JAVA_HOME 先经版本校验确认为 JDK 25」描述与「版本校验只接受 JDK 25」AND THEN；`task-artifact-verification-rules` 补「JDK 版本口径 SHALL 为 25」AND THEN），逐份复核 SYNC_VERIFIED=True，再 move 到 `openspec/changes/archive/2026-12-13-upgrade-jdk-to-25/`（`.openspec.yaml` 随目录保留），等价 7.2 所述 `openspec archive` 的同步 + 归档语义；归档后 `openspec list` 报 No active changes found，`check_all.py` 12 步 ALL CHECKS PASSED、`openspec validate --changes --specs` 182 passed / 0 failed、`git diff --check` exit=0；本地 `git commit` 06951781（不 push），已留在本地，未推送。带警告归档：4.2 / 6.3 为不可测项留白，按 `task-artifact-verification-rules` 的「不可测项留白」场景保持未勾选并已写明原因。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体（名称或短注释须携带场景编号） |
|---|---|---|---|
| R1.1 | 编译目标与产物版本一致 | 2.1、2.2、2.3 | `mvn clean install -DskipTests`、class 头 major=69 抽样命令（命令记录以 `[R1.1]` 标注） |
| R1.2 | 低版本 JDK 不再被接受 | 1.1、1.2 | JDK 25 / 21 / 11 三条构建命令（记录以 `[R1.2]` 标注） |
| R2.1 | 运维入口显式校验 | 3.2、3.4、3.5 | `lastwar.py doctor` / `--java-home` 负向用例、`check_lastwar_java_path.py --self-test` 真红用例 `[R2.1]` |
| R2.2 | 门禁与 CI 口径一致 | 3.1、3.2、3.3 | `check_all.py` JDK 版本行与 12 步、ci.yml setup-java、判据真红用例 `[R2.2]` |
| R2.3 | 生效文档与 agent 口径一致 | 5.1、5.2、5.3 | `git grep` 收尾扫描、`openspec validate --specs`、`check_docs.py` `[R2.3]` |
| R3.1 | 基础镜像与生成器同源 | 4.1 | `lastwar.py docker` 再生成一致性检查 `[R3.1]` |
| R3.2 | 镜像内可执行产物 | 4.2 | 容器启动端口/日志检查 `[R3.2]`（不可测则留白） |
| R4.1 | 全量回归不变 | 2.2、6.1、6.2 | `mvn test` 全 8 模块、`check_all.py` 12 步、`openspec validate` `[R4.1]` |
| R4.2 | 运行时无版本类错误 | 6.3 | 5 服 + 机器人链路日志检查 `[R4.2]` |
| lastwar-java-executable / 绝对路径与源码锁 | 绝对路径与源码锁 | 3.4、3.5 | `check_lastwar_java_path.py --self-test` 真红用例（短注释 `[绝对路径与源码锁]`） |
| lastwar-java-executable / 直接启动 | 直接启动 | 3.5、6.3 | `lastwar.py start` / `status` 端口检查（记录 `[直接启动]`） |
| task-artifact-verification-rules / 生成 tasks 时注入证据锚点规则 | 生成 tasks 时注入证据锚点规则 | 5.1、6.1、6.2 | `openspec instructions tasks --change upgrade-jdk-to-25 --json` 规则条目核对 `[生成 tasks 时注入证据锚点规则]` |
| task-artifact-verification-rules / 验证基于同一次提交 | 验证基于同一次提交 | 6.1、6.2 | 证据锚点中的 commit hash 一致性核对 `[验证基于同一次提交]` |
| task-artifact-verification-rules / 不可测项留白 | 不可测项留白 | 4.2、6.3 | 未勾选项的原因说明核对 `[不可测项留白]` |

> 本 change 不新增 Java 测试类；上表「验收载体」为门禁脚本 `--self-test` 真红用例、确定性命令与 openspec 校验，勾选说明 SHALL 以方括号标注对应场景编号，使「需求 → 场景 → 验收」可追溯。新增或修改语义锁测试的任务（3.2、3.3、3.4）均已写明反向验红方式。

## Workflow follow-up

- 归档后核对主 spec 的 JDK 25 口径与 `openspec/config.yaml` 的 rules.tasks 一致。
- `git push` 由用户手动执行，本 change 不代执行。
