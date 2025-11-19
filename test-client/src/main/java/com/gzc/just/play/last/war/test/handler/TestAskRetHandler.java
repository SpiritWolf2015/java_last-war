package com.gzc.just.play.last.war.test.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 测试客户端的通用响应消息处理器
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class TestAskRetHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(TestAskRetHandler.class);
    
    private static final int MESSAGE_ID = GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GSToGC.AskRet)) {
            logger.error("Expected AskRet but got: {}", 
                        message != null ? message.getClass().getName() : "null");
            return;
        }
        
        GSToGC.AskRet response = (GSToGC.AskRet) message;
        logger.info("Received AskRet response: askId={}, errorCode={}", 
                   response.getAskid(), response.getErrorcode());
        
        if (response.getErrorcode() == 0) {
            logger.info("Request successful with askId: {}", response.getAskid());
        } else {
            logger.warn("Request failed with askId: {}, errorCode: {}", 
                       response.getAskid(), response.getErrorcode());
        }
    }
    
    @Override
    public int getMessageId() {
        return MESSAGE_ID;
    }
    
    @Override
    public String getName() {
        return "TestAskRetHandler";
    }
    
    @Override
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(GSToGC.AskRet.class, MESSAGE_ID, bytes -> {
            try {
                return GSToGC.AskRet.parseFrom(bytes);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse AskRet message", e);
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}