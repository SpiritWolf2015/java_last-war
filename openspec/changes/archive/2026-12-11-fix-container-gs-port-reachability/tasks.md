# Tasks（compose 形态 GS 端口可达性）

> 由 `fix-container-instance-loopback-address` 的 4.2 显式留白登记；D1 实证后定稿为「`SERVER_BIND_HOST` 覆盖 + central 补 60002 映射」，artifacts 已按实证结论修订。
> 仅本地 commit，SHALL NOT `git push`；所有 `mvn` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 方案定稿

- [x] 1.1 【G1.1】全库实证 5 个启动壳的 `VirtualThreadNettyServer.configure` 调用点与 `*.server.host` 读取链，定稿 D1 的绑定地址覆盖方案；记录 grep 与结论。 — 证据 [G1.1]：生产读取点恰 5 处——`BalanceRuntimeBootstrap:129` / `GateRuntimeBootstrap:153` / `CentralRuntimeBootstrap:324` / `LoginRuntimeBootstrap:122` / `SceneRuntimeBootstrap:135`，均为 `configXml.textConfig(config, "<module>.server.host", "127.0.0.1")`，随后把 `host` 传给 `nettyServer.configure(config, port, host, ...)`；`CentralRuntimeBootstrap:328/331` 的主端口 60001 与 gs 端口 60002 两个 server 共用同一个 `host` 变量，改一处即覆盖两者；`VirtualThreadNettyServer.getNettyHost()` 返回 `serverHost`，`bootstrap.bind(getNettyHost(), port)`（:288）。`SceneRuntimeWiringTest:115` 只构造配置快照、不断言源码文本，不受影响。D1 定稿：`ServerConfigXml.serverBindHost(config, key)` 单点覆盖 + 5 处收敛调用 + 5 服注入 `SERVER_BIND_HOST=0.0.0.0` + central 补 60002 映射。

## 2. 实施

- [x] 2.1 【G1.1】`ServerConfigXml` 增 `serverBindHost(ServerConfig, String key)`（`Environment` 读 `SERVER_BIND_HOST`，空则回落 `textConfig(config, key, "127.0.0.1")`），5 个启动壳各一处改为调用它；补语义锁测试与真红验证。 — 证据 [G1.1]：`ServerConfigXml.java:98` 为唯一方法定义；5 个启动壳 `*.server.host` 生产读取点全部收敛为 `configXml.serverBindHost(config, "<module>.server.host")`（balance:129 / gate:153 / central:324 / login:122 / scene:135），`textConfig` 与其它配置键不变；`ServerConfigXmlTest` 补 `serverBindHostUsesEnvironmentOverride` / `serverBindHostFallsBackToXmlValueWhenNoOverride`，10 用例全绿，真红（改坏覆盖）exit=1、恢复后 10 用例全绿。
- [x] 2.2 【G2.1】`scripts/docker/docker-compose.yml` 的 5 服注入 `- SERVER_BIND_HOST=0.0.0.0`，`central-server` 补 `- "60002:60002"`，同步生成器；再生成后忽略行尾内容一致、恢复 CRLF、`git diff --check` 通过。 — 证据 [G2.1]：`docker-compose.yml` 5 服各增 environment 第三条，`central-server` 的 `ports` 增 `- "60002:60002"`（:67），生成器同源；`python scripts/docker/update_docker.py` exit=0，`Dockerfile` / `docker-compose.yml` 忽略行尾内容一致（`content_match(ignore_eol)=True`），CRLF 保持 24/24、114/114；`git diff --check` exit=0。
- [x] 2.3 【G3.1】复核 `NACOS_*` 注入、SQLite 数据卷、其它 4 服端口映射与 `command` 不变，SHALL NOT 引入静态兜底或 Java 侧硬编码地址。 — 证据 [G3.1]：`docker-compose.yml` 计数 `NACOS_SERVER_ADDR=nacos:8848` 5、`NACOS_REGISTER_IP=host.docker.internal` 5、`host.docker.internal:host-gateway` 5、`../../data:/app/data` 1、`60002:60002` 1；其它 4 服 `ports` 与 5 服 `command` 未出现在 `git diff` 中；生产 Java 代码 grep `"0.0.0.0"` 零命中（`0.0.0.0` 仅由 compose 注入），未新增静态地址分支或降级路径。

## 3. 本机回归

- [x] 3.1 【G3.1】重建 `-exec.jar`（`mvn clean install -DskipTests`）并跑定向测试；`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录退出码与 commit hash。 — 证据 [G3.1]：`mvn clean install -DskipTests` exit=0（9 项 reactor SUCCESS，7 个 `-exec.jar` 重建）；`mvn -pl common -Dtest=ServerConfigXmlTest test` exit=0、10 用例全绿，真红 exit=1 后恢复再绿；`python scripts/ci/check_all.py` exit=0、`===== ALL CHECKS PASSED =====`（[11/12] layer-hygiene scanned=1302 violations=0、[12/12] java-size scanned=1302 violations=0 stale=0）；`openspec validate --changes --specs` exit=0、179 passed / 0 failed。被测代码树 HEAD=`064c06b5` + 本 change 未提交改动。

## 4. 虚拟机 compose 验证

- [x] 4.1 【G2.1】【G3.1】重新同步到 `/srv/java_last-war`（含重建的 `-exec.jar`），`docker compose config` 核对 60002 映射，`docker compose ... build` 后 `up -d`。 — 证据 [G2.1]：`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"` exit=0（15.595s）；`docker compose config` 中 `SERVER_BIND_HOST: 0.0.0.0` 5 处、`target: 60002` / `published: "60002"` 1 处，central 段 `NACOS_REGISTER_IP` 仍在。证据 [G3.1]：`docker compose ... build` exit=0（5 镜像重建）、`up -d` exit=0，`docker-nacos-1 Healthy` 后 5 服依次 Started。
- [x] 4.2 【G3.1】验证 6 个端口 LISTENING、6 容器 Up，日志 `Failed to connect to` 归零，从其它服务容器 TCP 探测 `host.docker.internal:60002` 成功且 central 容器内 60002 绑全地址，且版本类 / 依赖缺失 / OOM / SQLite 路径错误与注册失败均为 0。 — 证据 [G3.1]：`PORTS_READY after=1x2s`，`ss -lntp` 的 31001/40001/50001/60001/60002/7001 全 LISTEN（60002 首次出现）；`docker compose ps` 6 容器 Up（nacos healthy）；`Failed to connect to` **0 命中**（修复前 5 条 `host.docker.internal:60002`，再往前 21 条回环）；从 `docker-gate-server-1` 执行 `bash -c 'echo > /dev/tcp/host.docker.internal/60002'` 返回 `TCP_60002_OK`（60001 亦 `TCP_60001_OK`）；`docker-central-server-1` 的 `/proc/net/tcp6` LISTEN 项为 `00000000...:EA61` / `:EA62`（60001/60002 绑全地址，不再是 `FFFF00000100007F`）；5 服日志 `[G3.1]` 专项扫描 `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError` / `path to './data/dev.db'` / `Failed to register ... to Nacos` / `Client not connected` 均 `forbidden_hits=0`。说明：INFO 级 `Successfully connected to` 在 exec jar 的 console 输出中 0 命中，故按实证把验收载体改为 TCP 探测 + 绑定地址 + 失败日志归零，并同步修订 spec G3.1 / design D3 / 场景映射表。
- [x] 4.3 【G3.1】`docker compose ... down` 一并清理 6 容器与网络，复核端口释放与内存恢复；SHALL NOT 批量 kill 进程。 — 证据 [G3.1]：`docker compose ... down` exit=0，6 容器 Removed、`Network docker_default Removed`；`docker ps -a | grep -E '^(docker-|lw-nacos)'` 为 `NO_PROJECT_CONTAINERS`，`ss -lntp` 端口扫描 `NO_PORTS`；`free -h` free 2.1Gi、available 7.1Gi；宿主机无关容器未触碰，未执行批量 kill。

## 5. 收尾

- [x] 5.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。 — 证据：本轮改动为 `common` 的监听地址配置读取补齐环境变量覆盖、5 个启动壳调用点收敛、测试与 compose 编排，未搬运 C++ 原件逻辑、未引用 `cpp_lastwar` 行号、未改 proto / 线格式 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0，6 passed / 0 failed；`openspec validate --changes --specs` 179 passed / 0 failed；`git diff --check` exit=0。本轮不归档，change 保持活动。
- [x] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `b7e0a6b0`（13 files changed, 96 insertions(+), 27 deletions(-)），含 `common` 与 5 个启动壳、2 个部署文件与 4 份 change artifacts；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| G1.1 | 绑定地址覆盖与回落 | 1.1、2.1 | 启动壳 grep 结论与语义锁测试真红 `[G1.1]` |
| G2.1 | 端口映射与生成器同源 | 2.2、4.1 | `docker compose config` 与生成器一致性 `[G2.1]` |
| G3.1 | 互联成功与回归 | 2.3、3.1、4.1、4.2、4.3 | `docker compose logs` 扫描、`/dev/tcp` 探测、`/proc/net/tcp6`、`ss -lntp`、`check_all.py` 12 步 `[G3.1]` |
