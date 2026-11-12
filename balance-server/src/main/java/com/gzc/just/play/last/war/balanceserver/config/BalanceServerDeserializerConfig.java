package com.gzc.just.play.last.war.balanceserver.config;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.DeserializerConfigSource;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;

/**
 * Balance Server 消息反序列化器配置
 */
@Component
@MessageDeserializer(
    messageId = 32770, // eMsgToBSFromGC_OneClinetLogin
    messageType = GCToBS.OneClinetLogin.class,
    module = "balance-server",
    name = "OneClinetLoginDeserializer")
public class BalanceServerDeserializerConfig implements DeserializerConfigSource {
    // 仅声明式配置，不含业务逻辑
}
