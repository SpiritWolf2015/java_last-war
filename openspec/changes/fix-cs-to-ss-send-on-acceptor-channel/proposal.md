## Why

匹配达成后 central-server 向 SceneServer 下发 CSToSS.CreateBattle(16500) 时，日志打印 Sent CreateBattle to SceneServer battleId=1 ssId=1 表示成功，但 SceneServer 侧从未收到该消息：全量运行日志中 16500 只在启动时作为 handler/deserializer 注册出现过一次，没有任何 Received server message 16500 from central server 记录。后果是 SceneServer 里没有这场战斗，Unity 客户端的 AskEnterBattle(16386) 被 cannot resolve guid by netinfo 拒绝（回 AskRet errorCode=2），玩家卡在匹配 UI，选英雄与符文 UI 以及战斗场景都进不去。

根因是发送 API 与 channel 的 pipeline 不匹配：NetUtils.sendServerMessage() 写出的是 ServerToServerMessageDecoder.ServerMessage 对象，需要 pipeline 中存在 ServerToServerMessageEncoder；而 central-server 侧这些 channel 来自 acceptor（VirtualThreadNettyServer 接受的连接），其 pipeline 只有 NetUtils.addNettyCodec()（面向 int32LE msgId + payload 的 ByteBuf 线格式），因此该对象无法编码，写失败只落在 Netty 的 future 上，sendServerMessage 不抛异常，调用方得到 ok=true 并打印假成功日志。

同一条链路上其它 CS 到 SS 的消息（AskRegisteRet 16386、配置下发 16393/16417 等）用的是 NetUtils.sendMsg()，写的是 ByteBuf，所以能正常到达，这也反证线格式本身没问题，问题只在发送 API 的选择。

## What Changes

- 新增 server-to-server-message-send-api capability：服务器间消息 SHALL 按 channel 所属 pipeline 选择发送 API；向 acceptor 侧连接发送 SHALL 使用 NetUtils.sendMsg()，SHALL NOT 使用依赖 ServerToServerMessageEncoder 的 sendServerMessage()。
- 发送失败 SHALL 可观测：写失败 SHALL 被记录，SHALL NOT 出现日志报成功而对端没收到的假成功。
- 修正三处误用：MatchmakingService（建战下发 16500）、FinishBattleHandler（战斗结束回执）、UserStatusService（给 Gate 的 24581 指令）。
- 不改动任何线格式（A7 冻结线格式）：sendMsg 与 ServerToServerMessageDecoder 本来就是同一套小端 LengthField + int32LE msgId + payload 帧结构，对端解码逻辑无需变化。

## Capabilities

### New Capabilities
- server-to-server-message-send-api：服务器间消息发送 API 与 channel pipeline 的匹配规则，以及写失败必须可观测（禁止假成功日志）。

### Modified Capabilities
- match-battle-creation：建战下发的判定从调用返回成功收紧为消息 SHALL 送达且被 SceneServer 接收。

## Impact

- 涉及架构约束 A9（唯一消息路由归属）与 A7（冻结线格式）：本次只改发送 API 与失败可观测性，不改帧结构、不改 msgId、不改 handler 归属，因此不触碰 A7 的线格式本身，也不改变 A9 的归属判定。
- 涉及代码：central-server 的 MatchmakingService.java、FinishBattleHandler.java、UserStatusService.java，以及 common 的 NetUtils.java（失败可观测所需的辅助能力）。
- 影响联调链路：建战下发、战斗结束回执、CS 到 Gate 指令；修好后玩家可从匹配 UI 进入选英雄与符文及战斗场景。
- 无 C++ 语义变更（纯 Java 侧发送通道修复），按 .codebuddy/rules/移植文档沉淀规则.md 第 4 节不需要同步 SceneServerAnalysis。
