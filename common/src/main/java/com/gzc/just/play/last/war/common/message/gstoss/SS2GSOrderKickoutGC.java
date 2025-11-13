package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * SceneServer向GateServer发送的踢出客户端的请求
 */
public class SS2GSOrderKickoutGC implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_KICKOUT_GC;
    private int gateClientId; // GateServer上的客户端ID
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public int getGateClientId() {
        return gateClientId;
    }
    
    public void setGateClientId(int gateClientId) {
        this.gateClientId = gateClientId;
    }
}
