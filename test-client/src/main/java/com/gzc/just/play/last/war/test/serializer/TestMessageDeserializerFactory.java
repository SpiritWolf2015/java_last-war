package com.gzc.just.play.last.war.test.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializerRegistry;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 测试客户端模块的消息反序列化器工厂
 * 使用注解驱动的注册机制，而不是长的switch-case
 */
public class TestMessageDeserializerFactory extends MessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(TestMessageDeserializerFactory.class);
    
    // 静态初始化块，用于注册所有反序列化器
    static {
        registerDeserializers();
    }
    
    /**
     * 注册所有反序列化器
     */
    private static void registerDeserializers() {
        // 注册登录消息反序列化器
        MessageDeserializerRegistry.register("test-client", GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE, new TestLoginMessageDeserializer());
        
        // 注册重连游戏消息反序列化器
        MessageDeserializerRegistry.register("test-client", GCToCS.MsgNum.eMsgToGSToCSFromGC_AskReconnectGame_VALUE, new TestReconnectMessageDeserializer());
        
        // 注册心跳响应消息反序列化器
        MessageDeserializerRegistry.register("test-client", GSToGC.MsgID.eMsgToGCFromGS_GCAskPingRet_VALUE, new TestPingRetMessageDeserializer());
        
        // 注册通用响应消息反序列化器
        MessageDeserializerRegistry.register("test-client", GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE, new TestAskRetMessageDeserializer());
        
        logger.info("Registered all Test client message deserializers");
    }
    
    @Override
    public String getModuleName() {
        return "test-client";
    }
}