# Tasks（跨容器注册回环地址）

> 承接 `fix-compose-nacos-connectivity` design Risks 中登记的实例互联限制。
> 仅本地 commit，SHALL NOT `git push`；所有 `mvn` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 方案定稿

- [x] 1.1 【A3.1】实证回环地址链路与 Nacos 对 hostname 形式 `instance.ip` 的接受度，定稿 D1；记录全库 grep 与探测结果。 — 证据 [A3.1]：`ServerConfig.xml:47` 的 `nacos.service.register.ip=127.0.0.1` 被 `VirtualThreadNettyServer.configure:105`（→ `registerToNacos:321`）与 `NacosServiceDiscovery.configure:79`（→ `convertToServiceInstance:221` 的 all-in-one 覆盖）两处消费，`NacosAwareConnector:236` 用实例 host 构造连接配置；独立 Nacos standalone 上注册 `ip=host.docker.internal` 返回 `ok` 且列表保真，故 D1 定为「`NACOS_REGISTER_IP` 覆盖 + `host.docker.internal` / `extra_hosts`」。

## 2. 实施

- [x] 2.1 【A1.1】`ServerConfigXml` 增 `nacosRegisterIp(ServerConfig)`（`Environment` 读 `NACOS_REGISTER_IP`，空则回落 `textConfig`），`VirtualThreadNettyServer.configure` 与 `NacosServiceDiscovery.configure` 改为调用它并补语义锁测试；`convertToServiceInstance` 的覆盖判定不变。 — 证据 [A1.1]：`ServerConfigXml.java:85` 为全库生产代码唯一读取 `nacos.service.register.ip` 处，两个 `configure` 各一处改为 `xml.nacosRegisterIp(config)`；`convertToServiceInstance` / `shouldOverrideInstanceHost` 未改；`ServerConfigXmlTest` 补 `nacosRegisterIpUsesEnvironmentOverride` / `nacosRegisterIpFallsBackToXmlValueWhenNoOverride` 两例，8 用例全绿，真红（改坏覆盖）exit=1、恢复后 8 用例全绿。
- [x] 2.2 【A2.1】`scripts/docker/docker-compose.yml` 的 5 服注入 `NACOS_REGISTER_IP=host.docker.internal` 与 `extra_hosts: host.docker.internal:host-gateway`，同步生成器；再生成后忽略行尾内容一致、恢复 CRLF、`git diff --check` 通过。 — 证据 [A2.1]：`docker-compose.yml` 5 服各增 3 行（environment 第二条 + `extra_hosts` 两条），生成器 `docker_compose_content` 同源；`python scripts/docker/update_docker.py` exit=0，`Dockerfile` / `docker-compose.yml` 忽略行尾内容一致（`content_match(ignore_eol)=True`），CRLF 保持 24/24、108/108；`git diff --check` exit=0。
- [x] 2.3 【A4.1】复核 `spring.cloud.nacos.discovery.enabled=false` 仍显式失败、`tcpReady=true` 与 `lastwar.nacos.wait-timeout-ms` 不变，`textConfig` 与其它配置键语义不变，SHALL NOT 引入静态兜底或 Java 侧硬编码地址。 — 证据 [A4.1]：`ServerConfig.xml` 三行（60000 / 127.0.0.1 / enabled=true）未改；`VirtualThreadNettyServer.java:311/316` 的 `IllegalStateException` 与 `:333` 的 `addMetadata("tcpReady", "true")` 未改；`ServerConfigXml.textConfig` 方法体未动，新方法只被两个 `configure` 调用；生产 Java 代码 grep `host.docker.internal` 零命中（仅语义锁测试用其作为夹具值）；未新增静态地址分支或降级路径。

## 3. 本机回归

- [x] 3.1 【A4.1】重建 `-exec.jar`（`mvn clean install -DskipTests`）并跑定向测试（含语义锁真红）；`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录退出码与 commit hash。 — 证据 [A4.1]：`mvn clean install -DskipTests` exit=0（9 项 reactor SUCCESS，7 个 `-exec.jar` 重建）；`mvn -pl common -Dtest=ServerConfigXmlTest test` exit=0、8 用例全绿，真红 exit=1 后恢复再绿；`python scripts/ci/check_all.py` exit=0、`===== ALL CHECKS PASSED =====`（[11/12] layer-hygiene scanned=1302 violations=0、[12/12] java-size scanned=1302 violations=0 stale=0）；`openspec validate --changes --specs` exit=0、178 passed / 0 failed。被测代码树 HEAD=`d77ed27c` + 本 change 未提交改动。

## 4. 虚拟机 compose 验证

- [x] 4.1 【A2.1】【A3.1】重新同步到 `/srv/java_last-war`（含重建的 `-exec.jar`），`docker compose config` 核对 5 服 `NACOS_REGISTER_IP` 与 `extra_hosts`，`docker compose ... build` 后 `up -d`。 — 证据 [A2.1]：`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"` exit=0（20.302s）；`docker compose config` 中 `NACOS_REGISTER_IP: host.docker.internal` 5 处、`extra_hosts: host.docker.internal=host-gateway` 5 处，`NACOS_SERVER_ADDR: nacos:8848` 5 处、`condition: service_healthy` 5 处均未被改动。证据 [A3.1]：`docker compose ... build` exit=0（5 镜像重建）、`up -d` exit=0，`docker-nacos-1 Healthy` 后 5 服依次 Started。
- [x] 4.2 【A3.1】验证 31001 / 40001 / 50001 / 60001 / 7001 全部 LISTENING、6 容器 Up，Nacos API 实例列表 `ip` 非 `127.0.0.1`，5 服日志 SHALL NOT 命中回环地址互联失败与版本类 / 依赖缺失 / OOM / SQLite 路径错误 / 注册失败；记录扫描输出。 — 证据 [A3.1]：`PORTS_READY after=1x2s`，`ss -lntp` 5 端口（IPv4/IPv6 docker-proxy）全 LISTEN；`docker compose ps` 6 容器 Up（nacos healthy）；Nacos API 逐个查询 5 服实例 `ip` 全为 `host.docker.internal`，`central-server-gs` 实例亦为 `host.docker.internal:60002`、`tcpReady=true`；日志分类 `Failed to connect to ... at 127.0.0.1:` **0 命中**（修复前 21 条），`UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError` / `path to './data/dev.db'` / `Failed to register ... to Nacos` / `Client not connected` 均 0 命中。**显式留白**：仅剩 5 条 `Failed to connect to central server at host.docker.internal:60002`（`172.17.0.1:60002`），实测 `central` 容器内 60001/60002 绑 `::ffff:127.0.0.1` 且 compose 无 60002 映射，属监听绑定 + 端口映射问题，已另开 change `fix-container-gs-port-reachability`（4/4 artifacts，`openspec validate` 179 passed / 0 failed）并记入 design Risks；spec A3.1 已按「回环地址」精确口径修订，SHALL NOT 在本轮静默扩张端口映射。
- [x] 4.3 【A3.1】`docker compose ... down` 一并清理 6 容器与网络，复核端口释放与内存恢复；SHALL NOT 批量 kill 进程。 — 证据 [A3.1]：`docker compose ... down` exit=0，6 容器 Removed、`Network docker_default Removed`；`docker ps -a | grep -E '^(docker-|lw-nacos)'` 为 `NO_PROJECT_CONTAINERS`，`ss -lntp` 端口扫描 `NO_PORTS`；`free -h` free 2.1Gi、available 7.1Gi；宿主机无关容器未触碰，未执行批量 kill。

## 5. 收尾

- [x] 5.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。 — 证据：本轮改动为 `common` 的注册 IP 配置读取补齐环境变量覆盖、测试与 compose 编排，未搬运 C++ 原件逻辑、未引用 `cpp_lastwar` 行号、未改 proto / 线格式 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0，6 passed / 0 failed；`openspec validate --changes --specs` 179 passed / 0 failed；`git diff --check` exit=0。本轮不归档，change 保持活动。
- [x] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `02c893be`（18 files changed, 391 insertions(+), 2 deletions(-)），含 4 个 `common` Java 文件、2 个部署文件与 `fix-container-instance-loopback-address/`、`fix-container-gs-port-reachability/` 两个 change 目录；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| A1.1 | 覆盖入口与回落 | 2.1、3.1 | `ServerConfigXml` 语义锁测试与真红验证 `[A1.1]` |
| A2.1 | 挂载口径与生成器同源 | 2.2、4.1 | `docker compose config` 与生成器一致性 `[A2.1]` |
| A3.1 | 实例地址与互联 | 1.1、4.1、4.2、4.3 | Nacos API 实例列表、`ss -lntp`、`docker compose ps` / `logs` 扫描 `[A3.1]` |
| A4.1 | 无兜底与回归不变 | 2.3、3.1 | `check_all.py` 12 步、`openspec validate`、`git diff --check` `[A4.1]` |
