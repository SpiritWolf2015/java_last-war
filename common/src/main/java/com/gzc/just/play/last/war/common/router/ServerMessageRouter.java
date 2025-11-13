package com.gzc.just.play.last.war.common.router;

import java.util.Map;

/**
 * æå¡å¨æ¶æ¯è·¯ç±å¨æ¥å£
 */
public interface ServerMessageRouter {
    
    /**
     * åéæ¶æ¯å°æå®çå®¢æ·ç«¯
     * @param sessionId å®¢æ·ç«¯ä¼è¯ID
     * @param messageId æ¶æ¯ID
     * @param message æ¶æ¯åå®¹
     */
    void sendToClient(int sessionId, int messageId, byte[] message);
    
    /**
     * æ­å¼å®¢æ·ç«¯è¿æ?
     * @param sessionId å®¢æ·ç«¯ä¼è¯ID
     */
    void disconnectClient(int sessionId);
    
    /**
     * è·åææå®¢æ·ç«¯ä¼è¯ä¿¡æ¯
     * @return å®¢æ·ç«¯ä¼è¯ä¿¡æ¯æ å°?
     */
    Map<Integer, Object> getClientSessions();
}
