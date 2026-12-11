# Tasks（compose 原生形态 Nacos 连通性）

> 本 change 由 `add-container-sqlite-data-volume` 的 4.3 风险应对登记，**只登记不实施**，任务留待后续轮次。
> 仅本地 commit，SHALL NOT `git push`；所有 `mvn` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 方案定稿

- [ ] 1.1 【N2.1】实证 `spring.cloud.nacos.discovery.server-addr` 的覆盖入口（`ServerConfigXml.textConfig` / `common/compat/Environment.java` 是否参与），定稿 D1 的网络与地址方案；记录全库 grep 与结论。

## 2. 实施

- [ ] 2.1 【N1.1】按定稿方案改 `scripts/docker/docker-compose.yml`，使 5 服在 `docker_default` 网络内可达 Nacos；不改端口映射、`command`、`-exec.jar` 清单、SQLite 数据卷与其它服务 `volumes`。
- [ ] 2.2 【N2.1】同步生成器 `scripts/docker/update_docker.py`，再生成后忽略行尾内容一致、恢复 CRLF、`git diff --check` 通过。
- [ ] 2.3 【N2.1】复核 `spring.cloud.nacos.discovery.enabled=false` 仍显式失败、`tcpReady=true` 与 `lastwar.nacos.wait-timeout-ms` 不变，SHALL NOT 引入静态兜底。

## 3. 本机回归

- [ ] 3.1 【N2.1】`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录退出码与 commit hash。

## 4. 虚拟机 compose 验证

- [ ] 4.1 【N1.1】重新同步到 `/srv/java_last-war`，`docker compose config` 核对网络/地址口径，起独立 Nacos standalone 后 `docker compose ... up -d`。
- [ ] 4.2 【N1.1】验证 31001 / 40001 / 50001 / 60001 / 7001 全部 LISTENING、`docker compose ps` 5 服 Up，5 服日志 SHALL NOT 命中 `Failed to register ... to Nacos`、`Client not connected`、`UnsupportedClassVersionError`、`NoClassDefFoundError`、`OutOfMemoryError`、`path to './data/dev.db'`。
- [ ] 4.3 【N1.1】`docker compose ... down` 与按名精确删除 Nacos 容器，复核端口释放与内存恢复；SHALL NOT 批量 kill 进程。

## 5. 收尾

- [ ] 5.1 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；`openspec validate --changes` 通过。
- [ ] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| N1.1 | 5 服注册成功并监听 | 2.1、4.1、4.2、4.3 | `ss -lntp` / `docker compose ps` / `docker compose logs` 扫描 `[N1.1]` |
| N2.1 | 无兜底与回归不变 | 1.1、2.2、2.3、3.1 | `check_all.py` 12 步、`openspec validate`、生成器一致性 `[N2.1]` |
