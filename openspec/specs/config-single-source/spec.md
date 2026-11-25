# config-single-source Specification

## Purpose
定义 balance 监听端口与 SQLite 数据库文件名的单一来源契约：两者以 `ServerConfig.xml` 为唯一真值，Docker 部署文件、门禁、运维脚本、生效口径文档与代码镜像 SHALL 保持一致，历史文档按只增不改留档，避免同一配置出现相互矛盾的两个值。

## Requirements

### Requirement: balance 监听端口 SHALL 以 ServerConfig.xml 的 7001 为单一来源

`common/src/main/resources/ServerConfig.xml` 的 `balance.server.port` SHALL 为 7001；`ServerType.BALANCE_SERVER` 的端口镜像、Docker 的 `EXPOSE` 与 compose 宿主/容器端口映射、生成器、`SpringResidualHygieneTest.REAL_PORTS`、`scripts/lastwar.py` 的端口表 SHALL 全部使用 7001，SHALL NOT 出现历史脏值 70001。历史文档正文按只增不改留档，其现状说明段 SHALL 指明 7001 为生效口径。

#### Scenario: S14 端口在生效口径中一致

- **WHEN** 检查 ServerConfig.xml、ServerType、Docker 三件套、门禁 REAL_PORTS、运维脚本端口表
- **THEN** balance 端口 SHALL 均为 7001，且 SHALL NOT 出现 70001

#### Scenario: S15 门禁拒绝端口回退

- **WHEN** 任一生效口径文件把 balance 端口改回 70001 或删掉 7001
- **THEN** `ConfigSingleSourceTest` SHALL FAIL，`SpringResidualHygieneTest` 的 S3 SHALL FAIL

### Requirement: SQLite 数据库文件名 SHALL 以 dev.db 为单一来源

`ServerConfig.xml` 的 `sqlite.database.path` SHALL 为 `./data/dev.db`；`CentralRuntimeBootstrap` 的默认值、`scripts/lastwar.py` 的 `clean-db` 目标集合、README / CODEBUDDY 的 ALL_IN_ONE 说明 SHALL 全部使用 `dev.db`，SHALL NOT 出现历史脏值 `lastwar_dev.db`。`clean-db` SHALL 继续覆盖 `-wal` / `-shm` 伴随文件。历史文档正文按只增不改留档，其现状说明段 SHALL 指明 `dev.db` 为生效口径。

#### Scenario: S16 DB 文件名在生效口径中一致

- **WHEN** 检查 ServerConfig.xml、CentralRuntimeBootstrap、运维脚本 DB_BASENAMES、README / CODEBUDDY
- **THEN** SHALL 均为 `dev.db`，且 SHALL NOT 出现 `lastwar_dev.db`

#### Scenario: S17 门禁拒绝 DB 口径回退

- **WHEN** 任一生效口径文件把 DB 文件名改回 `lastwar_dev.db` 或 `clean-db` 丢掉伴随文件
- **THEN** `ConfigSingleSourceTest` SHALL FAIL，`UnifiedDevScriptsContractTest` 的 S12 SHALL FAIL
