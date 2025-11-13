package com.gzc.just.play.last.war.common.message.gstoss;

/**
 * GateServer到SceneServer的消息ID定义
 */
public class GS2SSMessageId {
    // 消息ID范围起始
    public static final int MSG_TO_SS_FROM_GS_BEGIN = 16384;
    
    // 具体消息ID
    public static final int GS_TO_SS_ASK_PING = 16385;
    public static final int GS_TO_SS_ASK_REGISTER = 16386;
    public static final int GS_TO_SS_REPORT_GC_MSG = 16387;
    public static final int GS_TO_SS_USER_OFFLINE = 16388;
    
    // 消息ID范围结束
    public static final int MSG_TO_SS_FROM_GS_END = 17000;
}
