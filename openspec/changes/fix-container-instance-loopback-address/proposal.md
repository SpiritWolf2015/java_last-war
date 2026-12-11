# Proposal

## Why

`fix-compose-nacos-connectivity` 之后 compose 形态已能起齐 6 容器与 5 端口，但 Nacos 实例列表仍是 `central-server-127.0.0.1-60001`（`ip=127.0.0.1`、`tcpReady=true`），5 服日志共 21 条 `Failed to connect to xxx server at 127.0.0.1:<port>`，跨容器互联实际不通。根因是回环地址被两处消费：`common/src/main/resources/ServerConfig.xml:47` 的 `nacos.service.register.ip=127.0.0.1`，由 `VirtualThreadNettyServer.configure` 经 `registerToNacos` 作为注册实例 IP（`ServiceInstance.setHost`），又由 `NacosServiceDiscovery.configure` 经 `convertToServiceInstance` 在 `shouldOverrideInstanceHost()`（默认 `dev-all-in-one`）成立时把**所有**发现的实例 host 覆盖成该值；`NacosAwareConnector` 再用 `instance.getHost()` 构造 `ServerConnectionManager` 的连接配置。容器网络里 `127.0.0.1` 指向自身，注册端与发现端同时落到 loopback。实测（`nacos/nacos-server:v2.5.2`）Nacos 接受 hostname 形式的 `instance.ip`，可用跨容器可解析地址替换回环地址。

## What Changes

- `ServerConfigXml` 增加单点实例方法 `nacosRegisterIp(ServerConfig)`：用 `common/compat/Environment` 读 `NACOS_REGISTER_IP`，非空则覆盖，否则回落 `textConfig(config, "nacos.service.register.ip", "127.0.0.1")`；`VirtualThreadNettyServer.configure` 与 `NacosServiceDiscovery.configure` 改为调用它。未配置环境变量时本机 ALL_IN_ONE 形态完全不变，发现端的覆盖语义也保持不变。
- compose 的 5 服注入 `NACOS_REGISTER_IP=host.docker.internal` 与 `extra_hosts: host.docker.internal:host-gateway`（Linux Docker 上把该名字解析到宿主机网关，配合既有 `0.0.0.0:<port>-><port>` 端口映射实现跨容器可达），生成器 `scripts/docker/update_docker.py` 同源。
- 不改 `ServerConfig.xml`、`--mode=ALL_IN_ONE`、5 服端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷、`NACOS_SERVER_ADDR` 与 `depends_on` 健康条件；SHALL NOT 增加静态地址兜底、缩短等待或静默降级，SHALL NOT 用 `network_mode: host` 伪装直连。

## Capabilities

### New Capabilities
- `container-instance-address`：容器形态下注册实例 IP 的可达性、覆盖入口单一来源与跨容器互联无回环失败的契约。

### Modified Capabilities
（无；`container-nacos-connectivity` 等仍为活动 change 的 delta，尚未归档成主 spec）

## Impact

- 代码面：`common` 的 `ServerConfigXml` / `VirtualThreadNettyServer` / `NacosServiceDiscovery` 与一份语义锁测试；`scripts/docker/docker-compose.yml` 与生成器。不改配置 XML 默认值。
- 验证面：重建 `-exec.jar` 后虚拟机 `docker compose config` / `up -d`，断言 Nacos 实例列表 ip 非回环、5 服日志 `Failed to connect to` 与版本类 / 依赖缺失 / OOM / SQLite 路径错误均为 0、5 端口 LISTENING、`docker compose down` 端口释放；本机 `python scripts/ci/check_all.py` 12 步、定向测试与 `openspec validate --changes --specs`。
- `git push` 由用户手动执行，本 change 只做本地 commit。
