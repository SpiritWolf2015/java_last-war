package com.gzc.just.play.last.war.common.message.gstoss;

/**
 * SceneServer到GateServer的消息ID定义
 */
public class SS2GSMessageId {
    // 消息ID范围起始
    public static final int MSG_TO_GS_FROM_SS_BEGIN = 24576;
    
    // 具体消息ID
    public static final int SS_TO_GS_ASK_PING_RET = 24577;
    public static final int SS_TO_GS_ASK_REGISTER_RET = 24578;
    public static final int SS_TO_GS_ORDER_POST_TO_GC = 24579;
    public static final int SS_TO_GS_ORDER_KICKOUT_GC = 24580;
    
    // 消息ID范围结束
    public static final int MSG_TO_GS_FROM_SS_END = 25000;
}
