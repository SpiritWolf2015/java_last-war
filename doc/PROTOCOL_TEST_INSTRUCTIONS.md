# 协议兼容性测试说明

## 概述
本说明描述如何测试Java服务器与Unity客户端的协议兼容性。

## 测试步骤

### 1. 启动Gate Server
在命令行中运行：
```bash
cd gate-server
mvn spring-boot:run
```

服务器将在40001端口启动，等待客户端连接。

### 2. 运行测试客户端
在另一个命令行中运行：
```bash
cd test-client
java -cp "target/classes;../common/target/classes" com.gzc.just.play.last.war.test.client.ProtocolTestClient
```

### 3. 预期结果
1. 服务器日志显示：
   ```
   Client connected: /127.0.0.1:xxxxx
   Handling login request from: /127.0.0.1:xxxxx
   Login request: username=testuser, deviceId=device123
   Login successful for user: testuser
   Received heartbeat from client
   ```

2. 客户端日志显示：
   ```
   Connecting to 127.0.0.1:40001
   Connected to 127.0.0.1:40001
   Sending login request: username=testuser, deviceId=device123
   Login response: Login successful
   ```

## 测试用例

### 登录测试
测试客户端登录请求：
- 消息ID: 8193 (CG_USER_LOGIN)
- 请求内容: username, password, deviceId
- 预期响应: GS_LOGIN_RESP (5) 包含成功状态

### 心跳测试
测试客户端心跳请求：
- 消息ID: 8192 (CG_HEARTBEAT)
- 预期响应: GS_PING_RESP (1) 包含时间戳

## 故障排除

### 编译错误
如果遇到编译错误，请运行：
```bash
mvn clean compile -DskipTests
```

### 连接错误
1. 确保Gate Server正在40001端口运行
2. 检查防火墙设置
3. 确保没有其他应用程序占用40001端口

### 消息解析错误
1. 检查MessageDecoder和MessageEncoder的实现
2. 确保消息格式与Unity客户端匹配
3. 验证消息ID与MessageConstants中定义一致

## 下一阶段测试

一旦基本协议测试通过，可以测试：
1. 快速战斗请求 (CG_QUICK_BATTLE = 8197)
2. 英雄选择请求 (CG_SELECT_HERO = 8201)
3. 战斗加载完成 (CG_LOAD_COMPLETE = 8204)

## 结论

这些测试验证了Java服务器的基本协议兼容性，是确保Unity客户端能够连接的关键步骤。