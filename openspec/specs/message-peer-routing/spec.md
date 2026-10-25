# message-peer-routing Specification

## Purpose
TBD - created by archiving change split-server-vs-client-msg-routing. Update Purpose after archive.
## Requirements
### Requirement: 消息 handler 注册 SHALL 声明发送方
每个 `SimpleMessageHandler` 实现 SHALL 通过 `@MessageHandler(peer = ...)` 声明其处理消息的发送方，取值与 proto 文件的发送方前缀一一对应（`GCTo*` → `GC`，`GSTo*` → `GS`，`CSTo*` → `CS`，`SSTo*` → `SS`，`BSTo*` → `BS`，`LSTo*` → `LS`）。注册表 SHALL 按 `(peer, msgId)` 索引。

#### Scenario: 不同发送方的同数值 msgId 可共存
- **WHEN** 某服务器注册 `GSToSS.ReportGCMsg`(16387, peer=GS) 与 `CSToSS.NotifyUserInfo`(16387, peer=CS)
- **THEN** 两者 SHALL 共存，各自按发送方分发，互不覆盖

#### Scenario: GC 与 GS 的同数值 msgId 可共存
- **WHEN** 某服务器注册 `GCToSS.AskMoveDir`(16387, peer=GC) 与 `GSToSS.ReportGCMsg`(16387, peer=GS)
- **THEN** 两者 SHALL 共存，互不覆盖

### Requirement: 同一发送方内的 msgId 冲突 SHALL 启动失败
注册表 SHALL NOT 静默覆盖。当同一服务器、同一发送方、同一 msgId 被多个 handler 注册时，系统 SHALL 抛出 `IllegalStateException`，日志 SHALL 列出冲突双方的 handler 名称与类名。

#### Scenario: 同发送方重复注册触发 fail-fast
- **WHEN** 两个 handler 在同一服务器以相同 peer 与相同 msgId 注册
- **THEN** 注册过程 SHALL 抛 `IllegalStateException`，且日志 SHALL 同时包含两个 handler 的 `getName()` 与 `getClass().getName()`

#### Scenario: 16387 冲突被显式暴露而非静默覆盖
- **WHEN** SceneServer 存在两个 peer=GS、msgId=16387 的 handler
- **THEN** SHALL 启动失败，且日志 SHALL 指出 `SceneReportGCMsgHandler` 与冲突方

#### Scenario: 不同发送方不构成冲突
- **WHEN** peer=CS 的 msgId=16387 与 peer=GS 的 msgId=16387 同时注册
- **THEN** SHALL NOT 抛异常

### Requirement: 服务器间消息 SHALL 按来源服务器选择发送方
服务器间消息不走 `ServerSession`，而由 `ServerConnectionManager` 回调处理。该路径 SHALL 依据回调提供的 `sourceType` 选择发送方，SHALL NOT 使用固定默认值。

#### Scenario: CentralServer 下发的消息按 CS 分发
- **WHEN** GateServer 收到来自 CentralServer 的 `CSToGS.OrderPostToGC`(24581)
- **THEN** SHALL 以 peer=CS 查表并路由到 `OrderPostToGCHandler`

#### Scenario: SceneServer 下发的消息按 SS 分发
- **WHEN** GateServer 收到来自 SceneServer 的 `SSToGS.OrderPostToGC`
- **THEN** SHALL 以 peer=SS 查表并路由到 `OrderPostToGCFromSSHandler`

### Requirement: 入站连接 SHALL 按服务器类型的发送方候选列表查找
ServerSession 处理的入站连接 SHALL 优先使用监听端口固定的 `MessagePeer`；其次使用连接在
`AskRegiste` 阶段登记到的 `MessagePeer`；两者都没有时 SHALL 按本服务器类型取得有序的发送方
候选列表，并按顺序查找首个命中的 handler：Gate / Login / Balance / RobotClient → GC；
CentralServer → GS 然后 SS；SceneServer → GS 然后 CS。首选发送方未命中时 SHALL 继续按后续
候选查找，SHALL NOT 直接判定为无 handler。

#### Scenario: 端口已固定时不再查候选
- **WHEN** 连接落在固定了发送方的监听端口上（如 CentralServer 的 GSPort 固定 GS）
- **THEN** SHALL 直接按固定值查表，SHALL NOT 再遍历候选列表

#### Scenario: 端口未固定且连接已登记
- **WHEN** 连接所在端口没有固定发送方，但该连接在 `AskRegiste` 阶段登记了 `MessagePeer`
- **THEN** SHALL 按登记值查表，SHALL NOT 回退候选

#### Scenario: 端口未固定且连接未登记
- **WHEN** 连接所在端口没有固定发送方且未登记
- **THEN** SHALL 按候选列表查找，行为与分端口改造前一致

（修订原因：候选列表只能表达"这个端口可能来哪些发送方"，无法表达"这条连接的对端是谁"；8194 在
GS→CS 与 SS→CS 两个方向字段布局完全相同，单端口上不可区分——实测补一个 peer=GS 的 8194 handler
会抢走 SceneServer 的登记请求。对齐 C++ 的 SSPort / GSPort 双端口。）

### Requirement: 已知数值重叠 SHALL 被显式登记并测试
项目 SHALL 维护并测试已知跨发送方的数值重叠清单，至少包含：
- SceneServer 接收：16385 / 16386 / 16387 / 16388（`GSToSS` vs `CSToSS` vs `GCToSS`）
- CentralServer 接收：8193 / 8194 / 8195 / 8196 / 8197（`GSToCS` vs `SSToCS` vs `GCToCS`）
- LoginServer 接收：40960 / 40961（`GCToLS` vs `BSToLS`）
- BalanceServer 接收：32768 / 32769 / 32770（`GCToBS` vs `GSToBS` vs `LSToBS`）

#### Scenario: 重叠清单测试覆盖四组数值
- **WHEN** 运行 `MessagePeerOverlapTest`
- **THEN** SHALL 断言四组数值在六个发送方下各自共存互不覆盖，且同一发送方内仍唯一

### Requirement: ReportGCMsg 转发入口的注释 SHALL 使用 GS 语义
转发器中用于包装转发的 msgId 常量与注释 SHALL 使用 `GSToSS` / `GSToCS` 语义；数值本身 SHALL NOT 改变。

#### Scenario: CentralMessageForwarder 不再误标 8195
- **WHEN** 阅读 `CentralMessageForwarder` 中 msgId 8195 的注释
- **THEN** 该注释 SHALL 标明它是 `GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg`，SHALL NOT 写作 `eMsgToGSToCSFromGC_AskComleteUserInfo`

