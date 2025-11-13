package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

public class SS2GSOrderKickoutGC implements Serializable {
    private static final long serialVersionUID = 1L;

    private int messageId = SS2GSMessageId.SS_TO_GS_ORDER_KICKOUT_GC;
    private int gateClientId; 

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
