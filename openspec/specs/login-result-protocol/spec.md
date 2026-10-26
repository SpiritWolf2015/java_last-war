# login-result-protocol Specification

## Purpose

约定 LoginServer → 客户端的登录结果（512 `LoginResult`）与 BS 地址列表（513 `ServerBSAddr`）的下发时机、字段语义与错误码：512 是登录失败专用消息，认证成功只下发 513；`ServerInfo.ServerState` 按客户端枚举填 `0`（Fluent）。

## Requirements


### Requirement: 登录成功只下发 BS 地址列表
当客户端登录认证通过时，LoginServer SHALL 只向该客户端下发 `eMsgToGCFromLS_NotifyServerBSAddr`(513)，并且 MUST NOT 下发 `eMsgToGCFromLS_NotifyLoginResult`(512)。513 中的服务器实例 SHALL 取自 Nacos 中 `tcpReady=true` 的 balance-server 实例。

#### Scenario: 认证成功后不触发客户端登录失败
- **WHEN** 客户端发送 40961 `GCToLS.AskLogin` 且 `AuthService.authenticate` 返回成功
- **THEN** LoginServer 只发送 513 `LSToGC.ServerBSAddr`
- **THEN** LoginServer 不发送 512 `LSToGC.LoginResult`
- **THEN** 客户端不会调用 `LoginCtrl.LoginFail()`，不弹出"请重新登录"面板

#### Scenario: Nacos 无可用 balance-server 实例
- **WHEN** 认证成功但在 `lastwar.nacos.wait-timeout-ms` 内拿不到 `tcpReady=true` 的 balance-server 实例
- **THEN** LoginServer 仍只发送 513（`serverinfo` 为空列表），不发送 512

### Requirement: 登录失败时才下发 LoginResult
LoginServer SHALL 仅在登录失败（消息类型异常、uin 为空、认证失败）时下发 512 `LSToGC.LoginResult`，其 `result` 字段 MUST 为非 0 的错误码值，并且 MUST NOT 使用用户 ID 或其他业务标识充当 `result`。

#### Scenario: uin 为空
- **WHEN** `AskLogin.uin` 为空或纯空白
- **THEN** LoginServer 下发 512，`result` 为非 0 错误码（当前取值 -1）
- **THEN** 不下发 513

#### Scenario: 消息类型无法识别
- **WHEN** 收到的 40961 消息体既不是 `byte[]` 也不是 `GCToLS.AskLogin`
- **THEN** LoginServer 下发 512，`result` 为非 0 错误码（当前取值 -2）
- **THEN** 不下发 513

#### Scenario: 认证失败
- **WHEN** `AuthService.authenticate` 返回失败
- **THEN** LoginServer 下发 512，`result` 为非 0 错误码（当前取值 -1）
- **THEN** 不下发 513

### Requirement: ServerBSAddr 服务器状态字段语义
LoginServer 组装 `LSToGC.ServerBSAddr` 时，SHALL 将每个 `ServerInfo.ServerState` 设置为 `0`（客户端枚举 `Fluent` = 正常），MUST NOT 设置为 `1`（`Busy`）或 `2`（`HouseFull`）。

#### Scenario: 下发服务器列表状态为正常
- **WHEN** LoginServer 组装 513 消息中的 `ServerInfo`
- **THEN** 每个 `ServerInfo.ServerState` 等于 0
- **THEN** 客户端服务器列表中该服务器显示为 `Fluent`（正常），而非 `Busy`