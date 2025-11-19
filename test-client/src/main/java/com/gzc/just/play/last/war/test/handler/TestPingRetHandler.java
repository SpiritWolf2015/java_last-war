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
 * 测试客户端的心跳响应消息处理器
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class TestPingRetHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(TestPingRetHandler.class);
    
    private static final int MESSAGE_ID = GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE;
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GSToGC.PingRet)) {
            logger.error("Expected PingRet but got: {}", 
                        message != null ? message.getClass().getName() : "null");
            return;
        }
        
        GSToGC.PingRet pingResponse = (GSToGC.PingRet) message;
        logger.info("Received PingRet response: time={}", pingResponse.getTime());
        
        // 这里可以添加心跳响应的处理逻辑
        // 例如更新最后接收时间、计算延迟等
    }
    
    @Override
    public int getMessageId() {
        return MESSAGE_ID;
    }
    
    @Override
    public String getName() {
        return "TestPingRetHandler";
    }
    
    @Override
    public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(GSToGC.PingRet.class, MESSAGE_ID, bytes -> {
            try {
                return GSToGC.PingRet.parseFrom(bytes);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse PingRet message", e);
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}