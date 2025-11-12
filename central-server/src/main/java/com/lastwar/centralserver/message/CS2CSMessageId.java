package com.lastwar.centralserver.message;

/**
 * CS2CS消息ID定义
 */
public class CS2CSMessageId {
    // 注册请求
    public static final int CS2CS_ASK_REGISTER = 1001;
    
    // 注册响应
    public static final int CS2CS_ASK_REGISTER_RET = 1002;
    
    // 服务器状态通知
    public static final int CS2CS_NOTIFY_SERVER_STATUS = 2001;
    
    // 用户数据通知
    public static final int CS2CS_NOTIFY_USER_DATA = 2002;
}