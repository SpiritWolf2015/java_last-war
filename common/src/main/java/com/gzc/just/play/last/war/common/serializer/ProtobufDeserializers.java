package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

/**
 * Protocol Buffers消息反序列化器枚举
 * 使用枚举方式，避免重复对象创建，提高性能
 */
public enum ProtobufDeserializers {
    // 客户端到服务器消息
    LOGIN(8193, "GCToCS.Login", bytes -> {
        try {
            return GCToCS.Login.parseFrom(bytes);
        } catch (Exception e) {
            LoggerFactory.getLogger(ProtobufDeserializers.class)
                .error("Failed to parse Login message", e);
            return null;
        }
    }),
    
    RECONNECT(8194, "GCToCS.ReconnectToGame", bytes -> {
        try {
            return GCToCS.ReconnectToGame.parseFrom(bytes);
        } catch (Exception e) {
            LoggerFactory.getLogger(ProtobufDeserializers.class)
                .error("Failed to parse ReconnectToGame message", e);
            return null;
        }
    }),
    
    // 服务器到客户端消息
    ASK_RET(5, "GSToGC.AskRet", bytes -> {
        try {
            return GSToGC.AskRet.parseFrom(bytes);
        } catch (Exception e) {
            LoggerFactory.getLogger(ProtobufDeserializers.class)
                .error("Failed to parse AskRet message", e);
            return null;
        }
    }),
    
    PING_RET(1, "GSToGC.PingRet", bytes -> {
        try {
            return GSToGC.PingRet.parseFrom(bytes);
        } catch (Exception e) {
            LoggerFactory.getLogger(ProtobufDeserializers.class)
                .error("Failed to parse PingRet message", e);
            return null;
        }
    }),
    
    USER_BASE_INFO(2, "GSToGC.UserBaseInfo", bytes -> {
        try {
            return GSToGC.UserBaseInfo.parseFrom(bytes);
        } catch (Exception e) {
            LoggerFactory.getLogger(ProtobufDeserializers.class)
                .error("Failed to parse UserBaseInfo message", e);
            return null;
        }
    });
    
    private static final Logger logger = LoggerFactory.getLogger(ProtobufDeserializers.class);
    
    private final int messageId;
    private final String messageTypeName;
    private final Function<byte[], Object> deserializer;
    
    /**
     * 构造函数
     * @param messageId 消息ID
     * @param messageTypeName 消息类型名称
     * @param deserializer 反序列化函数
     */
    ProtobufDeserializers(int messageId, String messageTypeName, Function<byte[], Object> deserializer) {
        this.messageId = messageId;
        this.messageTypeName = messageTypeName;
        this.deserializer = deserializer;
    }
    
    /**
     * 根据消息ID反序列化消息
     * @param messageId 消息ID
     * @param bytes 消息字节数据
     * @return 反序列化后的消息对象
     */
    public static Object deserialize(int messageId, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        for (ProtobufDeserializers deserializer : values()) {
            if (deserializer.messageId == messageId) {
                return deserializer.deserializer.apply(bytes);
            }
        }
        
        logger.warn("No deserializer found for message ID: {}", messageId);
        return null;
    }
    
    /**
     * 获取消息ID
     */
    public int getMessageId() {
        return messageId;
    }
    
    /**
     * 获取消息类型名称
     */
    public String getMessageTypeName() {
        return messageTypeName;
    }
    
    /**
     * 检查是否有指定ID的反序列化器
     * @param messageId 消息ID
     * @return 是否存在
     */
    public static boolean hasDeserializer(int messageId) {
        for (ProtobufDeserializers deserializer : values()) {
            if (deserializer.messageId == messageId) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * 获取所有支持的消息ID
     * @return 消息ID数组
     */
    public static int[] getSupportedMessageIds() {
        int[] ids = new int[values().length];
        for (int i = 0; i < values().length; i++) {
            ids[i] = values()[i].messageId;
        }
        return ids;
    }
}