# server-to-server-message-send-api Specification

## Purpose
TBD - created by archiving change fix-cs-to-ss-send-on-acceptor-channel. Update Purpose after archive.
## Requirements
### Requirement: 服务器间消息 SHALL 按 channel 所属 pipeline 选择发送 API，且发送结果 SHALL 可观测

向另一台服务器下发消息时，系统 SHALL 按目标 channel 的 pipeline 形态选择发送入口：
acceptor 侧连接（pipeline 只装了长度帧编解码）SHALL 走写 ByteBuf 的发送入口；
只有装了服务器间对象编码器的连接 SHALL 走写消息对象的发送入口。
任一种发送失败 SHALL 被记录（含消息 ID 与目标地址），SHALL NOT 出现调用方判定成功
而对端从未收到的静默丢弃。

#### Scenario: acceptor 侧连接下发服务器间消息时对端 SHALL 收到

- **WHEN** 服务器通过 acceptor 侧连接（pipeline 只装了长度帧编解码）向对端下发一条服务器间消息
- **THEN** 对端 SHALL 解码出该消息 ID 并进入其消息处理器，SHALL NOT 因无法编码而被丢弃

#### Scenario: 发送 API 与目标 pipeline 不匹配时 SHALL 留下失败日志

- **WHEN** 某次发送写出的对象类型在该 channel 的 pipeline 中没有对应的出站编码器
- **THEN** 系统 SHALL 记录一条含消息 ID 与目标地址的失败日志，SHALL NOT 打印发送成功

#### Scenario: 切换发送入口 SHALL 不改变线格式

- **WHEN** 同一条服务器间消息分别用写 ByteBuf 的入口与写消息对象的入口发出
- **THEN** 两者在网络上 SHALL 是逐字节相同的帧（小端长度字段含自身 + 小端消息 ID + protobuf 载荷），
  对端解码逻辑 SHALL NOT 有任何变化

