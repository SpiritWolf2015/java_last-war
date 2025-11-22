package com.gzc.just.play.last.war.common.message.handler;

/**
 * 消息处理器接口
 */
public interface MessageHandlerInterface {
    /**
     * 处理消息
     * @param playerId 玩家ID
     * @param messageData 消息数据
     */
    void handle(Long playerId, Object messageData);
}