## Context

服务器间通信在本仓库里有两条发送路径，二者的线格式字节完全相同，但入口类型不同：

1. NetUtils.sendMsg(channel, msgId, protobufMessage)：手工拼 ByteBuf（int32LE msgId + payload），
   由 LengthFieldPrepender 补长度字段。适用于 pipeline 里装了 NetUtils.addNettyCodec() 的 channel，
   也就是所有 acceptor 侧连接（VirtualThreadNettyServer.initChannel，VirtualThreadNettyServer.java:293
   注释明确写了 acceptor 不再区分客户端/服务器间，统一走 addNettyCodec）。
2. NetUtils.sendServerMessage(channel, msgId, protobufMessage)：写出 ServerMessage 对象，
   依赖 pipeline 里的 ServerToServerMessageEncoder。该 encoder 只装在
   ServerConnectionManager 主动连出的连接上（ServerConnectionManager.java:451-453）。

两者编码出的字节一致：ServerToServerMessageEncoder 写的也是
int32LE length（含自身）+ int32LE msgId + payload，与 addNettyCodec + sendMsg 的组合逐字节等价，
因此切换发送 API 不改变任何线格式。

故障形态：central-server 的三处代码拿的是 acceptor 侧 channel（handler 的 ctx.channel()、
SceneServerRegistry 登记的 channel），却调用了 sendServerMessage()。Netty 找不到能编码
ServerMessage 的 outbound handler，write 以失败结束，但 sendServerMessage 不抛异常
（失败只在 ChannelFuture 上），调用方拿到 ok=true 并打印发送成功日志，消息实际被丢弃。

- MatchmakingService.java:765：CSToSS.CreateBattle(16500) 到 SceneServer 没收到建战请求，
  客户端 AskEnterBattle 被 cannot resolve guid by netinfo 拒绝（AskRet errorCode=2），卡在匹配 UI。
- FinishBattleHandler.java:69：CSToSS.FinishBattleResponse 战斗结束回执发不出去。
- UserStatusService.java:373：给 Gate 的 24581 指令发不出去。

同进程（all-in-one）下 scene 与 central 只隔一条 TCP，问题与跨进程部署无关，是纯 API 误用。

## Goals / Non-Goals

**Goals:**
- 让 CS 到 SS / CS 到 GS 的下发真正到达对端（首要目标：建战下发 16500）。
- 写失败可观测：任何一次发送失败 SHALL 留下 WARN 或 ERROR 日志，禁止日志报成功而对端没收到。
- 保持线格式与 msgId 完全不变，对端解码与 handler 归属逻辑零改动。

**Non-Goals:**
- 不改帧结构、不引入新协议、不升级 protobuf 或 msgpack。
- 不给 acceptor pipeline 补装 ServerToServerMessageEncoder（会与 LengthFieldPrepender 重复加长度字段）。
- 不重构 ServerConnectionManager 的路由与心跳逻辑。
- 不动 MatchmakingService 里走 ServerConnectionManager 的 legacy 分支（那条连接的 pipeline 有 encoder，用法正确）。
- 不涉及 C++ 语义，不改动 BattleSession。

## Decisions

### 决策 1：acceptor 侧 channel 一律改用 NetUtils.sendMsg()

MatchmakingService.java:765、FinishBattleHandler.java:69、UserStatusService.java:373
三处的目标 channel 都来自 acceptor，SHALL 改为 NetUtils.sendMsg(channel, msgId, message)。

理由：sendMsg 写 ByteBuf，正是 addNettyCodec 期望的入站与出站形态；字节层面与
sendServerMessage 完全等价，对端 ServerToServerMessageDecoder 无需任何改动。
同一条链路上已验证可达的消息（AskRegisteRet 16386、配置下发 16393/16417）用的就是 sendMsg。

MatchmakingService 里的 legacy 分支（centralServerConnector.getConnectionManager().trySendMsg(...)）
保持不动：它走的是 ServerConnectionManager 的 client 连接，pipeline 有 encoder。

### 决策 2：发送失败统一可观测，放在 NetUtils 内部

在 NetUtils 的两个发送方法里，对 writeAndFlush 返回的 ChannelFuture 加失败监听器：
失败时记一条 WARN（含 msgId、目标地址、channel 是否 active 与失败原因），成功路径不打日志。
这样不需要调用方逐个改，也不改变成功路径的行为（监听器只在失败时触发日志）。

同时消除假成功：任何一次失败都会留下日志，不再出现日志报成功而对端没收到的形态。

### 决策 3：不新增类

改动落在既有文件内：NetUtils（失败监听）、三处调用点（换 API）。
不新增 service / facade / util 类，本次是发送通道修正，不是新能力。

## Risks / Trade-offs

- 监听器开销：每次发送挂一个 ChannelFutureListener。Netty 监听器本身很轻，
  且只在失败时打日志；广播类高频发送（每帧数百条）只增加一次对象分配，可接受。
- sendMsg 与 sendServerMessage 长期并存：二者字节等价但入口类型不同，仍存在再次误用的风险。
  缓解方式：在两个方法的 Javadoc 上写清各自适用的 pipeline，并在本次 change 的 spec 里把规则固化。
- 修复后才会暴露下游问题：建战下发打通后 SceneServer 真正开始建战斗，
  可能暴露 CreateBattleHandler 之后的第二处卡点（例如 userNetRegistry 的 guid 解析）。
  这属于预期内的分阶段暴露，不在本 change 内预先修。

## Architecture Principles Compliance

按 openspec/architecture-principles.md 评审清单 1-16 逐条核对：

1. SRP：未变。NetUtils 仍只负责线格式组装与写出；三处调用点仍只负责业务下发。
   失败日志属于发送这一职责内的可观测性，未把业务逻辑塞进 NetUtils。
2. OCP：扩展方式是在既有 NetUtils 方法内加监听器，不修改对端解码器与 handler 归属表。
3. LSP：不涉及继承与多态。
4. DIP：调用点仍依赖 NetUtils 静态方法与注入的 registry / connector，未引入新的具体依赖。
5. ISP：不涉及接口变更。
6. LoD：调用点仍只接触自己的 channel 与 NetUtils，未新增跨层访问。
7. CARP：不涉及继承复用。
8. A1（BattleSession 边界）：不适用。本次不触碰 scene-server 的 BattleSession。
9. A2（单例由 Spring 持有）：不适用。未新增进程级单例，未引入 getInstance()。
10. A3（虚拟线程走 VirtualExecutors）：不适用。未新增异步执行，Netty 监听器在 eventLoop 上回调，不新建线程。
11. A4（服务发现只认 Nacos）：不适用。不改连接建立与注册逻辑，未加任何静态兜底。
12. A5（共享连接路由唯一归属）：不改变路由判定。消息到达对端后仍由
    ServerConnectionManager 按 (namespace, msgId) 判唯一归属；本次只是让消息能真正到达。
13. A6（完整复刻 C++、不抄死代码、回写文档）：不适用。非 C++ 移植改动，无 C++ 语义变更，
    按 .codebuddy/rules/移植文档沉淀规则.md 第 4 节不需要同步 SceneServerAnalysis，归档说明中会显式注明。
14. A7（battle 内 ID 对齐 C++）：不适用。不涉及 objguid 与 battleId 编码。
15. A8（线格式契约）：触及但不违反。两种发送 API 产出的字节逐字节等价
    （ServerToServerMessageEncoder 与 addNettyCodec + sendMsg 都是
    int32LE length 含自身 + int32LE msgId + payload），切换 API 不改变任何一端的解码行为，
    msgId 与 protobuf 契约均未变化。
16. A9（外部源码只读）：未触碰 cpp_lastwar 与 unity_lastwar，仅读取日志与代码，改动全在 java_last-war。
