## Why

项目当前把运维动作散落在 25 个跨平台脚本里（19 个 `.bat`、2 个 `.ps1`、4 个 `.sh`），
另有 `scripts/python/` 下 24 个历史一次性修复脚本（`fix_*` / `remove_*` / `batch_*` 等，零生产调用）。
这套脚本体系存在四类问题：

1. **同一功能三份实现**：编译有 `compile.bat` / `build.sh` / `run_mvn_all_install.bat`，
   启动有 `scripts/cmd/start-*.bat` 与 `scripts/shell/start-all.sh`，Windows 与 Linux 各自漂移。
   `.codebuddy/rules/Java代码格式规范.md` 与 CI 已确立「脚本优先跨平台语言（Python / Node.js）」长期规则，
   `scripts/ci/check_all.py` 与 `.github/workflows/ci.yml` 已经是单一 Python 入口，运维脚本却没有跟上。
2. **部分脚本已失效**：`run-all-in-one.bat` 仍带 `--spring.profiles.active=dev-all-in-one` 与旧 jar 名
   （CODEBUDDY 已知陷阱 3）；`all-in-one/start-dev.ps1` 同样带 Spring profile；`compile.bat` 硬编码
   `c:\lastWar\Server_2015021\java_last-war`；`scripts/cmd/start-login-server-simple.bat` 已失效。
3. **停服方式危险**：`scripts/shell/stop-all.sh` 用 `pkill -f` 按 jar 名批量杀进程，
   与「停本地服务禁止批量杀 java」约束（会误杀同机 Nacos 的 JDK11 进程）冲突。
4. **启动参数是手写解析**：`DeploymentModeFactory.resolveMode` 自己扫描 `--mode=` 前缀，
   没有 `--help` / `--version`、没有类型校验、错误信息也不统一。

有名开源项目（Kafka `bin/`、Hadoop `sbin/start-all.sh`、Flink `bin/start-cluster.sh`、
Nacos `bin/startup.sh`、Gradle/Maven wrapper、现代 `just` / `Taskfile`）的共性是：
**单一自描述入口 + start/stop/status 对称 + clean 分级 + doctor 自检 + 跨平台一套实现**。
本轮据此收敛，并引入 Picocli 把「进程参数解析」这一职责从手写字符串扫描换成成熟库。

## What Changes

- **依赖**：root `pom.xml` 的 `dependencyManagement` 新增 `info.picocli:picocli:4.7.7`
  （官方 GitHub releases 确认的最新稳定版，Apache-2.0、单文件、零运行时依赖、Java 8+ 可用），
  版本提到 `<properties>`；`common/pom.xml` 声明依赖（不带 version）。
- **CLI**：新增 `StartupArgs`（`@Command` + `ProcessPojo`），用 `@Option` 声明 `--mode` / `--help` / `--version`；
  `DeploymentModeFactory.resolveMode(String[])` 改为委托 Picocli 解析并保持既有契约
  （`--mode=ALL_IN_ONE` 等号形式、无参默认 ALL_IN_ONE、非法值抛 `IllegalArgumentException`）；
  7 个手写 `main()` 接入 help/version 短路。
- **脚本**：新增唯一入口 `scripts/lastwar.py`（Python + argparse 子命令，完整集），
  覆盖 build / clean / clean-db / clean-logs / run(all-in-one) / run-cluster / start / stop / restart /
  status / logs / test / check / format / docker / doctor / env-check / bench / version / help；
  清理类带 `--dry-run`；stop 按 pid 文件精确停，禁止批量 pkill / `taskkill /IM`。
- **清理**：删除 25 个 `.bat`/`.ps1`/`.sh` 与 `scripts/python/` 24 个历史脚本；
  保留 `scripts/ci/`、`scripts/format-utils-*.py`、`.codebuddy/**/*.py` 等在用的 Python 工具。
- **联动**：`scripts/docker/Dockerfile` 去掉对已删 `.sh` 的 COPY/chmod/CMD；
  `scripts/docker/update_docker.py` 同步；`ExecutableJarPackagingTest` 与 `SpringResidualHygieneTest`
  的脚本清单改为指向新入口，门禁强度不降低；README / CODEBUDDY / 受影响 docs 刷新。
- **文档**：历史报告与归档产物按「只增不改留档」处理，仅追加 2026-11-25 现状说明。

## Capabilities

### New Capabilities

- `startup-cli-options`: 基于 Picocli 的进程启动参数解析契约——`--mode` 等号形式保持兼容、
  无参默认、非法值显式失败、`--help` / `--version` 自描述、7 个 main 统一接入。
- `unified-dev-scripts`: 单一跨平台 Python 运维入口契约——功能集、清理分级与 `--dry-run`、
  PID 文件精确停服、零 `.bat`/`.ps1`/`.sh` 残留、可执行文件打包契约不回退。
- `config-single-source`（批次 6，2026-11-25 用户裁定补充）：balance 端口以
  `ServerConfig.xml` 的 7001、SQLite 库文件名以 `dev.db` 为单一来源，Docker、门禁、
  运维脚本与生效口径文档 SHALL 一致，历史文档按只增不改留档。

> 批次 6 说明：上一轮交付登记了两处既有不一致（DB 两个文件名、balance 7001 vs 70001），
> 用户本轮要求统一，并裁定「端口→7001 / DB→dev.db / 生效口径改正文 + 历史 docs 只增不改留档」。
> 该批次只订正配置值与文档，不改运行时监听行为、不改 proto / 线格式 / 战斗逻辑，
> 仍属纯工程化改动，无 C++ 语义变更，不同步服务器知识库。

### Modified Capabilities

（无。`spring-boot-residual-hygiene` 的 S3 部署文件清单在本 change 内以门禁测试同步，
不修改其 spec 正文；spec delta 只写可观察行为，SHALL NOT 把易变的脚本文件名写成长期要求。）

## Impact

- **代码 / 构建**：root `pom.xml`、`common/pom.xml`、common 的 2 个类、7 个模块的 `main()`、
  2 个契约测试、`scripts/docker/Dockerfile`、`scripts/docker/update_docker.py`、新增 `scripts/lastwar.py`。
- **删除**：25 个跨平台脚本 + 24 个历史一次性 Python 脚本，共 49 个文件；
  全部功能由 `scripts/lastwar.py` 的子命令覆盖，没有功能净损失。
- **行为**：服务器启动参数解析结果不变（`--mode=ALL_IN_ONE` 仍是唯一显式形态参数）；
  新增 `--help` / `--version` 短路；运维命令入口从「一堆脚本」变为 `python scripts/lastwar.py <cmd>`。
- **A10 结构变更**：`DeploymentModeFactory` 新增字段/方法、`StartupArgs` 为全新型，
  属于 P1 结构变更；本 change 按停服更新发布，SHALL NOT 作为 JVM 热更 patch。
- **不涉及 C++ 语义**：本轮纯工程化（依赖 / CLI / 脚本 / 文档），按
  `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明「无 C++ 语义变更，不同步对应服务器知识库」。
- **不改动**：proto / 线格式 / 战斗逻辑 / Nacos 发现 / 端口表 / `scripts/ci/` 门禁逻辑。
