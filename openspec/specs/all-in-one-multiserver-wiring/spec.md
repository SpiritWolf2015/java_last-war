# all-in-one-multiserver-wiring Specification

## Purpose
定义 all-in-one 真实多服编排的可观察契约：端口以 ServerConfig.xml 的 Xxx.server.port 键为单一来源、robot 配置从同一快照精确注入、5 服启停链完整，且零引用空壳与过时缺口措辞清零。

## Requirements

### Requirement: all-in-one SHALL 以 ServerConfig.xml 的端口键为单一来源、精确注入 robot 配置，并保持真实多服启停链完整

all-in-one 编排 SHALL 以 `ServerConfig.xml` 的端口键为单一来源：5 个 `ServerType` 端口 SHALL 与 `Xxx.server.port` 一致且互异；`start()` SHALL 经 `RobotConfigApplier` 把 `robot.client.*` 精确注入 `RobotClientProperties`；`startRuntime` / `closeRuntime` SHALL 覆盖 5 服启停；零引用空壳 `AllInOneImportConfiguration.java` SHALL 删除，缺口措辞 SHALL 清零。细目见下方 S1 / S2 / S3。

#### Scenario: S1 端口映射单一来源且互异

- **WHEN** 用 `ServerConfigXml().load()` 读 `ServerConfig.xml` 并比对 5 个 `ServerType.getPort()`
- **THEN** 每个端口 SHALL 等于对应 `Xxx.server.port` 键的值，5 个端口 SHALL 两两互异
- **AND** `ServerType.java` SHALL NOT 残留 `"central", 6001`（central 真实端口为 60001）

#### Scenario: S2 robot 配置值从 XML 精确注入

- **WHEN** 以 `lastwar.netty.auto-start=false` 与自定义 `robot.client.*` 键构造快照并调用 `AllInOneRuntimeBootstrap.start()`
- **THEN** `getRobotProperties()` 的 `enabled` / `maxRobots` / `initialCount` / `login-server-port` SHALL 与快照一致（SHALL NOT 为默认值 false / 50 / 0 / 31001）
- **AND** 源码 SHALL 含 `configApplier.apply(config, robotProperties)`，SHALL NOT 含 `configure(new RobotClientManager(), new RobotClientProperties())`

#### Scenario: S3 真实启停链与空壳清理

- **WHEN** 检查 `AllInOneRuntimeBootstrap` 源码与 `all-in-one/src/main/java` 全部 Java 文件
- **THEN** `startRuntime` SHALL 含 5 个 `start(config, mode)` 调用、`closeRuntime` SHALL 含 5 个 `close()` 调用
- **AND** `AllInOneImportConfiguration.java` SHALL 不存在、`src/main` SHALL NOT 残留 `AllInOneImportConfiguration` 引用、缺口措辞 SHALL 清零
