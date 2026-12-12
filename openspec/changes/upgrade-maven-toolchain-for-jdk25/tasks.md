# Tasks（升级 Maven 工具链到 JDK 25 验证组合）

> 仅本地 commit，SHALL NOT `git push`；所有 `./mvnw` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 实施

- [x] 1.1 【T1.1】`.mvn/wrapper/maven-wrapper.properties` 的 `distributionUrl` 改 3.9.16，同步 `CODEBUDDY.md` / `check_all.py` / `lastwar.py` 中「锁定 3.9.9」的口径；验证 `./mvnw -v` 报 3.9.16 + JDK 25。 — 证据 [T1.1]：`distributionUrl` 改为 apache-maven-3.9.16-bin.zip；`./mvnw -v` 报 `Apache Maven 3.9.16` / `Java version: 25.0.4`；口径文案 7 处替换（README 3 / CODEBUDDY 1 / check_all 2 / lastwar 1），grep 3.9.9 零残留。
- [x] 1.2 【T1.1】【T2.1】root `pom.xml` 的 `maven-compiler-plugin` 升 3.16.0，属性 `maven.compiler.source/target` 收敛为 `maven.compiler.release=25`，配置改 `<release>25</release>`；同步 `CODEBUDDY.md:20` 与 `check_all.py:115` 文案；验证全库 `<source>25</source>` / `<target>25</target>` 零命中。 — 证据 [T1.1][T2.1]：`maven-compiler-plugin` 3.16.0、root 属性收敛为 `maven.compiler.release=25`、配置 `<release>${maven.compiler.release}</release>`；全库 source/target 25 零命中；`CODEBUDDY.md:20` 与 `check_all.py:115` 文案改为 release 口径。
- [x] 1.3 【T3.1】三个模块 pom 的 JaCoCo 取消注释、版本改 0.8.16；`./mvnw verify` 实测 80% INSTRUCTION check 并留结论。 — 证据 [T3.1]：三模块 JaCoCo 0.8.16 取消注释启用 `prepare-agent` / `report`；`./mvnw verify` 在 login-server 因 `instructions covered ratio is 0.28, but expected minimum is 0.80` BUILD FAILURE；`verify -Djacoco.haltOnFailure=false` 跑完 reactor 得 login 0.28 / central 0.53 / balance 0.27，全部未达 0.80，故 check execution 以中文注释显式留白（规则文本与 0.80 阈值完整保留），SHALL NOT 降阈值或删规则；最终 `./mvnw verify` BUILD SUCCESS、三处 jacoco report 正常且无 check 执行，日常 `install` 不挂。
- [x] 1.4 【T1.1】复核未改 Lombok / Mockito / surefire / shade / protobuf 版本、CI workflow、wrapper 脚本与 `.gitattributes`；记录 `git diff --stat`。 — 证据 [T1.1]：`git diff --stat` 仅 9 个文件（wrapper 属性、root pom、3 个模块 pom、README / CODEBUDDY / check_all.py / lastwar.py）；Lombok 1.18.38 / Mockito 5.18.0 / surefire 3.2.5 / shade 3.6.0 / protobuf 3.6.1 版本、CI workflow、wrapper 脚本、`.gitattributes`、Java 源码均未改；CODEBUDDY.md Lint 段 JaCoCo 口径同步为 0.8.16 + 显式留白。

## 2. 本机回归

- [x] 2.1 【T2.1】【T4.1】`./mvnw clean install -DskipTests` 9 项 SUCCESS 且全部 class 主版本仍为 69；记录编译日志的 `release 25` 与注解处理器链无报错。 — 证据 [T2.1][T4.1]：`./mvnw clean install -DskipTests` exit=0、9 项 reactor SUCCESS；编译日志均为 `javac [debug release 25]`；`*/target/classes` 5633 个 class 主版本集合仅 69；Lombok → Dagger 注解处理器链无报错。
- [x] 2.2 【T4.1】`./mvnw test` 全量用例全绿、`python scripts/ci/check_all.py` 12 步全绿、`openspec validate --changes --specs` 通过；记录退出码与 commit hash。 — 证据 [T4.1]：`./mvnw verify`（含全量 test）exit=0 BUILD SUCCESS；`python scripts/ci/check_all.py` exit=0、ALL CHECKS PASSED；`openspec validate --changes --specs` exit=0、180 passed / 0 failed；`git diff --check` exit=0。被测代码树 HEAD=`e2af7648` + 本 change 未提交改动。

## 3. 容器 smoke

- [x] 3.1 【T4.1】重新同步虚拟机 `/srv/java_last-war`（含重建的 `-exec.jar`），`docker compose ... build` 后 `up -d`；验证 5 端口 LISTENING、6 容器 Up、日志禁用错误 0 命中，`down` 精确清理。 — 证据 [T4.1]：tar 同步 exit=0（20.271s）；`docker compose config` 5 处 `SERVER_BIND_HOST` / `NACOS_REGISTER_IP`、60002 映射与 5 处 `service_healthy` 仍在；build exit=0（5 镜像）、up -d exit=0；`PORTS_READY after=1x2s`，6 端口全 LISTEN，`docker compose ps` 6 容器 Up，`Failed to connect to` 0 命中，5 服 `[T4.1]` 专项扫描 forbidden_hits 全 0；down 后 NO_PROJECT_CONTAINERS / NO_PORTS，内存恢复。

## 4. 收尾

- [x] 4.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。 — 证据：本轮改动为构建工具链版本、编译级别形态、JaCoCo 配置与口径文案，未搬运 C++ 原件逻辑、未引用 `cpp_lastwar` 行号、未改 proto / 线格式，故无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0、2 passed / 0 failed。本轮不归档，change 保持活动。
- [x] 4.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `b4792073`（15 files changed, 193 insertions(+), 27 deletions(-)），含 wrapper 属性、root pom、3 个模块 pom、4 份口径文件与 6 份 change artifacts；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| T1.1 | 版本与口径一致 | 1.1、1.2、1.4 | `./mvnw -v`、`git grep` 版本口径 `[T1.1]` |
| T2.1 | release 形态与产物不变 | 1.2、2.1 | 编译日志 `release 25`、class major 69 `[T2.1]` |
| T3.1 | check 评估 | 1.3 | `./mvnw verify` 的 jacoco check 结论 `[T3.1]` |
| T4.1 | 回归与容器 | 2.1、2.2、3.1 | 全量 test / `check_all.py` / compose smoke `[T4.1]` |
