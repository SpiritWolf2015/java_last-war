# Design

## Context

在 Debian12 VirtualBox 虚拟机（192.168.56.12，Docker 29.5.3，JDK 25 升级补测）上实证到 3 个既存缺陷，均与 JDK 版本无关：

1. **compose 构建上下文**：`scripts/docker/docker-compose.yml` 与生成器 `scripts/docker/update_docker.py` 的 5 处 `build.context: ..`；compose 以自身目录 `scripts/docker/` 为 project directory，`..` 解析为 `<root>/scripts`，`dockerfile: scripts/docker/Dockerfile` 再拼成 `<root>/scripts/scripts/docker/Dockerfile`，实测报 `lstat /srv/java_last-war/scripts/scripts: no such file or directory`。
2. **jackson 版本**：`mvn -pl gate-server dependency:tree -Dincludes=com.fasterxml.jackson.core` 显示 `jackson-core:2.13.5` 与 `jackson-databind:2.15.3` 并存；root `pom.xml` 的 `dependencyManagement` 只管理 `jackson-databind` 与 `jackson-datatype-jsr310`（`${jackson.version}=2.15.3`），漏管 `jackson-core`。`gate`/`scene` 的 shade jar 因此缺 `StreamConstraintsException`，而 `central` 的树正常解析到 2.15.3。msgpack 0.9.8 与 jackson 版本强耦合（root pom 注释已明确升 jackson 需重测），故 SHALL NOT 借机升 jackson。
3. **central OOM**：`common/src/main/java/.../config/cs/CfgXml.java:109` 的 `parseIntList(String text, int max)` 直接 `new int[Math.max(0, max)]`；`central-server/.../CsUserCfgManager.java:90-91` 与 `CsCfgManager.java:354-356` 共 5 处传入 `Integer.MAX_VALUE / 4`（约 5.37 亿 int ≈ 2GB/次）。Windows 物理内存大因而被掩盖，Linux 虚拟机 3.8Gi 下 `OutOfMemoryError: Java heap space`，`-Xmx1g` 实测仍失败。`CfgXml` 是 `public final` 无状态工具类，无层契约、无 `static final` 业务常量。实施前复核发现约 15 处 `System.arraycopy(result, 0, cfg.xxx, 0, cfg.xxx.length)` 依赖 `intListOf` 返回长度恒为 `max`，故 SHALL NOT 改动工具方法的返回长度契约。

约束见 proposal.md 的 Impact：不触碰协议/线格式、线程模型、`BattleSession`、四层契约与 DI 图；`docs/` 历史文档与归档文字冻结；不新增 Spring 注解；只做本地 commit。

## Goals / Non-Goals

**Goals:**
- 3 个根因各自收敛到最小改动点，并在产物、定向测试、全量回归与虚拟机部署四层留下可复现证据。
- 容器形态起齐 5 服且无版本类/依赖缺失/OOM 错误。
- 所有改动可一次回退（无数据迁移、无协议变更）。

**Non-Goals:**
- 不升级 jackson / msgpack / nacos 版本，不做无关依赖整理。
- 不重构 `CfgXml` 的取值方法、不动其它固定上限调用点、不动 surefire `argLine` 或 JVM 堆参数。
- 不把 Nacos 服务加进 compose（本次用独立 Nacos 容器做验证宿主），不改端口映射与 `-exec.jar` 清单。

## Decisions

### D1 · compose `build.context` 改为 `../..`

把 `scripts/docker/docker-compose.yml` 与 `scripts/docker/update_docker.py` 的 5 处 `context: ..` 改为 `context: ../..`，`dockerfile: scripts/docker/Dockerfile` 保持不变：project directory 仍为 `scripts/docker/`，上两级即项目根，Dockerfile 与 `COPY */target/*-exec.jar` 的相对路径全部解析成功。

- 备选 A：调用方加 `--project-directory <root>` —— 否决，`scripts/lastwar.py docker` 已固定 `-f` 调用形式，且把正确性强加给调用方。
- 备选 B：把 compose 文件移到项目根 —— 否决，牵动生成器、`lastwar.py` 与既有部署口径。
- 备选 C：把 Dockerfile 与 jar 复制进 context —— 否决，复制构建产物属自造第二套来源。

### D2 · 在 `dependencyManagement` 补齐 jackson-core 与 jackson-annotations

在 root `pom.xml` 的 `<!-- Jackson版本管理 -->` 段增加 `com.fasterxml.jackson.core:jackson-core` 与 `jackson-annotations`，版本均为 `${jackson.version}`，使传递依赖的 2.13.5 被统一管理覆盖；不改 `jackson.version=2.15.3`、不改 `msgpack.version=0.9.8`。

- 备选 A：用 shade 的 relocate / exclude 处理冲突类 —— 否决，掩盖版本分歧且改变 jar 结构。
- 备选 B：升 jackson 到 2.17+ —— 否决，root pom 注释明确 msgpack 0.9.8 与该组合强耦合，升版需重新实测，超出本轮范围。
- 备选 C：只在 gate / scene 模块显式声明 jackson-core —— 否决，版本口径重新分散到模块级，违背 `config-single-source`。

### D3 · 5 处哨兵上限调用点改用实际分段数

把 `central-server/.../CsUserCfgManager.java:90-91` 与 `CsCfgManager.java:354-356` 共 5 处 `parseIntList(text, Integer.MAX_VALUE / 4)` 的上限改为 `CfgXml.listSize(text)`（实际分段数；`CsUserCfgManager` 已有基于 `listSize` 的 `pairs` 计算，可复用文本局部变量）。`CfgXml.parseIntList` 源码一字不改，「返回长度恒为 max、缺失项补 0」契约保持不变，约 15 处 `arraycopy` 调用点不受影响。副作用：`CsCfgManager` 的 `last = items.length - 1` 将取到真实列表末元素而非全零数组末位的 0，与该文件「C++ 缺陷复刻：实际生效的是该页列表的最后一个元素」注释意图一致，属修正既有数值行为。

- 备选 A（原主方案）：改 `parseIntList` 为 `min(分段数, max)` 分配 —— **否决**，实证约 15 处 `System.arraycopy` 依赖返回长度恒为 `max`，配置分段数不足时会数组越界。
- 备选 B：给容器加 `-Xmx` / `--memory` —— 实测 `-Xmx1g` 无效，属掩盖症状。
- 备选 C：只在工具方法内按阈值区分「小 max 补齐 / 大 max 按分段数」—— 否决，引入魔法阈值且让工具类承担调用点语义。

### D4 · 定向测试锁住工具契约与调用点上限

在 `common/src/test/java/com/gzc/just/play/last/war/common/config/cs/` 新增 `CfgXmlParseIntListTest.java`（单一顶层类型 `CfgXmlParseIntListTest`）：`[L1.1]` 断言 `CfgXml.listSize` 返回真实分段数、null / 空白为 0（调用点上限的唯一来源）；`[L1.2]` 断言 `parseIntList("1,2", 5)` 返回长度 5 且元素 `[1,2,0,0,0]`、null / 空白文本返回上限长度的全 0 数组。**真红验证**：`[L1.1]` 把任一调用点上限改回 `Integer.MAX_VALUE / 4` 后 `git grep` 扫描 SHALL 命中（验收 FAIL）；`[L1.2]` 把 `parseIntList` 改为 `min(分段数, max)` 后契约断言 SHALL FAIL，之后恢复。测试类位于 `src/test`，不纳入四层契约与热更形态门禁的业务源码范围；生产侧只改 2 个 central 文件的方法体实参，仍是各自单一顶层类型，符合 A10。

## Risks / Trade-offs

- [dependencyManagement 补项改变了 shade 打包内容，可能影响其它模块运行期] → 以 7 个 `-exec.jar` 的 `pom.properties` / `StreamConstraintsException.class` 产物断言 + 全量 1835 用例 + 虚拟机 5 服日志共同兜底。
- [compose 的 `version: '3'` 仍报 obsolete 警告] → 非阻断且不在本轮范围，记录在验证输出里，不改生成器其余内容。
- [调用点上限改为 `listSize` 会改变 `CsCfgManager` 的 `items[last]` 取值] → 与该文件「C++ 缺陷复刻」注释意图一致；以全量 1835 用例、配置加载产物断言与虚拟机 central 启动共同兜底。
- [虚拟机仅 3.8Gi，5 容器并存时 swap 吃紧] → 验证时分批启动并监控 `free -h`，结束后按容器名精确 `docker rm -f`，SHALL NOT 批量 kill 进程。
- [同步目录 `/srv/java_last-war` 与本机的改动可能漂移] → 修复后重新完整同步并复核 `pom.xml` 关键行与 jar 时间戳，再重建镜像。

## Migration Plan

1. 本机按 D1/D2/D3/D4 落地，逐项跑定向测试与门禁，最后全量 `mvn test` + `python scripts/ci/check_all.py` + `openspec validate`。
2. 重新完整同步到虚拟机 `/srv/java_last-war`，用 `docker compose -f scripts/docker/docker-compose.yml build` 验证 D1，重建 `lastwar/jdk25-test:local`。
3. 起独立 Nacos 容器 + 5 服容器，验证 5 端口 LISTENING 与日志无三类错误；按容器名精确清理。
4. 本地 commit（不 push）；按 A10 本次为方法体修改 + 构建配置，发布按停服更新口径。
5. 回滚：无数据迁移、无协议变更，回退本地 commit 并重新同步即可。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 合规说明 |
|---|--------|---------|---------|
| 1 | 类/方法只做一件事（SRP） | 是 | `CfgXml.parseIntList` 仍只做列表解析，修复限于分配策略；工具类职责不变。 |
| 2 | 新增功能通过扩展而非修改（OCP） | 是 | 通过补 dependencyManagement 项与修工具方法实现，未改业务实现。 |
| 3 | 子类可安全替换父类（LSP） | 否 | 无继承关系变化。 |
| 4 | 依赖接口而非实现（DIP） | 否 | 不改 DI 图与注入形态。 |
| 5 | 接口足够精简（ISP） | 否 | 无契约接口变化。 |
| 6 | 无不必要的跨层访问（LoD） | 否 | 无跨层调用变化。 |
| 7 | 继承/组合关系合理（CARP） | 否 | 无类结构变化。 |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 否 | 不触碰 `BattleSession.java`；三层线程归属与零锁约定不变。 |
| 9 | 业务单例由 DI 图持有、无 Spring 注解/getInstance（A2） | 否 | 不新增单例、无 Spring 容器注解或反查。 |
| 10 | 虚拟线程走 `VirtualExecutors`（A3/A4） | 否 | 异步创建入口不变。 |
| 11 | 服务发现无静态兜底/静默降级（A4） | 否 | 容器验证仍依赖 Nacos standalone，不添加任何兜底。 |
| 12 | 路由按 `(namespace, msgId)` 唯一归属（A5） | 否 | 无路由代码变化。 |
| 13 | 完整复刻 C++ 语义、不抄死代码（A6） | 否 | 非移植类改动；`parseIntList` 的「超过 max 截断」语义显式保持。 |
| 14 | battle ID 与对外 GUID 一致（A7） | 否 | 无 ID/GUID 逻辑变化。 |
| 15 | 序列化/线格式按既有契约（A8） | 否 | msgpack 0.9.8 与两种线格式不变，jackson 版本管理只统一到既有 2.15.3。 |
| 16 | 只读外部源码（A9） | 否 | 不读写 `cpp_lastwar` / `unity_lastwar`；产出在 `java_last-war` 与虚拟机 `/srv`。 |
| 17 | 一文件一主体、禁 lambda/嵌套类/switch（A10） | 是 | 生产侧 `CsUserCfgManager.java` / `CsCfgManager.java` 各自单一顶层类型、只改方法体内实参；新增测试文件单一顶层类型 `CfgXmlParseIntListTest`；验证跑 `check_hotswap_shape.py --all`。 |
| 18 | P1/P5/P6 结构变更与 patch 发布（A10） | 否 | 只改方法体实参与构建配置，不增删方法/字段/接口，不改 extends/implements；按停服更新口径发布。 |
| 19 | 四层架构卫生 J1~J7（A10 / 4.1.2） | 否 | `CfgXml` 无层契约、无 `static final` 业务常量、无 `transient`；测试类在 `src/test` 豁免；`check_layer_hygiene.py` 仍纳入回归。 |
| 20 | 源文件规模 2000/200 有效行 | 否 | 改动不增加有效行；`check_java_size.py --all` 仍纳入回归。 |

新类落点：仅新增测试类 `common/src/test/java/com/gzc/just/play/last/war/common/config/cs/CfgXmlParseIntListTest.java`；生产侧改动落在 `central-server/src/main/java/com/gzc/just/play/last/war/centralserver/config/cs/` 的两个既有配置加载类（均为方法体内实参变更，不新增类型）。`src/test` 与 `central-server` 配置层不纳入 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节的战斗内四层目录落点，故无需 `model` / `world` / `system` / `service` / `facade` 判定。
