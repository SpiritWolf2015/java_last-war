package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;

/**
 * SceneServer向GateServer返回的心跳响应
 */
@Data
public class SS2GSAskPingRet implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ASK_PING_RET;
    private long timestamp;
}