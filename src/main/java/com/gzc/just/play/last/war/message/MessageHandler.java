package com.gzc.just.play.last.war.message;

/**
 * 消息处理器接口
 */
public interface MessageHandler {
    
    /**
     * 处理消息
     * @param context 上下文对象
     * @param data 消息数据
     */
    void handle(Object context, byte[] data);
}