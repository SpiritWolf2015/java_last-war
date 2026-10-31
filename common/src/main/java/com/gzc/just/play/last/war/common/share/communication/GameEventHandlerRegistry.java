package com.gzc.just.play.last.war.common.share.communication;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 游戏事件处理器注册表
 */
public class GameEventHandlerRegistry {

    private static final Map<String, List<GameEventHandler>> HANDLERS = new ConcurrentHashMap<>();

    /**
     * 注册事件处理器
     */
    public static void registerHandler(String eventType, GameEventHandler handler) {
        HANDLERS.computeIfAbsent(eventType, k -> new CopyOnWriteArrayList<>()).add(handler);
    }

    /**
     * 获取事件处理器列表
     */
    public static List<GameEventHandler> getHandlers(String eventType) {
        return HANDLERS.get(eventType);
    }

    /**
     * 移除事件处理器
     */
    public static void removeHandler(String eventType, GameEventHandler handler) {
        List<GameEventHandler> handlerList = HANDLERS.get(eventType);
        if (handlerList != null) {
            handlerList.remove(handler);
            if (handlerList.isEmpty()) {
                HANDLERS.remove(eventType);
            }
        }
    }

    /**
     * 清空所有事件处理器
     */
    public static void clearHandlers() {
        HANDLERS.clear();
    }
}
