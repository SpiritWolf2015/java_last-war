package com.gzc.just.play.last.war.gateserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import org.springframework.stereotype.Component;

/**
 * Gate Server Message Deserializer Configuration
 */
@Component
@MessageDeserializer(
    messageId = 8193, // eMsgToGSToCSFromGC_AskLogin
    messageType = GCToCS.Login.class,
    module = "gate-server",
    name = "GateLoginDeserializer"
)
@MessageDeserializer(
    messageId = 24581, // eMsgToGSFromCS_OrderPostToGC
    messageType = CSToGS.OrderPostToGC.class,
    module = "gate-server",
    name = "OrderPostToGCDeserializer"
)
public class GateServerDeserializerConfig {
}