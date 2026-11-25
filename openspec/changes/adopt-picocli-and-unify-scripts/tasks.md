## 0. 开工前实证（已完成，2026-11-25）

- [x] 0.1 实测 Picocli 官方 GitHub releases 与 `Download` 段：Latest `4.7.7`、坐标 `info.picocli:picocli:4.7.7`、Apache-2.0、单文件零运行时依赖；全库 `picocli` 零命中。
- [x] 0.2 实测脚本清单：19 `.bat` / 2 `.ps1` / 4 `.sh` / 39 `.py`；`scripts/ci/`（8）、`scripts/format-utils-*.py`（4）、`.codebuddy/**/*.py`（3）为在用工具；`scripts/python/`（24）为一次性历史脚本。
- [x] 0.3 实测删脚本会命中的门禁：`ExecutableJarPackagingTest.SCRIPTS/START_SCRIPTS`、`SpringResidualHygieneTest.DEPLOY_FILES`、`Dockerfile` 的 `.sh` COPY/CMD、`update_docker.py` 生成内容。
- [x] 0.4 实测启动参数契约：`--mode=ALL_IN_ONE` 等号形式、无参默认、非法值抛 `IllegalArgumentException`，被 `DeploymentModeTest` / `StartupWithoutSpringTest` / `ClusterModeServicesTest` / `ExecutableJarPackagingTest` 锁定；7 个 `main()` 同构。
- [x] 0.5 实测两个 DB 口径（`ServerConfig.xml:87` 的 `dev.db` 与 README 的 `lastwar_dev.db`）及行尾分布（Java / bat / sh / README 为 CRLF，`.py` / change md 为 LF）。

## 1. 批次 1：Maven 引入 Picocli + common CLI 改造

- [x] 1.1 `pom.xml`：`<properties>` 新增 `<picocli.version>4.7.7</picocli.version>`；`dependencyManagement` 新增 `info.picocli:picocli:${picocli.version}`。保持文件 CRLF。
- [x] 1.2 `common/pom.xml`：声明 `info.picocli:picocli`（不带 version），与现有依赖写法一致。保持文件 CRLF。
- [x] 1.3 新增 `common/src/main/java/com/gzc/just/play/last/war/common/config/StartupArgs.java`：单个顶层类型 `StartupArgs implements ProcessPojo`，`@Command` + 3 个显式 `@Option`（`--mode`/`-m`、`--help`/`-h` usageHelp、`--version`/`-V` versionHelp），Lombok `@Getter`，零手写方法、零 lambda / 方法引用 / enum-switch（A10）。**A10 声明：该文件恰好一个顶层类型，无嵌套/匿名类型、无 lambda、无方法引用、无 enum-switch。**
- [x] 1.4 新增 `common/src/main/java/com/gzc/just/play/last/war/common/config/ServerStartup.java`：单个顶层类型 `ServerStartup implements ProcessController`，`handleHelpAndVersion(String[])` 打印 usage/version 并返回是否短路；不含 lambda / 方法引用 / enum-switch（A10）。**A10 声明：恰好一个顶层类型。**
- [x] 1.5 改 `common/.../config/DeploymentModeFactory.java`：`resolveMode(String[])` 内部改用 Picocli 解析，删除 `MODE_PREFIX` 前缀扫描，保留 if/else 三分支与 `IllegalArgumentException`（A10 禁 enum-switch）。保持 CRLF。
- [x] 1.6 7 个 `main()`（login/gate/scene/central/balance/robot/all-in-one）统一在解析形态前插入 `ServerStartup.handleHelpAndVersion(args)` 短路；Javadoc `@param args` 同步补 help/version 说明（规则 29）。保持 CRLF。
- [x] 1.7 新增 `common/src/test/java/.../config/StartupArgsTest.java`（S1-S4，方法名带 scenario 编号）：S1 等号形式与默认、S2 空格形式与短选项、S3 非法值、S4 help/version 短路。
- [x] 1.8 新增 `common/src/test/java/.../di/StartupCliWiringTest.java`（S5）：静态门禁，逐个断言 7 个 `main()` 均调用入口门面。
- [x] 1.9 定向验证 + 真红：`mvn -pl common -am -Dtest=StartupArgsTest,StartupCliWiringTest,DeploymentModeTest,StartupWithoutSpringTest,ClusterModeServicesTest,CommonLayerContractTest -Dsurefire.failIfNoSpecifiedTests=false test`（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）；`python scripts/ci/check_hotswap_shape.py` 覆盖新增 Java 文件。
  - 真红 S1/S2：删掉 `StartupArgs` 的 `--mode` `@Option` 或把 `defaultValue` 改成 CLUSTER，S1/S2 SHALL FAIL。
  - 真红 S3：把 `resolveMode` 的非法分支改为返回 ALL_IN_ONE，`scenarioS3` 与既有 `DeploymentModeTest.invalidModeFailsExplicitly` SHALL FAIL。
  - 真红 S4：让 `handleHelpAndVersion` 恒返回 false，S4 SHALL FAIL。
  - 真红 S5：删掉任一 `main()` 的门面调用，`StartupCliWiringTest` SHALL FAIL。
  - 恢复后全部 GREEN，删除临时破坏脚本。
- [x] 1.10 本批单独本地 commit（不 push）。

## 2. 批次 2：新建 `scripts/lastwar.py` 单一入口

- [x] 2.1 新增 `scripts/lastwar.py`：UTF-8 无 BOM + LF；argparse 子命令完整集（S7）：build / clean / clean-db / clean-logs / run / run-cluster / start / stop / restart / status / logs / test / check / format / docker / doctor / env-check / bench / version / help；中文 docstring、英文运行时输出。
- [x] 2.2 清理分级 + `--dry-run`（S11/S12）：`clean-db` 同时覆盖 `dev.db` 与 `lastwar_dev.db` 及 `-wal`/`-shm`；`clean-logs` 只作用 `./logs`；`clean` 管 target；三者 dry-run 只列清单不删文件。
- [x] 2.3 精确停服（S13）：`start`/`run-cluster` 在 `./data/pids/` 写 pid；`stop`/`restart` 逐 pid 停止（POSIX `os.kill` / Windows `taskkill /PID`）；源码 SHALL NOT 出现 `pkill -f` 或 `taskkill /IM`。
- [x] 2.4 跨平台（S8）：外部命令一律 `subprocess` 列表形式、`shutil.which` 解析、`sys.executable` 调其它 Python 脚本；JDK 21 由 `resolve_java_home()` 校验并给显式修正提示，SHALL NOT 静默用 JDK 11。
- [x] 2.5 自测：`python scripts/lastwar.py --help`（列全子命令）、`version`、`env-check`、`doctor`、`clean-db --dry-run`、`clean-logs --dry-run`、`check`（转 `check_all.py`）均 exit 0；确认 dry-run 后目标文件仍存在。
- [x] 2.6 本批单独本地 commit（不 push）。

## 3. 批次 3：删除旧脚本 + 同步 Dockerfile 与两个契约测试

- [x] 3.1 `git rm` 25 个 `.bat`/`.ps1`/`.sh`（含 `docs/thread/sceneVirtualThread/test_virtual_threads.sh`）与 24 个 `scripts/python/*.py`，共 49 个文件；用 `git status --short` 复核清单（S9）。
- [x] 3.2 `scripts/docker/Dockerfile`：删除 `.sh` 的 COPY / chmod，CMD 改为显式 `java -jar ...-1.0.0-exec.jar --mode=ALL_IN_ONE`；`EXPOSE` 五个真实端口不变。保持 CRLF（S9/S10）。
- [x] 3.3 `scripts/docker/update_docker.py`：同步其生成的 Dockerfile / compose 内容，去掉 `.sh` 引用并保留 5 个端口与 `-exec.jar`；顺手对齐 build context。保持 CRLF（S9/S10）。
- [x] 3.4 `common/.../di/ExecutableJarPackagingTest.java`：`SCRIPTS` / `START_SCRIPTS` 改指向 `scripts/lastwar.py` + 3 个 Docker 部署文件；保持 `-exec.jar` / `--mode=ALL_IN_ONE` / 无 Spring 残留断言（S10）。保持 CRLF。
- [x] 3.5 `common/.../di/SpringResidualHygieneTest.java`：`DEPLOY_FILES` 去掉 `organize_project.py`；S2 增强为「零 `.bat`/`.ps1`/`.sh` 残留 + `scripts/python/` 一次性脚本清零」；S3 端口与 `-exec.jar` 校验不变（S9/S10）。保持 CRLF。
- [x] 3.6 新增 `common/src/test/java/.../di/UnifiedDevScriptsContractTest.java`（S7/S8/S9/S11/S12/S13）：静态门禁读 `scripts/lastwar.py` 断言子命令全集、`--dry-run`、两种 db 文件名与 `-wal`/`-shm`、逐 pid 停服、无批量杀进程写法、零跨平台脚本残留；另真实执行 `--help` / `version` / `clean-db --dry-run` 断言退出码与 dry-run 不删文件。方法名带 scenario 编号。
  - 真红 S7：从 `--help` 输出里删掉一个子命令名 → FAIL。
  - 真红 S9：造一个 `.bat` 残留或把 `DEPLOY_FILES` 指回已删文件 → FAIL。
  - 真红 S11：让 `clean-db --dry-run` 真的删文件 → FAIL。
  - 真红 S12：去掉 `lastwar_dev.db` 口径 → FAIL。
  - 真红 S13：加入 `pkill -f` 字面量 → FAIL。
- [x] 3.7 定向验证：`mvn -pl common -am -Dtest=UnifiedDevScriptsContractTest,ExecutableJarPackagingTest,SpringResidualHygieneTest -Dsurefire.failIfNoSpecifiedTests=false test`；`git status --short` 复核 49 个删除。
- [x] 3.8 本批单独本地 commit（不 push）。

## 4. 批次 4：刷新文档

- [x] 4.1 `README.md`：去掉 `run_mvn_*.bat` / `start-*.bat` / `start-all.sh` / `run-all-in-one.bat` 等失效引用，改为 `python scripts/lastwar.py <cmd>` 单一入口与技术栈加 Picocli 4.7.7；更新「已知问题」（根脚本失效条目删除、balance 端口差异如实保留）。保持 CRLF。
- [x] 4.2 `CODEBUDDY.md`：同步「常用命令」/「脚本选型」/「启动」章节的脚本口径，登记 Picocli 与单一入口。保持 LF。
- [x] 4.3 受影响历史 docs（`DEPLOYMENT.md`、`PROJECT_REORGANIZATION_SUMMARY.md`、`docs/fileEncode/*`、`docs/libVersion/VERSION_COMPATIBILITY.md` 等引用旧脚本的文档）按「只增不改留档」追加 2026-11-25 现状说明，不重写正文、保持各文件原行尾。
- [x] 4.4 `git diff --check` 与行尾复核（Python 实测 CR/LF 计数）。
- [x] 4.5 本批单独本地 commit（不 push）。

## 5. 批次 5：全套回归与证据

- [x] 5.1 勾选全部 tasks 并在本文末尾「验证证据」段记录：每条定向命令、exit code、用例数、被验证树的 commit hash。
- [x] 5.2 `python scripts/ci/check_all.py`（8 步全绿，含 `check_hotswap_shape.py` 全量、`CommonLayerContractTest`）。
- [x] 5.3 `mvn clean test` 全量（基线 1518 用例 + 本批新增，0 failures / 0 errors）。
- [x] 5.4 `openspec validate --changes` 与 `openspec validate --specs` 通过；`git diff --check` CLEAN。
- [x] 5.5 本地 commit（不 push）；change 保持活动，按用户节奏留待 push 后归档。
- [x] 5.6 按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明「无 C++ 语义变更，不同步对应服务器知识库」。

## 6. 批次 6：配置单一来源统一（2026-11-25 用户裁定）

用户裁定：balance 端口统一到 **7001**（以 ServerConfig.xml / ServerType / 进程实际监听为准），
SQLite 库文件名统一到 **dev.db**，生效口径改正文 + 历史 docs 只增不改留档。

- [x] 6.1 `scripts/docker/Dockerfile`：`EXPOSE` 的 `70001` → `7001`。保持 CRLF。
- [x] 6.2 `scripts/docker/docker-compose.yml`：balance 的 `70001:70001` → `7001:7001`。保持 CRLF。
- [x] 6.3 `scripts/docker/update_docker.py`：生成内容里的 `EXPOSE` 与 balance 端口映射同步到 7001。保持 CRLF。
- [x] 6.4 `common/.../di/SpringResidualHygieneTest.java`：`REAL_PORTS` 第 5 项 `70001` → `7001`；`STALE_PORTS` 增加 `70001` 与 `lastwar_dev.db`；S3 标题/注释「四个部署文件」→「三个部署文件」。保持 CRLF。**A10：测试类不新增生产形态违规。**
- [x] 6.5 `openspec/specs/spring-boot-residual-hygiene/spec.md`：S3 Requirement 与 Scenario 正文里的 `70001` → `7001`，保留并追加文首勘误段说明本批次统一口径。保持 LF。
- [x] 6.6 `scripts/lastwar.py`：删除 `DOCKER_HOST_PORTS` 重复映射（宿主=容器=7001），`DB_BASENAMES` 收敛为单值 `dev.db`，注释改为单一来源说明；保留 `-wal` / `-shm`。保持 LF。
- [x] 6.7 `README.md`：`jdbc:sqlite:./data/lastwar_dev.db` → `dev.db`；「已知问题」里 balance `70001:70001` 历史映射条目改为「已统一到 7001」；端口表本就是 7001。保持 CRLF。
- [x] 6.8 `CODEBUDDY.md`：`jdbc:sqlite:./data/lastwar_dev.db` → `dev.db`；架构章节端口说明复核为 7001。保持 LF。
- [x] 6.9 `all-in-one/README.md` 与 `docs/nacos/NACOS_INTEGRATION.md` 表格：`70001` → `7001`（生效口径文档正文）。保持各自 CRLF。
- [x] 6.10 历史 docs 与 openspec 归档产物按只增不改留档，正文不改；`docs/cppToJava/servers/balance/00-索引.md` 与 phase4 归档报告里的 70001 属 C++ 原件/历史形态记录，明确不改（交付说明如实标注）。
- [x] 6.11 新增 `common/.../di/ConfigSingleSourceTest.java`（S14-S17）：静态核对 ServerConfig.xml / ServerType / Docker 三件套 / `scripts/lastwar.py` / README / CODEBUDDY 的端口与 DB 值一致，生效口径中 `70001` / `lastwar_dev.db` 零命中；扫生效口径文件 SHALL NOT 纳入历史正文。保持 CRLF。**A10：一文件一主体、无 lambda / 方法引用 / enum-switch。**
- [x] 6.12 定向验证 + 真红：`mvn -pl common -am -Dtest=ConfigSingleSourceTest,UnifiedDevScriptsContractTest,SpringResidualHygieneTest,ExecutableJarPackagingTest -Dsurefire.failIfNoSpecifiedTests=false test`（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）。
  - 真红 S14/S15：把任一生效口径文件的 7001 改回 70001 或删掉 7001 → `ConfigSingleSourceTest` 与 S3 SHALL FAIL。
  - 真红 S16/S17：把任一生效口径文件的 `dev.db` 改回 `lastwar_dev.db` → `ConfigSingleSourceTest` SHALL FAIL；`UnifiedDevScriptsContractTest` 的 S12 断言同步更新为「单值 dev.db」。
  - 恢复后全部 GREEN，删除临时破坏脚本。
- [x] 6.13 全套回归：`mvn clean test`、`python scripts/ci/check_all.py`、`openspec validate --changes/--specs`、`git diff --check`；回填「验证证据」段。
- [x] 6.14 单独本地 commit（不 push）；change 保持活动待用户 push 后归档。

## Scenario → 验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 命令 |
|---|---|---|
| S1 等号形式与默认值 | 1.5 / 1.7 | `StartupArgsTest#scenarioS1`、`DeploymentModeTest` |
| S2 空格形式与短选项 | 1.7 | `StartupArgsTest#scenarioS2` |
| S3 非法形态值显式失败 | 1.5 / 1.7 | `StartupArgsTest#scenarioS3`、`DeploymentModeTest#invalidModeFailsExplicitly` |
| S4 help / version 短路 | 1.4 / 1.7 | `StartupArgsTest#scenarioS4` |
| S5 七个 main 统一接入 | 1.6 / 1.8 | `StartupCliWiringTest#scenarioS5` |
| S6 四层契约与热更形态 | 1.3 / 1.4 / 1.9 | `CommonLayerContractTest`、`check_hotswap_shape.py` |
| S7 单一入口与完整功能集 | 2.1 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS7` |
| S8 子命令可执行 / 跨平台调用 | 2.4 / 2.5 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS8` |
| S9 零跨平台脚本残留 | 3.1 / 3.2 / 3.3 / 3.5 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS9`、`SpringResidualHygieneTest#scenarioS2` |
| S10 既有打包契约不回退 | 3.4 / 3.5 | `ExecutableJarPackagingTest`、`SpringResidualHygieneTest#scenarioS3` |
| S11 dry-run 不删文件 | 2.2 / 2.5 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS11` |
| S12 两种 DB 口径与伴随文件 | 2.2 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS12` |
| S13 精确停服 / 无批量杀 | 2.3 / 3.6 | `UnifiedDevScriptsContractTest#scenarioS13` |

## 验证证据（2026-11-25，Java 21 / Python 3.14.7）

被验证树基线 `origin/main == 2ee47aba`（归档 remove-integration-test-module-and-refresh-docs，用户已 push）；
本 change 分 4 个本地 commit 实施，最终验证树 HEAD=`1e9fb80b`：

| commit | 内容 |
| --- | --- |
| `57c83987` | Picocli 4.7.7 引入 + StartupArgs / ServerStartup + 7 个 main 接入 + S1-S5 测试 |
| `5d4ce09e` | 新增 scripts/lastwar.py 单一入口（完整集） |
| `60c23b8b` | 删除 49 个旧脚本 + Dockerfile / 生成器 / 两个契约测试同步 + S7-S13 门禁 |
| `1e9fb80b` | README / CODEBUDDY / 5 个历史 docs / 主 spec 勘误 |

### 开工前实证

- Picocli：官方 GitHub `Releases` 段 `Latest: 4.7.7`、`Download` 段坐标 `info.picocli:picocli:4.7.7`、
  Apache-2.0、单文件、零运行时依赖、最低 Java 5；全库 `picocli` 开工前零命中。
- 脚本：tracked 19 `.bat` / 2 `.ps1` / 4 `.sh` / 39 `.py`；`scripts/ci/`（8）、`format-utils-*.py`（4）、
  `.codebuddy/**/*.py`（3）为在用工具；`scripts/python/`（24）为一次性历史脚本。
- 删脚本命中点：`ExecutableJarPackagingTest.SCRIPTS/START_SCRIPTS`（13/11 路径）、
  `SpringResidualHygieneTest.DEPLOY_FILES`（含 organize_project.py）、Dockerfile 的 .sh COPY/CMD。
- 启动契约：`--mode=ALL_IN_ONE` 等号形式、无参默认、非法值 `IllegalArgumentException`，
  被 4 个既有测试类锁定；7 个 `main()` 同构。
- 两个 DB 口径：`ServerConfig.xml:87` 的 `dev.db` 与 README 的 `lastwar_dev.db`。

### 定向测试（每个场景真实执行，非静默跳过）

- 批次 1：`mvn -pl common -am -Dtest=StartupArgsTest,StartupCliWiringTest,DeploymentModeTest,StartupWithoutSpringTest,ClusterModeServicesTest,CommonLayerContractTest,ExecutableJarPackagingTest,SpringResidualHygieneTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0。
  surefire 报告：`StartupArgsTest` 5 / `StartupCliWiringTest` 1 / `DeploymentModeTest` 3，均 0 failures。
- 批次 3：`mvn -pl common -am -Dtest=UnifiedDevScriptsContractTest,ExecutableJarPackagingTest,SpringResidualHygieneTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0。
  surefire 报告：`UnifiedDevScriptsContractTest` 7 / `ExecutableJarPackagingTest` 3 / `SpringResidualHygieneTest` 3，均 0 failures。
- 批次 3 恢复后：`mvn -pl common -am -Dtest=UnifiedDevScriptsContractTest,ExecutableJarPackagingTest,SpringResidualHygieneTest,StartupArgsTest,StartupCliWiringTest,CommonLayerContractTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0。

### 真红验证（全部 11 个破坏点均 FAIL，恢复后 GREEN）

批次 1（5 点，临时脚本 `scripts/_batch1_red.py` 用后即删）：
- S1 把 `defaultValue` 改成 CLUSTER → `scenarioS1` FAIL（expected ALL_IN_ONE but was CLUSTER）。
- S2 删掉 `-m` 短选项 → `scenarioS2` FAIL（1 error）。
- S3 把非法分支改成返回 ALL_IN_ONE → `scenarioS3` FAIL（Expected IllegalArgumentException）。
- S4 让 `handleHelpAndVersion` 恒返回 false → `scenarioS4_helpAndVersionShortCircuit` FAIL。
- S5 改掉 LoginServerApplication 的门面调用 → `scenarioS5` FAIL（wiring incomplete）。

批次 3（6 点，临时脚本 `scripts/_batch3_red.py` 用后即删）：
- S7 把 doctor 子命令改名 → `--help` 输出缺 doctor，FAIL。
- S9 造一个 `.bat` 残留 → `scenarioS9` FAIL（OS-split scripts remain）。
- S10 把 Dockerfile 的 `--mode=ALL_IN_ONE` 改掉 → `scenarioS10` FAIL。
- S11 让 `clean-db --dry-run` 真删文件 → `scenarioS11` FAIL（dry-run must keep dev.db）。
- S12 去掉 `lastwar_dev.db` 口径 → `scenarioS12` FAIL（DB_BASENAMES 断言）。
- S13 加入 `pkill -f` 字面量 → `scenarioS13` FAIL（batch kill forbidden）。

恢复后两批定向套件均 exit 0；临时脚本与备份目录均已删除（`ls scripts/_*.py` → NO_TEMP）。

### 全套门禁与全量回归（HEAD=`1e9fb80b`）

- `python scripts/ci/check_all.py` → exit 0，8 步 `ALL CHECKS PASSED`：
  encoding 2854 / language 1556 / battle-no-lock 663（allowlist 22 used 22）/
  hotswap-shape mode=all 1245 均 0 违规；第 5 步 structural diff mode=report
  `STRUCT P1 DeploymentModeFactory.java -field String MODE_PREFIX`（预期的 P1 结构变更，
  本 change 按停服更新发布，SHALL NOT 作为热更 patch）——见 design 检查项 18；
  spotless:check、checkstyle:check、四层契约门禁测试全过。
- `mvn clean test -q` → exit 0，surefire 汇总 **303 报告 / 1531 tests / 0 failures / 0 errors / 0 skipped**
  （基线 1518，新增 13 = StartupArgsTest 5 + StartupCliWiringTest 1 + UnifiedDevScriptsContractTest 7）。
- `openspec validate --changes` → **9 passed / 0 failed**；`openspec validate --specs` → **118 passed / 0 failed**。
- `git diff --check` → CLEAN；`git diff --cached --check` 各批次提交前均 CLEAN。

### 脚本自测与终检

- `python -m py_compile scripts/lastwar.py` → OK；`python scripts/lastwar.py --help` 列出全部 20 个子命令。
- `version` / `env-check` / `doctor` / `bench` / `status` / `logs` / `help` / `clean --dry-run` → 全部 exit 0。
- `clean-db --dry-run` / `clean-logs --dry-run` 在隔离临时目录验证：列出 6 / 2 个待删项，目标文件全部仍存在。
- 零 `.bat` / `.ps1` / `.sh` 残留（tracked count=0）；`scripts/python/` tracked count=0。
- 编码终检：`lastwar.py` / `update_docker.py` / `Dockerfile` / `docker-compose.yml` 均 UTF-8 无 BOM；
  `scripts/lastwar.py` 仓库内纯 LF（与 `check_all.py` 一致），新增 Java 文件与修改的 Java 文件保持 CRLF。
- 文档行尾：README.md 纯 CRLF、CODEBUDDY.md 纯 LF、5 个历史 docs 纯 CRLF、主 spec 纯 LF，均与原状一致。

### 文档沉淀

- 本轮为纯工程化改动（依赖 / CLI / 脚本 / 文档），**无 C++ 语义变更**，按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明：不同步对应服务器知识库，不派 doc-syncer。
- 历史报告与归档产物按「只增不改留档」处理；`spring-boot-residual-hygiene` 主 spec 以文首勘误同步
  `organize_project.py` 删除事实，未改 Requirement / Scenario 正文。
- change 保持活动，按用户节奏留待 push 后指示归档。

## 批次 6 验证证据（2026-11-25，Java 21 / Python 3.14.7）

被验证树基线：批次 5 结束 HEAD=`c5f3df12`（用户未 push，5 个 commit 仍在本地），
批次 6 追加 `d65b14c3`（实质改动）与本文所属证据 commit。

### 开工前实证（不照抄上轮结论）

- 全库实测：`dev.db` 命中 ServerConfig.xml:87 / CentralRuntimeBootstrap:316；
  `lastwar_dev.db` 命中 README:76 / CODEBUDDY:246 / 6 个历史 docs。
- `7001` 命中 ServerConfig.xml:5 / ServerType.java:34 / BalanceRuntimeBootstrap:128 /
  BalanceRuntimeWiringTest:92 / README / CODEBUDDY / 13 个 docs 现状说明；
  `70001` 命中 Docker 三件套 / SpringResidualHygieneTest.REAL_PORTS / 主 spec S3 /
  all-in-one/README.md / NACOS_INTEGRATION.md / 2 个 cppToJava 历史文档。
- C++ 原件 `cpp_lastwar/BalanceServer/` 全目录 grep `7001|70001` 零命中（只读核查，
  未写外部源码）；balance 知识库索引的 70001 属历史形态记录，按裁定留档。
- 行尾实测：Java / Docker / README / all-in-one README / nacos / phase4 为 CRLF；
  CODEBUDDY / change md / 主 spec / lastwar.py / balance 索引 / config-single-source spec 为 LF。

### 用户裁定（一次 AskUserQuestion 问完三项边界）

1. 端口 → **7001**（以 ServerConfig.xml / ServerType / 进程监听为准，不改运行时行为）。
2. DB 文件名 → **dev.db**（以 ServerConfig.xml / CentralRuntimeBootstrap 默认值为准）。
3. 范围 → 生效口径改正文 + 历史 docs/归档产物只增不改留档。

### 定向测试（场景真实执行）

- `mvn -pl common -am -Dtest=ConfigSingleSourceTest,UnifiedDevScriptsContractTest,SpringResidualHygieneTest,ExecutableJarPackagingTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0。
  surefire：`ConfigSingleSourceTest` 4 / `UnifiedDevScriptsContractTest` 7 /
  `SpringResidualHygieneTest` 3，均 0 failures。
- 恢复后完整定向：`mvn -pl common -am -Dtest=ConfigSingleSourceTest,UnifiedDevScriptsContractTest,SpringResidualHygieneTest,ExecutableJarPackagingTest,StartupArgsTest,StartupCliWiringTest,CommonLayerContractTest -Dsurefire.failIfNoSpecifiedTests=false test` → exit 0。

### 真红验证（8 个破坏点全部 FAIL，恢复后 GREEN）

临时脚本 `scripts/_batch6_red.py` 用后即删、备份目录已清理：
- S14 Dockerfile EXPOSE 7001→70001 → `ConfigSingleSourceTest`(3 失败) + S3(1 失败)。
- S14 ServerType 7001→70001 → `ConfigSingleSourceTest` FAIL。
- S15 compose / 生成器回退 70001 → `ConfigSingleSourceTest` + S3 FAIL。
- S16 ServerConfig.xml / lastwar.py DB 回退 → `ConfigSingleSourceTest` FAIL；
  lastwar.py 回退还使 `UnifiedDevScriptsContractTest` S12 FAIL。
- S17 README / CODEBUDDY 回退 `lastwar_dev.db` → `ConfigSingleSourceTest` FAIL。
- 恢复后定向套件 exit 0，12 个生效口径文件重新扫描零脏值。

### 全套门禁与全量回归

- `python scripts/ci/check_all.py` → exit 0，8 步 `ALL CHECKS PASSED`：
  encoding 2856 / language 1557 / battle-no-lock 663（allowlist 22 used 22）/
  hotswap-shape mode=all 1245 均 0 违规；第 5 步 structural diff 仍为批次 1 的
  P1 `-field String MODE_PREFIX`（report 模式，停服更新范围）；spotless / checkstyle /
  契约门禁全过。
- `mvn clean test -q` → exit 0，surefire 汇总 **304 报告 / 1535 tests /
  0 failures / 0 errors / 0 skipped**（批次 5 的 1531 + 本批 ConfigSingleSourceTest 4）。
- `openspec validate --changes` → 9 passed / 0 failed；
  `openspec validate --specs` → 118 passed / 0 failed（主 spec S3 正文订正后结构完好）。
- `git diff --check` → CLEAN；各批次 `git diff --cached --check` 提交前均 CLEAN。

### 生效口径 / 历史留档分层复核

- 12 个生效口径文件（ServerConfig.xml / ServerType / 2 个 Bootstrap / Docker 三件套 /
  lastwar.py / README / CODEBUDDY / all-in-one README / NACOS_INTEGRATION）扫描
  `70001` 与 `lastwar_dev.db` → **零命中**。
- 历史 docs 与 openspec 归档产物按裁定只增不改：`docs/cppToJava/servers/balance/00-索引.md`
  （1 处 70001，C++ 原件形态）、phase4 归档报告（4 处）、`docs/all-in-one/*`
  （6 处 lastwar_dev.db）均保留原文，未触碰。全库 grep 仍会命中这些历史正文，
  属预期留档，不是遗漏。
- 行尾终检：所有改动文件保持各自原行尾（CRLF/LF 分组与开工前实测一致），UTF-8 无 BOM。

### 文档沉淀

- 纯工程化配置/文档改动，**无 C++ 语义变更**，按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明不同步服务器知识库、不派 doc-syncer。
- change 保持活动，按用户节奏留待 push 后指示归档。
