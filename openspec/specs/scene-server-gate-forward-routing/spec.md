# scene-server-gate-forward-routing Specification

## Purpose
TBD - created by archiving change remove-ss-direct-movedir-handler. Update Purpose after archive.
## Requirements
### Requirement: SceneServer 的 msgId 16387 SHALL 唯一绑定到 ReportGCMsgHandler
SceneServer 的消息注册表 MUST 保证 msgId 16387 解析到的 handler 是 `SceneReportGCMsgHandler`。任何以 `GCToSS.MsgNum` 常量作为 `getMessageId()` 返回值的 handler MUST NOT 注册到 `MessageHandler.ServerType.SCENE_SERVER`。

#### Scenario: 启动时 16387 只有一个注册者
- **WHEN** SceneServer 完成 handler 扫描与注册
- **THEN** 注册表 msgId=16387 SHALL 解析为 `SceneReportGCMsgHandler`，且启动日志中 `(ID: 16387) in server: SceneServer` 的 `Registered message handler` 记录 SHALL 只出现一次

#### Scenario: Gate 转发的 ReportGCMsg 被正确分发
- **WHEN** SceneServer 收到 `GSToSS.ReportGCMsg`(16387)，其 `othermsgid=16387`(AskMoveDir)
- **THEN** SHALL 进入 `ReportGCMsgHandler.handleMoveDir(...)`，且 SHALL NOT 输出 `Unexpected message type for AskMoveDir`

#### Scenario: 进战斗主链不再被丢弃
- **WHEN** GateServer 转发 `AskEnterBattle`(16386) 的 ReportGCMsg 到 SceneServer
- **THEN** SHALL 进入 `ReportGCMsgHandler.handleAskEnterBattle(...)`，并输出 `[BATTLE_FLOW] ReportGCMsg received`

### Requirement: SceneServer SHALL NOT 保留 GC 直连时代的消息入口
SceneServer SHALL NOT 注册任何以「客户端直连 SceneServer」为假设的 handler。客户端只连 GateServer，SceneServer 的所有客户端消息 MUST 经 `GSToSS.ReportGCMsg` 包装送达。

#### Scenario: scene-server 中不存在 GCToSS 语义的外层 handler 注册
- **WHEN** 扫描 scene-server 全部 `SimpleMessageHandler` 实现
- **THEN** 任何 handler 的 `getMessageId()` SHALL NOT 返回来源于 `GCToSS.MsgNum` 的值

#### Scenario: 16387 上的 GC 直连 handler 已被移除
- **WHEN** 检查 scene-server 源码
- **THEN** SHALL NOT 存在 `AskMoveDirHandler` 类

#### Scenario: 16385 上的 GC 直连 handler 已被移除
- **WHEN** 检查 scene-server 源码
- **THEN** SHALL NOT 存在 `AskPingSSHandler` 类（由 change `gs-reply-gc-ping-locally` 移交：ping 改由 GateServer 本地应答）

### Requirement: 16387 的归属 SHALL 由自动化测试锁定
回归测试 SHALL 断言 SceneServer 注册表中 16387 的归属，防止再次被静默覆盖。

#### Scenario: 归属断言失败时测试不通过
- **WHEN** 有新的 handler 以 16387 注册到 SceneServer 并覆盖了 `SceneReportGCMsgHandler`
- **THEN** 回归测试 SHALL 失败，并指出实际解析到的 handler 名称

#### Scenario: 归属断言正常通过
- **WHEN** 运行 `ReportGCMsgHandlerRoutingTest`
- **THEN** 从注册表按 16387 取 handler，其 `getName()` SHALL 等于 `SceneReportGCMsgHandler`

