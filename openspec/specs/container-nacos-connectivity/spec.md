# container-nacos-connectivity Specification

## Purpose

保证 `docker compose up -d` 原生网络形态下 5 个服务能连到 Nacos 并完成注册，不依赖手工 host network 或额外启动参数，且不破坏 Nacos-only 的强制服务发现架构。

## Requirements

### Requirement: compose 形态 SHALL 让 5 服可达 Nacos

`docker compose -f scripts/docker/docker-compose.yml up -d` 启动的 5 个服务 SHALL 在 bridge 网络下解析到可达的 Nacos 地址并完成注册；SHALL NOT 依赖容器内 `127.0.0.1` 指向宿主机，SHALL NOT 靠手工 `docker run --network host` 达成。

#### Scenario: 5 服注册成功并监听（N1.1）
- **WHEN** 在具备 Docker 的 Linux 主机上由 compose 的 `nacos` 服务承载 Nacos 后执行 `docker compose up -d` 并等待编排完成
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 LISTENING，`docker compose ps` 的 5 个服务 SHALL 为 Up
- **AND THEN** 5 服日志 SHALL NOT 命中 `Failed to register ... to Nacos`、`Client not connected`、`UnsupportedClassVersionError`、`NoClassDefFoundError`、`OutOfMemoryError`、`path to './data/dev.db'`

### Requirement: Nacos-only 架构 SHALL NOT 被削弱

修复 SHALL NOT 增加静态 host/port 兜底、缩短 Nacos 等待或静默降级；Nacos 关闭时 SHALL 仍显式失败，服务发现的元数据 `tcpReady=true` 与端口口径 SHALL 保持不变。

#### Scenario: 无兜底与回归不变（N2.1）
- **WHEN** 检查修复后的 compose 与配置读取链，并跑全套规则门禁
- **THEN** SHALL NOT 出现 Nacos 不可用时改用静态地址的分支，`NACOS_SERVER_ADDR` 覆盖 SHALL 只作用于 Nacos 地址键、`textConfig` 与其它配置键语义不变，`spring.cloud.nacos.discovery.enabled=false` 仍抛 `IllegalStateException`
- **AND THEN** `python scripts/ci/check_all.py` 12 步与 `openspec validate --changes --specs` SHALL 全绿，生成器再生成 SHALL NOT 回退修复
