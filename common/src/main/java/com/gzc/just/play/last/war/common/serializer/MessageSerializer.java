package com.gzc.just.play.last.war.common.serializer;

import com.gzc.just.play.last.war.common.message.Message;

/**
 * æ¶æ¯åºååæ¥å?
 * æä¾ç»ä¸çæ¶æ¯åºåååååºååæºå?
 */
public interface MessageSerializer {
    
    /**
     * å°æ¶æ¯å¯¹è±¡åºååä¸ºJSONå­ç¬¦ä¸?
     * 
     * @param message æ¶æ¯å¯¹è±¡
     * @return JSONå­ç¬¦ä¸?
     */
    String serialize(Object message);
    
    /**
     * å°JSONå­ç¬¦ä¸²ååºååä¸ºæ¶æ¯å¯¹è±¡
     * 
     * @param json JSONå­ç¬¦ä¸?
     * @param messageId æ¶æ¯ID
     * @return æ¶æ¯å¯¹è±¡
     */
    Object deserialize(String json, int messageId);
    
    /**
     * å°æ¶æ¯å¯¹è±¡åºååä¸ºå­èæ°ç»?
     * 
     * @param message æ¶æ¯å¯¹è±¡
     * @return å­èæ°ç»
     */
    default byte[] serializeToBytes(Object message) {
        String json = serialize(message);
        return json != null ? json.getBytes() : null;
    }
    
    /**
     * å°å­èæ°ç»ååºååä¸ºæ¶æ¯å¯¹è±¡
     * 
     * @param bytes å­èæ°ç»
     * @param messageId æ¶æ¯ID
     * @return æ¶æ¯å¯¹è±¡
     */
    default Object deserializeFromBytes(byte[] bytes, int messageId) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        String json = new String(bytes);
        return deserialize(json, messageId);
    }
}
