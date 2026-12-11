# linux-container-deployment Specification

## Purpose

保证项目在 Linux 容器部署形态下可解析、可构建、可起齐全部服务：配置列表解析不因上限参数产生巨量内存分配，可执行 jar 的运行期依赖版本与构建管理一致，compose 构建上下文正确，且启动日志无版本类或依赖缺失错误。

## Requirements

### Requirement: 配置列表加载 SHALL 以实际分段数作为上限

逗号分隔整数列表的加载 SHALL 以实际分段数（或等价的小上限）调用解析，SHALL NOT 以 `Integer.MAX_VALUE / 4` 级别的哨兵上限请求固定长度数组；解析工具的「返回长度恒为上限、缺失项补 0」契约 SHALL 保持不变。

#### Scenario: 极大上限不产生巨量分配（L1.1）
- **WHEN** 在受限堆（Linux 容器）加载含列表的 central 配置
- **THEN** 解析分配的数组长度 SHALL 与实际分段数同级，加载 SHALL NOT 抛 `OutOfMemoryError`
- **AND THEN** 源码中 SHALL NOT 残留 `Integer.MAX_VALUE / 4` 作为解析上限

#### Scenario: 上限截断与空值语义不变（L1.2）
- **WHEN** 以固定小上限解析超过该上限的分段列表，或解析 null / 空白文本
- **THEN** 返回数组长度 SHALL 等于该上限，前 `max` 个分段 SHALL 按序写入且缺失项为 0
- **AND THEN** null / 空白文本 SHALL 同样返回该上限长度的全 0 数组

### Requirement: 可执行 jar 的 jackson 运行期依赖 SHALL 与构建管理版本一致

所有 `-exec.jar` 内的 `jackson-core` SHALL 由 root `pom.xml` 的 `dependencyManagement` 统一解析为 `${jackson.version}`，SHALL NOT 由传递依赖降级到旧版本；jar 内 SHALL 存在 2.15+ 新增的 `StreamConstraintsException` 类。

#### Scenario: 产物断言（L2.1）
- **WHEN** 重新构建 7 个 `-exec.jar` 并检查 `gate-server` 与 `scene-server` 产物
- **THEN** `META-INF/maven/com.fasterxml.jackson.core/jackson-core/pom.properties` 的 version SHALL 为 `${jackson.version}` 对应值，且 SHALL 含 `com/fasterxml/jackson/core/exc/StreamConstraintsException.class`
- **AND THEN** `mvn dependency:tree` 中 `jackson-core` SHALL 不再出现 2.13.5

#### Scenario: 容器日志无依赖缺失（L2.2）
- **WHEN** 在 Linux 容器形态启动 gate 与 scene 服务
- **THEN** 日志 SHALL NOT 出现 `NoClassDefFoundError: com/fasterxml/jackson/core/exc/StreamConstraintsException`

### Requirement: docker compose 构建 SHALL 从项目根解析上下文

`scripts/docker/docker-compose.yml` 的构建上下文 SHALL 指向项目根，`dockerfile` 与 `COPY` 的 `-exec.jar` 相对路径 SHALL 能解析；生成器再生成 SHALL NOT 回退到错误上下文。

#### Scenario: compose build 成功（L3.1）
- **WHEN** 在项目根执行 `docker compose -f scripts/docker/docker-compose.yml build`
- **THEN** 5 个服务 SHALL 共用同一构建上下文成功产出镜像，SHALL NOT 报 `scripts/scripts` 路径不存在
- **AND THEN** `python scripts/lastwar.py docker` 的 compose 口径 SHALL 与生成器内容一致

### Requirement: 容器形态 SHALL 起齐 5 服且无版本类或依赖缺失错误

在具备 Docker 的 Linux 主机上，配合 Nacos standalone 启动 5 个服务容器后，5 个真实 TCP 端口 SHALL 全部可监听，日志 SHALL NOT 出现 `UnsupportedClassVersionError` / `NoClassDefFoundError` / `OutOfMemoryError`。

#### Scenario: 5 服端口与日志（L4.1）
- **WHEN** 以同一镜像启动 login / balance / central / scene / gate 五个服务容器
- **THEN** 31001 / 40001 / 50001 / 60001 / 7001 SHALL 全部 LISTENING
- **AND THEN** 5 个容器日志 SHALL NOT 命中上述三类错误，按容器名精确停止后端口 SHALL 全部释放

#### Scenario: 全量回归不变（L4.2）
- **WHEN** 修复后在同一次提交上执行全量测试与全套规则门禁
- **THEN** 8 模块测试、12 步门禁与 `openspec validate` SHALL 全绿，且两种线格式与协议契约 SHALL NOT 改变
