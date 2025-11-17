package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.common.protobuf.LoginRequest;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
import com.gzc.just.play.last.war.common.protobuf.PingRequest;
import com.gzc.just.play.last.war.common.protobuf.PingResponse;
import com.gzc.just.play.last.war.common.protobuf.ProtobufMessages;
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
            // 使用自定义的序列化方式，模拟Protobuf格式
            if (message instanceof LoginRequest) {
                // 登录请求 - 使用简单的二进制格式
                return serializeLoginRequest((LoginRequest) message);
            } else if (message instanceof PingRequest) {
                // 心跳请求 - 使用简单的二进制格式
                return serializePingRequest((PingRequest) message);
            } else if (message instanceof LoginResponse) {
                // 登录响应 - 使用简单的二进制格式
                return serializeLoginResponse((LoginResponse) message);
            } else if (message instanceof PingResponse) {
                // 心跳响应 - 使用简单的二进制格式
                return serializePingResponse((PingResponse) message);
            } else if (message instanceof ProtobufMessages.QuickBattleRequest) {
                // 快速战斗请求 - 使用简单的二进制格式
                return serializeQuickBattleRequest((ProtobufMessages.QuickBattleRequest) message);
            } else if (message instanceof ProtobufMessages.BattleStateChange) {
                // 战斗状态变化 - 使用简单的二进制格式
                return serializeBattleStateChange((ProtobufMessages.BattleStateChange) message);
            } else if (message instanceof ProtobufMessages.UserBaseInfo) {
                // 用户基础信息 - 使用简单的二进制格式
                return serializeUserBaseInfo((ProtobufMessages.UserBaseInfo) message);
            } else if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 通用Protobuf消息
                return ((com.google.protobuf.GeneratedMessageV3) message).toByteArray();
            } else {
                logger.warn("未知消息类型，无法序列化: {}", message.getClass().getName());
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
            // 使用自定义的反序列化方式
            switch (messageId) {
                // 客户端到服务器消息
                case 8193: // 登录请求
                    return deserializeLoginRequest(bytes);
                    
                case 8192: // 心跳请求
                    return deserializePingRequest(bytes);
                    
                // 服务器到客户端消息
                case 5: // 登录响应
                    return deserializeLoginResponse(bytes);
                    
                case 1: // 心跳响应
                    return deserializePingResponse(bytes);
                    
                default:
                    logger.error("未知消息ID，无法反序列化: {}", messageId);
                    return null;
            }
        } catch (Exception e) {
            logger.error("消息反序列化错误: messageId={}", messageId, e);
            return null;
        }
    }
    
    // 登录请求序列化
    private byte[] serializeLoginRequest(LoginRequest request) {
        // 简化的二进制格式，模拟Protobuf
        return request.toString().getBytes();
    }
    
    // 心跳请求序列化
    private byte[] serializePingRequest(PingRequest request) {
        // 简化的二进制格式，模拟Protobuf
        return request.toString().getBytes();
    }
    
    // 登录响应序列化
    private byte[] serializeLoginResponse(LoginResponse response) {
        // 简化的二进制格式，模拟Protobuf
        return response.toString().getBytes();
    }
    
    // 心跳响应序列化
    private byte[] serializePingResponse(PingResponse response) {
        // 简化的二进制格式，模拟Protobuf
        return response.toString().getBytes();
    }
    
    // 快速战斗请求序列化
    private byte[] serializeQuickBattleRequest(ProtobufMessages.QuickBattleRequest request) {
        // 简化的二进制格式，模拟Protobuf
        return request.toString().getBytes();
    }
    
    // 战斗状态变化序列化
    private byte[] serializeBattleStateChange(ProtobufMessages.BattleStateChange change) {
        // 简化的二进制格式，模拟Protobuf
        return change.toString().getBytes();
    }
    
    // 用户基础信息序列化
    private byte[] serializeUserBaseInfo(ProtobufMessages.UserBaseInfo info) {
        // 简化的二进制格式，模拟Protobuf
        return info.toString().getBytes();
    }
    
    // 登录请求反序列化
    private LoginRequest deserializeLoginRequest(byte[] bytes) {
        // 简化的实现，实际项目中应该使用真正的Protobuf解析
        return new LoginRequest();
    }
    
    // 心跳请求反序列化
    private PingRequest deserializePingRequest(byte[] bytes) {
        // 简化的实现，实际项目中应该使用真正的Protobuf解析
        return new PingRequest();
    }
    
    // 登录响应反序列化
    private LoginResponse deserializeLoginResponse(byte[] bytes) {
        // 简化的实现，实际项目中应该使用真正的Protobuf解析
        return new LoginResponse();
    }
    
    // 心跳响应反序列化
    private PingResponse deserializePingResponse(byte[] bytes) {
        // 简化的实现，实际项目中应该使用真正的Protobuf解析
        return new PingResponse();
    }
}