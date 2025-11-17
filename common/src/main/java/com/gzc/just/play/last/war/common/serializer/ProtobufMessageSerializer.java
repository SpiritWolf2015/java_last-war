package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.protobuf.Login;
import com.gzc.just.play.last.war.common.protobuf.LoginRequest;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
import com.gzc.just.play.last.war.common.protobuf.PingRequest;
import com.gzc.just.play.last.war.common.protobuf.PingResponse;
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
            // 使用真正的Protobuf序列化
            if (message instanceof com.google.protobuf.GeneratedMessageV3) {
                // 真正的Protobuf消息
                return ((com.google.protobuf.GeneratedMessageV3) message).toByteArray();
            } else if (message instanceof LoginRequest) {
                // 登录请求 - 转换为Protobuf格式
                return serializeLoginRequest((LoginRequest) message);
            } else if (message instanceof PingRequest) {
                // 心跳请求 - 转换为Protobuf格式
                return serializePingRequest((PingRequest) message);
            } else if (message instanceof LoginResponse) {
                // 登录响应 - 转换为Protobuf格式
                return serializeLoginResponse((LoginResponse) message);
            } else if (message instanceof PingResponse) {
                // 心跳响应 - 转换为Protobuf格式
                return serializePingResponse((PingResponse) message);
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
            // 使用真正的Protobuf反序列化
            switch (messageId) {
                // 客户端到服务器消息
                case 8193: // 登录请求
                    return deserializeLoginRequest(bytes);
                    
                case 8192: // 心跳请求 (CG_HEARTBEAT)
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
    
    // 登录请求序列化为Protobuf
    private byte[] serializeLoginRequest(LoginRequest request) {
        try {
            // 将Java对象转换为Protobuf格式
            Login.LoginRequest.Builder protoBuilder = Login.LoginRequest.newBuilder();
            
            if (request.getUsername() != null) {
                protoBuilder.setUsername(request.getUsername());
            }
            if (request.getPassword() != null) {
                protoBuilder.setPassword(request.getPassword());
            }
            if (request.getDeviceId() != null) {
                protoBuilder.setDeviceId(request.getDeviceId());
            }
            
            return protoBuilder.build().toByteArray();
        } catch (Exception e) {
            logger.error("序列化登录请求失败", e);
            return null;
        }
    }
    
    // 心跳请求序列化为Protobuf
    private byte[] serializePingRequest(PingRequest request) {
        try {
            // 将Java对象转换为Protobuf格式
            Login.PingRequest.Builder protoBuilder = Login.PingRequest.newBuilder();
            
            protoBuilder.setTimestamp(request.getTimestamp());
            
            return protoBuilder.build().toByteArray();
        } catch (Exception e) {
            logger.error("序列化心跳请求失败", e);
            return null;
        }
    }
    
    // 登录响应序列化为Protobuf
    private byte[] serializeLoginResponse(LoginResponse response) {
        try {
            // 将Java对象转换为Protobuf格式
            Login.LoginResponse.Builder protoBuilder = Login.LoginResponse.newBuilder();
            
            protoBuilder.setResult(response.getResult());
            if (response.getMessage() != null) {
                protoBuilder.setMessage(response.getMessage());
            }
            protoBuilder.setUserId(response.getUserId());
            if (response.getSessionId() != null) {
                protoBuilder.setSessionId(response.getSessionId());
            }
            protoBuilder.setServerTime(response.getServerTime());
            
            return protoBuilder.build().toByteArray();
        } catch (Exception e) {
            logger.error("序列化登录响应失败", e);
            return null;
        }
    }
    
    // 心跳响应序列化为Protobuf
    private byte[] serializePingResponse(PingResponse response) {
        try {
            // 将Java对象转换为Protobuf格式
            Login.PingResponse.Builder protoBuilder = Login.PingResponse.newBuilder();
            
            protoBuilder.setTimestamp(response.getTimestamp());
            protoBuilder.setStatus(response.getStatus());
            
            return protoBuilder.build().toByteArray();
        } catch (Exception e) {
            logger.error("序列化心跳响应失败", e);
            return null;
        }
    }
    
    // 登录请求反序列化
    private LoginRequest deserializeLoginRequest(byte[] bytes) {
        try {
            // 从Protobuf字节数组解析为Java对象
            Login.LoginRequest proto = Login.LoginRequest.parseFrom(bytes);
            
            LoginRequest request = new LoginRequest();
            request.setUsername(proto.getUsername());
            request.setPassword(proto.getPassword());
            request.setDeviceId(proto.getDeviceId());
            
            return request;
        } catch (Exception e) {
            logger.error("反序列化登录请求失败", e);
            return new LoginRequest(); // 返回空对象，避免null
        }
    }
    
    // 心跳请求反序列化
    private PingRequest deserializePingRequest(byte[] bytes) {
        try {
            // 从Protobuf字节数组解析为Java对象
            Login.PingRequest proto = Login.PingRequest.parseFrom(bytes);
            
            PingRequest request = new PingRequest();
            request.setTimestamp(proto.getTimestamp());
            
            return request;
        } catch (Exception e) {
            logger.error("反序列化心跳请求失败", e);
            return new PingRequest(); // 返回空对象，避免null
        }
    }
    
    // 登录响应反序列化
    private LoginResponse deserializeLoginResponse(byte[] bytes) {
        try {
            // 从Protobuf字节数组解析为Java对象
            Login.LoginResponse proto = Login.LoginResponse.parseFrom(bytes);
            
            LoginResponse response = new LoginResponse();
            response.setResult(proto.getResult());
            response.setMessage(proto.getMessage());
            response.setUserId(proto.getUserId());
            response.setSessionId(proto.getSessionId());
            response.setServerTime(proto.getServerTime());
            
            return response;
        } catch (Exception e) {
            logger.error("反序列化登录响应失败", e);
            return new LoginResponse(); // 返回空对象，避免null
        }
    }
    
    // 心跳响应反序列化
    private PingResponse deserializePingResponse(byte[] bytes) {
        try {
            // 从Protobuf字节数组解析为Java对象
            Login.PingResponse proto = Login.PingResponse.parseFrom(bytes);
            
            PingResponse response = new PingResponse();
            response.setTimestamp(proto.getTimestamp());
            response.setStatus(proto.getStatus());
            
            return response;
        } catch (Exception e) {
            logger.error("反序列化心跳响应失败", e);
            return new PingResponse(); // 返回空对象，避免null
        }
    }
}