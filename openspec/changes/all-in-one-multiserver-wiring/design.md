## 背景与范围裁定

用户裁定（2026-11-24）：大工程组五项全部实施，每项独立 openspec change + 单独本地 commit，按依赖顺序逐批验证；本 change 为第 5 项（最后一项）。前四项 `cluster-mysql-redis` / `robot-config-injection` / `central-jdbc-repositories` / `scene-constructor-injection` 已完成并保持活动。

实证结论（见 proposal.md Why）：`startRuntime` / `closeRuntime` 于 `1279062e` 已接线，真实缺口是端口枚举错值、robot 配置未注入、空壳未清理、过时措辞与过时文档，以及缺少可控门禁验证。

## 决策 1：端口映射单一来源

- `ServerType` 5 个枚举端口以 `ServerConfig.xml` 的 `Xxx.server.port` 为唯一事实来源；修正 `CENTRAL_SERVER` 的 `6001 → 60001`，与 `CentralRuntimeBootstrap.start()` 的 `intConfig(config, "central.server.port", 60001)` 一致。
- `ServerHealthChecker.checkTcpConnection()` 用 `serverType.getPort()` 连 TCP；修正后健康巡检连到真实监听端口，不再误判 UNHEALTHY。
- 另 4 个枚举端口（login 31001 / gate 40001 / scene 50001 / balance 7001）实测已与 XML 一致，保持不变。
- 枚举在类加载时固定，SHALL NOT 改成运行时读 config 的「动态端口」（会破坏 `ServerType` 作为纯值枚举的职责，且属过度设计）；一致性改由 `AllInOneMultiServerWiringTest` 的 S1 静态门禁锁定。
- `CODEBUDDY.md:175` 过时端口段按规则 29 订正为「共用同一份 `ServerConfig.xml`」的事实；Docker 部署层的宿主→容器端口映射属部署配置，不在本 change 范围（低风险组已定口径）。

## 决策 2：robot 集成复用 RobotConfigApplier

- `AllInOneRuntimeBootstrap` 新增 `private final RobotConfigApplier configApplier` 与 `private RobotClientProperties robotProperties`。
- `start()` 中把 `robotConfig.configure(new RobotClientManager(), new RobotClientProperties())` 改为：先 `new RobotClientProperties()` → `configApplier.apply(config, robotProperties)` → `robotConfig.configure(new RobotClientManager(), robotProperties)`。
- SHALL NOT 引入第二套配置读取；`RobotConfigApplier` 是 change `robot-config-injection` 交付的 `ProcessService`，all-in-one 已依赖 robot-client 模块，可直接复用。
- 新增包级 `getRobotProperties()` 供同包门禁断言注入结果，SHALL NOT 用反射读私有字段。

## 决策 3：空壳清理与措辞订正

- `git rm` 删除零引用 `AllInOneImportConfiguration.java`；语义锁 S3 扫描 `all-in-one/src/main/java` 断言无残留引用。
- `AllInOneRuntimeBootstrap` 类 Javadoc 删除「可控门禁与已知缺口（决策 12，骨架 + 登记缺口）」整段，改为「可控门禁与真实启动链路」：写明 5 服端口由 XML 单一来源提供、`ServerType.getPort()` 为镜像、robot 配置由 `RobotConfigApplier` 注入。
- SHALL NOT 残留「决策 12 / 另开 change / 骨架 + 登记缺口 / central 6001 / 空壳」措辞（`Java代码格式规范.md` 规则 29）。

## 决策 4：可控门禁与真红

新建 `AllInOneMultiServerWiringTest`（`src/test`，A10 形态豁免但仍一文件一主体、显式 for 循环、无 lambda / 方法引用 / 匿名类 / 嵌套类型）。三个 scenario 全部以 `lastwar.netty.auto-start=false` 快照运行，不真 bind、不真连 Nacos、不真起 robot：

- **S1**：`ServerConfigXml().load()` 读 XML，5 个 `ServerType.getPort()` 与对应 `Xxx.server.port` 逐一相等、5 值互异；`ServerType.java` SHALL NOT 残留 `"central", 6001`。
- **S2**：自定义 `robot.client.*` 快照 + `auto-start=false`，`bootstrap.start()` 后 `getRobotProperties()` 的 `enabled` / `maxRobots` / `initialCount` / `login-server-port` SHALL 与快照一致（区分默认值）；源码含 `configApplier.apply(config, robotProperties)`、SHALL NOT 含旧 `configure(new RobotClientManager(), new RobotClientProperties())`。
- **S3**：`startRuntime` 含 5 个 `start(config, mode)`、`closeRuntime` 含 5 个 `close()`；空壳文件不存在、`src/main` 无残留引用；缺口措辞清零。

**真红验证**：`ServerType` 改回 6001（S1 FAIL）、删除 `configApplier.apply(...)` 行（S2 FAIL）、删除 `((SceneRuntimeBootstrap) runtime).start(config, mode)` 行（S3 FAIL）；恢复后全 GREEN。

## Architecture Principles Compliance

| # | 判定 |
|---|------|
| 1 SRP | 满足：`ServerType` 只作端口值枚举，`AllInOneRuntimeBootstrap` 只做编排与委托，配置注入交 `RobotConfigApplier` |
| 2 OCP | 满足：端口一致性靠门禁锁定，无需改业务类内部查找逻辑 |
| 3 LSP | 满足：不改任何类的对外行为契约，枚举常量值修正不改变类型层次 |
| 4 DIP | 满足：`RobotConfigApplier` 经字段显式装配，SHALL NOT 容器反查 / static 兜底 |
| 5 ISP | 满足：不新增接口方法；空标记契约不动 |
| 6 LoD | 满足：`AllInOneRuntimeBootstrap` 把注入后的 properties 交给 `AllInOneRobotConfig`，不越层读取 |
| 7 CARP | 满足：组合持有 `configApplier`，无新增继承层次 |
| 8 A1 BattleSession | 不适用：本 change 不触碰 `BattleSession` |
| 9 A2 业务单例与配置 | 满足：无 Spring 注解 / `getInstance()` / 容器反查；robot 配置构造期从 XML 读取后显式注入 |
| 10 A3 VirtualExecutors | 不适用：不新增异步 / 线程 |
| 11 A4 Nacos / 配置兜底 | 满足：不改服务发现路径，SHALL NOT 加静态 / 本地兜底 |
| 12 A5 路由唯一归属 | 不适用：不含共用实例 / 连接的路由分派变更 |
| 13 A6 完整复刻与死代码 | 满足：无 C++ 移植语义；零引用空壳删除，SHALL NOT 留桩 |
| 14 A7 battle ID | 不适用 |
| 15 A8 线格式 | 不适用 |
| 16 A9 只读外部源码 | 满足：所有写入落在 `java_last-war/` 内 |
| 17 A10 一文件一主体 | 满足：删除 1 个空壳、不新增生产类；新增测试类单一顶层类型，显式 for 循环，无 lambda / 方法引用 / 匿名类 / 嵌套类型 / enum-switch |
| 18 A10 P1/P5/P6 | 满足：`CENTRAL_SERVER` 常量值改动不是枚举值增删（P5 不触发）；新增字段 / 包级 getter 属 P1 结构变更，本次按停服更新处理，`HOTSWAP_PATCH_MODE=1` 下由 diff 审查阻断 patch |

## Open Questions

- 无。端口单一来源、robot 注入复用、空壳删除、文档订正与可控门禁方式均按实测与用户裁定确定；Docker 部署层端口映射差异明确排除在本 change 范围外。
