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

### D1 · `SERVER_BIND_HOST` 单点覆盖 + 5 壳收敛（定稿）

实证（1.1）：`VirtualThreadNettyServer.configure(config, listeningPort, host, ...)` 的 `host` 由 5 个启动壳各自以 `configXml.textConfig(config, "<module>.server.host", "127.0.0.1")` 取得，`getNettyHost()` 返回 `serverHost` 并由 `bootstrap.bind(getNettyHost(), port)` 使用；`CentralRuntimeBootstrap` 的 60001 / 60002 两个 server 共用同一 `host`。

定稿方案：
1. `ServerConfigXml` 增单点实例方法 `serverBindHost(ServerConfig config, String key)`：用 `common/compat/Environment` 读 `SERVER_BIND_HOST`，非空则覆盖，否则回落 `textConfig(config, key, "127.0.0.1")`；与既有 `nacosServerAddr` / `nacosRegisterIp` 同范式，键仍由各启动壳传入（各服键名不同），`textConfig` 语义不变。
2. 5 个启动壳各一处改为 `configXml.serverBindHost(config, "<module>.server.host")`；不改 `configure` 签名、端口、Netty bind 逻辑与 `ServerConfig.xml` 默认值。
3. compose 的 5 服注入 `SERVER_BIND_HOST=0.0.0.0`（不只是 central：其它 4 服同样需从宿主机网关被访问），`central-server` 另补 `60002:60002` 端口映射。

SHALL NOT 在 Java 侧硬编码 `0.0.0.0` 或容器地址，SHALL NOT 直接改 XML 破坏本机 ALL_IN_ONE。

### D2 · compose 补 5 服绑定地址与 central 的 60002 映射

5 服 `environment` 各增 `- SERVER_BIND_HOST=0.0.0.0`，`central-server` 的 `ports` 增 `- "60002:60002"`，生成器同源；其余 4 服端口映射、`command`、`volumes` 与 `NACOS_*` 注入不变。再生成以 `newline="\n"` 写出，SHALL 先读后写恢复 CRLF。

### D3 · 验收走 compose 原生形态

`docker compose config` / `up -d` / `ps` / `logs` / `down`，以 `Failed to connect to` 归零、从其它服务容器 TCP 探测 `host.docker.internal:60002` 成功、central 容器内 60002 绑全地址为互联验收；Nacos 实例列表与端口断言沿用既有口径。实测 Log4j2 的 INFO 业务日志在 exec jar 的 console 输出中不稳定（`Successfully connected to` 0 命中），故 SHALL NOT 以 INFO 日志条数作为唯一验收载体。

## Risks / Trade-offs

- [绑 0.0.0.0 后本机 ALL_IN_ONE 形态是否受影响] → 覆盖只在容器环境变量存在时生效，未注入时回落 `127.0.0.1`，须由语义锁测试锁定。
- [60002 映射与 60001 同服不冲突] → 端口两两互异，由 `ServerConfig.xml` 既有口径保证。
- [与 4 个活动 delta 并存] → 归档顺序按依赖关系处理，本 change 只登记不实施。

## Migration Plan

1. 实证绑定地址读取链并定稿 D1。
2. 改启动壳 / `ServerConfigXml`、compose 与生成器，重建 `-exec.jar`；本机跑 `check_all.py` 与定向测试。
3. 同步虚拟机，`docker compose config` / `up -d` 验收互联日志与 5 端口，`docker compose down` 精确清理。
4. 勾选 tasks、同步 delta spec 到主 spec 后归档。
