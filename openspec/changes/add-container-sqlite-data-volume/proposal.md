# Proposal

## Why

上一轮 `fix-linux-container-deployment` 在 Debian12 虚拟机验证 5 服时，必须给 `central` 额外挂 `-v /srv/java_last-war/data:/app/data` 才能起 60001；compose 形态下 `central-server` 报 `java.sql.SQLException: path to './data/dev.db': '/app/./data' does not exist`。原因是 `ServerConfig.xml` 的 `sqlite.database.path=./data/dev.db` 相对容器 `WORKDIR /app` 要求 `/app/data` 存在，而 `scripts/docker/Dockerfile` 只 `RUN mkdir -p /app/logs`、compose 只挂 `./logs:/app/logs`（实测相对路径基准为 `scripts/docker/`，解析成 `<root>/scripts/docker/logs`）。需补目录创建与数据卷，让 compose 直接起齐 5 服。

## What Changes

- 在 `scripts/docker/Dockerfile` 与生成器 `scripts/docker/update_docker.py` 的 `dockerfile_content` 补 `RUN mkdir -p /app/data`，使镜像自身（不带 compose volume 的 `docker run`）也能越过目录缺失。
- 在 `scripts/docker/docker-compose.yml` 与生成器 `docker_compose_content` 的 `central-server` 服务补 `- ../../data:/app/data`：`../../data` 相对 compose 目录 `scripts/docker/` 上两级即项目根 `data/`，复用 `scripts/lastwar.py` 的 `data_dir()` / `clean-db` 单一来源与既有 `dev.db`，SHALL NOT 新建第二套数据位置。
- 不改端口映射、`command`、`-exec.jar` 清单、其它 4 个服务的 `volumes`、协议/线格式、线程模型与 Java 源码。

## Capabilities

### New Capabilities
- `container-sqlite-data-volume`：容器形态下 SQLite 数据目录的镜像内存在性、compose 持久化挂载口径，以及 5 服无 SQLite 路径错误起齐的契约。

### Modified Capabilities
（无；`linux-container-deployment` 仍为活动 change 的 delta，尚未归档成主 spec，故不列为 Modified）

## Impact

- 触及 A8（线格式与协议契约不变）、A9（不触碰只读外部源）、A10（只改 Dockerfile / 生成器 / compose 文本，不新增或编辑 Java 类）；A2/A4 不涉及。
- 代码面：`scripts/docker/{Dockerfile,docker-compose.yml,update_docker.py}` 三个文件；生成器与产物须保持同源，且保持既有 CRLF 行尾。
- 验证面：需重新同步到虚拟机、`docker compose config` 核对 bind source、`docker compose build` 重建镜像、起独立 Nacos 后 `docker compose up -d` 验证 5 端口与日志，最后按服务名精确清理；本机跑 `python scripts/ci/check_all.py` 12 步与 `openspec validate`。
- `git push` 仍由用户手动执行，本 change 只做本地 commit。
