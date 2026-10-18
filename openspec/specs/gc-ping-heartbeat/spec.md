# gc-ping-heartbeat Specification

## Purpose
TBD - created by archiving change gs-reply-gc-ping-locally. Update Purpose after archive.
## Requirements
### Requirement: GateServer SHALL 本地应答客户端 AskPingSS
GateServer SHALL 处理 msgId 16385 (`GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS`)，并直接向同一客户端连接回复 `GSToGC.PingRet`(msgId=1)。GateServer SHALL NOT 将 16385 转发给 SceneServer。

#### Scenario: 大厅中未进战斗的玩家收到 PingRet
- **WHEN** GateServer 收到客户端的 AskPingSS(16385)，且该 session 尚未绑定任何战斗会话或 guid
- **THEN** GateServer SHALL 回复 PingRet（time 回显请求中的 time、flag=1），且 SHALL NOT 输出错误日志或跳过回包

#### Scenario: 已进入战斗的玩家同样由 GateServer 应答
- **WHEN** 处于战斗中的客户端发送 AskPingSS(16385)
- **THEN** SHALL 仍由 GateServer 本地回复 PingRet，SceneServer SHALL NOT 收到该消息

#### Scenario: 客户端不再因无下行而断线
- **WHEN** 客户端处于大厅且每秒发送一次 AskPingSS
- **THEN** gate-server 日志中 SHALL NOT 出现该客户端 session 的反复关闭与重建（session 号持续递增）

### Requirement: PingRet 的 msgId 与字段 SHALL 显式填充
GateServer 构造 `GSToGC.PingRet` 时 SHALL 显式设置 `msgid = eMsgToGCFromGS_GCAskPingRet(1)`、`time = AskPingSS.time`、`flag = 1`，SHALL NOT 依赖 proto2 optional enum 的默认值。

#### Scenario: 发出帧的 msgId 头为 1
- **WHEN** GateServer 向客户端写出 PingRet 帧
- **THEN** 帧体前 4 字节（小端）SHALL 等于 1，且 SHALL NOT 等于 0 (`eMsgToGCFromGS_Begin`)

#### Scenario: time 与 flag 字段取值
- **WHEN** 客户端 AskPingSS 的 time 字段为 T
- **THEN** 回包的 time SHALL 等于 T，flag SHALL 等于 1

### Requirement: SceneServer SHALL NOT 注册 16385 的消费方
SceneServer SHALL NOT 保留任何 msgId 16385 的消息入口（反序列化注册或 handler）。其 C++ 对应物 `CSSUser::GCAskPing()` 无调用点，属死代码。

#### Scenario: SceneServer 反序列化配置中不存在 16385
- **WHEN** SceneServer 启动并完成反序列化器注册
- **THEN** `SceneServerDeserializerConfig` 中 SHALL NOT 存在 msgId 16385 的注册项

#### Scenario: Gate 不再向 Scene 转发 ping
- **WHEN** GateServer 收到客户端 AskPingSS(16385)
- **THEN** gate-server 日志中 SHALL NOT 出现「Forwarded message 16385 to Scene Server」

