# container-instance-address Specification

## Purpose

保证 compose 原生形态下注册到 Nacos 的实例地址与发现端解析出的连接地址都是跨容器可达的，不再落到容器自身的 127.0.0.1，同时不破坏本机 ALL_IN_ONE 形态与 Nacos-only 强制架构。

## Requirements

### Requirement: 注册实例 IP SHALL 支持环境变量覆盖且保持单一来源

`nacos.service.register.ip` 的读取 SHALL 收敛到 `ServerConfigXml` 的单点方法，`NACOS_REGISTER_IP` 非空时 SHALL 覆盖该值，未配置时 SHALL 回落 `ServerConfig.xml` 的 `127.0.0.1`；注册端与发现端 SHALL 共用同一取值，`textConfig` 与其它配置键语义 SHALL 保持不变。

#### Scenario: 覆盖入口与回落（A1.1）
- **WHEN** 检查 `ServerConfigXml.nacosRegisterIp` 与两个 `configure` 调用点，并跑定向语义锁测试
- **THEN** `NACOS_REGISTER_IP` 存在时 SHALL 返回该值，不存在时 SHALL 返回 `127.0.0.1`
- **AND THEN** 全库 `nacos.service.register.ip` 的读取 SHALL 只剩 `ServerConfigXml` 一处，本机 ALL_IN_ONE 的注册行为 SHALL NOT 改变

### Requirement: compose SHALL 注入跨容器可达地址

compose 的 5 服 SHALL 注入 `NACOS_REGISTER_IP=host.docker.internal` 并以 `extra_hosts` 提供 `host-gateway` 解析，生成器再生成 SHALL NOT 回退；SHALL NOT 改 `ServerConfig.xml`、端口映射、`command` 与既有 `NACOS_SERVER_ADDR` / `depends_on` 口径。

#### Scenario: 挂载口径与生成器同源（A2.1）
- **WHEN** 执行 `docker compose -f scripts/docker/docker-compose.yml config` 并运行生成器
- **THEN** 5 服 `environment.NACOS_REGISTER_IP` SHALL 均为 `host.docker.internal` 且含 `extra_hosts` 的 `host-gateway` 条目
- **AND THEN** 再生成后忽略行尾内容 SHALL 一致，三个部署文件 SHALL 保持 CRLF

### Requirement: compose 形态 SHALL 无回环地址互联失败

配合 compose 的 `nacos` 服务，`docker compose up -d` 启动的 5 服 SHALL 注册非回环实例地址，发现端解析出的连接地址 SHALL 为跨容器可达地址，日志 SHALL NOT 出现指向 `127.0.0.1` 的互联失败与版本类 / 依赖缺失 / OOM / SQLite 路径错误。

#### Scenario: 实例地址与互联（A3.1）
- **WHEN** 在具备 Docker 的 Linux 主机上 `docker compose up -d` 并等待编排完成
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 LISTENING，Nacos 实例列表的 `ip` SHALL NOT 为 `127.0.0.1`
- **AND THEN** 5 服日志 SHALL NOT 命中 `Failed to connect to ... at 127.0.0.1:`、`UnsupportedClassVersionError`、`NoClassDefFoundError`、`OutOfMemoryError`、`path to './data/dev.db'`、`Failed to register ... to Nacos`，按服务名精确 `docker compose down` 后端口 SHALL 全部释放

### Requirement: Nacos-only 架构与全量回归 SHALL 不变

修复 SHALL NOT 增加静态 host/port 兜底、禁用 Nacos 或静默降级；`spring.cloud.nacos.discovery.enabled=false` 仍 SHALL 显式失败，`tcpReady=true` 与 `lastwar.nacos.wait-timeout-ms` SHALL 保持不变。

#### Scenario: 无兜底与回归不变（A4.1）
- **WHEN** 检查修复后的配置读取链并跑全套规则门禁
- **THEN** `python scripts/ci/check_all.py` 12 步与 `openspec validate --changes --specs` SHALL 全绿，且两种线格式与协议契约 SHALL NOT 改变
