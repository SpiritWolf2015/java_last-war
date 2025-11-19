package com.gzc.just.play.last.war.test.serializer;

import com.gzc.just.play.last.war.common.serializer.AutoMessageDeserializerFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 测试客户端模块的消息反序列化器工厂
 * 使用自动扫描机制，无需手动注册反序列化器
 */
@Component
public class TestMessageDeserializerFactory extends AutoMessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(TestMessageDeserializerFactory.class);
    
    public TestMessageDeserializerFactory() {
        super("test-client");
        logger.info("Created Test client message deserializer factory with auto-scanning");
    }
}