package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Protocol Buffers消息序列化器实现类
 * 提供与Unity客户端兼容的Protobuf序列化/反序列化功能
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger logger = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    @Override
    public String serialize(Object message) {
        if (message == null) {
            return null;
        }
        
        // 对于Protobuf消息，可以尝试转换为文本用于调试
        try {
            if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 对于真正的Protobuf消息，可以尝试转换为文本用于调试
                return message.toString();
            } else {
                // 对于普通Java对象，使用toString()
                return message.toString();
            }
        } catch (Exception e) {
            logger.error("Protobuf消息序列化为字符串错误", e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        // 这种反序列化方式主要用于调试
        logger.debug("尝试从JSON反序列化消息: messageId={}", messageId);
        return null; // 不支持从JSON反序列化Protobuf
    }
    
    @Override
    public byte[] serializeToBytes(Object message) {
        if (message == null) {
            return null;
        }
        
        try {
            // 直接使用Protobuf序列化
            if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 直接是Protobuf消息，直接序列化
                return ((com.google.protobuf.GeneratedMessageV3) message).toByteArray();
            } else {
                logger.error("未知消息类型，无法序列化: {}", message.getClass().getName());
                return null;
            }
        } catch (Exception e) {
            logger.error("消息序列化为字节数组错误", e);
            return null;
        }
    }
    
    @Override
    public Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        try {
            // 直接使用Protobuf反序列化
            switch (messageId) {
                // 客户端到服务器消息
                case 8193: // eMsgToGSToCSFromGC_AskLogin - 登录请求
                    return GCToCS.Login.parseFrom(bytes);
                    
                case 8194: // eMsgToGSToCSFromGC_AskReconnectGame - 重连游戏请求
                    return GCToCS.ReconnectToGame.parseFrom(bytes);
                    
                // 服务器到客户端消息
                case 5: // eMsgToGCFromGS_GCAskRet - 通用响应消息
                    return GSToGC.AskRet.parseFrom(bytes);
                    
                case 1: // eMsgToGCFromGS_GCAskPingRet - 心跳响应
                    return GSToGC.PingRet.parseFrom(bytes);
                    
                case 2: // eMsgToGCFromGS_NotifyUserBaseInfo - 用户基本信息通知
                    return GSToGC.UserBaseInfo.parseFrom(bytes);
                    
                default:
                    logger.error("未知消息ID，无法反序列化: {}", messageId);
                    return null;
            }
        } catch (Exception e) {
            logger.error("消息反序列化错误: messageId={}", messageId, e);
            return null;
        }
    }
    
    
}