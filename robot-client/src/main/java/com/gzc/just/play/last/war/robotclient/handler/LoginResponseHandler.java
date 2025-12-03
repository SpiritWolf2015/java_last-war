package com.gzc.just.play.last.war.robotclient.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 机器人登录响应处理器
 */
@Component
@MessageHandler(name = "LoginResponseHandler", serverTypes = MessageHandler.ServerType.ROBOT_CLIENT)
public class LoginResponseHandler implements SimpleMessageHandler {
    
    private static final Logger log = LoggerFactory.getLogger(LoginResponseHandler.class);
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        log.info("Robot received login response: {}", message);
        // 处理登录响应逻辑
    }
    
    @Override
    public int getMessageId() {
        return 1001;
    }
    
    @Override
    public String getName() {
        return "LoginResponseHandler";
    }
    
    @Override
    public MessageDeserializer<Object> getDeserializer() {
        return null; // 使用默认反序列化器
    }
    
    @Override
    public Logger getLogger() {
        return log;
    }
}