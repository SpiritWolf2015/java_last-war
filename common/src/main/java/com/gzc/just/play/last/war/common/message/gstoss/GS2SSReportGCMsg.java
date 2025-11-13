package com.gzc.just.play.last.war.common.message.gstoss;

import java.io.Serializable;

/**
 * GateServer到SceneServer报告客户端消息
 */
public class GS2SSReportGCMsg implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private int messageId = GS2SSMessageId.GS_TO_SS_REPORT_GC_MSG;
    private int sessionId; // 客户端会话ID
    private String message; // 消息内容
    private int otherMessageId; // 客户端原始消息ID
    
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public int getSessionId() {
        return sessionId;
    }
    
    public void setSessionId(int sessionId) {
        this.sessionId = sessionId;
    }
    
    public String getMessage() {
        return message;
    }
    
    public void setMessage(String message) {
        this.message = message;
    }
    
    public int getOtherMessageId() {
        return otherMessageId;
    }
    
    public void setOtherMessageId(int otherMessageId) {
        this.otherMessageId = otherMessageId;
    }
}
