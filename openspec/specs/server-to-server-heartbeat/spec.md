# server-to-server-heartbeat Specification

## Purpose
TBD - created by archiving change align-server-to-server-heartbeat-with-cpp. Update Purpose after archive.
## Requirements
### Requirement: 服务器间心跳 SHALL 只有 C++ 的三条链路，且按方向注册 handler

服务器间心跳 SHALL 只存在三条链路，消息与回包 SHALL 与 C++ 一致：

| 方向 | 请求 | 回包 |
|---|---|---|
| GateServer → CentralServer | `GSToCS.Asking` 8193 | `CSToGS.AskPing` 24577 |
| GateServer → SceneServer | `GSToSS.AskPing` 16385 | `SSToGS.AskPingRet` 24577 |
| SceneServer → CentralServer | `SSToCS.AskPing` 8193 | `CSToSS.PingRet` 16385 |

LoginServer 与 BalanceServer SHALL NOT 参与服务器间心跳（既不发送也不注册 handler）。
心跳消息 SHALL 按 (发送方 namespace, msgId) 分方向注册 handler；
8193 / 16385 / 24577 三个数值均被多个命名空间共用，SHALL NOT 依赖 msgId 单值判断来源。

#### Scenario: Gate 只给 central 与 scene 发心跳
- **WHEN** `ServerConnectionManager` 的心跳周期到达
- **THEN** SHALL 只向 CENTRAL_SERVER（8193）与 SCENE_SERVER（16385）发送
- **AND** SHALL NOT 向 LOGIN_SERVER / BALANCE_SERVER 发送任何心跳

#### Scenario: 登录/余额服务器不再报 8193 无 handler
- **WHEN** all-in-one 运行一个心跳周期
- **THEN** 日志 SHALL NOT 出现 `No handler found for message: Unknown (ID: 8193) ... for server: LoginServer`
      或 `... for server: BalanceServer`

#### Scenario: 同值不同义的心跳请求共存于 CentralServer
- **WHEN** CentralServer 收到 GS 发来的 8193（peer=GS）与 SS 发来的 8193（peer=SS）
- **THEN** SHALL 分别路由到 GS 与 SS 两个 handler，前者回 `CSToGS.AskPing`(24577)，后者回 `CSToSS.PingRet`(16385)
- **AND** 两者 SHALL NOT 互相覆盖

#### Scenario: 回包按来源解析
- **WHEN** Gate 收到 24577 的回包
- **THEN** 来自 CS 的 SHALL 按 `CSToGS.AskPing` 解析，来自 SS 的 SHALL 按 `SSToGS.AskPingRet` 解析

#### Scenario: Scene 补齐到 Central 的心跳
- **WHEN** SceneServer 的心跳周期到达
- **THEN** SHALL 向 CentralServer 发送 `SSToCS.AskPing`(8193)
- **AND** 收到 `CSToSS.PingRet`(16385) 后 SHALL 只记录往返耗时，SHALL NOT 影响战斗主循环

