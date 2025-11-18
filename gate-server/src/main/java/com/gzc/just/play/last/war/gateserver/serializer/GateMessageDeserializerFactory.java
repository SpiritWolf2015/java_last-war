package com.gzc.just.play.last.war.gateserver.serializer;

import com.gzc.just.play.last.war.common.serializer.MessageDeserializerFactory;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Gate服务器模块的消息反序列化器工厂
 * 只负责Gate服务器需要处理的消息类型
 */
public class GateMessageDeserializerFactory extends MessageDeserializerFactory {
    private static final Logger logger = LoggerFactory.getLogger(GateMessageDeserializerFactory.class);
    
    // Gate服务器支持的消息类型
    private static final int[] SUPPORTED_MESSAGE_IDS = {
        // 客户端到服务器消息
        8193, // eMsgToGSToCSFromGC_AskLogin - 登录请求
        8194, // eMsgToGSToCSFromGC_AskReconnectGame - 重连游戏请求
        
        // 服务器到客户端消息
        5,    // eMsgToGCFromGS_GCAskRet - 通用响应消息
        1,    // eMsgToGCFromGS_GCAskPingRet - 心跳响应
        2     // eMsgToGCFromGS_NotifyUserBaseInfo - 用户基本信息通知
    };
    
    @Override
    public String getModuleName() {
        return "gate-server";
    }
    
    @Override
    public ProtobufDeserializer createDeserializer(int messageId) {
        switch (messageId) {
            // 客户端到服务器消息
            case 8193: // eMsgToGSToCSFromGC_AskLogin
                return new ProtobufDeserializer<>(
                    GCToCS.Login.class,
                    8193,
                    bytes -> {
                        try {
                            return GCToCS.Login.parseFrom(bytes);
                        } catch (Exception e) {
                            logger.error("Failed to parse Login message", e);
                            return null;
                        }
                    });
                
            case 8194: // eMsgToGSToCSFromGC_AskReconnectGame
                return new ProtobufDeserializer<>(
                    GCToCS.ReconnectToGame.class,
                    8194,
                    bytes -> {
                        try {
                            return GCToCS.ReconnectToGame.parseFrom(bytes);
                        } catch (Exception e) {
                            logger.error("Failed to parse ReconnectToGame message", e);
                            return null;
                        }
                    });
                
            // 服务器到客户端消息
            case 5: // eMsgToGCFromGS_GCAskRet
                return new ProtobufDeserializer<>(
                    GSToGC.AskRet.class,
                    5,
                    bytes -> {
                        try {
                            return GSToGC.AskRet.parseFrom(bytes);
                        } catch (Exception e) {
                            logger.error("Failed to parse AskRet message", e);
                            return null;
                        }
                    });
                
            case 1: // eMsgToGCFromGS_GCAskPingRet
                return new ProtobufDeserializer<>(
                    GSToGC.PingRet.class,
                    1,
                    bytes -> {
                        try {
                            return GSToGC.PingRet.parseFrom(bytes);
                        } catch (Exception e) {
                            logger.error("Failed to parse PingRet message", e);
                            return null;
                        }
                    });
                
            case 2: // eMsgToGCFromGS_NotifyUserBaseInfo
                return new ProtobufDeserializer<>(
                    GSToGC.UserBaseInfo.class,
                    2,
                    bytes -> {
                        try {
                            return GSToGC.UserBaseInfo.parseFrom(bytes);
                        } catch (Exception e) {
                            logger.error("Failed to parse UserBaseInfo message", e);
                            return null;
                        }
                    });
                
            default:
                logger.warn("Unsupported message ID for gate-server: {}", messageId);
                return null;
        }
    }
    
    @Override
    public int[] getSupportedMessageIds() {
        return SUPPORTED_MESSAGE_IDS.clone();
    }
}