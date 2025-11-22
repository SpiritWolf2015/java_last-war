package com.gzc.just.play.last.war.common.share.communication;

/**
 * Game event handler interface
 */
public interface GameEventHandler {
    
    /**
     * Handle game event
     *
     * @param event Game event
     */
    void handle(GameEvent event);
}