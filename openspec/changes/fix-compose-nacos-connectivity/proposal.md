# Proposal

## Why

`add-container-sqlite-data-volume` 在 Debian12 虚拟机按 D4 以 `docker compose up -d`（bridge 网络 + 端口映射）验收时，5 个容器创建并 Started 后全部 `Exited (1)`，端口无 LISTENING。日志统一为 `Failed to register XxxServer to Nacos` → `NacosException: Client not connected, current status:STARTING`（`VirtualThreadNettyServer.registerToNacos`）。根因是配置口径而非 SQLite 修复：`common/src/main/resources/ServerConfig.xml` 的 `spring.cloud.nacos.discovery.server-addr` 固定 `127.0.0.1:8848`，由 `NacosServiceRegistry` / `NacosServiceDiscovery` 经 `ServerConfigXml.textConfig` 只读 XML 快照取得；compose 未注入环境变量、也未把独立 `nacos/nacos-server:v2.5.2` 容器接入 `docker_default` 网络，bridge 下容器内 `127.0.0.1` 指向自身，注册必然失败。此前手工 `docker run --network host` 能起齐 5 服，正是因为 loopback 指向宿主机 Nacos；D4 明确 SHALL NOT 静默改回 host network，故本问题另开 change 登记。

## What Changes

- 补齐 `NACOS_SERVER_ADDR` 环境变量覆盖入口：在 `ServerConfigXml` 增加单点方法，`NacosServiceRegistry` / `NacosServiceDiscovery` 的 `configure` 改为调用它；`textConfig` 泛用语义与 `ServerConfig.xml` 的默认值均不变，本机 ALL_IN_ONE 形态不受影响。
- compose 新增 `nacos` 服务（standalone，8848/9848）并与 5 服同处 `docker_default`；5 服注入 `NACOS_SERVER_ADDR=nacos:8848`，以 `depends_on` 的健康条件保证注册前 Nacos 就绪。SHALL NOT 依赖 `127.0.0.1` 落到容器自身，SHALL NOT 用 `network_mode: host` 或转发伪装 loopback。
- 保持 Nacos-only 强制架构：SHALL NOT 增加静态 host/port 兜底、缩短等待或静默降级；`spring.cloud.nacos.discovery.enabled=false` 仍须显式失败。
- 同步生成器 `scripts/docker/update_docker.py`，使再生成不回退；不改 5 服端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷与其它服务的 `volumes`。

## Capabilities

### New Capabilities
- `container-nacos-connectivity`：compose 原生网络形态下 5 服注册 Nacos 并起齐端口的契约。

### Modified Capabilities
（无；`container-sqlite-data-volume` 与 `linux-container-deployment` 仍为活动 change 的 delta，尚未归档成主 spec）

## Impact

- 代码面：`common` 的 `ServerConfigXml` / `NacosServiceRegistry` / `NacosServiceDiscovery` 与一份语义锁测试；`scripts/docker/docker-compose.yml` 与生成器 `update_docker.py`；不改 `ServerConfig.xml`、端口映射与 `command`。
- 验证面：重建 `-exec.jar` 后虚拟机 `docker compose config` / `up -d`，5 端口 LISTENING、5 服日志无 `Failed to register ... to Nacos` 与 `Client not connected`、`docker compose down` 端口释放；本机 `python scripts/ci/check_all.py` 12 步、定向测试与 `openspec validate --changes --specs`。
- `git push` 由用户手动执行，本 change 只做本地 commit。
