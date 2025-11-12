package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;

/**
 * GateServer向SceneServer发送的心跳请求
 */
@Data
public class GS2SSAskPing implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_ASK_PING;
    private long timestamp;
}