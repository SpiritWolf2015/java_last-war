# C++服务器网络连接架构分析

## 概述

本文档详细分析了C++游戏服务器系统中的网络连接架构，包括Unity客户端的连接方式以及各服务器间的TCP连接关系。

## 网络连接架构图

```
Unity客户端/Robot ←→ GateServer ←→ CentralServer ←→ SceneServer
                        ↓           ↓         ↓
                    LoginServer  BalanceServer LogServer
                        ↓           ↓         ↓
                    第三方SDK      Robot    RemoteConsole
```

## Unity客户端/Robot连接分析

### 1. Unity客户端连接架构

Unity客户端只维持一个TCP连接到GateServer，不直接连接其他服务器。所有消息都通过GateServer进行转发：

```
Unity客户端 ──TCP──> GateServer ──TCP──> CentralServer ──TCP──> SceneServer
                         │
                         └─TCP──> LoginServer (通过GateServer转发)
```

**证据**：
1. Robot项目中的连接流程代码显示：
   - 首先连接LoginServer进行认证（通过GateServer转发）
   - 然后连接BalanceServer获取GateServer地址
   - 最后连接GateServer进行游戏通信
   - 所有游戏消息都发送给GateServer，由GateServer转发给相应服务器

2. Robot的消息处理代码中：
   - `HandleMsgFalter()`函数处理来自LoginServer的消息（通过GateServer转发）
   - `HandleMsg()`函数处理来自GateServer的消息
   - 没有直接与SceneServer或其他服务器的连接代码

3. Robot发送的消息代码中：
   - 所有消息都通过`m_pRobotMgr->PostMsg(m_n32NSID, pMsg, pMsg.msgnum())`发送给GateServer
   - 没有直接发送给其他服务器的代码

### 2. Robot连接架构

Robot连接架构与Unity客户端类似，但增加了对BalanceServer的直接连接：

```
Robot ──TCP──> LoginServer
  │
  └─TCP──> BalanceServer ──TCP──> GateServer ──TCP──> CentralServer ──TCP──> SceneServer
                                            │
                                            └─TCP──> Robot (游戏消息)
```

**证据**：
1. Robot项目中的`OnMsg_NotifySdkLoginResult()`处理LoginServer返回的登录结果
2. `OnMsg_NotifyServerAddr()`处理BalanceServer返回的服务器地址
3. `OnMsg_NotifyGateServerInfo()`处理GateServer返回的网关服务器信息
4. 后续的游戏消息都通过GateServer处理

## C++服务器TCP连接分析

### 1. GateServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| 客户端监听 | GCListenPort | Unity客户端/Robot | 处理客户端连接和消息 |
| 负载均衡监听 | BSListenPort | BalanceServer | 接收负载均衡请求 |

**证据**：
1. `GSKernel.h`中的`SGSConfig`结构体定义：
   ```cpp
   SIPAddr sGCListenIP;    //网关监听地址
   INT32 n32GCListenPort;    //网关监听端口
   SIPAddr sBSListenIP;     //负载监听地址
   INT32 n32BSListenPort;   //负载监听端口
   ```

2. `GSKernel.cpp`中的配置加载：
   ```cpp
   m_sGSConfig.n32GCListenPort = atoi(m_pXMLEle->FirstChildElement("ListenPort")->GetText());
   m_sGSConfig.n32BSListenPort = atoi(m_pXMLEle->FirstChildElement("BSPort")->GetText());
   ```

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| CentralServer | 1 | 转发客户端消息，接收中央服务器指令 |

**证据**：
1. `GSKernel.h`中的`CSNetSessionId`成员变量：
   ```cpp
   INT32 m_CSNetSessionId;  //与中央服务器的连接ID
   ```

2. `GSKernel.h`中的`TransToCS()`函数：
   ```cpp
   INT32 TransToCS(const char* sMsgBuffer, int n32MsgLen, int n32MsgID, int n32TransID, int gcNetID);
   ```

### 2. CentralServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| SceneServer监听 | SSNetListenerPort | SceneServer | 处理场景服务器连接 |
| GateServer监听 | GSNetListenerPort | GateServer | 处理网关服务器连接 |
| RemoteConsole监听 | RCNetListenerPort | RemoteConsole | 处理远程管理控制台连接 |

**证据**：
1. `CSKernel.h`中的`SCSKernelCfg`结构体：
   ```cpp
   INT32 n32SSNetListenerPort;   //场景服务器监听端口
   INT32 n32GSNetListenerPort;   //网关服务器监听端口
   INT32 n32RCNetListenerPort;   //远程管理控制台监听端口
   ```

2. `CSKernel.h`中的连接信息数组：
   ```cpp
   SSSNetInfo* m_psSSNetInfoList;  //场景列表信息
   SGSNetInfo* m_psGSNetInfoList;  //网关列表信息
   SRCNetInfo* m_psRCNetInfoList;  //场景列表信息
   ```

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| 无 | 0 | CentralServer作为中心节点，不接受连接 |

### 3. SceneServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| 无 | 无 | 无 | SceneServer不直接监听外部连接 |

**证据**：
1. `SSBattleMgr.h`中没有监听端口配置
2. SceneServer通过CentralServer接收所有消息

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| CentralServer | 1 | 接收中央服务器指令，上报战斗状态 |

**证据**：
1. `SSBattleMgr.h`中的消息处理函数：
   ```cpp
   INT32 OnMsgFromCS(const char* pData, int n32DataLength, int n32MsgID);
   ```

### 4. LoginServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| 客户端认证监听 | 未明确 | Unity客户端/Robot | 处理客户端认证请求 |

**证据**：
1. `SDKAsynHandler.h`中的`CheckLogin()`函数处理登录请求

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| 第三方SDK服务器 | 多个 | 验证用户凭证 |

**证据**：
1. `SDKAsynHandler.h`中使用libcurl进行HTTP请求：
   ```cpp
   struct ConnInfo {
       CURL *easy;
       int platformid;
       string resData;
   };
   ```

### 5. BalanceServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| 负载均衡监听 | BSListenPort | Unity客户端/Robot | 分配最优GateServer |

**证据**：
1. 从GateServer的配置中可以看出GateServer会连接BalanceServer

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| 无 | 0 | BalanceServer仅提供负载均衡服务 |

### 6. LogServer网络连接

#### 监听端口 (TCP Listeners)

| 端口类型 | 监听端口 | 连接方 | 功能 |
|---------|----------|--------|------|
| 日志接收监听 | 未明确 | 所有服务器 | 接收各服务器的日志消息 |

**证据**：
1. `LogHandler.cpp`中创建监听器：
   ```cpp
   CLogNetSessionMgr* pSessionMgr = new CLogNetSessionMgr;
   INetSessionMgr::GetInstance()->CreateListener(port, 102400, 102400, 0, &gClientSessionFactory);
   ```

#### 对外连接 (TCP Connectors)

| 连接目标 | 连接数 | 功能 |
|---------|--------|------|
| 数据库服务器 | 1 | 存储日志数据 |

**证据**：
1. `LogHandler.cpp`中的数据库操作：
   ```cpp
   INT32 nRet = pConn->ExecQuery(sMsg.log_str());
   ```

## 消息转发机制

### 1. Unity客户端消息转发流程

```
Unity客户端 → GateServer → CentralServer → SceneServer
              ↓            ↓            ↓
          验证用户     业务逻辑处理   战斗逻辑处理
```

**证据**：
1. `GSKernel.h`中的消息处理函数：
   ```cpp
   INT32 OnMsgFromGC(INT32 n32NSID, const char* pMsg, int n32MsgLength, int n32MsgID);
   INT32 OnMsgFromCS(const char* pMsg, int n32MsgLength, int n32MsgID, int n32TransID, int n32GcNetID);
   INT32 OnMsgFromSS(CGSSSInfo *piSSInfo, const char* pMsg, int n32MsgLength, int n32MsgID, int n32TransID, int n32GcNetID);
   ```

2. `GSKernel.cpp`中的消息转发函数：
   ```cpp
   INT32 TransToCS(const char* sMsgBuffer, int n32MsgLen, int n32MsgID, int n32TransID, int gcNetID);
   INT32 TransToSS(CGSSSInfo *piSSInfo, const char* sMsgBuffer, int n32MsgLen, int n32MsgID, int n32TransID, int gcNetID);
   ```

### 2. 服务器间消息处理

各服务器通过定义的消息处理器函数处理接收到的消息：

| 服务器 | 消息处理函数 | 消息来源 |
|--------|-------------|----------|
| GateServer | OnMsgFromCS() | CentralServer |
| GateServer | OnMsgFromSS() | SceneServer |
| GateServer | OnMsgFromGC() | Unity客户端/Robot |
| CentralServer | OnMsgFromGS() | GateServer |
| CentralServer | OnMsgFromSS() | SceneServer |
| SceneServer | OnMsgFromCS() | CentralServer |
| SceneServer | OnMsgFromGC() | Unity客户端/Robot(通过GateServer转发) |

## 网络架构特点

1. **单一客户端连接**：Unity客户端只维持一个到GateServer的TCP连接，简化了客户端网络管理

2. **消息转发机制**：GateServer作为消息中转站，负责客户端与各服务器之间的消息转发

3. **中心化架构**：CentralServer作为中心节点，协调各个服务器之间的通信

4. **专用服务器**：每个服务器专注于特定功能，通过明确的接口进行通信

5. **异步消息处理**：各服务器使用异步方式处理网络消息，提高系统性能

6. **协议统一**：所有服务器间通信使用Protocol Buffers序列化，确保协议一致性

## 总结

C++服务器系统采用了典型的"客户端-网关-业务服务器"架构：

1. **Unity客户端**：只维持一个TCP连接到GateServer，简化了客户端网络管理

2. **GateServer**：
   - 监听2个端口：客户端连接和负载均衡请求
   - 维护1个到CentralServer的连接
   - 作为消息中转站，处理客户端与各服务器之间的消息转发

3. **CentralServer**：
   - 监听3个端口：SceneServer、GateServer和RemoteConsole
   - 作为中心节点，协调各服务器之间的通信
   - 不对外建立连接

4. **SceneServer**：
   - 不监听外部端口
   - 维护1个到CentralServer的连接
   - 专注于战斗逻辑处理

5. **LoginServer**：
   - 监听1个端口处理客户端认证
   - 对外连接第三方SDK服务器验证用户凭证

6. **BalanceServer**：
   - 监听1个端口处理负载均衡请求
   - 不对外建立连接

7. **LogServer**：
   - 监听1个端口接收各服务器的日志
   - 对外连接数据库服务器

这种架构设计使得系统具有良好的扩展性和维护性，各服务器职责明确，通信协议统一。