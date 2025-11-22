package com.gzc.just.play.last.war.common.share.communication;

/**
 * 消息处理器接口
 */
public interface MessageHandler {
    
    /**
     * 处理消息
     * 
     * @param message 消息对象
     */
    void handle(Message message);
}