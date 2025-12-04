package com.gzc.just.play.last.war.centralserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 排行榜消息反序列化器
 */
@Component
@MessageDeserializer(
    messageId = 3004, // RANKING
    messageType = byte[].class,
    module = "central-server",
    name = "RankingDeserializer"
)
public class RankingDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(RankingDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        return bytes;
    }
}
