package com.gzc.just.play.last.war.test;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageRouter;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.ProtobufMessageSerializer;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 优化后的系统测试
 * 验证枚举反序列化器和简化消息处理器是否正常工作
 */
public class OptimizedTest {
    private static final Logger logger = LoggerFactory.getLogger(OptimizedTest.class);
    
    public static void main(String[] args) {
        try {
            logger.info("Starting optimized system test...");
            
            // 测试消息反序列化器工厂
            testProtobufDeserializers();
            
            // 测试消息路由器
            testMessageRouter();
            
            logger.info("Optimized system test completed successfully!");
            
        } catch (Exception e) {
            logger.error("Error in optimized system test", e);
        }
    }
    
    /**
     * 测试消息反序列化器工厂
     */
    private static void testProtobufDeserializers() {
        logger.info("Testing MessageDeserializerFactory...");
        
        // 自动发现并注册工厂
        MessageDeserializerFactory.discoverFactories();
        
        // 获取test-client模块的工厂
        MessageDeserializerFactory factory = MessageDeserializerFactory.getFactory("test-client");
        if (factory == null) {
            logger.error("No factory found for test-client module");
            return;
        }
        
        // 测试支持的消息ID
        int[] supportedIds = factory.getSupportedMessageIds();
        logger.info("Supported message IDs: {}", supportedIds);
        
        // 测试登录消息反序列化
        GCToCS.Login loginRequest = GCToCS.Login.newBuilder()
                .setName("testuser")
                .setPasswd("testpass")
                .setEquimentid("device123")
                .setSdk(1)
                .setPlatform(1)
                .setIpaddress("127.0.0.1")
                .build();
        
        byte[] loginBytes = loginRequest.toByteArray();
        
        // 使用工厂创建反序列化器并反序列化消息
        Object deserialized = factory.createDeserializer(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE).deserialize(loginBytes);
        
        if (deserialized instanceof GCToCS.Login) {
            GCToCS.Login loginResponse = (GCToCS.Login) deserialized;
            logger.info("Login deserialization successful: {}", loginResponse.getName());
        } else {
            logger.error("Login deserialization failed");
        }
        
        // 测试不支持的消息ID
        if (!factory.supportsMessage(9999)) {
            logger.info("Unknown message ID correctly handled");
        } else {
            logger.error("Unknown message ID incorrectly handled");
        }
    }
    
    /**
     * 测试消息路由器
     */
    private static void testMessageRouter() {
        logger.info("Testing SimpleMessageRouter...");
        
        // 创建消息序列化器
        ProtobufMessageSerializer serializer = new ProtobufMessageSerializer("test-client");
        
        // 获取反序列化器工厂
        MessageDeserializerFactory.discoverFactories();
        MessageDeserializerFactory factory = MessageDeserializerFactory.getFactory("test-client");
        
        // 创建消息路由器
        SimpleMessageRouter router = new SimpleMessageRouter(serializer, factory);
        
        // 注册测试处理器
        router.registerHandler(new SimpleMessageHandler() {
            @Override
            public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
                if (message instanceof GCToCS.Login) {
                    GCToCS.Login login = (GCToCS.Login) message;
                    logger.info("Received login message: {}", login.getName());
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
            public org.slf4j.Logger getLogger() {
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
        });
        
        logger.info("Router has {} handlers registered", router.getHandlerCount());
        logger.info("Router has handler for login (ID={}): {}", GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE, router.hasHandler(GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE));
        logger.info("Router has handler for unknown (ID=9999): {}", router.hasHandler(9999));
    }
}