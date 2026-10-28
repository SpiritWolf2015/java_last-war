package com.gzc.just.play.last.war.common.share.communication;

/**
 * 游戏事件处理器接口
 */
public interface GameEventHandler {
    
    /**
     * 处理游戏事件
     *
     * @param event 游戏事件
     */
    void handle(GameEvent event);
}