# Spec Delta

## Purpose

定义 GSID 基准的单一配置来源契约：C++ 只有一个 `GSBaseIndex` 配置来源，Java 单 Gate 部署下 SHALL 由 `ServerConfig.xml` 的 `gate.server.id` 单一真值贯通建战下发、SS 注册回包与 Gate 注册，SHALL NOT 维护第二套常量或默认值 0。

## ADDED Requirements

### Requirement: GSID 基准 SHALL 以 gate.server.id 为单一来源

`MatchmakingService.defaultGateServerId`、`SsAskRegisteHandler` 下发的 `AskRegisteRet.basegsid`、`GateServerConnector` 的注册 gsid SHALL 全部来自 `ServerConfig.xml` 的 `gate.server.id`，SHALL NOT 保留默认 0、`BASE_GS_ID` 硬编码或第二套 GSID 值；C++ 实证与部署形态差异见 `design.md`「C++ 语义实证结论」。

#### Scenario: S3 GSID 三处 SHALL 同源且无第二套常量

- **WHEN** 核对 `cpp_lastwar/CentralServer/CSBattleMgr/CSKernel.cpp:62` 与 `conf/CSConfig/CSKernelCfg.xml` 的 `GSBaseIndex`（30000）、`Net/SceneSession.cpp:34` 的 `basegsid` 下发，并检查 Java 侧 `MatchmakingService` / `SsAskRegisteHandler` / `GateServerConnector` 三处的取值
- **THEN** Java 三处 SHALL 均来自 `gate.server.id`（单 Gate 部署值 1），源码 SHALL NOT 残留 `BASE_GS_ID` 硬编码或 `defaultGateServerId` 默认 0；C++ 的 30000 与 Java 的 1 属部署形态差异，SHALL NOT 改动协议 GSID 数值

#### Scenario: S4 真红拒绝 GSID 回退

- **WHEN** 把 `defaultGateServerId` 改回默认 0 或把 `basegsid` 改回硬编码常量
- **THEN** `GsidSingleSourceTest`（验收项 S4）SHALL FAIL，恢复后 SHALL GREEN
