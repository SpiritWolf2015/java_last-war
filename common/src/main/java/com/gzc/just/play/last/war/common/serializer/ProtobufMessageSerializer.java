package com.gzc.just.play.last.war.common.serializer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gzc.just.play.last.war.common.protobuf.LoginRequest;
import com.gzc.just.play.last.war.common.protobuf.LoginResponse;
import com.gzc.just.play.last.war.common.protobuf.PingResponse;
import com.gzc.just.play.last.war.common.protobuf.ProtobufMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

/**
 * Protocol Buffers compatible message serializer.
 * Provides compatibility with Unity client which uses a binary format.
 */
public class ProtobufMessageSerializer implements MessageSerializer {
    private static final Logger log = LoggerFactory.getLogger(ProtobufMessageSerializer.class);
    
    private final ObjectMapper objectMapper;
    
    public ProtobufMessageSerializer() {
        this.objectMapper = new ObjectMapper();
    }
    
    @Override
    public String serialize(Object message) {
        if (message == null) {
            return null;
        }
        
        try {
            // Convert to JSON string for debugging/compatibility
            return objectMapper.writeValueAsString(message);
        } catch (Exception e) {
            log.error("Error serializing message to string", e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        
        try {
            // Use Jackson to deserialize JSON
            return objectMapper.readValue(json, getMessageClass(messageId));
        } catch (Exception e) {
            log.error("Error deserializing message from JSON: messageId={}", messageId, e);
            return null;
        }
    }
    
    @Override
    public byte[] serializeToBytes(Object message) {
        if (message == null) {
            return null;
        }
        
        try {
            // Use Java serialization for now (can be replaced with actual ProtoBuf later)
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ObjectOutputStream oos = new ObjectOutputStream(baos);
            oos.writeObject(message);
            oos.flush();
            return baos.toByteArray();
        } catch (IOException e) {
            log.error("Error serializing message to bytes", e);
            return null;
        }
    }
    
    @Override
    public Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        
        try {
            // Use Java deserialization for now (can be replaced with actual ProtoBuf later)
            ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
            ObjectInputStream ois = new ObjectInputStream(bais);
            return ois.readObject();
        } catch (Exception e) {
            log.error("Error deserializing message from bytes: messageId={}", messageId, e);
            return null;
        }
    }
    
    /**
     * Get the appropriate message class based on message ID.
     * 
     * @param messageId the message ID
     * @return the message class
     */
    private Class<?> getMessageClass(int messageId) {
        switch (messageId) {
            // Client to Server messages
            case 8193: // eMsgToGSToCSFromGC_AskLogin
                return LoginRequest.class;
            case 8197: // eMsgToGSToCSFromGC_AskQuickBattle
                return ProtobufMessages.QuickBattleRequest.class;
            
            // Server to Client messages
            case 1: // eMsgToGCFromGS_GCAskPingRet
                return PingResponse.class;
            case 2: // eMsgToGCFromGS_NotifyUserBaseInfo
                return ProtobufMessages.UserBaseInfo.class;
            case 5: // eMsgToGCFromGS_GCAskRet
                return LoginResponse.class;
            case 10: // eMsgToGCFromGS_NotifyBattleStateChange
                return ProtobufMessages.BattleStateChange.class;
            
            default:
                log.warn("Unknown message ID: {}", messageId);
                return Object.class;
        }
    }
}