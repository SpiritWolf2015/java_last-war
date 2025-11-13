package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * SceneServer到GateServer返回的心跳响应
 */
public class SS2GSAskPingRet implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = SS2GSMessageId.SS_TO_GS_ASK_PING_RET;
    private long timestamp;
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public long getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
