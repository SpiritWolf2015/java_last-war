package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * GateServer向SceneServer发送的心跳请求
 */
public class GS2SSAskPing implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_ASK_PING;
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
