package com.gzc.just.play.last.war.gateserver.handler;

import io.netty.util.AttributeKey;

/**
 * 客户端连接属性常量
 * 用于存储和获取与客户端连接相关的属性
 */
public class ClientAttributes {
    /**
     * 会话ID属性键
     */
    public static final AttributeKey<Long> SESSION_ID = AttributeKey.valueOf("sessionId");
    
    /**
     * 用户ID属性键
     */
    public static final AttributeKey<Long> USER_ID = AttributeKey.valueOf("userId");
    
    /**
     * 用户名属性键
     */
    public static final AttributeKey<String> USERNAME = AttributeKey.valueOf("username");
    
    /**
     * 设备ID属性键
     */
    public static final AttributeKey<String> DEVICE_ID = AttributeKey.valueOf("deviceId");
}