## ADDED Requirements

### Requirement: 消息 handler 注册 SHALL 声明命名空间
每个 `SimpleMessageHandler` 实现 SHALL 声明其所属命名空间：`CLIENT`（客户端→服务器，如 GCToGS / GCToSS / GCToCS）或 `SERVER`（服务器→服务器，如 GSToSS / GSToCS / CSToGS / SSToGS）。注册表 SHALL 按 `(namespace, msgId)` 索引，SHALL NOT 按 msgId 单一索引。

#### Scenario: 同数值不同命名空间可共存
- **WHEN** 某服务器同时注册 namespace=CLIENT 的 msgId=8195 与 namespace=SERVER 的 msgId=8195
- **THEN** 两者 SHALL 共存，各自按来源分发，互不覆盖

#### Scenario: 客户端连接上的消息按 CLIENT 命名空间分发
- **WHEN** 客户端连接上收到 msgId=8195
- **THEN** SHALL 路由到 namespace=CLIENT 的 handler，SHALL NOT 路由到 namespace=SERVER 的 handler

#### Scenario: 服务器间连接上的消息按 SERVER 命名空间分发
- **WHEN** 服务器间连接上收到 msgId=8195 (`GSToCS.ReportGCMsg`)
- **THEN** SHALL 路由到 namespace=SERVER 的 handler，SHALL NOT 路由到 namespace=CLIENT 的 handler

### Requirement: 同命名空间内的 msgId 冲突 SHALL 导致启动失败
注册表 SHALL NOT 静默覆盖。当同一服务器、同一命名空间、同一 msgId 被多个 handler 注册时，系统 SHALL 抛出 `IllegalStateException`，日志 SHALL 列出冲突双方的 handler 名称与类名。

#### Scenario: 重复注册触发 fail-fast
- **WHEN** 两个 handler 在同一服务器以相同 namespace 与相同 msgId 注册
- **THEN** 注册过程 SHALL 抛 `IllegalStateException`，且日志 SHALL 同时包含两个 handler 的 `getName()` 与 `getClass().getName()`

#### Scenario: 16387 冲突被显式暴露而非静默覆盖
- **WHEN** SceneServer 存在两个 namespace=SERVER、msgId=16387 的 handler
- **THEN** SHALL 启动失败，且日志 SHALL 指出 `SceneReportGCMsgHandler` 与冲突方

#### Scenario: 不同命名空间不构成冲突
- **WHEN** namespace=CLIENT 的 msgId=8195 与 namespace=SERVER 的 msgId=8195 同时注册
- **THEN** SHALL NOT 抛异常

### Requirement: 已知重叠数值段 SHALL 被显式登记并测试
项目 SHALL 维护并测试已知的 GC 与 GS 数值重叠清单：SceneServer 的 16385 / 16386 / 16387（`GSToSS` vs `GCToSS`），CentralServer 的 8193 / 8194 / 8195 / 8196 / 8197（`GSToCS` vs `GCToCS`）。

#### Scenario: SceneServer 重叠值在 SERVER 命名空间内唯一
- **WHEN** 运行 `MessageNamespaceOverlapTest`
- **THEN** SHALL 断言 16385 / 16386 / 16387 在 SceneServer 的 SERVER 命名空间内各自只有唯一注册者

#### Scenario: CentralServer 重叠值在 SERVER 命名空间内唯一
- **WHEN** 运行 `MessageNamespaceOverlapTest`
- **THEN** SHALL 断言 8193 / 8194 / 8195 / 8196 / 8197 在 CentralServer 的 SERVER 命名空间内各自只有唯一注册者

### Requirement: ReportGCMsg 转发入口的常量与注释 SHALL 使用 GS 语义
转发器（`SceneMessageForwarder` / `CentralMessageForwarder`）中用于包装转发的 msgId 常量与注释 SHALL 使用 `GSToSS` / `GSToCS` 语义，SHALL NOT 使用 `GCToSS` / `GCToCS` 语义描述。数值本身 SHALL NOT 改变。

#### Scenario: CentralMessageForwarder 不再误标 8195
- **WHEN** 阅读 `CentralMessageForwarder` 中 msgId 8195 的注释
- **THEN** 该注释 SHALL 标明它是 `GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg`，SHALL NOT 写作 `eMsgToGSToCSFromGC_AskComleteUserInfo`

#### Scenario: 转发数值保持不变
- **WHEN** 本 change 完成后 GateServer 向 CentralServer 转发客户端消息
- **THEN** 线上 msgId SHALL 仍为 8195，客户端与服务器间协议 SHALL NOT 发生变化
