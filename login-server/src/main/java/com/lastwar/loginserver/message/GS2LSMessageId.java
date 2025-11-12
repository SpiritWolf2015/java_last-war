package com.lastwar.loginserver.message;

/**
 * GateServer到LoginServer的消息ID定义
 */
public class GS2LSMessageId {
    // 用户登录请求
    public static final int GS2LS_ASK_LOGIN = 20001;
    
    // 用户登出通知
    public static final int GS2LS_NOTIFY_LOGOUT = 20002;
    
    // 用户会话验证请求
    public static final int GS2LS_ASK_VERIFY_SESSION = 20003;
    
    // 心跳请求
    public static final int GS2LS_ASK_PING = 20004;
    
    // 注册请求（GateServer向LoginServer注册）
    public static final int GS2LS_ASK_REGISTER = 20005;
}