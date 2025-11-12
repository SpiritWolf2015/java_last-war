package com.gzc.just.play.last.war.common.message.gstoss;

import lombok.Data;

import java.io.Serializable;

/**
 * SceneServer向GateServer发送的踢出客户端的请求
 */
@Data
public class SS2GSOrderKickoutGC implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_KICKOUT_GC;
    private int gateClientId; // GateServer上的客户端ID
}