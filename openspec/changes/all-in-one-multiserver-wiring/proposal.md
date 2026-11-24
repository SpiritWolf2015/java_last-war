## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md:573-575` 与 `design.md:384-387`（决策 12）登记「all-in-one 真实多服启动链路（调各 `RuntimeBootstrap.start`）、端口映射精确化（central 6001 等）、robot 集成精确化与 `AllInOneImportConfiguration` 空壳清理」另开 change。开工前全库实证（2026-11-24）：

- **真实多服启动链路已在**：`startRuntime(...)` / `closeRuntime(...)` 由 `1279062e`（wire-runtime-assembly batch 3）引入，`start()` 在 `lastwar.netty.auto-start=true` 时按 `ServerDependencyGraph.getStartupOrder()` 调用 5 个 `start(config, mode)`，关闭时逆序调用 5 个 `close()`；决策 12 第 4 点也写明该链路。真正缺口是「可控门禁无法验证这条真实链路的接线完整性」+ 类 Javadoc 仍写「SHALL 另开 change」的过时措辞（`Java代码格式规范.md` 规则 29）。
- **端口映射精确化是真实 bug**：`ServerType.CENTRAL_SERVER("central", 6001)` 硬编码 6001，而 central 实际监听 `ServerConfig.xml` 的 `central.server.port=60001`；`ServerHealthChecker.checkTcpConnection()` 正是 `int port = serverType.getPort()` 连 `127.0.0.1:port`，健康巡检会连错端口、误判 central 为 UNHEALTHY。另 4 个 `ServerType` 端口（31001 / 40001 / 50001 / 7001）与 XML 一致。
- **robot 集成精确化是真实 bug**：`AllInOneRuntimeBootstrap.start()` 传 `new RobotClientProperties()`（`enabled` 默认 `false`、`maxRobots=50`），而 change `robot-config-injection` 已交付 `RobotConfigApplier` 从 `ServerConfig.xml` 的 17 个 `robot.client.*` 键精确注入；all-in-one 未复用，导致 robot 永不启动。
- **空壳清理**：`AllInOneImportConfiguration.java` 全库 Java 零引用（仅历史 openspec / docs / CODEBUDDY.md 提及），`cleanup-spring-boot-residuals` 明确把删除留给本组。
- **过时文档口径**：`CODEBUDDY.md:175` 写「all-in-one 端口与独立部署不同：scene 51001、...、central 6001」，与「共用同一份 `ServerConfig.xml`」的代码事实矛盾。

用户裁定（2026-11-24）大工程组五项全部实施、每项独立 change，本 change 为第 5 项（最后一项）。

## What Changes

- **端口单一来源**：`ServerType.CENTRAL_SERVER` 端口 `6001 → 60001`，5 个枚举端口与 `ServerConfig.xml` 的 `Xxx.server.port` 键建立可验证一致性；类 Javadoc 说明端口来源与用途。
- **robot 配置注入**：`AllInOneRuntimeBootstrap` 新增 `RobotConfigApplier` 字段与 `RobotClientProperties` 装配字段，`start()` 先 `configApplier.apply(config, robotProperties)` 再 `robotConfig.configure(...)`；新增包级 `getRobotProperties()` 供门禁断言。
- **空壳清理**：`git rm` 删除 `AllInOneImportConfiguration.java`。
- **Javadoc / 文档订正**：`AllInOneRuntimeBootstrap` 类 Javadoc 删除「决策 12 骨架 + 登记缺口 / SHALL 另开 change / central 6001」整段，改为真实链路、端口单一来源、robot 注入的精确表述；`CODEBUDDY.md:175` 端口段订正为与 XML 一致的事实。
- **验收**：新增 `AllInOneMultiServerWiringTest`（S1 端口单一来源 / S2 robot 注入 / S3 真实启停链与空壳清理），全部以 `lastwar.netty.auto-start=false` 可控快照运行，SHALL NOT 真 bind / 真连 Nacos / 真起 robot。
- **不做**：不改各服 `RuntimeBootstrap.start()` 的端口读取键；不翻修 Docker 部署层端口映射（低风险组已定口径，属宿主→容器映射，不在本 change 范围）；不归档（change 保持活动）；不 push。

## Capabilities

### New Capabilities

- `all-in-one-multiserver-wiring`：all-in-one 真实多服启停链、端口单一来源与 robot 配置精确注入的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（配置构造期从 XML 读取、`RobotConfigApplier` 显式装配、SHALL NOT 容器反查 / static 兜底）、A9（不触碰只读外部源码）、A10（枚举常量值改动不算 P5 枚举增删；新增字段 / 包级 getter 属 P1 结构变更，按停服更新处理；新增测试类一文件一主体、显式 for 循环、无 lambda / 方法引用 / 匿名类 / 嵌套类型）。A1 / A3-A8 不触碰。
- **代码**：改 2 个生产文件（`ServerType.java`、`AllInOneRuntimeBootstrap.java`）、删 1 个空壳、订正 1 个文档、新增 1 个测试；另含 openspec 产物 4 个 md。
- **C++ 语义**：无变更，纯 Java 工程化；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer、不回写服务器知识库。
- **门禁**：定向 `mvn -pl all-in-one -am -Dtest=AllInOneMultiServerWiringTest -Dsurefire.failIfNoSpecifiedTests=false test`、`python scripts/ci/check_all.py`（8 步）、`openspec validate --changes/--specs`、`git diff --check`；真红验证 S1/S2/S3。
- **提交**：单独本地 commit（不 push），change 保持活动直至五项全部收口后由 #11 统一验证。
