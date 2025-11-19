package com.gzc.just.play.last.war.test.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 测试客户端的重连消息处理器
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.TEST_CLIENT})
public class TestReconnectHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(TestReconnectHandler.class);
    
    private static final int MESSAGE_ID = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskReconnectGame_VALUE;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToCS.ReconnectToGame)) {
            logger.error("Expected Reconnect but got: {}", 
                        message != null ? message.getClass().getName() : "null");
            return;
        }
        
        GCToCS.ReconnectToGame reconnectRequest = (GCToCS.ReconnectToGame) message;
        logger.info("Handling reconnect request: name={}", reconnectRequest.getName());
        
        // 这里可以添加重连请求的处理逻辑
        // 例如验证会话ID、恢复会话状态等
        
        logger.info("Reconnect request processed: {}", reconnectRequest.getName());
    }
    
    @Override
    public int getMessageId() {
        return MESSAGE_ID;
    }
    
    @Override
    public String getName() {
        return "TestReconnectHandler";
    }
    
    @Override
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(GCToCS.ReconnectToGame.class, MESSAGE_ID, bytes -> {
            try {
                return GCToCS.ReconnectToGame.parseFrom(bytes);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse Reconnect message", e);
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}