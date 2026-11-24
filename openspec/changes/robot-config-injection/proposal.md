## Why

归档 change `2026-11-24-wire-runtime-assembly` 的 `tasks.md:571-572` 登记「robot-client 完整 `robot.client.*` 配置值（初始机器人数量、登录/网关地址、默认账号等）从 XML 精确注入，另开 change」。用户裁定（2026-11-24）大工程组五项全部实施、每项独立 change，本 change 为第 2 项。

开工前全库实测：

- `RobotClientProperties` 有 10 个字段（enabled / maxRobots / initialCount / initialRobotId / serviceWaitTimeoutMs / heartbeatInterval / reconnectInterval / loginServer / gateServer / robotDefault），嵌套 `ServerConfig`（host / port）与 `RobotDefaultConfig`（6 个字段）。
- `ServerConfig.xml` 只有 3 个 robot 相关键：`robot.client.enabled`、`robot.client.service-wait-timeout-ms`、`lastwar.robot.auto-connect`。
- `RobotRuntimeBootstrap.start()` 只读取 3 个键、注入 2 个字段（enabled / serviceWaitTimeoutMs），其余 8 个字段沿用 Java 默认值；`initialRobotConfig()` 从这些默认值拼装初始机器人模板。
- `RobotServerConfiguration` / `RobotRuntimeBootstrap` 的类 Javadoc 明确把精确化登记为「决策 11 后续 change」。
- `RobotRuntimeBootstrap` 已有包级 mock 构造器与 `getProperties()`，但 `start()` 会构建 Dagger 图并可能触网，不适合直接作为配置读取的验收入口。

## What Changes

- **配置键补齐**：`ServerConfig.xml` 补齐 `robot.client.*` 全套键（max-robots / initial-count / initial-robot-id / heartbeat-interval-ms / reconnect-interval-ms / login-server-host|port / gate-server-host|port / default.username-prefix|password|nickname-prefix|sex|header-id|platform-id），沿用现有键名风格与显式默认值口径。
- **独立装配类**：新增 `RobotConfigApplier`（`ProcessService`），把全部配置值从 `ServerConfig` 快照读到 `RobotClientProperties`；`RobotRuntimeBootstrap.start()` 只做一行委托，SHALL NOT 在启动壳重复散读配置。
- **措辞订正**：去掉 `RobotServerConfiguration` / `RobotRuntimeBootstrap` / `initialRobotConfig()` 的「登记后续 change」缺口措辞。
- **验收**：新增 `RobotConfigApplierTest` 走可控门禁（不触网、不构建 Dagger 图），断言 10 个字段、XML 键齐全与接线。
- **不做**：其余三项缺口（central Repository JDBC、scene @Inject、all-in-one 真实链路）另开 change；push。

## Capabilities

### New Capabilities

- `robot-config-injection`：robot.client 配置值从 XML 精确注入的可观察验收。

### Modified Capabilities

（无）

## Impact

- **架构原则**：触碰 A2（配置只在构造期从 XML 读取、显式注入，无 Spring `@Value` / 容器反查）、A9（不触碰只读外部源码）、A10（新增 `RobotConfigApplier` 一文件一主体、无 lambda / 匿名类 / 嵌套类型 / enum-switch）。A1 / A3 / A4 / A5 / A6 / A7 / A8 不触碰。
- **显式偏离**：无。
- **代码**：新增 1 个配置装配类 + 1 个测试类；改 `ServerConfig.xml`、`RobotRuntimeBootstrap.java`、`RobotServerConfiguration.java`；约 5 个文件。
- **C++ 语义**：无变更，纯 Java 工程化；按 `移植文档沉淀规则.md` 第 4 节不派 doc-syncer。
- **门禁**：定向 `mvn -pl robot-client -Dtest=RobotConfigApplierTest test`、`python scripts/ci/check_all.py`、`openspec validate --changes/--specs`、`git diff --check`；真红验证。
- **提交**：单独本地 commit（不 push），change 保持活动直至五项全部收口。
