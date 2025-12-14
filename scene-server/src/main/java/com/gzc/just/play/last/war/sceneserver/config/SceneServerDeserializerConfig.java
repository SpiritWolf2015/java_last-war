package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import org.springframework.stereotype.Component;

/**
 * Scene Server 统一反序列化配置（仿 RobotClientDeserializerConfig 风格）
 */
@Component
@MessageDeserializer(
    messageId = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskPingSS_VALUE, // 16385 GC->SS Ping
    messageType = GCToSS.AskPingSS.class,
    module = "scene-server",
    name = "AskPingSSDeserializer"
)
public class SceneServerDeserializerConfig {
}
