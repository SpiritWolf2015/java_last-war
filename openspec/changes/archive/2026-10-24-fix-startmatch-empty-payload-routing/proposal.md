## Why

Unity 客户端点击「开始匹配」后服务端完全无响应。logs/all-in-one-server.log 显示 Gate 确实收到了 8284
（GCToCS.AskStartMatch）并分发到 handler，但紧接着报：

```
WARN  GenericProtobufDeserializer - Cannot deserialize null or empty bytes for AskStartMatch
ERROR ServerSession - Failed to deserialize message: Unknown (ID: 8284)
```

根因是客户端对「只有 optional 字段且未赋值」的消息序列化后 body 为 0 字节，而 GenericProtobufDeserializer
把 0 字节当作解析失败返回 null，ServerSession 随即丢弃整条消息——Central 永远收不到开始匹配请求。

排查过程中还暴露两处登记缺口：8287（RequestMatchTeamList）在 Gate 侧既无 handler 也无反序列化器
（submitMessage error,No handler found for message: Unknown (ID: 8287)）；8195（CompleteInfo）在
gate-server 模块无反序列化器，却因 all-in-one 全局表中同值的 GSToCS.ReportGCMsg 而使启动自检
checkMissingDeserializers() 漏报。此外 ServerSession 日志恒定打印 Unknown，把一次成功分发的消息伪装成
未识别消息，直接误导了本次定位。

## What Changes

- **0 字节 payload 按 protobuf 语义解析为默认实例**：GenericProtobufDeserializer.deserialize(byte[]) 中
  bytes.length == 0 不再返回 null，改为解析为默认实例；bytes == null 仍返回 null。
- **8287 接入 GC→CS 转发链**：CentralMessageForwarder 的 @GcForward 补 8287；
  GateServerDeserializerConfig 补 RequestMatchTeamListDeserializer；ReportGCMsgHandler 增加 8287 分支；
  MatchmakingService 新增 handleRequestMatchTeamList()（移植
  C++ CCSBattleMgr::OnMsgFromGC_QuestMatchTeamList → MatchMgr.pushDataOnlinePlayer），失败回 AskRet，
  成功路径不下发（与 C++ 一致，队伍信息由 222/223 下发）。
- **补齐 gate 侧 8195 反序列化器**：GateServerDeserializerConfig 增加 CompleteInfoDeserializer
  （GCToCS.CompleteInfo，GC 语义；与 GS 语义的 GSToCS.ReportGCMsg 同值不同义）。
- **修正 ServerSession 日志命名空间**：4 处 getMessageName(messageId) 改为
  getMessageName(messageId, inboundPeer())，GC 消息不再误查 GS 表而显示 Unknown。

## Capabilities

### New Capabilities

- `empty-payload-deserialization`: protobuf 线格式中 0 字节 body 必须解析为默认实例，不得判定为解析失败丢弃消息
- `gc-message-registration`: 客户端（GC）消息必须在 Gate 侧成对登记 handler 与反序列化器，且启动自检能按模块发现缺口

### Modified Capabilities

<!-- 无 spec 级行为变更：ServerSession 日志仅修正显示用的命名空间，不改变分发语义 -->

## Impact

- common：GenericProtobufDeserializer（所有模块的反序列化行为）、ServerSession（所有模块的会话日志）。
- gate-server：CentralMessageForwarder（转发 8287）、GateServerDeserializerConfig（新增 8287/8195 解析）。
- central-server：ReportGCMsgHandler（新增 8287 分发）、MatchmakingService（新增 8287 处理）。
- 客户端可观测变化：未建队时发起 8287 会收到 AskRet(8287, errorCode=1)——与 C++ 返回
  eEC_UnKnownError 一致，替代此前「服务端静默无响应」。
- 需全量 mvn install 后重启 all-in-one 生效（改动落在 common，其余模块依赖其产物）。
