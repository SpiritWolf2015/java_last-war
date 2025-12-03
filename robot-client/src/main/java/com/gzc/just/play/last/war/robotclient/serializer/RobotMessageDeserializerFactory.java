package com.gzc.just.play.last.war.robotclient.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;

/**
 * RobotClient 模块的消息反序列化器工厂
 */
public class RobotMessageDeserializerFactory extends MessageDeserializerFactory {
    
    private static final String MODULE_NAME = "robot-client";
    
    @Override
    public String getModuleName() {
        return MODULE_NAME;
    }
    
    @Override
    public MessageDeserializer<?> createDeserializer(int messageId) {
        // 根据消息ID创建对应的反序列化器
        switch (messageId) {
            case 1001: // 登录响应
                return new LoginResponseDeserializer();
            case 1002: // 心跳响应
                return new HeartbeatResponseDeserializer();
            case 1003: // 移动响应
                return new MoveResponseDeserializer();
            case 1004: // 技能响应
                return new SkillResponseDeserializer();
            default:
                return null;
        }
    }
    
    @Override
    public int[] getSupportedMessageIds() {
        return new int[]{1001, 1002, 1003, 1004};
    }
    
    /**
     * 登录响应反序列化器
     */
    private static class LoginResponseDeserializer implements MessageDeserializer<Object> {
        @Override
        public Object deserialize(byte[] data) {
            // 简化实现，直接返回数据
            return data;
        }
    }
    
    /**
     * 心跳响应反序列化器
     */
    private static class HeartbeatResponseDeserializer implements MessageDeserializer<Object> {
        @Override
        public Object deserialize(byte[] data) {
            // 简化实现，直接返回数据
            return data;
        }
    }
    
    /**
     * 移动响应反序列化器
     */
    private static class MoveResponseDeserializer implements MessageDeserializer<Object> {
        @Override
        public Object deserialize(byte[] data) {
            // 简化实现，直接返回数据
            return data;
        }
    }
    
    /**
     * 技能响应反序列化器
     */
    private static class SkillResponseDeserializer implements MessageDeserializer<Object> {
        @Override
        public Object deserialize(byte[] data) {
            // 简化实现，直接返回数据
            return data;
        }
    }
}