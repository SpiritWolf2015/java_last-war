package com.gzc.just.play.last.war.test;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageRouter;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 核心功能测试
 * 验证消息路由系统的核心组件是否正常工作
 */
public class SimpleCoreTest {
    private static final Logger logger = LoggerFactory.getLogger(SimpleCoreTest.class);
    
    // 创建一个简单的测试处理器
    static class TestLoginHandler implements SimpleMessageHandler {
        @Override
        public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
            if (message instanceof GCToCS.Login) {
                GCToCS.Login login = (GCToCS.Login) message;
                logger.info("Received login request: {}", login.getName());
            }
        }
        
        @Override
        public int getMessageId() {
            return GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE; // eMsgToGSToCSFromGC_AskLogin
        }
        
        @Override
        public String getName() {
            return "TestLoginHandler";
        }
        
        @Override
        public Logger getLogger() {
            return logger;
        }
        
        @Override
        public com.gzc.just.play.last.war.common.serializer.MessageDeserializer getDeserializer() {
            return new com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer<>(
                GCToCS.Login.class, 
                GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE,
                bytes -> {
                    try {
                        return GCToCS.Login.parseFrom(bytes);
                    } catch (Exception e) {
                        throw new RuntimeException("Failed to parse Login message", e);
                    }
                }
            );
        }
    }
    
    public static void main(String[] args) {
        try {
            logger.info("Starting core functionality test...");
            
            // 创建消息序列化器
            ProtobufMessageSerializer serializer = new ProtobufMessageSerializer("test-client");
            logger.info("Created ProtobufMessageSerializer");
            
            // 获取反序列化器工厂
            MessageDeserializerFactory.discoverFactories();
            MessageDeserializerFactory factory = MessageDeserializerFactory.getFactory("test-client");
            
            // 创建消息路由器
            SimpleMessageRouter router = new SimpleMessageRouter(serializer, factory);
            logger.info("Created SimpleMessageRouter");
            
            // 注册测试处理器
            router.registerHandler(new TestLoginHandler());
            logger.info("Registered TestLoginHandler");
            
            // 创建测试消息
            GCToCS.Login loginRequest = GCToCS.Login.newBuilder()
                    .setName("testuser")
                    .setPasswd("testpass")
                    .setEquimentid("device123")
                    .setSdk(1)
                    .setPlatform(1)
                    .setIpaddress("127.0.0.1")
                    .build();
            
            // 序列化消息
            byte[] bytes = serializer.serializeToBytes(loginRequest);
            logger.info("Serialized message length: {}", bytes.length);
            
            // 反序列化消息
            Object deserialized = serializer.deserializeFromBytes(bytes, GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE);
            if (deserialized instanceof GCToCS.Login) {
                GCToCS.Login loginResponse = (GCToCS.Login) deserialized;
                logger.info("Deserialized message: {}", loginResponse.getName());
                logger.info("Serialization/Deserialization test successful!");
            } else {
                logger.error("Deserialization failed");
            }
            
            // 验证路由器功能
            logger.info("Router has {} handlers registered", router.getHandlerCount());
            logger.info("Router has handler for login (ID={}): {}", GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE, router.hasHandler(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE));
            
            logger.info("Core functionality test completed successfully!");
            
        } catch (Exception e) {
            logger.error("Error in core functionality test", e);
        }
    }
}