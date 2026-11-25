# unified-dev-scripts Specification

## Purpose
定义跨平台运维脚本的可观察契约：全部运维动作收敛到单一 Python 入口并提供自描述帮助；构建、清理、运行、生命周期、门禁、诊断、容器、基准按子命令组织；清理动作分级且可预览；停止服务按记录精确停止而不误杀同机其它 Java 进程；仓库不再维护按操作系统分裂的脚本。

## Requirements

### Requirement: 运维动作 SHALL 收敛到单一跨平台入口并提供完整功能集

仓库 SHALL 提供唯一的 Python 脚本入口，以子命令形式提供 build / clean / clean-db / clean-logs / run（all-in-one 单进程）/ run-cluster（集群多进程）/ start / stop / restart / status / logs / test / check / format / docker / doctor / env-check / bench / version / help；入口 SHALL 自带 `--help` 输出全部子命令与用途；SHALL 用 Python 标准库实现，SHALL NOT 依赖 bash、PowerShell 或平台专用 shell。

#### Scenario: S7 单一入口与完整功能集

- **WHEN** 运行入口的 `--help`
- **THEN** 输出 SHALL 包含上述全部子命令名称
- **AND** 仓库 SHALL 只存在这一个运维入口脚本（CI 门禁工具与格式化工具等在用工具不计）

#### Scenario: S8 子命令可执行且外部命令跨平台调用

- **WHEN** 分别运行 `version` / `env-check` / `doctor` 的 dry 路径
- **THEN** SHALL 正常退出并返回可读结果
- **AND** 调用 Maven / Java / Python 时 SHALL 使用列表形式的子进程参数，SHALL NOT 经过 shell 解释

### Requirement: 跨平台运维脚本 SHALL 清零且历史一次性脚本 SHALL 删除

仓库 SHALL NOT 残留任何 `.bat` / `.ps1` / `.sh` 脚本；`scripts/python/` 下的一次性历史修复脚本（`fix_*` / `remove_*` / `batch_*` / `organize_project.py` 等）SHALL 删除；`scripts/ci/`、`scripts/format-utils-*.py`、`.codebuddy/**/*.py` 等在用的 Python 工具 SHALL 保留。容器镜像 SHALL NOT 引用已删除的 shell 脚本。

#### Scenario: S9 零跨平台脚本残留且部署文件自洽

- **WHEN** 扫描全库 tracked 文件
- **THEN** `.bat` / `.ps1` / `.sh` 计数 SHALL 均为 0
- **AND** `scripts/python/` 一次性脚本 SHALL 为 0
- **AND** Docker 部署文件与生成器 SHALL NOT 引用已删除的 `.sh`

#### Scenario: S10 既有可执行 jar 打包契约不回退

- **WHEN** 运行 `ExecutableJarPackagingTest` 与 `SpringResidualHygieneTest`
- **THEN** 全部场景 SHALL 通过
- **AND** 现存启动 / 部署脚本 SHALL 继续使用 `-1.0.0-exec.jar` 与显式 `--mode=ALL_IN_ONE`
- **AND** 门禁强度 SHALL NOT 低于清理前

### Requirement: 清理动作 SHALL 分级且支持可预览的 dry-run

clean / clean-db / clean-logs SHALL 分级；三者 SHALL 支持 `--dry-run`，命中时只列出待删文件、SHALL NOT 实际删除任何文件；clean-db SHALL 覆盖 SQLite 数据库文件及其 `-wal` / `-shm` 伴随文件，并 SHALL 同时兼容配置文件与文档里出现的两种数据库文件名口径；clean-logs SHALL 只作用于日志目录。

#### Scenario: S11 dry-run 不删除任何文件

- **WHEN** 以 `--dry-run` 调用 clean-db / clean-logs
- **THEN** 退出码 SHALL 为 0 且输出待删清单
- **AND** 目标文件 SHALL 仍然存在

#### Scenario: S12 清理目标覆盖两种数据库文件名与伴随文件

- **WHEN** 检查 clean-db 的目标集合
- **THEN** SHALL 同时包含配置口径与文档口径的 `.db` 文件名，以及 `-wal` / `-shm` 后缀

### Requirement: 停止服务 SHALL 按记录的进程精确停止

start / run-cluster SHALL 记录各服务进程标识；stop / restart SHALL 只按记录逐进程停止，SHALL NOT 使用按命令行模式批量匹配的杀进程写法，SHALL NOT 使用按进程名批量终止的写法，以免误杀同机 Nacos 等其它 Java 进程。

#### Scenario: S13 精确停服且无批量杀进程写法

- **WHEN** 检查入口源码中的停服实现
- **THEN** SHALL 逐 pid 停止
- **AND** 源码 SHALL NOT 出现 `pkill -f` 或 `taskkill /IM` 等批量匹配写法
