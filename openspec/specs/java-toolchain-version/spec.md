# java-toolchain-version Specification

## Purpose

把 JDK 版本确立为工程构建、CI、规则门禁、统一运维入口与容器部署共同遵循的单一可观察口径，使版本不匹配能被显式检出，并保证升级 JDK 不改变对外运行时行为。

## Requirements

### Requirement: 编译产物与编译级别 SHALL 为 Java 25

全 8 个模块的编译目标 SHALL 统一为 Java 25，产出的 class 文件主版本号 SHALL 为 69；工程 SHALL 在 JDK 25 上完成编译，SHALL NOT 保留任何 21 级编译目标或允许在更低的 JDK 上编译成功。

#### Scenario: 编译目标与产物版本一致（R1.1）
- **WHEN** 在 JDK 25 下执行全量构建并读取各模块产出的 class 文件头
- **THEN** 所有手写 Java 源码编译产物的主版本号 SHALL 为 69，构建 SHALL 成功退出
- **AND THEN** 构建配置中 SHALL NOT 残留 `source`/`target`/`release` 为 21 的声明

#### Scenario: 低版本 JDK 不再被接受（R1.2）
- **WHEN** 用 JDK 21 或 JDK 11 执行同一构建
- **THEN** 构建 SHALL 以明确的版本不兼容信息失败，SHALL NOT 静默按低版本编译出可用产物

### Requirement: 所有需要 JDK 的入口 SHALL 以 JDK 25 为唯一版本口径

CI、规则门禁、统一运维入口、agent 与生效文档 SHALL 统一声明并校验 JDK 25；检测到非 25 的 JDK SHALL 显式报错并给出修正提示，SHALL NOT 静默沿用默认值或回落到其它版本。

#### Scenario: 运维入口显式校验（R2.1）
- **WHEN** 在 JDK 25 环境执行需要调用 Maven / Java 的运维子命令
- **THEN** 命令 SHALL 通过版本校验并正常启动，且 `doctor` 输出 SHALL 报告 JDK 25
- **AND THEN** 在 JDK 21 或 JDK 11 环境下同一命令 SHALL 报出含 25 的明确错误与修正提示

#### Scenario: 门禁与 CI 口径一致（R2.2）
- **WHEN** 执行项目规则门禁总入口与 GitHub Actions 的 setup 步骤
- **THEN** 门禁 SHALL 定位并打印 JDK 25 版本行、12 步全绿，CI SHALL 声明 25 作为 java-version
- **AND THEN** 门禁脚本的本机候选路径、覆盖变量名与错误文案 SHALL NOT 残留 21 口径

#### Scenario: 生效文档与 agent 口径一致（R2.3）
- **WHEN** 全库检索 `CODEBUDDY.md`、`README.md`、`openspec/config.yaml`、`.codebuddy/rules/`、`.codebuddy/agents/` 中的 JDK 版本口径
- **THEN** 这些生效文件 SHALL 一律给出 JDK 25 的环境前提与命令前缀，SHALL NOT 残留 21 的 export 路径或校验要求
- **AND THEN** `docs/` 历史文档与归档 change 文字按只增不改留档，SHALL NOT 因本检索被批量回写

### Requirement: 部署镜像 SHALL 提供 JDK 25 运行时

容器部署形态 SHALL 使用提供 JDK 25 JRE 的基础镜像，且其生成器再生成 SHALL NOT 回退到 JDK 21 镜像；镜像的启动命令、端口与 `-exec.jar` 清单 SHALL 保持不变。

#### Scenario: 基础镜像与生成器同源（R3.1）
- **WHEN** 读取 Dockerfile 并执行生成部署文件的运维子命令
- **THEN** 两处的 `FROM` SHALL 同为 JDK 25 JRE 镜像，且再生成后内容 SHALL NOT 变回 21

#### Scenario: 镜像内可执行产物（R3.2）
- **WHEN** 以该镜像启动 5 个 `-exec.jar`
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 可监听，日志 SHALL NOT 出现 `UnsupportedClassVersionError`

### Requirement: 版本升级 SHALL NOT 改变对外运行时行为

升级仅改变 JDK 版本口径与为兼容所必需的依赖版本，SHALL NOT 改变两种线格式、协议契约、三层线程归属、零锁约定、DI 图装配与战斗业务逻辑；测试与门禁结果 SHALL 与升级前一致。

#### Scenario: 全量回归不变（R4.1）
- **WHEN** 升级后在同一次提交上执行全量测试与全套规则门禁
- **THEN** 1518 个用例与 12 步门禁 SHALL 全绿，且 `openspec validate` SHALL 通过

#### Scenario: 运行时无版本类错误（R4.2）
- **WHEN** 升级后启动全部服务并跑一轮机器人链路
- **THEN** 日志 SHALL NOT 出现 `UnsupportedClassVersionError` / `[CONFIG ERROR]` / `NoClassDefFoundError`，客户端↔服务器与服务器↔服务器两种线格式 SHALL NOT 改变
