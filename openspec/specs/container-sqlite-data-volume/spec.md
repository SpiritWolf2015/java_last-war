# container-sqlite-data-volume Specification

## Purpose

保证容器部署形态下 SQLite 数据目录在镜像内存在、并经 compose 挂到项目根既有数据目录，使 central 无需额外手工参数即可启动，且数据库文件落在与运维入口 `clean-db` 一致的单一位置。

## Requirements

### Requirement: 镜像 SHALL 预建 SQLite 数据目录

容器镜像 SHALL 在 `WORKDIR /app` 下预建 `data` 目录，`RUN` 指令与生成器 SHALL 同源；不带 compose 数据卷直接 `docker run` 时 SHALL NOT 因 `/app/data` 不存在而启动失败。

#### Scenario: 镜像目录与生成器同源（V1.1）
- **WHEN** 重新构建镜像并检查 `/app/data`，同时比对 `scripts/docker/update_docker.py` 的 `dockerfile_content`
- **THEN** `/app/data` SHALL 存在且可写，生成器再生成 SHALL NOT 回退掉目录创建指令
- **AND THEN** `CMD`、端口、`-exec.jar` 清单 SHALL 保持不变

### Requirement: compose SHALL 把项目根 data 挂到 /app/data

`central-server` 服务的 bind 挂载 SHALL 指向项目根 `data/` 而非 compose 文件所在目录；其它 4 个服务的 `volumes` SHALL 保持不变，生成器再生成 SHALL NOT 回退。

#### Scenario: 挂载口径与单一来源（V2.1）
- **WHEN** 执行 `docker compose -f scripts/docker/docker-compose.yml config`
- **THEN** `central-server` SHALL 含 `source: <root>/data`、`target: /app/data` 的 bind 挂载，日志挂载与其它服务 SHALL 不变
- **AND THEN** 数据文件 SHALL 落在与 `scripts/lastwar.py` 的 `data_dir()` / `clean-db` 相同的项目根 `data/` 目录

### Requirement: compose 形态 SHALL 起齐 5 服且无 SQLite 路径错误

配合独立 Nacos standalone，`docker compose up -d` 启动的 5 个服务 SHALL 全部可监听，日志 SHALL NOT 出现 `path to './data/dev.db'` 或版本类 / 依赖缺失 / OOM 错误。

#### Scenario: 5 服与日志（V3.1）
- **WHEN** 在具备 Docker 的 Linux 主机上起 Nacos 后执行 `docker compose up -d` 并等待编排完成
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 LISTENING
- **AND THEN** 5 个服务日志 SHALL NOT 命中 `path to './data/dev.db'`、`UnsupportedClassVersionError`、`NoClassDefFoundError`、`OutOfMemoryError`，按服务名精确 `docker compose down` 后端口 SHALL 全部释放

#### Scenario: 全量回归不变（V3.2）
- **WHEN** 修复后在同一次提交上执行全套规则门禁与 openspec 校验
- **THEN** `python scripts/ci/check_all.py` 12 步与 `openspec validate --changes --specs` SHALL 全绿，且两种线格式与协议契约 SHALL NOT 改变
