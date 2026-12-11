# Proposal

## Why

`fix-container-instance-loopback-address` 把注册实例地址从 `127.0.0.1` 换成 `host.docker.internal` 后，指向回环地址的互联错误已归零，但 5 服日志仍有 `Failed to connect to central server at host.docker.internal:60002`（实测 5 条且随重连增长），`Successfully connected to` 为 0。实证：Nacos 服务列表含第 6 个服务 `central-server-gs`，实例为 `central-server-gs-host.docker.internal-60002`（`ip=host.docker.internal`、`port=60002`、`tcpReady=true`）；`common/src/main/resources/ServerConfig.xml:13` 的 `central.server.gs-port=60002`；`docker-central-server-1` 的 `/proc/net/tcp` 显示 60001/60002 均绑 `FFFF00000100007F`（::ffff:127.0.0.1），而 compose 只映射了 `60001:60001`。因此从宿主机网关到达容器 IP:60002 时既无端口映射、容器内也只监听 loopback。这是「监听地址绑定 + 端口映射」问题，与注册回环地址分属两个层次，另开 change 登记。

## What Changes

- `ServerConfigXml` 增单点 `serverBindHost(ServerConfig, String key)`：用 `Environment` 读 `SERVER_BIND_HOST`，非空则覆盖，否则回落 `textConfig(config, key, "127.0.0.1")`；5 个启动壳各一处改为调用它（central 的 60001 / 60002 共用同一 `host`），与 `NACOS_SERVER_ADDR` / `NACOS_REGISTER_IP` 同范式，SHALL NOT 直接改 `ServerConfig.xml` 的默认值而破坏本机 ALL_IN_ONE。
- compose 的 5 服注入 `SERVER_BIND_HOST=0.0.0.0`（其它 4 服同样需从宿主机网关被访问），`central-server` 补 `60002:60002` 端口映射，生成器 `scripts/docker/update_docker.py` 同源；不改其它 4 服端口映射、`command`、`-exec.jar` 清单、`NACOS_*` 环境变量与 SQLite 数据卷。
- 保持 Nacos-only 强制架构，SHALL NOT 加静态地址兜底或缩短等待。

## Capabilities

### New Capabilities
- `container-gs-port-reachability`：compose 形态下 `central-server-gs` 的 60002 监听可达性与跨服互联无失败的契约。

### Modified Capabilities
（无；相关能力仍为活动 change 的 delta，尚未归档成主 spec）

## Impact

- 代码面：各服启动壳的绑定地址读取链、`ServerConfigXml`（若需单点覆盖方法）、`scripts/docker/docker-compose.yml` 与生成器；需重建 `-exec.jar`。
- 验证面：虚拟机 `docker compose config` / `up -d` 后 `Successfully connected to` 非零、`Failed to connect to` 归零、5 端口 LISTENING、`docker compose down` 端口释放；本机 `python scripts/ci/check_all.py` 12 步与 `openspec validate --changes --specs`。
- 本 change 只登记方案，实施留待后续轮次；`git push` 由用户手动执行。
