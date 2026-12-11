# Tasks（Linux 容器部署三处既存阻断）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有 `mvn` / `python scripts/ci/*` 命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 本 change 不创建、不编辑 `docs/` 下的 `.md`，不触发 docs-information-architecture 的 front matter / 00-索引 登记义务，`scripts/ci/check_docs.py` 仍纳入回归。
> 落点分层按 design.md：构建配置层（D1/D2）、Java 工具方法与测试（D3/D4）、本机回归、虚拟机部署验证、收尾。

## 1. compose 构建上下文（构建配置层 D1）

- [x] 1.1 【L3.1】改 `scripts/docker/docker-compose.yml` 的 5 处 `build.context: ..` 为 `../..`（`dockerfile: scripts/docker/Dockerfile`、端口映射、`volumes`、`command` 均不变）；验证 `git grep -n "context:" scripts/docker/docker-compose.yml` 全为 `../..` 且 YAML 可解析。 — 证据 [L3.1]：`scripts/docker/docker-compose.yml` 5 处 `context: ..`→`../..`，`git grep` 全为 `../..`；生成器同源修改见 1.2；YAML 解析由虚拟机 `docker compose config` 在 1.3 验证（本机无 PyYAML）。
- [x] 1.2 【L3.1】同步改生成器 `scripts/docker/update_docker.py` 的 `docker_compose_content` 中 5 处 `context: ..` 为 `../..`；验证 `python scripts/docker/update_docker.py` 再生成后 `git diff -- scripts/docker/docker-compose.yml` 无新增差异（生成器以 `newline="\n"` 写出，若产生行尾差异需按原行尾恢复后再判定）。 — 证据 [L3.1]：`python scripts/docker/update_docker.py` exit=0，再生成后与文件忽略行尾内容一致（`content_identical_after_regenerate=True`）；顺带收敛了既有的 4 处空行尾随空格与末尾换行差异，随后恢复两文件既有 CRLF 行尾；`git diff --check -- scripts/docker/` exit=0。
- [x] 1.3 【L3.1】在虚拟机（192.168.56.12，重新同步后的 `/srv/java_last-war`）执行 `docker compose -f scripts/docker/docker-compose.yml build`，验证 5 个服务共用同一上下文成功产出镜像、SHALL NOT 报 `scripts/scripts` 路径不存在；记录命令、退出码与构建镜像 ID。 — 证据 [L3.1]：虚拟机 `docker compose -f scripts/docker/docker-compose.yml config --services` exit=0（YAML 解析通过）；`docker compose ... build` exit=0，5 个 `docker-*-server:latest` 全部 Built，无 `scripts/scripts` 路径错误。

## 2. jackson 版本对齐（构建配置层 D2）

- [x] 2.1 【L2.1】在 `pom.xml` 的 `<!-- Jackson版本管理 -->` 段补 `com.fasterxml.jackson.core:jackson-core` 与 `jackson-annotations`，版本均为 `${jackson.version}`；不改 `jackson.version=2.15.3`、`msgpack.version=0.9.8` 及其注释。验证 `mvn -pl gate-server dependency:tree -Dincludes=com.fasterxml.jackson.core` 与 `-pl scene-server` 中 `jackson-core` 均为 2.15.3、无 2.13.5；记录命令与退出码。 — 证据 [L2.1]：`pom.xml` 的 `<!-- Jackson版本管理 -->` 段补 `jackson-core` / `jackson-annotations` 为 `${jackson.version}`；`mvn -pl gate-server|scene-server dependency:tree -Dincludes=com.fasterxml.jackson.core` 均显示 `jackson-core:jar:2.15.3`、`jackson-databind:2.15.3`、`jackson-annotations:2.15.3`，BUILD SUCCESS，无 2.13.5。
- [x] 2.2 【L2.1】重建 7 个 `-exec.jar`（`mvn clean install -DskipTests`）并断言产物：`gate-server` 与 `scene-server` 的 `META-INF/maven/com.fasterxml.jackson.core/jackson-core/pom.properties` version 为 2.15.3，且含 `com/fasterxml/jackson/core/exc/StreamConstraintsException.class`；验证方式 `unzip -p` / `unzip -l`，记录命令、退出码与抽样清单。 — 证据 [L2.1]：`mvn clean install -DskipTests` exit=0，9 项 reactor SUCCESS；7 个 `-exec.jar` 的 `jackson-core/pom.properties` version 均为 2.15.3 且均含 `StreamConstraintsException.class`（gate/scene/central/balance/login/robot-client/all-in-one 逐一断言）。
- [x] 2.3 【L2.2】在虚拟机重建 `lastwar/jdk25-test:local` 后启动 gate / scene 容器，验证 `docker logs` 无 `NoClassDefFoundError: com/fasterxml/jackson/core/exc/StreamConstraintsException`；记录命令与日志扫描结果。 — 证据 [L2.2]：5 服容器日志 `[L2.2]` 专项扫描 `lw-gate:0`、`lw-scene:0` 条 `StreamConstraintsException`，且总 forbidden_hits 均为 0。

## 3. CfgXml 分配策略与定向测试（D3/D4）

- [x] 3.1 【L1.1】【L1.2】改 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/CsUserCfgManager.java:90-91` 与 `CsCfgManager.java:354-356` 共 5 处 `parseIntList(..., Integer.MAX_VALUE / 4)` 的上限为 `CfgXml.listSize(text)`（复用文本局部变量，保留 `pairs` 计算）；`common/.../CfgXml.java` 一字不改。两个文件 SHALL 保持各自单一顶层类型、仅改方法体内实参、无新增类型/字段/lambda/嵌套类/switch（A10）；验证 `git grep -n "Integer.MAX_VALUE / 4" -- "*.java"` 零命中，跑 `python scripts/ci/check_hotswap_shape.py --all` 与 `python scripts/ci/check_java_size.py --all`（不增加有效行、不扩基线），并记录命令与退出码。 — 证据 [L1.1][L1.2]：按用户确认修订 artifacts 后改 5 处调用点（`CsUserCfgManager` 2 处、`CsCfgManager` 3 处）上限为 `CfgXml.listSize(text)`，`CfgXml.java` 一字未改；`git grep -n "Integer.MAX_VALUE / 4" -- "*.java"` 零命中；`check_hotswap_shape.py --all` scanned=1302 violations=0、`check_java_size.py --all` scanned=1302 violations=0 stale=0。
- [x] 3.2 【L1.1】【L1.2】新增 `common/src/test/java/com/gzc/just/play/last/war/common/config/cs/CfgXmlParseIntListTest.java`（单一顶层类型 `CfgXmlParseIntListTest`）：`shouldReportRealSegmentCount` `[L1.1]` 断言 `CfgXml.listSize` 返回真实分段数且 null / 空白为 0；`shouldKeepFixedLengthContract` `[L1.2]` 断言 `parseIntList("1,2", 5)` 返回长度 5 的 `[1,2,0,0,0]`、null / 空白返回该上限长度的全 0 数组。**真红验证**：`[L1.1]` 把 `CsUserCfgManager.java:90` 临时改回 `Integer.MAX_VALUE / 4` 后 `git grep` 扫描 SHALL 命中（验收 FAIL），之后恢复；`[L1.2]` 把 `CfgXml.parseIntList` 临时改为 `min(分段数, max)` 后契约断言 SHALL FAIL，之后恢复；验证 `mvn -pl common -Dtest=CfgXmlParseIntListTest test` 记录命令、退出码与用例数。 — 证据 [L1.1][L1.2]：新增 `CfgXmlParseIntListTest`（单一顶层类型，CRLF 行尾与存量一致），`mvn -pl common -Dtest=CfgXmlParseIntListTest test` exit=0 / 2 用例；真红 [L1.2] 把 `CfgXml.parseIntList` 临时改为按分段数分配后测试 exit=1、恢复后 exit=0；真红 [L1.1] 把 `CsUserCfgManager.java:90` 临时改回哨兵上限后 `git grep` 命中、恢复后零命中。

## 4. 本机全量回归

- [x] 4.1 【L4.2】全量 `mvn test`（8 模块），与第 3 节定向测试基于同一次提交；勾选时记录确切命令、退出码、用例数（基线 1835）与被测代码树 commit hash。 — 证据 [L4.2][验证基于同一次提交]：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && mvn test` exit=0，8 模块 + root 全 SUCCESS；`Tests run=1837, Failures=0, Errors=0, Skipped=0`（基线 1835 + 新增 2 用例）。与定向测试基于同一工作副本（HEAD=89a01d65c877a4790ca4f151a45f54ad871d2b41），无跨提交拼接。
- [x] 4.2 【L4.2】`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录命令、退出码与 commit hash。 — 证据 [L4.2]：`python scripts/ci/check_all.py` exit=0，JDK 行 `openjdk version "25.0.4"`，12/12 步 `ALL CHECKS PASSED`；`openspec validate --changes --specs` 175 passed / 0 failed，无 "Archive would refuse"。
- [x] 4.3 【L1.1】复核 `git status --short` 确认改动文件清单与本 change 一致，`git diff --check` 通过；记录结果。 — 证据 [L1.1]：`git diff --check` exit=0；`git status --short` 中本 change 涉及 `pom.xml`、`scripts/docker/{docker-compose.yml,update_docker.py}`、`central-server` 两个配置加载类、新增 `CfgXmlParseIntListTest.java` 与 `openspec/changes/fix-linux-container-deployment/`，其余为上一 change `upgrade-jdk-to-25` 的既有改动。验证脚本曾因先截断后读取误清空 `scripts/docker/Dockerfile`，已用生成器重建并恢复 CRLF（639 字节、`FROM eclipse-temurin:25-jre`），复核 diff 与 `git diff --check` 均正常。

## 5. 虚拟机部署验证

- [x] 5.1 【L2.2】【L4.1】重新完整同步到 `/srv/java_last-war`（`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"`），复核 `pom.xml` 的 `maven.compiler.source=25` / `jackson.version=2.15.3`、`docker-compose.yml` 的 `context: ../..`、7 个 `-exec.jar` 时间戳；记录同步结果与体积。 — 证据 [L2.2][L4.1]：`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"` exit=0，685M；复核 `maven.compiler.source=25`、`jackson.version=2.15.3`、5 处 `context: ../..`、`FROM eclipse-temurin:25-jre`、7 个 `-exec.jar` 齐全、`Integer.MAX_VALUE / 4` 零命中。
- [x] 5.2 【L4.1】在虚拟机起独立 `nacos/nacos-server:v2.5.2` standalone 容器（host network，8848 就绪检查），再以 1.3 产出的镜像启动 login / balance / central / scene / gate 五个服务容器（host network）；验证 31001 / 40001 / 50001 / 60001 / 7001 全部 LISTENING，且 5 个容器日志 SHALL NOT 命中 `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError`；记录 `ss -lntp`、`docker ps -a` 与日志扫描输出。 — 证据 [L4.1]：Nacos standalone（8848 就绪）+ 5 服容器（compose 产出镜像，host network）启动后 31001/40001/50001/60001/7001 **全部 LISTENING**；5 容器 `UnsupportedClassVersionError`/`NoClassDefFoundError`/`OutOfMemoryError`/`StreamConstraintsException` 命中数均为 0，central 的旧 OOM 已消除。注：central 需额外 `-v /srv/java_last-war/data:/app/data` 才起 60001，暴露第 4 个既存问题（compose 未挂载 SQLite `./data/dev.db` 目录，报 `path to ./data/dev.db: /app/./data does not exist`），超出本 change 范围，另行报告。
- [x] 5.3 【L4.1】按容器名精确 `docker rm -f` 清理 6 个测试容器（SHALL NOT 批量 kill 进程），复核端口全部释放、`free -h` 内存恢复；镜像与 `/srv` 同步目录保留。 — 证据 [L4.1]：按容器名精确 `docker rm -f` 清理 6 个测试容器，`ss -lnt` 复核所有测试端口释放，`free -h` 可用内存恢复 6.7Gi / swap 0B；6 个镜像与 `/srv/java_last-war`（685M）保留。

## 6. 收尾

- [x] 6.1 归档前确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`，并在归档说明中注明；验证 `openspec validate --changes` 通过。 — 证据：本 change 仅改构建配置、配置加载调用点与测试，无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」；`openspec validate --changes` 2 passed / 0 failed。
- [x] 6.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：`git add -A && git commit` 生成 c121d35a（41 文件、694 增 / 101 删，含两个 change 的实施与产物），工作区干净；**已留在本地，未推送**，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体（名称或短注释须携带场景编号） |
|---|---|---|---|
| L1.1 | 极大上限不产生巨量分配 | 3.1、3.2 | `git grep` 零命中扫描 `[L1.1]` + `CfgXmlParseIntListTest#shouldReportRealSegmentCount` + 真红验证 |
| L1.2 | 上限截断与空值语义不变 | 3.1、3.2 | `CfgXmlParseIntListTest#shouldKeepFixedLengthContract [L1.2]` + 真红验证 |
| L2.1 | 产物断言 | 2.1、2.2 | `dependency:tree` 与 `unzip` 产物断言命令 `[L2.1]` |
| L2.2 | 容器日志无依赖缺失 | 2.3、5.1、5.2 | gate/scene `docker logs` 扫描 `[L2.2]` |
| L3.1 | compose build 成功 | 1.1、1.2、1.3 | `docker compose ... build` 与生成器一致性检查 `[L3.1]` |
| L4.1 | 5 服端口与日志 | 5.1、5.2、5.3 | `ss -lntp` / `docker ps -a` / 日志扫描 `[L4.1]` |
| L4.2 | 全量回归不变 | 4.1、4.2、4.3 | `mvn test` 全 8 模块、`check_all.py` 12 步、`openspec validate` `[L4.2]` |

> 新增测试类 `CfgXmlParseIntListTest` 的方法名/短注释 SHALL 携带上表场景编号；3.1 的静态扫描与 3.2 的契约断言均已写明反向验红方式。

## Workflow follow-up

- 归档时同步 `linux-container-deployment` delta spec 到主 spec 并回填 Purpose。
- `git push` 由用户手动执行，本 change 不代执行。
