# Design

## Context

Debian12 VirtualBox 虚拟机（192.168.56.12，Docker 29.5.3）实证：`docker compose up` 形态下 `central-server` 退出报 `java.sql.SQLException: path to './data/dev.db': '/app/./data' does not exist`；上一轮验证靠手工 `-v /srv/java_last-war/data:/app/data` 才起齐 5 服。实测口径：

- `common/src/main/resources/ServerConfig.xml:87` 为 `<sqlite.database.path>./data/dev.db</sqlite.database.path>`；容器 `WORKDIR /app`，故要求 `/app/data` 存在。
- `scripts/docker/Dockerfile` 只有 `RUN mkdir -p /app/logs`；`scripts/docker/update_docker.py` 的 `dockerfile_content` 同源。
- `scripts/docker/docker-compose.yml` 每个服务只有 `volumes: - ./logs:/app/logs`；`docker compose config` 实测 `source: /srv/java_last-war/scripts/docker/logs`，证明 volumes 相对路径基准为 compose 文件目录 `scripts/docker/`（与上一轮 `build.context: ../..` 的基准一致）。
- `scripts/lastwar.py` 的 `data_dir()` 返回 `<root>/data`（可被 `LASTWAR_DATA_DIR` 覆盖），`DB_BASENAMES=("dev.db",)`、`clean-db` 也以该目录为准；虚拟机同步树里已有 `/srv/java_last-war/data/dev.db`。

约束见 proposal.md 的 Impact：不改端口映射、command、jar 清单与其它服务 volumes；`docs/` 历史文档与归档文字冻结；不新增 Spring 注解；只做本地 commit。

## Goals / Non-Goals

**Goals:**
- 镜像内预建 `/app/data`，compose 把项目根 `data/` 挂到 `/app/data`，两者与生成器同源。
- `docker compose up -d`（配合独立 Nacos）直接起齐 5 服且无 SQLite 路径错误。
- 数据文件位置与 `lastwar.py` 的 `clean-db` 单一来源一致，不新建第二套数据目录。

**Non-Goals:**
- 不把 Nacos 服务加进 compose（本次仍用独立 Nacos 容器做验证宿主）。
- 不改 `ServerConfig.xml` 的 SQLite 路径、不改 `lastwar.py` 的数据目录逻辑、不迁移既有 `dev.db`。
- 不给其它 4 个服务挂数据卷、不改 `./logs` 挂载。

## Decisions

### D1 · compose 挂 `../../data:/app/data` 而非 `./data`

`../../data` 相对 compose 目录 `scripts/docker/` 上两级即项目根 `data/`，复用现有 `dev.db` 与 `clean-db` 口径。

- 备选 A：`./data:/app/data`（相对 compose 目录）→ 解析成 `<root>/scripts/docker/data`，会新建第二套数据位置且 `clean-db` 找不到，否决。
- 备选 B：绝对路径或 `${ENV}` 变量 → 绑定具体机器、破坏同步树可移植性，否决。
- 备选 C：只靠 Dockerfile 建目录、不挂 volume → 容器重建丢数据，且不满足持久化，否决。

### D2 · Dockerfile 与生成器同时补 `RUN mkdir -p /app/data`

与现有 `RUN mkdir -p /app/logs` 对称，保证不带 compose volume 的 `docker run` 也能越过目录缺失；生成器 `dockerfile_content` 同步，避免 `python scripts/lastwar.py docker` 再生成后回退。生成器以 `newline="\n"` 写出，验证时需先读后写恢复既有 CRLF 行尾（上一轮曾因先截断后读取误清空 Dockerfile，SHALL 避免同类错误）。

### D3 · 只给 `central-server` 挂数据卷

SQLite 由 central 侧 `JdbcStatusRepository` 使用，其它 4 服无数据目录需求；保持最小改动面，也让 spec 的「其它 4 个服务 volumes 不变」可判定。

- 备选：5 服统一挂 → 找平但引入无意义挂载，否决。

### D4 · 验证走 compose 原生形态

起独立 Nacos 容器后 `docker compose up -d`（bridge 网络 + 端口映射），用 `docker compose config` 核对 bind source、`docker compose logs` 扫描错误、`docker compose down` 精确清理；不再手工 `docker run --network host`，以真正覆盖 compose 部署形态。

## Risks / Trade-offs

- [compose bridge 网络下服务注册到 Nacos 的是容器 IP，5 服互联可能不通] → 以实际 5 端口 LISTENING 与日志断言为验收；若不通则在验证记录中显式留白并另开 change，SHALL NOT 静默改回 host network。
- [挂载项目根 `data/` 会与本机 `clean-db` 共享同一 `dev.db`] → 属预期（单一来源）；验证中不执行 `clean-db`，避免破坏既有数据。
- [生成器再生成改变行尾] → 先读后写恢复 CRLF，`git diff --check` 与内容一致性双重判定。
- [`/app/data` 在镜像内为空目录，被 volume 覆盖后仍以宿主 `dev.db` 为准] → 与 ALL_IN_ONE 形态一致。

## Migration Plan

1. 本机改 3 个文件与生成器同源内容，跑 `check_all.py` 12 步、`openspec validate --changes --specs`。
2. 重新完整同步到虚拟机 `/srv/java_last-war`，`docker compose config` 核对挂载，`docker compose build` 重建镜像。
3. 起独立 Nacos 容器 → `docker compose up -d` → 5 端口与日志断言 → `docker compose down` 精确清理并复核端口/内存。
4. 本地 commit（不 push）；本次只改部署文本，按停服更新口径发布。
5. 回滚：无数据迁移、无协议变更，回退本地 commit 并重新同步即可。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 合规说明 |
|---|--------|---------|---------|
| 1 | 类/方法只做一件事（SRP） | 否 | 无 Java 代码变化。 |
| 2 | 新增功能通过扩展而非修改（OCP） | 是 | 通过补 Dockerfile 指令与 compose 挂载项实现，未改业务实现。 |
| 3 | 子类可安全替换父类（LSP） | 否 | 无继承关系变化。 |
| 4 | 依赖接口而非实现（DIP） | 否 | 不改 DI 图。 |
| 5 | 接口足够精简（ISP） | 否 | 无契约接口变化。 |
| 6 | 无不必要的跨层访问（LoD） | 否 | 无跨层调用变化。 |
| 7 | 继承/组合关系合理（CARP） | 否 | 无类结构变化。 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 否 | 不触碰 `BattleSession.java`。 |
| 9 | 业务单例由 DI 图持有、无 Spring 注解/getInstance（A2） | 否 | 不新增单例、无 Spring 容器注解。 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3/A4） | 否 | 异步入口不变。 |
| 11 | 服务发现无静态兜底/静默降级（A4） | 否 | 仍依赖独立 Nacos standalone，不添加任何兜底。 |
| 12 | 路由按 `(namespace, msgId)` 唯一归属（A5） | 否 | 无路由代码变化。 |
| 13 | 完整复刻 C++ 语义、不抄死代码（A6） | 否 | 非移植类改动。 |
| 14 | battle ID 与对外 GUID 一致（A7） | 否 | 无 ID/GUID 逻辑变化。 |
| 15 | 序列化/线格式按既有契约（A8） | 否 | msgpack 0.9.8 与两种线格式不变。 |
| 16 | 只读外部源码（A9） | 否 | 不读写 `cpp_lastwar` / `unity_lastwar`；产出在 `java_last-war` 与虚拟机 `/srv`。 |
| 17 | 一文件一主体、禁 lambda/嵌套类/switch（A10） | 否 | 本 change 不新增或编辑 Java 文件；`check_hotswap_shape.py --all` 仍纳入回归。 |
| 18 | P1/P5/P6 结构变更与 patch 发布（A10） | 否 | 只改部署文本，不动类结构；按停服更新口径发布。 |
| 19 | 四层架构卫生 J1~J7（A10 / 4.1.2） | 否 | 无四层类变化；`check_layer_hygiene.py` 仍纳入回归。 |
| 20 | 源文件规模 2000/200 有效行 | 否 | 无 Java 文件变化；`check_java_size.py --all` 仍纳入回归。 |

新类落点：本 change 不新增任何 Java 类，故无 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节的目录落点判定。
