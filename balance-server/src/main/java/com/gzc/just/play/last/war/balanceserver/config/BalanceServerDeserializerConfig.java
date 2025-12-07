package com.gzc.just.play.last.war.balanceserver.config;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.gctobs.GCToBS;
import org.springframework.stereotype.Component;

/**
 * Balance Server Message Deserializer Configuration
 */
@Component
@MessageDeserializer(
    messageId = 32770, // eMsgToBSFromGC_OneClinetLogin
    messageType = GCToBS.OneClinetLogin.class,
    module = "balance-server",
    name = "OneClinetLoginDeserializer"
)
public class BalanceServerDeserializerConfig {
    // Declarative configuration only
}