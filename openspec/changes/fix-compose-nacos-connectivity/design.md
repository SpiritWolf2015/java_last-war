# Design（compose 原生形态 Nacos 连通性）

## Context

实测证据（`add-container-sqlite-data-volume` 4.3，2026-12-11，Debian12 / Docker 29.5.3 / Compose v5.1.4）：

- `docker compose ... up -d` exit=0，5 容器 Started；约 1 分钟后 `docker ps -a` 全部 `Exited (1)`，`ss -lntp` 无 5 服端口。
- 5 服日志统一 `Failed to register XxxServer to Nacos` → `com.alibaba.nacos.api.exception.NacosException: Client not connected, current status:STARTING`，栈经 `VirtualThreadNettyServer.registerToNacos` → `NacosServiceRegistry.register`。
- `common/src/main/resources/ServerConfig.xml:82` 的 `spring.cloud.nacos.discovery.server-addr` 为 `127.0.0.1:8848`；`NacosServiceRegistry.java:42` 与 `NacosServiceDiscovery.java:75` 经 `ServerConfigXml.textConfig` 读 XML 快照（不读环境变量），默认值同为 `127.0.0.1:8848`。
- 独立 Nacos 容器 `lw-nacos`（`nacos/nacos-server:v2.5.2`，`-p 8848:8848 -p 9848:9848`）已 READY，但位于默认 bridge；compose 的 `docker_default` 网络与它互不相通，且 compose 无 `environment` 段。
- 5 服日志 forbidden_hits（`path to './data/dev.db'` / `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError`）均为 0，说明 SQLite 目录修复本身已生效，失败点前移到 Nacos 注册。

## Goals / Non-Goals

- Goals：compose 原生形态下 5 服可达 Nacos 并起齐端口；生成器同源；Nacos-only 架构不变。
- Non-Goals：不改 `--mode=ALL_IN_ONE`、端口映射、`-exec.jar` 清单、SQLite 数据卷；不新增静态兜底；不改回手工 host network；不在本轮实施。

## Decisions

### D1 · 先确认配置覆盖机制，再选网络方案

`ServerConfigXml.textConfig` 只读 XML 快照，`common/compat/Environment.java` 的 `getProperty(key, getenv(key))` 是否参与该配置链需实证。方案候选：
1. 把 Nacos 纳入 compose（`docker compose` 内部服务或接入 `docker_default` 网络），并让 5 服以服务名地址配置 `server-addr`；
2. 经已存在的配置覆盖入口注入可达地址，不改 XML 默认值（保持本机 ALL_IN_ONE 形态不变）。
SHALL NOT 直接把 XML 里的 `127.0.0.1:8848` 改成容器网络地址而破坏单机部署。

### D2 · 保持 Nacos 强制与 tcpReady 时序

注册仍只在 TCP bind 成功后发生，元数据 `tcpReady=true` 不变；`spring.cloud.nacos.discovery.enabled=false` 仍显式抛 `IllegalStateException`。SHALL NOT 缩短 `lastwar.nacos.wait-timeout-ms` 或加静态 host/port 兜底。

### D3 · 生成器与行尾

`scripts/docker/update_docker.py` 与 `docker-compose.yml` 同源；再生成以 `newline="\n"` 写出，SHALL 先读后写恢复既有 CRLF，`git diff --check` 复核。

### D4 · 验收仍走 compose 原生形态

`docker compose config` / `up -d` / `ps` / `logs` / `down`，SHALL NOT 用手工 `docker run --network host` 代替；独立 Nacos 的存活与端口释放按容器名精确管理。

## Risks / Trade-offs

- [配置覆盖机制不存在 → 需要动 Java 配置读取] → 属 A10 / 四层卫生范围，须另开批次论证，不在本 change 内静默扩张。
- [Nacos 纳入 compose 后启动时序变长] → 以实际 5 端口 LISTENING 与日志断言为验收，SHALL NOT 靠缩短等待掩盖。
- [与 `add-container-sqlite-data-volume` / `linux-container-deployment` 的活动 delta 并存] → 归档顺序按依赖关系处理，本 change 只登记不实施。

## Migration Plan

1. 实证 `server-addr` 的覆盖入口并定稿 D1。
2. 改 compose 与生成器，本机跑 `check_all.py`、`openspec validate --changes --specs`。
3. 同步虚拟机，`docker compose config` / `up -d` 验收 5 端口与日志，`docker compose down` 精确清理。
4. 勾选 tasks、同步 delta spec 到主 spec 后归档。
