# Java-Unity 协议兼容性文档

## 概述
Java服务器已更新为与Unity客户端协议兼容，使用小端序通信，与C++服务器保持一致。

## 关键变更

### 1. 消息格式
- **Unity/C++客户端**: `[4字节总长度][4字节消息ID][消息体]`（小端序）
- **Java服务器**: 更新为与Unity客户端格式匹配
- **TCP粘包处理**: 使用Netty内置的`LengthFieldBasedFrameDecoder`和`LengthFieldPrepender`解决

### 2. 字节序
- **字节序**: 使用小端序（Little-Endian）与C++服务器兼容
- **配置示例**:
  ```java
  pipeline.addLast("decoder", new LengthFieldBasedFrameDecoder(
      ByteOrder.LITTLE_ENDIAN,   // 小端序
      1024*1024,             // 最大帧长度
      0,                      // 长度字段偏移量
      4,                      // 长度字段长度
      0,                      // 长度调整值
      4,                      // 初始跳过字节数
      false                    // 快速失败
  ));
  ```

### 3. 消息ID
- **客户端到服务器**: 8192+范围（如8193登录请求，8192心跳请求）
- **服务器到客户端**: 0-100范围（如5登录响应，1心跳响应）

### 4. 消息类型
- **登录请求**: ID 8193（0x2001）
- **登录响应**: ID 5（0x0005）
- **心跳请求**: ID 8192（0x2000）
- **心跳响应**: ID 1（0x0001）

### 5. 序列化
- **Java序列化**: 使用`JavaSerializer`类实现Java内置序列化
- **工具类**: `NetUtils`类提供统一的发送消息接口
- **消息类**: 实现了`Serializable`接口的Protobuf兼容类

### 6. 工具类实现
- **NetUtils类**: 
  ```java
  public static void javaSerializeAndSendMsg(Channel channel, int msgId, Serializable netMsg) {
      byte[] msgData = JavaSerializer.objectToByteArray(netMsg);
      io.netty.buffer.ByteBuf buffer = io.netty.buffer.Unpooled.buffer();
      buffer.order(ByteOrder.LITTLE_ENDIAN);
      buffer.writeIntLE(msgId);
      buffer.writeBytes(msgData);
      channel.writeAndFlush(buffer);
  }
  ```

- **JavaSerializer类**: 
  ```java
  public static byte[] objectToByteArray(Serializable obj) throws IOException {
      // Java内置序列化实现
  }
  ```

## 测试结果

### 连接测试
- 客户端成功连接到服务器
- 服务器正确分配会话ID

### 登录流程
1. 客户端发送登录请求（消息ID 8193）
2. 服务器正确解析并处理登录请求
3. 服务器返回登录响应（消息ID 5）
4. 客户端接收并成功解析登录响应

### 心跳机制
1. 客户端定期发送心跳请求（消息ID 8192）
2. 服务器正确解析并返回心跳响应（消息ID 1）
3. 心跳机制正常运行，连接保持活跃

### 实际日志示例
```
服务器端:
2025-11-17T11:17:01.709 INFO: Received message from client: messageId=8193
2025-11-17T11:17:01.716 INFO: Login successful for user: testuser
2025-11-17T11:17:01.723 INFO: send msg id=5,dataLen=217

客户端端:
11:17:01.594 INFO: send msg id=8193,dataLen=213
11:17:01.734 INFO: Received message from server: messageId=5, bodyLength=217
11:17:01.734 INFO: Login response: LoginResponse{result=0, message='Login successful', ...}
```

## 技术要点

### 1. 小端序与C++服务器兼容
- 使用`writeIntLE()`和`readIntLE()`方法
- 确保与x86/Windows平台C++服务器字节序一致

### 2. TCP粘包问题解决方案
- 使用`LengthFieldBasedFrameDecoder`自动处理帧边界
- 使用`LengthFieldPrepender`自动添加长度前缀
- 避免手动解析长度字段的复杂逻辑

### 3. 消息处理流水线
- 解码器 → 业务处理器 → 编码器的标准流水线
- 解码器和编码器处理协议格式，业务处理器只关注业务逻辑

## 后续工作

1. **完整身份验证**: 实现数据库验证和用户管理
2. **更多消息处理器**: 添加匹配、战斗等消息类型支持
3. **数据库集成**: 实现用户数据持久化
4. **错误处理**: 完善错误响应和异常处理机制
5. **性能优化**: 优化消息处理性能和内存使用