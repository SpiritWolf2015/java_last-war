package com.gzc.just.play.last.war.message;

/**
 * æ¶æ¯å¤çå¨æ¥å?
 */
public interface MessageHandler {
    
    /**
     * å¤çæ¶æ¯
     * @param context ä¸ä¸æå¯¹è±?
     * @param data æ¶æ¯æ°æ®
     */
    void handle(Object context, byte[] data);
}
