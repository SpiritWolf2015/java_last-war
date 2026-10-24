# gc-message-registration Specification

## Purpose

定义客户端（GC）消息在 Gate 侧的登记完整性要求与 Central 侧 ReportGCMsg 信封的分发约定：
消息必须同时具备 handler 与本模块反序列化器，既不能因缺口被静默丢弃，也不能在日志中显示为未识别。

## Requirements

### Requirement: Gate 侧 GC 消息必须成对登记 handler 与反序列化器

Gate 接收的客户端（GC）消息 SHALL 同时具备 (peer=GC, msgId) 的消息处理器与本模块
（module=gate-server, msgId）的反序列化器，二者缺一即视为登记不完整。

#### Scenario: 8287 在 Gate 侧具备完整登记

- **WHEN** 客户端发送 8287（GCToCS.RequestMatchTeamList）
- **THEN** Gate 能查到 handler 与反序列化器，消息被包装为 GSToCS.ReportGCMsg 转发给 Central，
  会话日志不得出现 No handler found

#### Scenario: 8195 在 gate-server 模块按 GC 语义解析

- **WHEN** 客户端发送 8195（GCToCS.AskComleteUserInfo）
- **THEN** Gate 使用 GCToCS.CompleteInfo 解析该消息，而不是 GS 语义的 GSToCS.ReportGCMsg

### Requirement: ReportGCMsg 信封按 othermsgid 分发到匹配服务

Central 的 ReportGCMsgHandler SHALL 按信封中的 othermsgid 分发到对应业务处理，匹配相关消息
SHALL 交由 MatchmakingService 处理。

#### Scenario: othermsgid=8287 分发到 pushDataOnlinePlayer

- **WHEN** Central 收到 8195 信封且 othermsgid 为 8287
- **THEN** 调用 MatchmakingService.handleRequestMatchTeamList，由其调用 MatchMgr.pushDataOnlinePlayer

#### Scenario: 8287 前置校验失败时回 AskRet

- **WHEN** 发起 8287 的 nsid 尚未创建匹配队伍，或 MatchMgr 不可用，或 pushDataOnlinePlayer 返回 false
- **THEN** 向该客户端回 AskRet(8287, errorCode)，errorCode 按原因分级，且不得静默丢弃请求

#### Scenario: 8287 成功路径不下发 AskRet

- **WHEN** pushDataOnlinePlayer 返回 true
- **THEN** 不下发 AskRet，队伍信息由 222/223（NotifyMatchTeamBaseInfo / NotifyMatchTeamPlayerInfo）下发

### Requirement: 会话日志按入站 peer 解析消息名

ServerSession 记录消息日志时 SHALL 使用入站连接的 peer 查询消息名，不得使用默认命名空间查询。

#### Scenario: GC 消息不再显示 Unknown

- **WHEN** Gate 收到 8193（登录）等注册在 GC 命名空间的客户端消息
- **THEN** 会话日志显示真实 handler 名称（如 SimpleLoginHandler / MatchMessageForwarder），
  不得显示 Unknown
