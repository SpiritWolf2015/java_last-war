package com.gzc.just.play.last.war.common.heartbeat;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

/**
 * 声明式注册跨服务器心跳协议的反序列化器。
 */
@Component
@MessageDeserializer(
    messageId = GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE,
    messageType = GSToCS.Asking.class,
    module = "server-heartbeat",
    name = "ServerHeartbeatPingDeserializer")
@MessageDeserializer(
    messageId = CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE,
    messageType = CSToGS.AskPing.class,
    module = "server-heartbeat",
    name = "ServerHeartbeatPongDeserializer")
public class ServerHeartbeatDeserializerConfig implements DeserializerConfigSource {
}
