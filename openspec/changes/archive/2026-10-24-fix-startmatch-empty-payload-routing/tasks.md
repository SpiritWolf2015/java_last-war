## 1. 空 payload 反序列化

- [x] 1.1 GenericProtobufDeserializer：bytes == null 返回 null；bytes.length == 0 解析为默认实例并跳过解密/解压分支
- [x] 1.2 新增 GenericProtobufDeserializerTest：空 payload 返回默认实例、null payload 返回 null

## 2. 8287 RequestMatchTeamList 接线

- [x] 2.1 CentralMessageForwarder 的 @GcForward 增加 8287
- [x] 2.2 GateServerDeserializerConfig 增加 RequestMatchTeamListDeserializer（8287 → GCToCS.RequestMatchTeamList）
- [x] 2.3 ReportGCMsgHandler 增加 MSG_ID_REQUEST_MATCH_TEAM_LIST 分支与内层消息解析
- [x] 2.4 MatchmakingService 新增 handleRequestMatchTeamList：调用 MatchMgr.pushDataOnlinePlayer，失败按原因回 AskRet(8287, 1/2/3)，成功不下发
- [x] 2.5 新增 ReportGCMsgHandlerMatchTeamListTest：验证 othermsgid=8287 分发到 MatchmakingService

## 3. gate 侧 8195 登记

- [x] 3.1 GateServerDeserializerConfig 增加 CompleteInfoDeserializer（8195 → GCToCS.CompleteInfo，GC 语义）

## 4. 会话日志命名空间

- [x] 4.1 ServerSession 中 4 处 getMessageName(messageId) 改为 getMessageName(messageId, inboundPeer())

## 5. 验证

- [x] 5.1 mvn -pl common test 通过（36 个用例）
- [x] 5.2 mvn -pl central-server test 通过（58 个用例）
- [x] 5.3 mvn -pl scene-server test 通过（受 common 改动影响）
- [x] 5.4 mvn install -DskipTests 全模块 BUILD SUCCESS
- [x] 5.5 重启 all-in-one 后回归：点击开始匹配出现 Player nsid {} started matching；8287 未建队回 AskRet(8287, errorCode=1)；日志不再出现 Submitted message Unknown
