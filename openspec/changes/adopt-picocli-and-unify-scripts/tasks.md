## 0. 开工前实证（已完成，2026-11-25）

- [x] 0.1 实测 Picocli 官方 GitHub releases 与 `Download` 段：Latest `4.7.7`、坐标 `info.picocli:picocli:4.7.7`、Apache-2.0、单文件零运行时依赖；全库 `picocli` 零命中。
- [x] 0.2 实测脚本清单：19 `.bat` / 2 `.ps1` / 4 `.sh` / 39 `.py`；`scripts/ci/`（8）、`scripts/format-utils-*.py`（4）、`.codebuddy/**/*.py`（3）为在用工具；`scripts/python/`（24）为一次性历史脚本。
- [x] 0.3 实测删脚本会命中的门禁：`ExecutableJarPackagingTest.SCRIPTS/START_SCRIPTS`、`SpringResidualHygieneTest.DEPLOY_FILES`、`Dockerfile` 的 `.sh` COPY/CMD、`update_docker.py` 生成内容。
- [x] 0.4 实测启动参数契约：`--mode=ALL_IN_ONE` 等号形式、无参默认、非法值抛 `IllegalArgumentException`，被 `DeploymentModeTest` / `StartupWithoutSpringTest` / `ClusterModeServicesTest` / `ExecutableJarPackagingTest` 锁定；7 个 `main()` 同构。
- [x] 0.5 实测两个 DB 口径（`ServerConfig.xml:87` 的 `dev.db` 与 README 的 `lastwar_dev.db`）及行尾分布（Java / bat / sh / README 为 CRLF，`.py` / change md 为 LF）。

## 1. 批次 1：Maven 引入 Picocli + common CLI 改造

- [ ] 1.1 `pom.xml`：`<properties>` 新增 `<picocli.version>4.7.7</picocli.version>`；`dependencyManagement` 新增 `info.picocli:picocli:${picocli.version}`。保持文件 CRLF。
- [ ] 1.2 `common/pom.xml`：声明 `info.picocli:picocli`（不带 version），与现有依赖写法一致。保持文件 CRLF。
- [ ] 1.3 新增 `common/src/main/java/com/gzc/just/play/last/war/common/config/StartupArgs.java`：单个顶层类型 `StartupArgs implements ProcessPojo`，`@Command` + 3 个显式 `@Option`（`--mode`/`-m`、`--help`/`-h` usageHelp、`--version`/`-V` versionHelp），Lombok `@Getter`，零手写方法、零 lambda / 方法引用 / enum-switch（A10）。**A10 声明：该文件恰好一个顶层类型，无嵌套/匿名类型、无 lambda、无方法引用、无 enum-switch。**
- [ ] 1.4 新增 `common/src/main/java/com/gzc/just/play/last/war/common/config/ServerStartup.java`：单个顶层类型 `ServerStartup implements ProcessController`，`handleHelpAndVersion(String[])` 打印 usage/version 并返回是否短路；不含 lambda / 方法引用 / enum-switch（A10）。**A10 声明：恰好一个顶层类型。**
- [ ] 1.5 改 `common/.../config/DeploymentModeFactory.java`：`resolveMode(String[])` 内部改用 Picocli 解析，删除 `MODE_PREFIX` 前缀扫描，保留 if/else 三分支与 `IllegalArgumentException`（A10 禁 enum-switch）。保持 CRLF。
- [ ] 1.6 7 个 `main()`（login/gate/scene/central/balance/robot/all-in-one）统一在解析形态前插入 `ServerStartup.handleHelpAndVersion(args)` 短路；Javadoc `@param args` 同步补 help/version 说明（规则 29）。保持 CRLF。
- [ ] 1.7 新增 `common/src/test/java/.../config/StartupArgsTest.java`（S1-S4，方法名带 scenario 编号）：S1 等号形式与默认、S2 空格形式与短选项、S3 非法值、S4 help/version 短路。
- [ ] 1.8 新增 `common/src/test/java/.../di/StartupCliWiringTest.java`（S5）：静态门禁，逐个断言 7 个 `main()` 均调用入口门面。
- [ ] 1.9 定向验证 + 真红：`mvn -pl common -am -Dtest=StartupArgsTest,StartupCliWiringTest,DeploymentModeTest,StartupWithoutSpringTest,ClusterModeServicesTest,CommonLayerContractTest -Dsurefire.failIfNoSpecifiedTests=false test`（先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）；`python scripts/ci/check_hotswap_shape.py` 覆盖新增 Java 文件。
  - 真红 S1/S2：删掉 `StartupArgs` 的 `--mode` `@Option` 或把 `defaultValue` 改成 CLUSTER，S1/S2 SHALL FAIL。
  - 真红 S3：把 `resolveMode` 的非法分支改为返回 ALL_IN_ONE，`scenarioS3` 与既有 `DeploymentModeTest.invalidModeFailsExplicitly` SHALL FAIL。
  - 真红 S4：让 `handleHelpAndVersion` 恒返回 false，S4 SHALL FAIL。
  - 真红 S5：删掉任一 `main()` 的门面调用，`StartupCliWiringTest` SHALL FAIL。
  - 恢复后全部 GREEN，删除临时破坏脚本。
- [ ] 1.10 本批单独本地 commit（不 push）。

## 2. 批次 2：新建 `scripts/lastwar.py` 单一入口

- [ ] 2.1 新增 `scripts/lastwar.py`：UTF-8 无 BOM + LF；argparse 子命令完整集（S7）：build / clean / clean-db / clean-logs / run / run-cluster / start / stop / restart / status / logs / test / check / format / docker / doctor / env-check / bench / version / help；中文 docstring、英文运行时输出。
- [ ] 2.2 清理分级 + `--dry-run`（S11/S12）：`clean-db` 同时覆盖 `dev.db` 与 `lastwar_dev.db` 及 `-wal`/`-shm`；`clean-logs` 只作用 `./logs`；`clean` 管 target；三者 dry-run 只列清单不删文件。
- [ ] 2.3 精确停服（S13）：`start`/`run-cluster` 在 `./data/pids/` 写 pid；`stop`/`restart` 逐 pid 停止（POSIX `os.kill` / Windows `taskkill /PID`）；源码 SHALL NOT 出现 `pkill -f` 或 `taskkill /IM`。
- [ ] 2.4 跨平台（S8）：外部命令一律 `subprocess` 列表形式、`shutil.which` 解析、`sys.executable` 调其它 Python 脚本；JDK 21 由 `resolve_java_home()` 校验并给显式修正提示，SHALL NOT 静默用 JDK 11。
- [ ] 2.5 自测：`python scripts/lastwar.py --help`（列全子命令）、`version`、`env-check`、`doctor`、`clean-db --dry-run`、`clean-logs --dry-run`、`check`（转 `check_all.py`）均 exit 0；确认 dry-run 后目标文件仍存在。
- [ ] 2.6 本批单独本地 commit（不 push）。

## 3. 批次 3：删除旧脚本 + 同步 Dockerfile 与两个契约测试

- [ ] 3.1 `git rm` 25 个 `.bat`/`.ps1`/`.sh`（含 `docs/thread/sceneVirtualThread/test_virtual_threads.sh`）与 24 个 `scripts/python/*.py`，共 49 个文件；用 `git status --short` 复核清单（S9）。
- [ ] 3.2 `scripts/docker/Dockerfile`：删除 `.sh` 的 COPY / chmod，CMD 改为显式 `java -jar ...-1.0.0-exec.jar --mode=ALL_IN_ONE`；`EXPOSE` 五个真实端口不变。保持 CRLF（S9/S10）。
- [ ] 3.3 `scripts/docker/update_docker.py`：同步其生成的 Dockerfile / compose 内容，去掉 `.sh` 引用并保留 5 个端口与 `-exec.jar`；顺手对齐 build context。保持 CRLF（S9/S10）。
- [ ] 3.4 `common/.../di/ExecutableJarPackagingTest.java`：`SCRIPTS` / `START_SCRIPTS` 改指向 `scripts/lastwar.py` + 3 个 Docker 部署文件；保持 `-exec.jar` / `--mode=ALL_IN_ONE` / 无 Spring 残留断言（S10）。保持 CRLF。
- [ ] 3.5 `common/.../di/SpringResidualHygieneTest.java`：`DEPLOY_FILES` 去掉 `organize_project.py`；S2 增强为「零 `.bat`/`.ps1`/`.sh` 残留 + `scripts/python/` 一次性脚本清零」；S3 端口与 `-exec.jar` 校验不变（S9/S10）。保持 CRLF。
- [ ] 3.6 新增 `common/src/test/java/.../di/UnifiedDevScriptsContractTest.java`（S7/S8/S9/S11/S12/S13）：静态门禁读 `scripts/lastwar.py` 断言子命令全集、`--dry-run`、两种 db 文件名与 `-wal`/`-shm`、逐 pid 停服、无批量杀进程写法、零跨平台脚本残留；另真实执行 `--help` / `version` / `clean-db --dry-run` 断言退出码与 dry-run 不删文件。方法名带 scenario 编号。
  - 真红 S7：从 `--help` 输出里删掉一个子命令名 → FAIL。
  - 真红 S9：造一个 `.bat` 残留或把 `DEPLOY_FILES` 指回已删文件 → FAIL。
  - 真红 S11：让 `clean-db --dry-run` 真的删文件 → FAIL。
  - 真红 S12：去掉 `lastwar_dev.db` 口径 → FAIL。
  - 真红 S13：加入 `pkill -f` 字面量 → FAIL。
- [ ] 3.7 定向验证：`mvn -pl common -am -Dtest=UnifiedDevScriptsContractTest,ExecutableJarPackagingTest,SpringResidualHygieneTest -Dsurefire.failIfNoSpecifiedTests=false test`；`git status --short` 复核 49 个删除。
- [ ] 3.8 本批单独本地 commit（不 push）。

## 4. 批次 4：刷新文档

- [ ] 4.1 `README.md`：去掉 `run_mvn_*.bat` / `start-*.bat` / `start-all.sh` / `run-all-in-one.bat` 等失效引用，改为 `python scripts/lastwar.py <cmd>` 单一入口与技术栈加 Picocli 4.7.7；更新「已知问题」（根脚本失效条目删除、balance 端口差异如实保留）。保持 CRLF。
- [ ] 4.2 `CODEBUDDY.md`：同步「常用命令」/「脚本选型」/「启动」章节的脚本口径，登记 Picocli 与单一入口。保持 LF。
- [ ] 4.3 受影响历史 docs（`DEPLOYMENT.md`、`PROJECT_REORGANIZATION_SUMMARY.md`、`docs/fileEncode/*`、`docs/libVersion/VERSION_COMPATIBILITY.md` 等引用旧脚本的文档）按「只增不改留档」追加 2026-11-25 现状说明，不重写正文、保持各文件原行尾。
- [ ] 4.4 `git diff --check` 与行尾复核（Python 实测 CR/LF 计数）。
- [ ] 4.5 本批单独本地 commit（不 push）。

## 5. 批次 5：全套回归与证据

- [ ] 5.1 勾选全部 tasks 并在本文末尾「验证证据」段记录：每条定向命令、exit code、用例数、被验证树的 commit hash。
- [ ] 5.2 `python scripts/ci/check_all.py`（8 步全绿，含 `check_hotswap_shape.py` 全量、`CommonLayerContractTest`）。
- [ ] 5.3 `mvn clean test` 全量（基线 1518 用例 + 本批新增，0 failures / 0 errors）。
- [ ] 5.4 `openspec validate --changes` 与 `openspec validate --specs` 通过；`git diff --check` CLEAN。
- [ ] 5.5 本地 commit（不 push）；change 保持活动，按用户节奏留待 push 后归档。
- [ ] 5.6 按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明「无 C++ 语义变更，不同步对应服务器知识库」。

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

## 验证证据

（待实施后填写，格式沿用前批：命令 / exit code / 用例数 / 被验证树 commit hash / 行尾与编码终检。）
