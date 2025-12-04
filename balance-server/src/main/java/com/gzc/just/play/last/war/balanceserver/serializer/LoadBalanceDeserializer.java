package com.gzc.just.play.last.war.balanceserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 负载均衡消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 2002, // LOAD_BALANCE
    messageType = byte[].class,
    module = "balance-server",
    name = "LoadBalanceDeserializer"
)
public class LoadBalanceDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(LoadBalanceDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
