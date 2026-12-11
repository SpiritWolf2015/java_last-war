# Tasks（compose 原生形态 Nacos 连通性）

> 本 change 由 `add-container-sqlite-data-volume` 的 4.3 风险应对登记；D1 实证后定稿为「`NACOS_SERVER_ADDR` 覆盖 + Nacos 纳入 compose 网络」，artifacts 已按实证结论修订。
> 仅本地 commit，SHALL NOT `git push`；所有 `mvn` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 方案定稿

- [x] 1.1 【N2.1】实证 `spring.cloud.nacos.discovery.server-addr` 的覆盖入口（`ServerConfigXml.textConfig` / `common/compat/Environment.java` 是否参与），定稿 D1 的网络与地址方案；记录全库 grep 与结论。 — 证据 [N2.1]：`ServerConfigXml.textConfig`（:48-51）只读 `ServerConfig.getValues()` 快照；`CfgXml.loadRoot`（:27-46）用 `Thread.currentThread().getContextClassLoader().getResourceAsStream(path)` 定位 classpath；全库 `Environment` 仅 `NacosServiceDiscovery` 用于 `supportsAllInOneMode`（:208），不参与配置键取值；`java -jar` 的 classpath 只由 manifest 决定，compose `environment` / 挂载外部 XML 均无法覆盖 ⇒ **无已实现的覆盖入口**。D1 定稿：`ServerConfigXml.nacosServerAddr()` 单点覆盖 + compose `nacos` 服务与 5 服 `NACOS_SERVER_ADDR=nacos:8848`；proposal / spec / design / tasks 按实证结论同步修订。

## 2. 实施

- [x] 2.1 【N1.1】【N2.1】按 D1 定稿实施：① `ServerConfigXml` 增 `nacosServerAddr(ServerConfig)`（`Environment` 读 `NACOS_SERVER_ADDR`，空则回落 `textConfig`），`NacosServiceRegistry.configure` 与 `NacosServiceDiscovery.configure` 改为调用它并补语义锁测试；② `scripts/docker/docker-compose.yml` 新增 `nacos` 服务（standalone，8848/9848，healthcheck）与 5 服 `environment: NACOS_SERVER_ADDR=nacos:8848`、`depends_on: condition: service_healthy`；不改 5 服端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷与其它服务 `volumes`，SHALL NOT 用 `network_mode: host`。 — 证据 [N1.1][N2.1]：`ServerConfigXml` 新增 `nacosServerAddr(ServerConfig)`（`Environment.getProperty("NACOS_SERVER_ADDR")` 非空优先、否则回落 `textConfig`），`NacosServiceRegistry.configure` / `NacosServiceDiscovery.configure` 各一处改为调用它；`ServerConfigXmlTest` 补 2 个语义锁用例并做真红（改坏覆盖后 `mvn -q -pl common -Dtest=ServerConfigXmlTest test` exit=1，恢复后 6 用例全绿）。compose 新增 `nacos` 服务（standalone、8848/9848、curl healthcheck），5 服注入 `NACOS_SERVER_ADDR=nacos:8848` 与 `depends_on: condition: service_healthy`；`git diff` 显示 5 服 ports/command/volumes 与 central 的 `../../data:/app/data` 均未变，无 `network_mode: host`。
- [x] 2.2 【N2.1】同步生成器 `scripts/docker/update_docker.py`，再生成后忽略行尾内容一致、恢复 CRLF、`git diff --check` 通过。 — 证据 [N2.1]：生成器 `docker_compose_content` 的 5 个服务段与末尾 `nacos` 段同源；`python scripts/docker/update_docker.py` exit=0，`Dockerfile` / `docker-compose.yml` 忽略行尾内容一致（`content_match(ignore_eol)=True`），恢复 CRLF（24/24、93/93），`git diff --check` exit=0。
- [x] 2.3 【N2.1】复核 `spring.cloud.nacos.discovery.enabled=false` 仍显式失败、`tcpReady=true` 与 `lastwar.nacos.wait-timeout-ms` 不变，`textConfig` 与其它配置键语义不变，SHALL NOT 引入静态兜底。 — 证据 [N2.1]：`ServerConfig.xml` 的 `lastwar.nacos.wait-timeout-ms=60000` / `nacos.service.register.ip=127.0.0.1` / `spring.cloud.nacos.discovery.enabled=true` 三行未改；`VirtualThreadNettyServer.java:311/316` 的 `IllegalStateException` 与 `:333` 的 `addMetadata("tcpReady", "true")` 未改，`NacosServiceRegistry.java:53` 的禁用态 `IllegalStateException` 未改；`ServerConfigXml.textConfig` 方法体未动，新方法只被两个 `configure` 调用；未新增静态地址分支或降级路径。

## 3. 本机回归

- [x] 3.1 【N2.1】重建 `-exec.jar`（`mvn clean install -DskipTests`）并跑定向测试；`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录退出码与 commit hash。 — 证据 [N2.1]：`mvn clean install -DskipTests` exit=0（9 项 reactor SUCCESS，7 个 `-exec.jar` 重建）；`mvn -pl common -Dtest=ServerConfigXmlTest test` exit=0、6 用例全绿；`python scripts/ci/check_all.py` exit=0、`===== ALL CHECKS PASSED =====`（[11/12] layer-hygiene scanned=1302 violations=0、[12/12] java-size scanned=1302 violations=0 stale=0）；`openspec validate --changes --specs` exit=0、177 passed / 0 failed。被测代码树 HEAD=`9791fc76` + 本 change 未提交改动。

## 4. 虚拟机 compose 验证

- [x] 4.1 【N1.1】重新同步到 `/srv/java_last-war`（含重建的 `-exec.jar`），`docker compose config` 核对 `nacos` 服务、5 服 `NACOS_SERVER_ADDR` 与健康条件，再由 compose 一并起 Nacos 与 5 服 `docker compose ... up -d`。 — 证据 [N1.1]：`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"` exit=0（27.670s）；`docker compose config` exit=0，6 服务同处 `docker_default`、5 服 `environment.NACOS_SERVER_ADDR=nacos:8848`、`depends_on.nacos.condition=service_healthy`，`nacos` 服务含 curl healthcheck 与 8848/9848；`docker compose ... build` exit=0（5 镜像重建以装入新 jar）；`up -d` exit=0，输出 `Container docker-nacos-1 Healthy` 后 5 服依次 Starting/Started。
- [x] 4.2 【N1.1】验证 31001 / 40001 / 50001 / 60001 / 7001 全部 LISTENING、`docker compose ps` 5 服 Up，5 服日志 SHALL NOT 命中 `Failed to register ... to Nacos`、`Client not connected`、`UnsupportedClassVersionError`、`NoClassDefFoundError`、`OutOfMemoryError`、`path to './data/dev.db'`。 — 证据 [N1.1]：`PORTS_READY after=1x2s`，`ss -lntp` 5 个端口（IPv4/IPv6 docker-proxy）全部 LISTEN；`docker compose ps` 6 容器 Up（`docker-nacos-1 Up 34 seconds (healthy)`）；5 服日志 `[N1.1]` 专项扫描上述 6 类模式均 `forbidden_hits=0`；Nacos API `/nacos/v1/ns/instance/list?serviceName=central-server` 返回 `central-server-127.0.0.1-60001`、`healthy=true`、metadata `tcpReady=true` / `serverType=CENTRAL_SERVER`，实证注册成功。已知限制：另有 21 条 `Failed to connect to xxx at 127.0.0.1:<port>` 属跨容器实例互联（`nacos.service.register.ip=127.0.0.1`），已记入 design Risks，SHALL 由后续 change 处理。
- [x] 4.3 【N1.1】`docker compose ... down` 一并清理 5 服与 `nacos` 服务，复核端口释放与内存恢复；SHALL NOT 批量 kill 进程。 — 证据 [N1.1]：`docker compose ... down` exit=0，6 容器 Removed、`Network docker_default Removed`；`docker ps -a | grep '^docker-'` 为 `NO_PROJECT_CONTAINERS`，`ss -lntp` 端口扫描 `NO_PORTS`；`free -h` free 1.9Gi、available 6.1Gi；宿主机上无关的 `elated_cerf` / `warsmashmodengine-*` 容器未触碰，未执行批量 kill。

## 5. 收尾

- [x] 5.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。 — 证据：本轮改动为 `common` 的 Nacos 地址配置读取补齐环境变量覆盖、测试与 compose 编排，未搬运 C++ 原件逻辑、未引用 `cpp_lastwar` 行号、未改 proto / 线格式 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0，4 passed / 0 failed；`openspec validate --changes --specs` 177 passed / 0 failed；`git diff --check` exit=0。本轮不归档，change 保持活动。
- [x] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `16218c91`（10 files changed, 180 insertions(+), 32 deletions(-)），含 4 个 `common` Java 文件、2 个部署文件与 4 份 change artifacts；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| N1.1 | 5 服注册成功并监听 | 2.1、4.1、4.2、4.3 | `ss -lntp` / `docker compose ps` / `docker compose logs` 扫描 `[N1.1]` |
| N2.1 | 无兜底与回归不变 | 1.1、2.2、2.3、3.1 | `check_all.py` 12 步、`openspec validate`、生成器一致性 `[N2.1]` |
