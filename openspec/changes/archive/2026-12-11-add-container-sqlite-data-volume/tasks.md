# Tasks（容器 SQLite 数据卷与目录创建）

> 仅本地 commit，**SHALL NOT `git push`**。
> 所有 `mvn` / `python scripts/ci/*` 命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 本 change 不新增或编辑任何 Java 文件与 `docs/` 下的 `.md`：A10 / 四层卫生 / 源文件规模 / docs-information-architecture 的落点与 front matter 判定不触发，但 `check_all.py` 12 步仍须回归。
> 生成器 `scripts/docker/update_docker.py` 以 `newline="\n"` 写出，任何"再生成"验证 SHALL 先读后写恢复既有 CRLF 行尾，避免先截断后读取造成文件清空。

## 1. 镜像内数据目录（D2）

- [x] 1.1 【V1.1】在 `scripts/docker/Dockerfile` 的 `# 创建日志目录` 段补 `RUN mkdir -p /app/data`（与 `RUN mkdir -p /app/logs` 对称）；`CMD`、端口、`EXPOSE`、5 个 `COPY` 的 `-exec.jar` 清单不变。验证 `grep -n "RUN mkdir" scripts/docker/Dockerfile` 含两条且与生成器一致。 — 证据 [V1.1]：`grep -n "RUN mkdir"` 输出 8:`/app/logs`、11:`/app/data` 两条；`git diff` 显示仅新增 `# 创建 SQLite 数据目录` + `RUN mkdir -p /app/data` 两行，其余不变；镜像内目录由 4.2 实测。
- [x] 1.2 【V1.1】同步改 `scripts/docker/update_docker.py` 的 `dockerfile_content`；验证 `python scripts/docker/update_docker.py` exit=0，再生成后与 `Dockerfile` 忽略行尾内容一致、恢复 CRLF 后 `git diff --check -- scripts/docker/` 通过。 — 证据 [V1.1]：`python scripts/docker/update_docker.py` exit=0，再生成后 `Dockerfile` 与 `docker-compose.yml` 忽略行尾内容均一致（`content_match(ignore_eol)=True`）；生成器以 LF 写出，随后先读后写恢复两文件 CRLF（`Dockerfile` 24/24、`compose` 53/53）；`git diff --check -- scripts/docker/` exit=0。

## 2. compose 数据卷（D1/D3）

- [x] 2.1 【V2.1】在 `scripts/docker/docker-compose.yml` 的 `central-server` 服务 `volumes` 段补 `- ../../data:/app/data`；其它 4 个服务 `volumes`、`ports`、`command`、`build` 均不变。验证 `grep -n -A3 "volumes:" scripts/docker/docker-compose.yml` 中仅 central 多一条，且 `docker compose config` 在虚拟机实测 source 为项目根 `data/`。 — 证据 [V2.1]：`grep -n -A3 "volumes:"` 显示 5 段中仅 40–43 行 central 段多出 `- ../../data:/app/data`；`git diff` 仅此一行新增；`docker compose config` 的 bind source 实测见 4.2。
- [x] 2.2 【V2.1】同步改生成器 `docker_compose_content` 的 `central-server` 段；验证再生成后忽略行尾内容一致、恢复 CRLF 后 `git diff --check` 通过。 — 证据 [V2.1]：生成器 `docker_compose_content` 的 central 段补 `- ../../data:/app/data`（以 `central-server-1.0.0-exec.jar` 的 command 行作唯一锚点）；与 1.2 同一次再生成验证 `content_match(ignore_eol)=True`，CRLF 恢复后 `git diff --check` exit=0。

## 3. 本机回归

- [x] 3.1 【V3.2】`python scripts/ci/check_all.py` 12 步全绿 + `openspec validate --changes --specs` 通过；记录命令、退出码与被测代码树 commit hash。 — 证据 [V3.2]：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"` 后 `python scripts/ci/check_all.py` exit=0、`===== ALL CHECKS PASSED =====`（[11/12] layer-hygiene scanned=1302 violations=0；[12/12] java-size scanned=1302 violations=0 stale=0；各步 self-test failed=0）；`openspec validate --changes --specs` exit=0，`Totals: 176 passed, 0 failed (176 items)`，仅存量 Purpose/长 requirement WARNING。被测代码树 HEAD=`3915ac84` + 本 change 的 3 个部署文件未提交改动。
- [x] 3.2 【V1.1】【V2.1】复核 `git status --short` 与 `git diff --check`，确认改动仅落在 `scripts/docker/{Dockerfile,docker-compose.yml,update_docker.py}` 与本 change 目录，且三个文件行尾保持 CRLF；记录结果。 — 证据 [V1.1][V2.1]：`git status --short` 仅 3 个 ` M scripts/docker/...` 与 `?? openspec/changes/add-container-sqlite-data-volume/`；`git diff --check` exit=0；三文件实测 `Dockerfile` 24/24、`docker-compose.yml` 53/53、`update_docker.py` 103/103，均为 pure_CRLF=True。

## 4. 虚拟机 compose 验证（D4）

- [x] 4.1 【V3.1】重新完整同步到 `/srv/java_last-war`（`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"`），复核三个部署文件的口径与 `<root>/data/dev.db` 存在；记录同步结果与体积。 — 证据 [V3.1]：`tar -cf - java_last-war | ssh debian12 "tar -xf - -C /srv"` exit=0（real 0m16.080s）；远端 `du -sh /srv/java_last-war` = 686M；`data/dev.db` 存在（204800 字节）；远端 `Dockerfile` 8/11 两行 `RUN mkdir`、`docker-compose.yml` 40–43 行仅 central 多 `- ../../data:/app/data`、`update_docker.py` 22/79 行同源、5 处 `context: ../..`、7 个 `-exec.jar` 齐全。
- [x] 4.2 【V1.1】【V2.1】在虚拟机执行 `docker compose -f scripts/docker/docker-compose.yml config`，验证 `central-server` 的 bind `source: <root>/data`、`target: /app/data` 且其它服务 volumes 不变；再 `docker compose ... build` 重建镜像并验证镜像内 `/app/data` 存在（可用 `docker run --rm --entrypoint sh <image> -c 'test -d /app/data && echo OK'`）；记录命令、退出码与镜像 ID。 — 证据 [V2.1]：`docker compose ... config` exit=0，5 个服务 `build.context` 均为 `/srv/java_last-war`；仅 `central-server` 有第二条 bind `source: /srv/java_last-war/data` → `target: /app/data`，其余 4 服仅 `scripts/docker/logs:/app/logs`。证据 [V1.1]：`docker compose ... build` exit=0，5 个 `docker-*-server:latest` 全部 Built（central `f8f105f34067`、login `c3269baef24d`、gate `922e85e6086d`、scene `512dcafe3a72`、balance `e0b35660498b`，各 1.11GB）；5 个镜像逐一 `docker run --rm --entrypoint sh <image> -c 'test -d /app/data && echo DATA_DIR_OK'` 全部 `DATA_DIR_OK`，central 镜像 `ls -ld` 显示 `/app/data`、`/app/logs` 均存在。
- [x] 4.3 【V3.1】起独立 `nacos/nacos-server:v2.5.2` standalone 容器（8848 就绪检查）后执行 `docker compose ... up -d`；验证 31001 / 40001 / 50001 / 60001 / 7001 全部 LISTENING，且 5 个服务日志 SHALL NOT 命中 `path to './data/dev.db'` / `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError`；记录 `ss -lntp`、`docker compose ps` 与 `docker compose logs` 扫描输出。若 bridge 网络下互联不通，SHALL 在勾选说明中显式留白并另开 change，SHALL NOT 静默改回 host network。 — 证据 [V3.1]（**显式留白**）：`lw-nacos` standalone 起后 `/nacos/v1/console/health/readiness` 15s 内 200；`docker compose ... up -d` exit=0、5 容器 Started，随后 `docker compose ps -a` 全部 `Exited (1)`，`ss -lntp` 无 5 服端口 ⇒ **V3.1 的「5 端口 LISTENING」未达成，留白**。根因是既存 compose/Nacos 网络配置而非本 change：`central`/`gate` 等日志统一 `Failed to register XxxServer to Nacos` → `NacosException: Client not connected, current status:STARTING`；`ServerConfig.xml` 的 `spring.cloud.nacos.discovery.server-addr=127.0.0.1:8848` 经 `ServerConfigXml.textConfig` 只读 XML 快照，compose 未注入环境、也未把 Nacos 接入 `docker_default`，bridge 下 loopback 指向容器自身。5 服日志 `[V3.1]` 专项扫描 `path to './data/dev.db'` / `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError` 均 `forbidden_hits=0`，SQLite 目录修复本身生效；compose `config` bind 与镜像 `/app/data` 已在 4.2 通过。已按风险应对另开 change `fix-compose-nacos-connectivity`（4/4 artifacts，`openspec validate --changes --specs` 177 passed / 0 failed）登记，SHALL NOT 静默改回 host network，本轮未使用手工 `--network host`。
- [x] 4.4 【V3.1】`docker compose ... down` 精确清理 5 服 + 精确删除 Nacos 容器（SHALL NOT 批量 kill 进程），复核端口全部释放、`free -h` 内存恢复；镜像与 `/srv` 同步目录保留。 — 证据 [V3.1]：`docker compose ... down` exit=0，5 容器 Stopped/Removed 且 `Network docker_default Removed`；`docker rm -f lw-nacos` 按名精确删除；`docker ps -a` 空、`ss -lntp` 端口扫描 `NO_PORTS`（8848/9848/5 服端口全释放）；`free -h` free 由 537Mi 恢复到 1.7Gi、available 4.9Gi；5 个 `docker-*-server:latest` 镜像与 `/srv/java_last-war`（686M）保留，未执行批量 kill。

## 5. 收尾

- [x] 5.1 归档前确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`，并在归档说明中注明；验证 `openspec validate --changes` 通过。 — 证据：本轮改动仅 `scripts/docker/{Dockerfile,docker-compose.yml,update_docker.py}` 与 openspec 文档，无 Java 源码 / proto / 配置语义变更，不引用 `cpp_lastwar` 行号 ⇒ 无 C++ 语义变更，不适用移植文档沉淀规则；后续归档说明 SHALL 注明「无 C++ 语义变更，不同步对应服务器知识库」。`openspec validate --changes` exit=0，`Totals: 4 passed, 0 failed`（4 个活动 change 全通过）；`openspec validate --changes --specs` 177 passed / 0 failed。本轮不归档，change 保持活动（与 `upgrade-jdk-to-25`、`fix-linux-container-deployment` 一致）。
- [x] 5.2 本地 `git commit`（不 push），报告 commit hash 与「已留在本地，未推送」。 — 证据：本地 commit `e1fc1e80`（14 files changed, 354 insertions），含 3 个部署文件与 `add-container-sqlite-data-volume/`、`fix-compose-nacos-connectivity/` 两个 change 目录；`git status --short` 提交后干净（本条勾选证据另作一笔提交）。已留在本地，未推送，由用户手动 push。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体（名称或短注释须携带场景编号） |
|---|---|---|---|
| V1.1 | 镜像目录与生成器同源 | 1.1、1.2、4.2 | `docker run --entrypoint sh ... test -d /app/data` `[V1.1]` + 生成器一致性检查 |
| V2.1 | 挂载口径与单一来源 | 2.1、2.2、4.2 | `docker compose config` bind source 断言 `[V2.1]` |
| V3.1 | 5 服与日志 | 4.1、4.3、4.4 | `ss -lntp` / `docker compose ps` / `docker compose logs` 扫描 `[V3.1]` |
| V3.2 | 全量回归不变 | 3.1、3.2 | `check_all.py` 12 步、`openspec validate`、`git diff --check` `[V3.2]` |

> 本 change 无 Java 测试类；上表验收载体均为确定性命令与 compose 校验，勾选说明 SHALL 以方括号标注对应场景编号，使「需求 → 场景 → 验收」可追溯。

## Workflow follow-up

- 归档时同步 `container-sqlite-data-volume` delta spec 到主 spec 并回填 Purpose。
- `git push` 由用户手动执行，本 change 不代执行。
