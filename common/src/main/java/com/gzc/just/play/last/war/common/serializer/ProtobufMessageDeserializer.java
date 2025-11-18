package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Protocol Buffers消息反序列化器实现
 * 使用泛型和策略模式，避免switch语句膨胀
 * @param <T> 消息类型
 */
public class ProtobufMessageDeserializer<T> implements MessageDeserializer<T> {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageDeserializer.class);
    
    private final Class<T> messageType;
    private final int messageId;
    private final DeserializerFunction<T> deserializerFunction;
    
    /**
     * 反序列化函数接口，用于处理不同类型的消息
     * @param <T> 消息类型
     */
    @FunctionalInterface
    public interface DeserializerFunction<T> {
        T apply(byte[] bytes) throws Exception;
    }
    
    /**
     * 构造函数
     * @param messageType 消息类型
     * @param messageId 消息ID
     * @param deserializerFunction 反序列化函数
     */
    public ProtobufMessageDeserializer(Class<T> messageType, int messageId, DeserializerFunction<T> deserializerFunction) {
        this.messageType = messageType;
        this.messageId = messageId;
        this.deserializerFunction = deserializerFunction;
    }
    
    @Override
    public T deserialize(byte[] bytes) {
        try {
            return deserializerFunction.apply(bytes);
        } catch (Exception e) {
            logger.error("Failed to deserialize message type: {} with ID: {}", 
                        messageType.getSimpleName(), messageId, e);
            return null;
        }
    }
    
    @Override
    public Class<T> getMessageType() {
        return messageType;
    }
    
    @Override
    public int getMessageId() {
        return messageId;
    }
    
    /**
     * 创建常用的反序列化器
     */
    public static class Factory {
        /**
         * 创建登录请求反序列化器
         */
        public static ProtobufMessageDeserializer<GCToCS.Login> createLoginDeserializer() {
            return new ProtobufMessageDeserializer<>(
                GCToCS.Login.class,
                8193, // eMsgToGSToCSFromGC_AskLogin
                bytes -> GCToCS.Login.parseFrom(bytes)
            );
        }
        
        /**
         * 创建重连游戏请求反序列化器
         */
        public static ProtobufMessageDeserializer<GCToCS.ReconnectToGame> createReconnectDeserializer() {
            return new ProtobufMessageDeserializer<>(
                GCToCS.ReconnectToGame.class,
                8194, // eMsgToGSToCSFromGC_AskReconnectGame
                bytes -> GCToCS.ReconnectToGame.parseFrom(bytes)
            );
        }
        
        /**
         * 创建通用响应反序列化器
         */
        public static ProtobufMessageDeserializer<GSToGC.AskRet> createAskRetDeserializer() {
            return new ProtobufMessageDeserializer<>(
                GSToGC.AskRet.class,
                5, // eMsgToGCFromGS_GCAskRet
                bytes -> GSToGC.AskRet.parseFrom(bytes)
            );
        }
        
        /**
         * 创建心跳响应反序列化器
         */
        public static ProtobufMessageDeserializer<GSToGC.PingRet> createPingRetDeserializer() {
            return new ProtobufMessageDeserializer<>(
                GSToGC.PingRet.class,
                1, // eMsgToGCFromGS_GCAskPingRet
                bytes -> GSToGC.PingRet.parseFrom(bytes)
            );
        }
        
        /**
         * 创建用户基本信息反序列化器
         */
        public static ProtobufMessageDeserializer<GSToGC.UserBaseInfo> createUserBaseInfoDeserializer() {
            return new ProtobufMessageDeserializer<>(
                GSToGC.UserBaseInfo.class,
                2, // eMsgToGCFromGS_NotifyUserBaseInfo
                bytes -> GSToGC.UserBaseInfo.parseFrom(bytes)
            );
        }
    }
}