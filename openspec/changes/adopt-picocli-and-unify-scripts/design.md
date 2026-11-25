## Context

实证（2026-11-25，开工前全库实测，不照抄历史文档）：

- **依赖现状**：全库 `picocli` 零命中。root `pom.xml` 用 `<properties>` + `dependencyManagement` 统一管版本
  （现有 20+ 个版本属性）；`common/pom.xml` 声明依赖不带 version。`maven-compiler-plugin` 的
  `annotationProcessorPaths` 只有 lombok + dagger-compiler；maven-shade-plugin 已排除 `module-info.class`。
- **Picocli 4.7.7**：官方 GitHub README `Download` 段与 `Releases` 段均标注 `Latest: 4.7.7`；
  坐标 `info.picocli:picocli:4.7.7`，Apache-2.0，单文件、零运行时依赖、最低 Java 5。
  4.7.7 是多版本 jar（含 module-info），shade 的既有 filter 已排除它，不会与本项目冲突。
  Java 21 兼容性由本批次 `mvn test` 实证，不照抄 README 的「tested 5..18-ea」旧声明。
- **启动参数现状**：`DeploymentModeFactory.resolveMode(String[])`（common/config/:31-51）手写扫描
  `--mode=` 前缀，用 if/else 校验 `ALL_IN_ONE` / `CLUSTER`（A10：禁 switch(enum)）。
  7 个手写 `main()`（login/gate/scene/central/balance/robot/all-in-one）结构同构，均
  `new DeploymentModeFactory().resolveMode(args)`；`DeploymentModeTest`、`StartupWithoutSpringTest`、
  `ClusterModeServicesTest`、`ExecutableJarPackagingTest` 锁定 `--mode=ALL_IN_ONE` 等号形式、
  无参默认 `ALL_IN_ONE`、`--mode=BOGUS` 抛 `IllegalArgumentException`。
- **脚本现状**：tracked 共 19 `.bat` + 2 `.ps1` + 4 `.sh` + 39 `.py`。其中
  `scripts/ci/`（8 个）是活门禁、`scripts/format-utils-*.py`（4 个）是活工具、
  `.codebuddy/**/*.py`（3 个）是活工具；`scripts/python/`（24 个）是 `fix_*`/`remove_*`/`batch_*`
  一次性历史脚本，零生产调用。失效脚本：`run-all-in-one.bat`（`--spring.profiles.active` + 旧 jar 名）、
  `all-in-one/start-dev.ps1`（同）、`compile.bat`（硬编码 `c:\lastWar\...`）、
  `scripts/cmd/start-login-server-simple.bat`。`scripts/shell/stop-all.sh` 用 `pkill -f` 批量杀。
- **删脚本会命中的门禁**：`ExecutableJarPackagingTest.SCRIPTS` / `START_SCRIPTS` 硬编码 13 / 11 个脚本路径，
  `read()` 用 `Files.readString`，文件删除即抛 `IllegalStateException`；
  `SpringResidualHygieneTest.DEPLOY_FILES` 含 `scripts/python/organize_project.py`；
  S2 遍历 `scripts/` 下 `.bat`/`.sh`；S3 逐个校验 5 个真实端口与 `-1.0.0-exec.jar`。
  另 `spring-boot-residual-hygiene/spec.md` 的 S3 正文提到 `organize_project.py`（历史 spec，按只增不改留档，
  不改正文；门禁数组同步即可）。
- **Docker**：`scripts/docker/Dockerfile` 仍 `COPY scripts/shell/start-all.sh .` / `stop-all.sh` +
  `CMD ["./start-all.sh"]`；`scripts/docker/update_docker.py` 是同内容生成器；
  `docker-compose.yml` 5 个 service 各自 `command: ["java","-jar",...,"--mode=ALL_IN_ONE"]`（不依赖 .sh）。
- **DB / 日志两个口径**：`ServerConfig.xml:87` 为 `./data/dev.db`，README / CODEBUDDY 为
  `./data/lastwar_dev.db`；AllInOneApplication:53-60 创建 `./data` 与 `./logs`。
  `clean-db` SHALL 同时覆盖两种文件名及 SQLite 的 `-wal` / `-shm` 伴随文件。
- **行尾**：`scripts/ci/*.py` 与 `CODEBUDDY.md`、change 产物为 LF；`.bat`/`.sh`/`Dockerfile`/`README.md`/
  Java 源码为 CRLF。新增 `.py` 用 LF，新增 / 修改的 Java 源码保持 CRLF。

## Goals / Non-Goals

**Goals:**

- `info.picocli:picocli:4.7.7` 由 root `dependencyManagement` 管版本、common 声明依赖。
- 启动参数解析改由 Picocli 承担；`--mode=ALL_IN_ONE` 等号形式、无参默认、非法值显式失败三项契约不变。
- 7 个 `main()` 具备 `--help` / `--version` 自描述能力。
- 唯一跨平台运维入口 `scripts/lastwar.py`，功能集覆盖用户所列（编译 / 清理 DB / 清理日志 /
  运行 all-in-one / 运行集群）及完整集（生命周期、门禁、诊断、容器、基准）。
- 清理类命令支持 `--dry-run`；停服按 pid 文件精确停，SHALL NOT 批量 pkill / `taskkill /IM`。
- 零 `.bat` / `.ps1` / `.sh` 残留；24 个 `scripts/python/` 历史脚本清零；门禁强度不降低。
- 相关文档刷新到新口径；历史 docs 按只增不改追加现状说明。

**Non-Goals:**

- 不做 Java 统一 CLI 工作台（用户裁定「进程参数解析」），不把 build / clean / run 塞进 Java 命令。
- 不改 proto / 线格式 / 战斗逻辑 / Nacos 发现 / 端口表（balance 7001 vs compose 70001 的历史差异
  属既有已知问题，本轮只如实标注，不擅自改）。
- 不删 `scripts/ci/`、`scripts/format-utils-*.py`、`.codebuddy/**/*.py` 等在用的 Python 工具。
- 不改 `spring-boot-residual-hygiene/spec.md` 主 spec 正文。
- 不引入 `picocli-codegen` / GraalVM native-image / 补全脚本生成（超出本轮范围）。

## Decisions

**D1：版本与依赖落在 root `pom.xml` + `common/pom.xml`，不放其它模块。**
版本属性 `<picocli.version>4.7.7</picocli.version>` 加入 root `<properties>`，
`dependencyManagement` 加 `info.picocli:picocli:${picocli.version}`；`common/pom.xml` 声明不带 version 的依赖。
理由：`DeploymentModeFactory` 在 common，7 个模块都依赖 common，compile scope 传递即可让所有 exec jar
经 shade 打进 picocli；与现有 20+ 个依赖的管法一致（A2）。
*备选*：每个模块各自声明（否决：重复 8 份、版本漂移）。

**D2：新增 `StartupArgs`（`common/config/`，`implements ProcessPojo`），一个文件一个主体。**
`@Command(name = "lastwar-server", version = "Last War Server 1.0.0", description = "...")` +
显式 `@Option`：`--mode` / `-m`（String，defaultValue `ALL_IN_ONE`）、`--help` / `-h`（usageHelp）、
`--version` / `-V`（versionHelp）。用 Lombok `@Getter` 生成访问器，源码只保留字段与注解，零手写方法。
落点依据 `BattleSession拆分开发规则.md` 4.2：进程级配置值对象属 `ProcessPojo`，恰好一个契约；
字段仅 `String` / `boolean`，不引用任何更上层契约类型，`CommonLayerContractTest` 四项检查通过。
*为什么不用 `mixinStandardHelpOptions`*：显式 `usageHelp` / `versionHelp` 字段让 `--help` / `--version`
判定不依赖 `ParseResult` API 细节，且 `StartupArgs` 保持纯 POJO。
*为什么 `--mode` 用 String 不用 `DeploymentMode` 枚举*：Picocli 对非法枚举值抛
`CommandLine.ParameterException`（非 `IllegalArgumentException`），会破坏 `DeploymentModeTest`
既有断言；保留 String + if/else 校验（A10 禁 enum-switch）是最小改动且契约不变。

**D3：新增 `ServerStartup`（`common/config/`，`implements ProcessController`），承接 help/version 门面。**
方法 `boolean handleHelpAndVersion(String[] args)`：`new CommandLine(new StartupArgs())` →
`parseArgs` → 若 `helpRequested` 则 `usage(System.out)`、若 `versionRequested` 则
`printVersionHelp(System.out)`，返回 `true` 表示「已处理，调用方 SHALL 直接 return，不启动服务」。
不含 lambda / 方法引用 / 匿名类 / enum-switch（A10）。落点依据 4.2：命令行入口属 controller 层；
它不持有任何更上层契约类型的字段（`ProcessController` rank 0 本就无更上层），单向检查通过。
*备选*：把 help/version 逻辑塞进 `DeploymentModeFactory`（否决：service 层承担 stdout 输出与提前退出，
职责混杂；且 `resolveMode` 返回类型是枚举，无法表达「不启动」）。

**D4：`DeploymentModeFactory.resolveMode(String[])` 保留签名，内部换 Picocli 解析。**
```java
StartupArgs options = new StartupArgs();
new CommandLine(options).parseArgs(args == null ? new String[0] : args);
String modeText = options.getMode();
// 沿用既有 if/else 三分支 + IllegalArgumentException，不做 enum-switch
```
保留签名的原因：7 个 `main()` + 4 个测试类都是既有调用点，不制造无谓改动。
`--mode=ALL_IN_ONE` 等号形式由 Picocli 原生支持；`--mode ALL_IN_ONE` 空格形式与 `-m` 短选项是新增能力。
`--mode=BOGUS`：String 字段原样落到 `modeText`，由既有 if/else 抛 `IllegalArgumentException`，契约不变。

**D5：7 个 `main()` 统一加 3 行 help/version 短路，不改启动链路其余部分。**
```java
ServerStartup startup = new ServerStartup();
if (startup.handleHelpAndVersion(args)) {
    return;
}
DeploymentMode mode = new DeploymentModeFactory().resolveMode(args);
```
`return` 是显式的「不启动」，不是静默降级（A4）：help/version 是用户显式请求的正常退出。

**D6：脚本收敛为单一 `scripts/lastwar.py`（argparse 子命令），完整集。**
子命令：`build` / `clean` / `clean-db` / `clean-logs` / `run`（all-in-one）/ `run-cluster` /
`start` / `stop` / `restart` / `status` / `logs` / `test` / `check` / `format` / `docker` /
`doctor` / `env-check` / `bench` / `version` / `help`。
- 跨平台：`subprocess` 一律列表形式（不经过 shell）、`shutil.which()` 解析外部命令、
  `os.pathsep` 拼 PATH、`sys.executable` 调其它 Python 脚本（沿用 `scripts/ci/check_all.py` 的既有写法）。
- JDK 21：`resolve_java_home()` 优先取显式 `--java-home` / `LASTWAR_JAVA_HOME`，否则校验当前
  `java -version`；非 21 时给出可执行的修正提示（`export JAVA_HOME=...`），SHALL NOT 静默用 JDK 11。
- 清理分级：`clean`（mvn clean + target）、`clean-db`（`./data/*.db` + `-wal` / `-shm`，
  同时覆盖 `dev.db` 与 `lastwar_dev.db` 两个口径）、`clean-logs`（`./logs/**/*.log*`），
  三者均支持 `--dry-run`（默认只列出待删文件）。危险操作幂等、可预览。
- 停服：`start` / `run-cluster` 在 `./data/pids/<name>.pid` 写 pid；`stop` 只按 pid 文件
  逐进程 `os.kill` / `taskkill /PID`，SHALL NOT 出现 `pkill -f` / `taskkill /IM java`。
- `status` 读 pid 文件 + 端口表；`doctor` 自检 JDK / Maven / Nacos / 端口 / 产物；
  `env-check` 只做环境部分；`bench` 转 JMH；`check` 转 `scripts/ci/check_all.py`。
- 编码 UTF-8 无 BOM + LF，中文 docstring 注释、运行时输出英文（与 `scripts/ci/*.py` 一致）。
*备选*：一对一同名 `.py` 替换 25 个脚本（否决：仍是 25 个入口，未解决漂移根因，用户已裁定单一入口）。

**D7：删除清单与门禁同步（强度不降低）。**
删 25 个 `.bat`/`.ps1`/`.sh` + 24 个 `scripts/python/*.py`，共 49 个文件；
`docs/thread/sceneVirtualThread/test_virtual_threads.sh` 属验证脚本，一并纳入「零 .sh」清理，
其功能由 `bench` / 文档说明承接。
- `ExecutableJarPackagingTest`：`SCRIPTS` / `START_SCRIPTS` 改指向
  `scripts/lastwar.py`、`scripts/docker/Dockerfile`、`scripts/docker/docker-compose.yml`、
  `scripts/docker/update_docker.py`；`Dockerfile` 的 CMD 改为显式 `java -jar ... --mode=ALL_IN_ONE`
  后，四个文件都含 `-1.0.0-exec.jar` 且 START_SCRIPTS 都含 `--mode=ALL_IN_ONE`。
- `SpringResidualHygieneTest`：`DEPLOY_FILES` 去掉 `organize_project.py`、保留 3 个真实部署文件；
  S2 增强为「零 `.bat`/`.ps1`/`.sh` 残留 + `scripts/python/` 一次性脚本清零」断言，
  把 4→3 的覆盖损失补回来并加强；S3 端口与 `-exec.jar` 校验不变。
- `scripts/docker/Dockerfile`：删除 `.sh` 的 COPY / chmod，CMD 改显式 java；
  `scripts/docker/update_docker.py` 同步其生成内容（并顺手把 build context 对齐现有 compose）。
- `docker-compose.yml` 本身不改（已用 `--mode=ALL_IN_ONE` + exec jar）。

**D8：spec delta 只写可观察行为，不写文件名。**
新增 capability `startup-cli-options` 与 `unified-dev-scripts`；Requirement 描述
「启动参数解析」「help/version」「清理分级 / dry-run」「精确停服」「零跨平台脚本残留」等行为，
SHALL NOT 把 `scripts/lastwar.py` 之外易变的脚本清单写进长期 spec（脚本会增删，spec 会立刻过时）。
每个 Scenario 映射到 tasks.md 的具名验收项与测试类。

## Risks / Trade-offs

- **[Picocli 4.7.7 在 JDK 21 的兼容性]** → README 只声明测到 18-ea；本批次用 JDK 21 实际
  `mvn -pl common -am test` + 全量 `mvn clean test` 实证，若编译/运行失败则按实测降级到可用版本并回写。
- **[新增类 / 方法属 P1 结构变更]** → 按 `JVM热更友好编码规范.md` 3.2，本 change 走停服更新，
  SHALL NOT 作为 JVM 热更 patch 发布；`check_hotswap_structural_diff.py` 默认 report 模式不阻断。
- **[`--help` 输出走 `System.out` 且为英文]** → 符合「运行时输出英文」规则；help/version 不写日志框架，
  避免为一次退出初始化日志。`check_language.py` 只检查含 CJK 的字符串字面量，英文 description 安全。
- **[DB 两个文件名口径不一致]** → `clean-db` 同时覆盖 `dev.db` / `lastwar_dev.db`；
  不擅自统一配置，避免越界改动 `ServerConfig.xml`（既有已知问题，如实标注）。
- **[删 49 个文件的大 diff]** → 用 `git rm` 单批提交，配合 `git status --short` 复核清单；
  历史 docs 正文不动，只追加现状说明，保证「只增不改留档」。
- **[`scripts/lastwar.py` 在 Windows / Linux 两种开发机]** → 不依赖 bash / PowerShell；
  pid 停止用 `os.kill`（POSIX）/ `taskkill /PID`（Windows）分支；`nohup` 后台语义用
  `subprocess.Popen` + `start_new_session` 等价实现，不写 `&`。

## Migration Plan

1. 批次 1：root / common pom 引入 Picocli 4.7.7；新增 `StartupArgs`、`ServerStartup`；
   改造 `DeploymentModeFactory`；7 个 `main()` 接入；新增 `StartupArgsTest`（S1-S4）与真红验证。
2. 批次 2：新建 `scripts/lastwar.py`（完整集 + `--dry-run` + pid 精确停）；自测 `--help` 与各子命令 dry 路径。
3. 批次 3：`git rm` 49 个旧脚本；同步 2 个契约测试、Dockerfile、update_docker.py；S5-S8 门禁验证。
4. 批次 4：README / CODEBUDDY 刷新；受影响历史 docs 追加现状说明（只增不改）。
5. 批次 5：勾选 tasks、填验证证据、`mvn clean test` + `check_all.py` + `openspec validate` +
   `git diff --check`，本地 commit（不 push），change 保持活动待用户 push 后归档。

**回滚**：纯工程化改动，逐批独立本地 commit，可按 commit 逆序 revert；无数据迁移、无协议变更。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单 1-18 逐条核对：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP 单一职责 | 满足。`StartupArgs` 只做参数载体，`ServerStartup` 只做 help/version 门面，`DeploymentModeFactory` 只做形态解析与构造，`scripts/lastwar.py` 只做运维编排；手写 `--mode=` 扫描从 factory 移除。 |
| 2 | OCP 开闭原则 | 满足。新增 `--help` / `--version` / `-m` 通过 Picocli 选项扩展，未修改 `resolveMode` 的对外契约；新脚本子命令通过 argparse 注册扩展，不改动既有子命令。 |
| 3 | LSP 里氏替换 | 不适用。无继承体系新增；`StartupArgs` / `ServerStartup` 都是独立顶层类，只实现空标记契约。 |
| 4 | DIP 依赖倒置 | 满足。`DeploymentModeFactory` 依赖 `StartupArgs`（`ProcessPojo` 数据载体）而非具体解析器实现；7 个 `main()` 依赖 `ServerStartup` 门面而非直接操作 `CommandLine`。 |
| 5 | ISP 接口隔离 | 满足。新增类各自只实现一个空标记契约（`ProcessPojo` / `ProcessController`），契约接口本身零方法，未给契约加方法。 |
| 6 | LoD 迪米特法则 | 满足。`main()` 只调 `ServerStartup.handleHelpAndVersion` 与 `DeploymentModeFactory.resolveMode`，不深入 `CommandLine` 内部；`ServerStartup` 只与 `StartupArgs` / `CommandLine` 交互。 |
| 7 | CARP 组合复用 | 满足。`ServerStartup` 内部组合 `CommandLine` 与 `StartupArgs`，无继承复用。 |
| 8 | A1 BattleSession 边界 | 不涉及。本轮零战斗逻辑改动，未触碰 `BattleSession`。 |
| 9 | A2 单例 / 无 Spring | 满足。未新增 `static INSTANCE` / `getInstance()` / 容器反查；未引入 `@Component` / `@Autowired` / `@Bean` / `@Value` 等 Spring 注解；依赖版本由 root pom 统一管理。 |
| 10 | A3 虚拟线程 | 不涉及。未起任何线程；运维脚本用普通子进程。 |
| 11 | A4 无静默降级 | 满足。`--mode=BOGUS` 仍显式抛 `IllegalArgumentException`；JDK 非 21 显式报错并给修正提示；`--help` / `--version` 的 `return` 是用户显式请求的正常退出，不是降级。 |
| 12 | A5 路由唯一归属 | 不涉及。未触碰消息路由 / 连接注册表。 |
| 13 | A6 完整移植 / 无死代码 | 不涉及 C++ 语义（纯工程化）；被删的 49 个脚本经实证为零生产调用的历史一次性文件，属主动清理而非照抄死代码。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 / msgpack | 不涉及。未改 proto、序列化或 msgpack 版本。 |
| 16 | A9 外部源码只读 | 满足。本轮未对 `cpp_lastwar` / `unity_lastwar` 做任何写操作。 |
| 17 | A10 一文件一主体 / 禁 lambda 等 | 满足。`StartupArgs.java` / `ServerStartup.java` 各自恰好一个顶层类型，无嵌套类型 / 匿名类 / lambda / 方法引用 / enum-switch；`@Command` 注解参数与 `System.out` 调用均非方法引用。验证含 `python scripts/ci/check_hotswap_shape.py`。 |
| 18 | A10 P1/P5/P6 结构变更 | 已标注。新增 2 个类、`DeploymentModeFactory` 改方法体、`ServerStartup` 新增方法属 P1 结构变更；本 change 按停服更新发布，SHALL NOT 走热更 patch；`check_hotswap_structural_diff.py` 默认 report 模式只报告不阻断。 |

三套四层契约：`StartupArgs` → `ProcessPojo`（进程级 pojo，common/layer/process）；
`ServerStartup` → `ProcessController`（进程级 controller）；二者恰好一个契约、不混用
`InBattle*` / `TcpSession*`、依赖沿 controller → pojo 单向；由 `CommonLayerContractTest` 门禁覆盖。

## 批次 6 补充决策：配置单一来源统一（2026-11-25，用户裁定）

上一轮的交付说明登记了两处既有不一致，用户本轮要求「改成统一的」，并用一次
`AskUserQuestion` 裁定三项边界：端口统一到 **7001**、DB 文件名统一到 **dev.db**、
生效口径改正文 + 历史 docs 只增不改留档。以下为补充决策。

**D10：以 `ServerConfig.xml` 为唯一真值，统一到 7001 与 dev.db，不改运行时监听行为。**
实证：`ServerConfig.xml:5` 的 `balance.server.port=7001` 与 `ServerType.BALANCE_SERVER(7001)`
（`AllInOneMultiServerWiringTest` 锁定）、`BalanceRuntimeBootstrap:128` 默认值、
`BalanceRuntimeWiringTest:92` 断言共同构成进程实际监听口径；`ServerConfig.xml:87` 的
`sqlite.database.path=./data/dev.db` 与 `CentralRuntimeBootstrap:316` 默认值构成 DB 真值。
`70001` 只存在于 Docker 三件套、`SpringResidualHygieneTest.REAL_PORTS`、主 spec S3 与 4 个历史 docs；
`lastwar_dev.db` 只存在于 README / CODEBUDDY 与 6 个历史 docs。
*备选*：统一到 70001（否决：需改运行时配置、端口锁定测试与 14 个 docs 的现状说明，
且 `70001` 只是历史 Docker 宿主映射，不是监听端口）；统一到 `lastwar_dev.db`
（否决：需改配置与代码默认值，会让已有 `data/dev.db` 变成孤儿文件）。
统一后 `scripts/lastwar.py` 的 `DOCKER_HOST_PORTS` 重复映射删除（宿主端口=容器端口=7001），
`DB_BASENAMES` 收敛为单值 `dev.db`（保留 `-wal` / `-shm` 伴随文件覆盖）。

**D11：门禁强度不降低，新增 `ConfigSingleSourceTest` 锁定单一来源。**
`SpringResidualHygieneTest.REAL_PORTS` 的第 5 项由 `70001` 改为 `7001`；
`STALE_PORTS` 增加 `70001` 与 `lastwar_dev.db`，使门禁能拦截回退。
新增 `ConfigSingleSourceTest`（S14-S17）静态核对 ServerConfig.xml / ServerType /
Docker 三件套 / `scripts/lastwar.py` / README / CODEBUDDY 的端口与 DB 值一致，
并要求 `70001` / `lastwar_dev.db` 在生效口径中零命中；每个 Scenario 有真红破坏点。
`UnifiedDevScriptsContractTest` 的 S12 从「双口径」改为「单值 dev.db + 伴随文件」，
S11 的 dry-run 断言不变。

**D12：文档分层处理，严格按各文件原行尾。**
- 生效口径改正文：`README.md`、`CODEBUDDY.md`、主 spec `spring-boot-residual-hygiene/spec.md`
  的 S3 正文与勘误段、`all-in-one/README.md`、`docs/nacos/NACOS_INTEGRATION.md` 的表格、
  Docker 三件套、两个门禁测试、`scripts/lastwar.py`。
- 历史 docs 与归档产物（含 `docs/cppToJava/servers/balance/00-索引.md` 与 phase4 归档报告、
  openspec archive 目录）按只增不改留档，正文不改；已在文首有「2026-11-25 现状说明」的
  13 个文档，其现状说明里的端口本就是 7001，无需改动。
- 主 spec S3 的 Requirement 正文属生效口径，SHALL 同步改为 7001（历史 spec 勘误段保留，
  追加本批次口径说明），避免 spec 与门禁矛盾。

**Risks 补充**：
- **[`70001` / `lastwar_dev.db` 仍会出现在历史 docs 与归档正文]** → 属用户裁定的只增不改留档，
  不是遗漏；`ConfigSingleSourceTest` SHALL 只扫描生效口径文件，SHALL NOT 把历史正文纳入断言，
  否则会与留档约定冲突。全库 grep 仍会命中历史正文，交付说明里 SHALL 如实标注两类命中。
- **[主 spec 正文被改]** → 属既有 Requirement 的数值订正，不是新增/删除 Requirement；
  `openspec validate --specs` 与归档同步 SHALL 复核无结构损伤。
- **[`7001` 是 `70001` 的子串]** → 门禁断言 SHALL 用 `contains("70001")` 判脏值、
  用显式端口表判真值，SHALL NOT 用 `contains("7001")` 反推，避免子串误判。

**批次 6 架构合规**：本批次为配置值与文档订正，不涉及新战斗逻辑 / 线程 / 消息路由 /
线格式 / 外部源码写入；检查清单 1-18 的结论与上文一致，新增的
`ConfigSingleSourceTest` 为测试类（src/test，不在 A10 生产形态门禁范围），
且仍按一文件一主体、无 lambda / 方法引用编写。无 C++ 语义变更，按
`.codebuddy/rules/移植文档沉淀规则.md` 第 4 节注明不同步服务器知识库。
