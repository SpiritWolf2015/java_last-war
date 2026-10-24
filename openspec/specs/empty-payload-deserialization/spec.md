# empty-payload-deserialization Specification

## Purpose

定义 protobuf 线格式中 0 字节 payload 的处理约定：客户端对「只有 optional 字段且未赋值」的消息
（如 GCToCS.AskStartMatch）序列化后 body 为 0 字节，服务端必须按协议语义解析为默认实例，
不得判定为解析失败并丢弃消息。

## Requirements

### Requirement: 0 字节 payload 必须解析为默认实例

反序列化器反序列化 protobuf 消息时，若 payload 长度为 0，SHALL 返回该消息类型的默认实例，
不得返回 null，也不得判定为解析失败。0 字节是 protobuf 的合法编码，等价于所有字段取默认值。

#### Scenario: 空 body 的 AskStartMatch 被正常投递

- **WHEN** Gate 收到客户端消息 8284（GCToCS.AskStartMatch）且消息体长度为 0
- **THEN** 反序列化返回 AskStartMatch 默认实例，消息被投递给对应 handler 并转发到 Central，
  会话日志不得出现 Failed to deserialize

#### Scenario: null payload 仍视为解析失败

- **WHEN** 反序列化器入参为 null
- **THEN** 返回 null，ServerSession 记录解析失败并丢弃该消息

### Requirement: 空 payload 不进入解密与解压分支

对长度为 0 的 payload，反序列化器 SHALL 直接解析默认实例，跳过解密与解压缩处理。

#### Scenario: 配置了压缩的空 payload

- **WHEN** 反序列化器启用了压缩或加密选项，且收到 0 字节 payload
- **THEN** 直接返回默认实例，不执行解密/解压，也不因解压失败而返回 null
