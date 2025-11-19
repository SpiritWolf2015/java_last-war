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
 * 测试客户端的登录消息处理器
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class TestLoginHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(TestLoginHandler.class);
    
    private static final int MESSAGE_ID = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToCS.Login)) {
            logger.error("Expected Login but got: {}", 
                        message != null ? message.getClass().getName() : "null");
            return;
        }
        
        GCToCS.Login loginRequest = (GCToCS.Login) message;
        logger.info("Handling login request: name={}, equimentid={}", 
                   loginRequest.getName(), loginRequest.getEquimentid());
        
        // 这里可以添加登录请求的预处理逻辑
        // 例如记录日志、验证参数等
        
        logger.info("Login request processed: {}", loginRequest.getName());
    }
    
    @Override
    public int getMessageId() {
        return MESSAGE_ID;
    }
    
    @Override
    public String getName() {
        return "TestLoginHandler";
    }
    
    @Override
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(GCToCS.Login.class, MESSAGE_ID, bytes -> {
            try {
                return GCToCS.Login.parseFrom(bytes);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse Login message", e);
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}