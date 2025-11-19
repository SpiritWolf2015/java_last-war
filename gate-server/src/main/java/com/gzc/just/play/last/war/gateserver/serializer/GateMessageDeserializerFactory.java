package com.gzc.just.play.last.war.gateserver.serializer;

import com.gzc.just.play.last.war.common.serializer.AutoMessageDeserializerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Gate服务器模块的消息反序列化器工厂
 * 使用自动扫描机制，无需手动注册反序列化器
 */
@Component
public class GateMessageDeserializerFactory extends AutoMessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(GateMessageDeserializerFactory.class);
    
    public GateMessageDeserializerFactory() {
        super("gate-server");
        logger.info("Created Gate server message deserializer factory with auto-scanning");
    }
}