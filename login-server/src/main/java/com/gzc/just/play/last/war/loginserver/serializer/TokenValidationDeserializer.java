package com.gzc.just.play.last.war.loginserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Token验证消息反序列化器
 * 处理Token验证请求
 * 
 * 注意：当前Token验证消息没有对应的protobuf定义，返回原始字节数组
 * 后续需要根据实际协议定义进行修改
 */
@Component
@MessageDeserializer(
    messageId = 4004, // TOKEN_VALIDATION
    messageType = byte[].class,
    module = "login-server",
    name = "TokenValidationDeserializer"
)
public class TokenValidationDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(TokenValidationDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        // 当前没有具体的protobuf消息类型，返回原始字节数组
        // 后续需要根据实际协议定义进行修改
        return bytes;
    }
}
