package com.gzc.just.play.last.war.robotclient.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 机器人心跳响应处理器
 */
@Component
@MessageHandler(name = "HeartbeatResponseHandler", serverTypes = MessageHandler.ServerType.ROBOT_CLIENT)
public class HeartbeatResponseHandler implements SimpleMessageHandler {
    
    private static final Logger log = LoggerFactory.getLogger(HeartbeatResponseHandler.class);
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        log.debug("Robot received heartbeat response: {}", message);
        // 更新最后心跳时间等逻辑
    }
    
    @Override
    public int getMessageId() {
        return 1002;
    }
    
    @Override
    public String getName() {
        return "HeartbeatResponseHandler";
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