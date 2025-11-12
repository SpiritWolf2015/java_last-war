package com.gzc.just.play.last.war.common.router;

import java.util.Map;

/**
 * 服务器消息路由器接口
 */
public interface ServerMessageRouter {
    
    /**
     * 发送消息到指定的客户端
     * @param sessionId 客户端会话ID
     * @param messageId 消息ID
     * @param message 消息内容
     */
    void sendToClient(int sessionId, int messageId, byte[] message);
    
    /**
     * 断开客户端连接
     * @param sessionId 客户端会话ID
     */
    void disconnectClient(int sessionId);
    
    /**
     * 获取所有客户端会话信息
     * @return 客户端会话信息映射
     */
    Map<Integer, Object> getClientSessions();
}