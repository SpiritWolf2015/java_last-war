package com.gzc.just.play.last.war.common.serializer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * JSON消息序列化实现
 */
@Component
public class JsonMessageSerializer implements MessageSerializer {
    private static final Logger log = LoggerFactory.getLogger(JsonMessageSerializer.class);
    
    private final ObjectMapper objectMapper;
    
    public JsonMessageSerializer() {
        this.objectMapper = new ObjectMapper();
    }
    
    @Override
    public String serialize(Object message) {
        try {
            if (message == null) {
                return null;
            }
            return objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException e) {
            log.error("Error serializing message: {}", message, e);
            return null;
        } catch (Exception e) {
            log.error("Unexpected error serializing message: {}", message, e);
            return null;
        }
    }
    
    @Override
    public Object deserialize(String json, int messageId) {
        try {
            if (json == null || json.isEmpty()) {
                return null;
            }
            
            // 鏍规嵁娑堟伅ID鍐冲畾鍙嶅簭鍒楀寲鐨勭洰鏍囩被鍨?
            Class<?> targetClass = getClassForMessageId(messageId);
            if (targetClass == null) {
                log.warn("Unknown message ID: {}", messageId);
                return null;
            }
            
            return objectMapper.readValue(json, targetClass);
        } catch (Exception e) {
            log.error("Error deserializing message: {}", json, e);
            return null;
        }
    }
    
    /**
     * 鏍规嵁娑堟伅ID鑾峰彇瀵瑰簲鐨勭被
     * 杩欎釜鏂规硶闇€瑕佹牴鎹疄闄呯殑娑堟伅绫绘潵鏄犲皠
     */
    private Class<?> getClassForMessageId(int messageId) {
        // 杩欓噷鍙彁渚涗竴涓畝鍗曠殑绀轰緥锛屽疄闄呬娇鐢ㄤ腑搴旇鏍规嵁椤圭洰鐨勬秷鎭疘D鏉ユ槧灏勫叿浣撶殑绫?
        // 鍙互浣跨敤Map鎴栬€卻witch-case鏉ュ疄鐜?
        
        // 绀轰緥锛氬亣璁炬湁涓€浜涙秷鎭被鍨?
        switch (messageId) {
            // LoginServer鐩稿叧娑堟伅
            case 1001: return Object.class; // GS2LS_ASK_LOGIN
            case 1002: return Object.class; // LS2GS_ASK_LOGIN_RET
            
            // GateServer鐩稿叧娑堟伅
            case 2001: return Object.class; // CG2GS_*
            case 2002: return Object.class; // GS2CG_*
            
            // SceneServer鐩稿叧娑堟伅
            case 3001: return Object.class; // GS2SS_*
            case 3002: return Object.class; // SS2GS_*
            
            default:
                return Object.class; // 榛樿杩斿洖Object锛岀敱璋冪敤鑰呭鐞?
        }
    }
}
