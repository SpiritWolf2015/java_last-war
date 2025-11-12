package com.lastwar.loginserver.message;

/**
 * LoginServer到GateServer的消息ID定义
 */
public class LS2GSMessageId {
    // 用户登录结果
    public static final int LS2GS_ASK_LOGIN_RET = 10001;
    
    // 用户登出通知
    public static final int LS2GS_NOTIFY_LOGOUT = 10002;
    
    // 用户会话验证结果
    public static final int LS2GS_ASK_VERIFY_SESSION_RET = 10003;
    
    // 心跳响应
    public static final int LS2GS_ASK_PING_RET = 10004;
    
    // 注册结果
    public static final int LS2GS_ASK_REGISTER_RET = 10005;
}