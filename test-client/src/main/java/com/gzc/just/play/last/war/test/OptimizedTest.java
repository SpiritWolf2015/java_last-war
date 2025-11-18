package com.gzc.just.play.last.war.test;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageRouter;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializers;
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
            
            // 测试枚举反序列化器
            testProtobufDeserializers();
            
            // 测试消息路由器
            testMessageRouter();
            
            logger.info("Optimized system test completed successfully!");
            
        } catch (Exception e) {
            logger.error("Error in optimized system test", e);
        }
    }
    
    /**
     * 测试枚举反序列化器
     */
    private static void testProtobufDeserializers() {
        logger.info("Testing ProtobufDeserializers...");
        
        // 测试支持的消息ID
        int[] supportedIds = ProtobufDeserializers.getSupportedMessageIds();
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
        Object deserialized = ProtobufDeserializers.deserialize(8193, loginBytes);
        
        if (deserialized instanceof GCToCS.Login) {
            GCToCS.Login loginResponse = (GCToCS.Login) deserialized;
            logger.info("Login deserialization successful: {}", loginResponse.getName());
        } else {
            logger.error("Login deserialization failed");
        }
        
        // 测试不支持的消息ID
        Object unknownMessage = ProtobufDeserializers.deserialize(9999, new byte[]{1, 2, 3});
        if (unknownMessage == null) {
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
        ProtobufMessageSerializer serializer = new ProtobufMessageSerializer();
        
        // 创建消息路由器
        SimpleMessageRouter router = new SimpleMessageRouter(serializer);
        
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
                return 8193; // eMsgToGSToCSFromGC_AskLogin
            }
            
            @Override
            public String getName() {
                return "TestLoginHandler";
            }
        });
        
        logger.info("Router has {} handlers registered", router.getHandlerCount());
        logger.info("Router has handler for login (ID=8193): {}", router.hasHandler(8193));
        logger.info("Router has handler for unknown (ID=9999): {}", router.hasHandler(9999));
    }
}