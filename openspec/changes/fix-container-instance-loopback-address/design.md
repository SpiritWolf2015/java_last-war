# Design（跨容器注册回环地址）

## Context

实测证据（承接 `fix-compose-nacos-connectivity` 4.2，2026-12-11，Debian12 / Docker 29.5.3 / Compose v5.1.4）：

- `up -d` 后 6 容器 Up、5 端口 LISTENING、5 服日志 6 类禁用错误 0 命中，但跨容器互联仍失败：日志共 21 条 `Failed to connect to xxx server at 127.0.0.1:<port>`（`ServerConnectionManager.handleConnectResult`）。
- Nacos API 返回 `central-server-127.0.0.1-60001`、`ip=127.0.0.1`、`healthy=true`、metadata `tcpReady=true`。
- 回环地址链路（全库实证）：`ServerConfig.xml:47` 的 `nacos.service.register.ip=127.0.0.1` → ① `VirtualThreadNettyServer.configure:105` → `registerToNacos:321` 的 `ServiceInstance.setHost`；② `NacosServiceDiscovery.configure:79` → `convertToServiceInstance:221` 在 `shouldOverrideInstanceHost()`（`EnvironmentUtils.supportsAllInOneMode`，默认 `dev-all-in-one`）成立时把**所有**发现的实例 host 覆盖成该值 → `NacosAwareConnector:236` 用 `instance.getHost()` 构造 `ServerConnectionManager` 的连接 `ServerConfig`。两端同时落到容器自身 loopback。
- 决定性实证：独立 `nacos/nacos-server:v2.5.2` standalone 上 `POST /nacos/v1/ns/instance?serviceName=probe-service&ip=host.docker.internal&port=12345&ephemeral=true` 返回 `ok`，实例列表保真返回 `ip=host.docker.internal` ⇒ Nacos 接受 hostname 形式的 `instance.ip`，无需为每个容器预置静态 IP。

## Goals / Non-Goals

- Goals：compose 形态下注册实例地址与发现端连接地址跨容器可达；覆盖入口单一来源；本机 ALL_IN_ONE 不变；生成器同源。
- Non-Goals：不改 `ServerConfig.xml`、`--mode=ALL_IN_ONE`、5 服端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷、`NACOS_SERVER_ADDR` 与 `depends_on`；不新增静态兜底；不改回手工 host network；不改 `convertToServiceInstance` 的覆盖判定分支。

## Decisions

### D1 · `NACOS_REGISTER_IP` 覆盖 + `host.docker.internal`（定稿）

候选对比：
1. 各容器注册自身服务名（如 `gate-server`）并禁用发现端覆盖 → 需要给 `shouldOverrideInstanceHost()` 增加形态判定，且 `nacosRegisterIp` 会因每个容器不同而把发现的实例 host 错误覆盖成自己；改动面更大。
2. 自定义网络静态 IP + 逐容器注入 → 需要 subnet / `ipv4_address`，配置脆弱。
3. **`host.docker.internal`（选用）**：5 服统一注入 `NACOS_REGISTER_IP=host.docker.internal` 与 `extra_hosts: host.docker.internal:host-gateway`，注册端注册该名字，发现端仍按既有 all-in-one 覆盖语义把它作为连接 host，所有容器都能经宿主机网关 + 既有 `0.0.0.0:<port>-><port>` 端口映射到达目标。改动最小、与既有覆盖语义自洽、实测 Nacos 接受。

实现：`ServerConfigXml` 增 `nacosRegisterIp(ServerConfig)`（`Environment` 读 `NACOS_REGISTER_IP`，空则回落 `textConfig`），`VirtualThreadNettyServer.configure` 与 `NacosServiceDiscovery.configure` 收敛调用；与既有 `nacosServerAddr()` 同范式，补齐同一组环境变量口径。SHALL NOT 在 XML 里写死容器地址，SHALL NOT 在 Java 侧硬编码 `host.docker.internal`。

### D2 · 保持 Nacos 强制与覆盖语义

注册仍只在 TCP bind 成功后发生，元数据 `tcpReady=true` 不变；`convertToServiceInstance` 的覆盖判定不变（本机 ALL_IN_ONE 仍是 127.0.0.1 覆盖）；`spring.cloud.nacos.discovery.enabled=false` 仍显式抛 `IllegalStateException`。SHALL NOT 缩短 `lastwar.nacos.wait-timeout-ms` 或加静态 host/port 兜底。

### D3 · 生成器与行尾

`scripts/docker/update_docker.py` 与 `docker-compose.yml` 同源；再生成以 `newline="\n"` 写出，SHALL 先读后写恢复既有 CRLF，`git diff --check` 复核。

### D4 · 验收仍走 compose 原生形态

`docker compose config` / `up -d` / `ps` / `logs` / `down`，6 容器由 compose 一并管理；Nacos API 实例列表断言 `ip` 非回环；SHALL NOT 用手工 `docker run --network host` 或批量 kill 进程。

### D5 · Java 改动的最小面与门禁

只改 `common` 的 3 个文件（新增 1 个实例方法 + 2 处调用点收敛 + 语义锁测试），不新增契约、不引入 lambda / 匿名类 / 嵌套类 / switch；改后重建 `-exec.jar` 供虚拟机验证，本机跑 `check_all.py` 12 步与定向测试。

## Risks / Trade-offs

- [`central-server-gs` 的 60002 端口仍不可达（**本轮显式留白**）] → 实测修复后 5 服日志仅剩 5 条 `Failed to connect to central server at host.docker.internal:60002`，指向 `127.0.0.1` 的互联错误已归零；根因是 `ServerConfig.xml:13` 的 `central.server.gs-port=60002` 在容器内绑 `127.0.0.1:60002`（`/proc/net/tcp` 的 `FFFF00000100007F:EA62`）且 compose 未映射 60002，属「监听地址绑定 + 端口映射」而非注册回环地址。已另开 change `fix-container-gs-port-reachability` 登记，SHALL NOT 在本轮静默扩张端口映射与启动壳绑定地址。
- [`host.docker.internal` 在 Linux 需 `extra_hosts` 的 `host-gateway`] → 由 compose 显式注入，实测 Debian12 / Docker 29 可用；`docker compose config` 断言该条目存在。
- [经宿主机端口映射绕行，不是纯 `docker_default` 网络内直连] → 属显式取舍，换来零 Java 侧形态判定与零静态 IP 配置；以实际互联日志为验收。
- [Nacos 服务端对 hostname 实例的检查] → 已实测注册与列表均正常；ephemeral 实例靠客户端心跳保活。
- [与 3 个活动 delta 并存] → 归档顺序按依赖关系处理，本 change 只实施不归档。

## Migration Plan

1. 实证 Nacos 对 hostname 形式 `instance.ip` 的接受度并定稿 D1（已完成）。
2. 改 `ServerConfigXml` / 两个消费点、compose 与生成器，重建 `-exec.jar`；本机跑 `check_all.py`、`openspec validate --changes --specs` 与定向测试。
3. 同步虚拟机，`docker compose config` / `up -d` 验收实例地址、互联日志与 5 端口，`docker compose down` 精确清理。
4. 勾选 tasks、同步 delta spec 到主 spec 后归档（归档由后续轮次决定）。
