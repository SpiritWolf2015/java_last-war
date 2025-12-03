package com.gzc.just.play.last.war.robotclient.serializer;

import com.gzc.just.play.last.war.common.serializer.AutoMessageDeserializerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * RobotClient 模块的消息反序列化器工厂
 * 使用自动扫描机制，无需手动注册反序列化器
 */
@Component
public class RobotMessageDeserializerFactory extends AutoMessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(RobotMessageDeserializerFactory.class);
    
    public RobotMessageDeserializerFactory() {
        super("robot-client");
        logger.info("Created Robot client message deserializer factory with auto-scanning");
    }
}