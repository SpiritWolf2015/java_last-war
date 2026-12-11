# container-gs-port-reachability Specification

## Purpose

保证 compose 原生形态下 `central-server-gs` 的 60002 端口在容器网络内可监听、可从其它容器到达，使跨服互联不再因绑定地址与端口映射失败，同时不破坏本机 ALL_IN_ONE 形态与 Nacos-only 强制架构。

## Requirements

### Requirement: 容器形态的监听地址 SHALL 可配置且保持单一来源

各服启动壳传给 `VirtualThreadNettyServer.configure` 的绑定地址 SHALL 收敛到单点读取，容器形态下 SHALL 允许环境变量覆盖为 `0.0.0.0`；未配置时 SHALL 回落 `ServerConfig.xml` 的 `*.server.host` 默认值，本机 ALL_IN_ONE 行为 SHALL NOT 改变。

#### Scenario: 绑定地址覆盖与回落（G1.1）
- **WHEN** 检查绑定地址读取链并跑定向语义锁测试
- **THEN** 容器形态注入的覆盖值 SHALL 成为 Netty 监听地址，未注入时 SHALL 仍为 `127.0.0.1`
- **AND THEN** 全库 `*.server.host` 的生产读取点 SHALL 收敛，SHALL NOT 在 Java 侧硬编码容器地址

### Requirement: compose SHALL 映射 GS 端口

`central-server` 服务 SHALL 增加 `60002:60002` 端口映射，5 服 SHALL 注入 `SERVER_BIND_HOST=0.0.0.0`，生成器再生成 SHALL NOT 回退；其它 4 服端口映射、`command`、`volumes` 与 `NACOS_*` 注入 SHALL 保持不变。

#### Scenario: 端口映射与生成器同源（G2.1）
- **WHEN** 执行 `docker compose -f scripts/docker/docker-compose.yml config` 并运行生成器
- **THEN** `central-server` SHALL 含 `target: 60002`、`published: "60002"` 的端口映射，5 服 `environment.SERVER_BIND_HOST` SHALL 均为 `0.0.0.0`
- **AND THEN** 再生成后忽略行尾内容 SHALL 一致，部署文件 SHALL 保持 CRLF

### Requirement: compose 形态 SHALL 建立跨服连接

配合 compose 的 `nacos` 服务，`docker compose up -d` 后 `central-server-gs` 的 60002 SHALL 在容器内绑全地址、SHALL 有端口映射且从其它服务容器可 TCP 到达，日志 SHALL NOT 出现 `Failed to connect to`。

#### Scenario: 互联成功与回归（G3.1）
- **WHEN** 在具备 Docker 的 Linux 主机上 `docker compose up -d` 并等待编排完成
- **THEN** `Failed to connect to` SHALL 归零，从其它服务容器 TCP 探测 `host.docker.internal:60002` SHALL 成功，central 容器内 60002 SHALL 绑全地址，31001 / 40001 / 50001 / 60001 / 60002 / 7001 SHALL 全部 LISTENING
- **AND THEN** `python scripts/ci/check_all.py` 12 步与 `openspec validate --changes --specs` SHALL 全绿，按服务名精确 `docker compose down` 后端口 SHALL 全部释放
