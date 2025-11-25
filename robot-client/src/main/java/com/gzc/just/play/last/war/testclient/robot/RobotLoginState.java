package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人登录状态枚举
 * 对应C++: RobotLoginState
 */
public enum RobotLoginState {
    /**
     * 初始状态
     */
    NONE,
    
    /**
     * 连接LoginServer中
     */
    LS_CONNECTING,
    
    /**
     * 已连接LoginServer
     */
    LS_CONNECTED,
    
    /**
     * 请求LS登录
     */
    LS_ASK_LOGIN,
    
    /**
     * LS登录错误
     */
    LS_ASK_LOGIN_ERROR,
    
    /**
     * 已从LS获取BalanceServer地址
     */
    LS_HAD_GET_BS_ADDRESS,
    
    /**
     * 连接BalanceServer中
     */
    BS_CONNECTING,
    
    /**
     * 已连接BalanceServer
     */
    BS_CONNECTED,
    
    /**
     * 请求BS登录
     */
    BS_ASK_LOGIN,
    
    /**
     * 已从BS获取登录返回
     */
    BS_ASK_LOGIN_RET,
    
    /**
     * 已从BS获取GateServer地址
     */
    BS_HAD_GET_GS_ADDRESS,
    
    /**
     * 连接GateServer中
     */
    GS_CONNECTING,
    
    /**
     * 已连接GateServer
     */
    GS_CONNECTED,
    
    /**
     * 请求GS登录
     */
    GS_ASK_LOGIN,
    
    /**
     * 已从GS获取基本信息
     */
    GS_HAD_GET_BASE_INFO
}
