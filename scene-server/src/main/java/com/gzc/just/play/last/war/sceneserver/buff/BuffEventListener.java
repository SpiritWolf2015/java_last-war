package com.gzc.just.play.last.war.sceneserver.buff;

/**
 * Buff事件监听器
 * 
 * 用于监听Buff相关事件
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-01-07
 */
public interface BuffEventListener {
    
    /**
     * 处理Buff事件
     * 
     * @param event Buff事件
     */
    void onBuffEvent(BuffEvent event);
    
    /**
     * Buff添加时触发
     * 
     * @param event Buff事件
     */
    default void onBuffAdded(BuffEvent event) {
        // 默认实现为空，子类可以重写
    }
    
    /**
     * Buff移除时触发
     * 
     * @param event Buff事件
     */
    default void onBuffRemoved(BuffEvent event) {
        // 默认实现为空，子类可以重写
    }
    
    /**
     * Buff刷新时触发
     * 
     * @param event Buff事件
     */
    default void onBuffRefreshed(BuffEvent event) {
        // 默认实现为空，子类可以重写
    }
    
    /**
     * Buff叠加时触发
     * 
     * @param event Buff事件
     */
    default void onBuffStacked(BuffEvent event) {
        // 默认实现为空，子类可以重写
    }
    
    /**
     * Buff过期时触发
     * 
     * @param event Buff事件
     */
    default void onBuffExpired(BuffEvent event) {
        // 默认实现为空，子类可以重写
    }
}