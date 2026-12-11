# Proposal

## Why

把项目同步到 Debian12 VirtualBox 虚拟机（192.168.56.12，Docker 29.5.3）做 JDK 25 升级的容器补测时，5 服只起齐 4 个，暴露 3 个与 JDK 版本无关的既存缺陷：`docker compose build` 因 `build.context: ..` 被解析成 `scripts/scripts` 直接失败；`gate`/`scene` 的 shade jar 混入 `jackson-core 2.13.5`（root pom 锁 2.15.3），nacos-client 2.5.2 后台线程报 `NoClassDefFoundError: StreamConstraintsException`；`central` 在 Linux 小内存下因 `CfgXml.parseIntList` 按 `max` 预分配约 2GB 的 int 数组而 `OutOfMemoryError`（加 `-Xmx1g` 无效），60001 未监听。三者共同阻断 Linux/容器部署形态，需要单独收敛。

## What Changes

- 修 `scripts/docker/docker-compose.yml` 与生成器 `scripts/docker/update_docker.py` 的 5 处 `build.context`，使 compose 从项目根解析 Dockerfile 与 `-exec.jar` 清单。
- 在 root `pom.xml` 的 `dependencyManagement` 补齐 `jackson-core` / `jackson-annotations` 的 `${jackson.version}` 管理，使所有 `-exec.jar` 的 jackson 运行期类与 2.15.3 一致；不改 `msgpack.version=0.9.8` 的既有锁定。
- 修 `central-server` 的 `CsUserCfgManager` / `CsCfgManager` 共 5 处以 `Integer.MAX_VALUE / 4` 为上限的列表解析调用，改用 `CfgXml.listSize(text)` 的实际分段数；`CfgXml.parseIntList` 的「返回长度恒为 max」契约不变，补定向测试锁住工具契约与调用点上限（实测约 15 处 `System.arraycopy` 依赖该契约，故不改动工具方法）。
- **不改**：两种线格式与协议契约、三层线程归属与零锁约定、`BattleSession` 职责、四层契约与 DI 图、Nacos-only 发现、C++/Unity 只读源、`docs/` 历史文档与归档文字。

## Capabilities

### New Capabilities
- `linux-container-deployment`：Linux/容器部署形态的可观察契约——配置列表解析的内存边界、可执行 jar 的依赖版本一致性、compose 构建可解析性，以及起齐 5 服且无版本类/依赖缺失错误。

### Modified Capabilities
（无）

## Impact

- 触及 A10（仅改一个 Java 方法体，不新增类型/字段/嵌套类，热更形态不受影响）、A8（线格式与 msgpack 0.9.8 锁定不变）、A2（不引入 Spring 容器注解）、A9（不触碰只读外部源）。
- 与既有 `shaded-exec-jar` spec 的关系：该 capability 的「修复 SHALL 收敛在构建配置层，SHALL NOT 改动 Java 源码」是针对当时 fat jar 打包缺陷的历史约束；本 change 的 Java 改动位于 `common` 的 XML 读取工具、与 fat jar 打包无关，**不修改该 capability 的任何 requirement**，在此显式说明以免评审误判为偏离。
- 代码面：`scripts/docker/{docker-compose.yml,update_docker.py}`、`pom.xml`、`common/src/main/java/.../CfgXml.java`、新增 1 个 common 模块定向测试类；Java 业务运行态零改动。
- 验证面：需重新同步到虚拟机并重建 `lastwar/jdk25-test:local` 镜像，跑 `docker compose build` 与 5 服容器；本机需全量 `mvn test`、`python scripts/ci/check_all.py` 12 步、`openspec validate`。
- `git push` 仍由用户手动执行，本 change 只做本地 commit。
