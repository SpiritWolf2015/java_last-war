package com.gzc.just.play.last.war.loginserver.serializer;

import com.gzc.just.play.last.war.common.annotation.MessageDeserializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 密码重置消息反序列化器
 * 处理密码重置请求
 * 
 * 注意：当前密码重置消息没有对应的protobuf定义，返回原始字节数组
 * 后续需要根据实际协议定义进行修改
 */
@Component
@MessageDeserializer(
    messageId = 4005, // PASSWORD_RESET
    messageType = byte[].class,
    module = "login-server",
    name = "PasswordResetDeserializer"
)
public class PasswordResetDeserializer implements com.gzc.just.play.last.war.common.serializer.MessageDeserializer<byte[]> {
    private static final Logger logger = LoggerFactory.getLogger(PasswordResetDeserializer.class);
    
    @Override
    public byte[] deserialize(byte[] bytes) {
        // 当前没有具体的protobuf消息类型，返回原始字节数组
        // 后续需要根据实际协议定义进行修改
        return bytes;
    }
}
