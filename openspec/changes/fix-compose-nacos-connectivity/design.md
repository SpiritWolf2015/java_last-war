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
- Non-Goals：不改 `--mode=ALL_IN_ONE`、5 服端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷与其它服务 `volumes`；不新增静态兜底；不改回手工 host network。

## Decisions

### D1 · 环境变量覆盖 + Nacos 纳入 compose 网络（定稿）

实证（1.1）：`ServerConfigXml.textConfig` 只读 `ServerConfig` 快照；`CfgXml.loadRoot` 用 `Thread.currentThread().getContextClassLoader().getResourceAsStream(path)` 定位 classpath 资源；全库 `Environment` 仅被 `NacosServiceDiscovery` 用于 `supportsAllInOneMode`，不参与配置键取值；`java -jar` 的 classpath 只由 jar manifest 决定，挂载外部 XML 或 compose `environment` 都无法改变 `server-addr`。结论：**不存在已实现的配置覆盖入口**，CODEBUDDY.md 中「可用 `NACOS_SERVER_ADDR` 覆盖」是去 Spring Boot 后遗留的文档口径。

定稿方案（两项配合，缺一不可）：
1. 在 `ServerConfigXml` 增加单点实例方法 `nacosServerAddr(ServerConfig)`：用既有的 `common/compat/Environment` 读 `NACOS_SERVER_ADDR`，非空则覆盖，否则回落到 `textConfig(config, "spring.cloud.nacos.discovery.server-addr", "127.0.0.1:8848")`；`NacosServiceRegistry.configure` 与 `NacosServiceDiscovery.configure` 改为调用它。这是补齐既有文档口径，不是新造 Java 侧规则；`textConfig` 的泛用语义与其它配置键不变。
2. compose 新增 `nacos` 服务（`nacos/nacos-server:v2.5.2` standalone，8848/9848），与 5 服同处 `docker_default`；5 服注入 `environment: NACOS_SERVER_ADDR=nacos:8848` 并 `depends_on` 带 Nacos 健康条件。

SHALL NOT 直接把 XML 里的 `127.0.0.1:8848` 改成容器网络地址（会破坏本机 ALL_IN_ONE），SHALL NOT 用 `network_mode: host` 或 sidecar 转发伪装 loopback。

### D2 · 保持 Nacos 强制与 tcpReady 时序

注册仍只在 TCP bind 成功后发生，元数据 `tcpReady=true` 不变；`spring.cloud.nacos.discovery.enabled=false` 仍显式抛 `IllegalStateException`。SHALL NOT 缩短 `lastwar.nacos.wait-timeout-ms` 或加静态 host/port 兜底。

### D3 · 生成器与行尾

`scripts/docker/update_docker.py` 与 `docker-compose.yml` 同源；再生成以 `newline="\n"` 写出，SHALL 先读后写恢复既有 CRLF，`git diff --check` 复核。

### D4 · 验收仍走 compose 原生形态

`docker compose config` / `up -d` / `ps` / `logs` / `down`，SHALL NOT 用手工 `docker run --network host` 代替；Nacos 由 compose 的 `nacos` 服务承载，`up -d` / `down` 一并管理其存活与端口释放，按服务名精确清理。SHALL NOT 批量 kill 进程。

### D5 · Java 改动的最小面与门禁

只改 `common` 的 3 个文件（新增 1 个实例方法 + 2 处调用点收敛 + 语义锁测试），不新增契约、不引入 lambda / 匿名类 / 嵌套类 / switch、不加 static 兜底；改后重建 `-exec.jar` 供虚拟机验证，本机跑 `check_all.py` 12 步与定向测试。

## Risks / Trade-offs

- [动 Java 配置读取触及 A10 / 四层卫生] → 只加一个 `ProcessDao` 实例方法、两处调用点收敛与一份语义锁测试；不改契约、不改 `textConfig` 语义，由 `check_all.py` 12 步与定向测试兜底。
- [Nacos 纳入 compose 后启动时序变长] → 用 `depends_on: condition: service_healthy` 保证注册前 Nacos 已就绪，以实际 5 端口 LISTENING 与日志断言为验收，SHALL NOT 缩短 `lastwar.nacos.wait-timeout-ms` 掩盖。
- [注册实例 IP 仍取 `nacos.service.register.ip=127.0.0.1`] → 本 change 只解决「注册可达」；实测 Nacos 实例列表为 `central-server-127.0.0.1-60001`（`tcpReady=true`、healthy=true），同时 5 服日志有 21 条 `Failed to connect to xxx server at 127.0.0.1:<port>`（`ServerConnectionManager` 按 XML 静态地址直连），属跨容器实例互联的既存限制，不列入 N1.1 的 forbidden 断言，留待后续 change 处理；SHALL NOT 在本轮顺手改 `VirtualThreadNettyServer.registerToNacos`。
- [与 `add-container-sqlite-data-volume` / `linux-container-deployment` 的活动 delta 并存] → 归档顺序按依赖关系处理，本 change 只实施不归档。

## Migration Plan

1. 实证 `server-addr` 的覆盖入口并定稿 D1（已完成）。
2. 改 `ServerConfigXml` / 两个 Nacos 客户端、compose 与生成器，重建 `-exec.jar`；本机跑 `check_all.py`、`openspec validate --changes --specs` 与定向测试。
3. 同步虚拟机，`docker compose config` / `up -d` 验收 5 端口与日志，`docker compose down` 精确清理。
4. 勾选 tasks、同步 delta spec 到主 spec 后归档（归档由后续轮次决定）。
