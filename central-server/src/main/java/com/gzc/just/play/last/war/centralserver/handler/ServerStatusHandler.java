package com.gzc.just.play.last.war.centralserver.handler;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 中心服务器状态处理器
 * 处理获取中心服务器状态的消息
 */
@Component
public class ServerStatusHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(ServerStatusHandler.class);
    
    @Autowired
    private ServerStatusService serverStatusService;
    
    private static final int SERVER_STATUS = 3001;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        // 获取中心服务器状态
        Map<String, Object> serverStatus = serverStatusService.getServerStatus();
        
        // 发送服务器状态响应
        sendServerStatusResponse(ctx, serverStatus, true, "Server status retrieved successfully");
        
        logger.info("Client requested central server status");
    }
    
    private void sendServerStatusResponse(ChannelHandlerContext ctx, Map<String, Object> serverStatus, 
                                        boolean success, String message) {
        // 实际实现中应该构造并发送服务器状态响应消息
        logger.info("Sending server status response: success={}, message={}", success, message);
        
        // 示例：打印服务器状态内容（实际实现中应该将状态序列化为响应消息）
        if (success && serverStatus != null) {
            logger.debug("Server status content:");
            for (Map.Entry<String, Object> entry : serverStatus.entrySet()) {
                logger.debug("{}: {}", entry.getKey(), entry.getValue());
            }
        }
    }

    @Override
    public int getMessageId() {
        return SERVER_STATUS;
    }
    
    @Override
    public String getName() {
        return "CentralServerStatusHandler";
    }
    
    @Override
    public MessageDeserializer getDeserializer() {
        // 返回反序列化器
        return new ProtobufDeserializer<>(Object.class, SERVER_STATUS, bytes -> {
            // 实际实现中应该根据具体的消息类型进行反序列化
            // 这里只是示例，返回null
            return null;
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}