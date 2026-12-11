# Design（compose 形态 GS 端口可达性）

## Context

实测证据（`fix-container-instance-loopback-address` 4.2，2026-12-11，Debian12 / Docker 29.5.3 / Compose v5.1.4）：

- 修复注册回环地址后，5 服日志仅剩 `Failed to connect to central server at host.docker.internal:60002`（5 条，随 backoff 重连增长），`Failed to connect to ... at 127.0.0.1:` 归零，`Successfully connected to` 为 0。
- Nacos 服务列表 `count=6`，除 5 服外有 `central-server-gs`，实例 `central-server-gs-host.docker.internal-60002`（`ip=host.docker.internal`、`port=60002`、`tcpReady=true`、`serverType=CENTRAL_SERVER`）。
- `common/src/main/resources/ServerConfig.xml:13` 的 `central.server.gs-port=60002`、`:20` 的 `central.server.port=60001`；`VirtualThreadNettyServer.getServiceName()` 的注释说明「同一 serverType 起多个监听端口时（对齐 C++ 的 SSPort / GSPort），子类必须重写」，`central-server-gs` 即第 2 个监听端口的服务名。
- `docker exec docker-central-server-1 cat /proc/net/tcp` 的 LISTEN（`0A`）项含 `...FFFF00000100007F:EA62`（::ffff:127.0.0.1:60002）与 `:EA61`（60001），即两个端口都绑 loopback；compose 只映射 `60001:60001`，宿主机无 60002 监听。

## Goals / Non-Goals

- Goals：容器形态下 60002 可从其它容器到达，跨服连接建立成功；覆盖入口单一来源；生成器同源。
- Non-Goals：不改 `ServerConfig.xml` 默认值、其它 4 服端口映射、`command`、`-exec.jar` 清单、`NACOS_*` 注入与 SQLite 数据卷；不加静态兜底；不批量 kill 进程；本轮只登记不实施。

## Decisions

### D1 · 先实证绑定地址读取链

`VirtualThreadNettyServer.configure(config, listeningPort, host, ...)` 的 `host` 由各服启动壳传入，`getNettyHost()` 直接返回 `serverHost`，Netty 的 bind 用它。实施前 SHALL 全库定位 5 个启动壳的 `configure` 调用点与 `*.server.host` 读取点，判断能否在 `ServerConfigXml` 增加单点 `serverBindHost(ServerConfig, key)` 方法（与 `nacosServerAddr` / `nacosRegisterIp` 同范式），由环境变量覆盖，SHALL NOT 直接改 XML。

### D2 · compose 只补 central 的 60002 映射

`central-server` 的 `ports` 增 `- "60002:60002"`，生成器同源；其余 4 服不变。再生成以 `newline="\n"` 写出，SHALL 先读后写恢复 CRLF。

### D3 · 验收走 compose 原生形态

`docker compose config` / `up -d` / `ps` / `logs` / `down`，以 `Successfully connected to` 非零与 `Failed to connect to` 归零为互联验收；Nacos 实例列表与 5 端口断言沿用既有口径。

## Risks / Trade-offs

- [绑 0.0.0.0 后本机 ALL_IN_ONE 形态是否受影响] → 覆盖只在容器环境变量存在时生效，未注入时回落 `127.0.0.1`，须由语义锁测试锁定。
- [60002 映射与 60001 同服不冲突] → 端口两两互异，由 `ServerConfig.xml` 既有口径保证。
- [与 4 个活动 delta 并存] → 归档顺序按依赖关系处理，本 change 只登记不实施。

## Migration Plan

1. 实证绑定地址读取链并定稿 D1。
2. 改启动壳 / `ServerConfigXml`、compose 与生成器，重建 `-exec.jar`；本机跑 `check_all.py` 与定向测试。
3. 同步虚拟机，`docker compose config` / `up -d` 验收互联日志与 5 端口，`docker compose down` 精确清理。
4. 勾选 tasks、同步 delta spec 到主 spec 后归档。
