## 背景与范围裁定

用户裁定（2026-11-24）：大工程组五项全部实施，每项独立 openspec change + 单独本地 commit，按依赖顺序逐批验证；本 change 为第 2 项。其余三项（central Repository JDBC、scene @Inject、all-in-one 真实链路）另开 change。

## 决策 1：配置装配落点与可控门禁

`RobotRuntimeBootstrap.start()` 会构建 Dagger 图、扫描 handler、按 `autoConnect` 订阅 Nacos，直接以 `start()` 作配置读取验收入口会触网且绑定大量无关装配。故 SHALL 把配置读取收敛到独立类：

- `RobotConfigApplier` → `robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/config/`，单一顶层类型、实现 `ProcessService` 空标记契约，实例方法 `apply(ServerConfig, RobotClientProperties)`。
- 构造器无参、内部持有 `ServerConfigXml`（实例方法，SHALL NOT 用 static）；`apply` SHALL NOT 触网、SHALL NOT 构建图。
- `RobotRuntimeBootstrap` 持有 `RobotConfigApplier` 字段，`start()` 内 `properties = serverConfig.robotClientProperties(); configApplier.apply(config, properties);` 一行委托。
- 测试直接 `new RobotConfigApplier().apply(config, props)`，完全可控。

## 决策 2：配置键与默认值口径

`ServerConfig.xml` 补齐下列键，取值一律经 `ServerConfigXml.textConfig / intConfig / longConfig / boolConfig` 并显式传默认值（SHALL NOT 隐式兜底）：

| 键 | 默认值 | 目标字段 |
|---|---|---|
| `robot.client.enabled` | true | `enabled` |
| `robot.client.service-wait-timeout-ms` | 60000 | `serviceWaitTimeoutMs` |
| `robot.client.max-robots` | 50 | `maxRobots` |
| `robot.client.initial-count` | 0 | `initialCount` |
| `robot.client.initial-robot-id` | 10000 | `initialRobotId` |
| `robot.client.heartbeat-interval-ms` | 10000 | `heartbeatInterval` |
| `robot.client.reconnect-interval-ms` | 5000 | `reconnectInterval` |
| `robot.client.login-server-host` / `login-server-port` | 127.0.0.1 / 31001 | `loginServer` |
| `robot.client.gate-server-host` / `gate-server-port` | 127.0.0.1 / 40001 | `gateServer` |
| `robot.client.default.username-prefix` / `password` / `nickname-prefix` | test_robot / 123456 / TestRobot | `robotDefault` |
| `robot.client.default.sex` / `header-id` / `platform-id` | 1 / 1 / 0 | `robotDefault` |

嵌套 `ServerConfig` / `RobotDefaultConfig` 对象 SHALL 就地 `setXxx(...)`（复用 `RobotClientProperties` 已构造的默认对象），SHALL NOT 新建同名 `ServerConfig`（与 `common.config.ServerConfig` 撞名，规则 31 要求避免类型歧义）。`lastwar.robot.auto-connect` 属启动开关、不是 properties 字段，仍由 `start()` 读取，不纳入 applier。

## 决策 3：缺口措辞订正

`RobotServerConfiguration` 类 Javadoc、「已知缺口（决策 11）」段落、`initialRobotConfig()` 的「完整配置值精确化登记后续 change」SHALL 改为已精确注入的现状表述，SHALL NOT 保留「注释描述 A、代码做 B」（规则 29）。

## 决策 4：验收测试

新建 `robot-client/src/test/.../robotclient/config/RobotConfigApplierTest.java`（`src/test`，A10 形态豁免但仍一文件一主体、显式 `for` 循环、无 lambda / 匿名类 / 嵌套类型 / enum-switch）。三个 scenario：

- **S1**：以完整 `ServerConfig` 快照调用 `apply`，SHALL 断言 10 个字段（含嵌套 host / port / default 6 字段）与快照值一致。
- **S2**：`ServerConfig.xml` SHALL 含全部新增键；缺失键时 applier SHALL 回退到显式默认值而非 0 / null。
- **S3**：`RobotRuntimeBootstrap` 源码 SHALL 含 `configApplier.apply(config, properties)` 且 SHALL NOT 残留「决策 11」缺口措辞。

**真红验证**：分别把某个键名改错、把 applier 的字段赋值删掉、把 `start()` 改回散读，对应 scenario SHALL FAIL；恢复后 GREEN。

## Architecture Principles Compliance

| # | 判定 | 说明 |
|---|------|------|
| 1 SRP | 满足 | `RobotConfigApplier` 只做配置读取与注入；启动壳只做一行委托 |
| 2 OCP | 满足 | 通过新增类扩展，SHALL NOT 改 `RobotClientProperties` 契约 |
| 3 LSP | 不适用 | 无继承 / 子类变更 |
| 4 DIP | 满足 | 启动壳依赖 `ProcessService` 语义，配置读取细节下沉降到独立类 |
| 5 ISP | 满足 | `ProcessService` 为空标记契约，不新增方法 |
| 6 LoD | 满足 | applier 只访问 `ServerConfig` 快照与 `RobotClientProperties`，不跨层反查 |
| 7 CARP | 满足 | 用组合持有 `ServerConfigXml`，无继承 |
| 8 A1 BattleSession | 不适用 | 不触碰战斗逻辑 |
| 9 A2 业务单例与配置 | 满足 | 无 Spring 注解、无 `getInstance()`、无容器反查；配置构造期从 XML 读取并显式注入 |
| 10 A3 VirtualExecutors | 不适用 | 无异步线程 |
| 11 A4 Nacos / 配置兜底 | 满足 | 缺失键用显式默认值（配置文件契约），SHALL NOT 静默返回 0 / null 而不声明默认值 |
| 12 A5 路由唯一归属 | 不适用 | 不触碰路由 |
| 13 A6 完整复刻与死代码 | 满足 | 无 C++ 移植语义；10 个字段全部注入，SHALL NOT 留默认值占位 |
| 14 A7 battle ID | 不适用 | 不触碰 ID |
| 15 A8 线格式 | 不适用 | 不触碰协议 |
| 16 A9 只读外部源码 | 满足 | 所有写入落在 `java_last-war/` 内 |
| 17 A10 一文件一主体 | 满足 | 新增 2 个类各自单一顶层类型，显式 `for` 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch |
| 18 A10 P1/P5/P6 | 满足 | 新增类与字段属 P1 结构变更；本次按停服更新处理，`HOTSWAP_PATCH_MODE` 下由 diff 审查阻断 patch |

## Open Questions

- 无。键名、默认值、落点与验收方式均按实测与用户裁定确定。
