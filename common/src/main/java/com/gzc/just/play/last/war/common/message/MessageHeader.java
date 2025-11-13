package com.gzc.just.play.last.war.common.message;

/**
 * 消息头
 */
public class MessageHeader {
    // 娑堟伅ID
    private int messageId;
    
    // 娑堟伅闀垮害
    private int length;
    
    // 浼氳瘽ID
    private int sessionId;
    
    // 搴忓垪鍙?
    private int sequence;
    
    // 鏃堕棿鎴?
    private long timestamp;
    
    // 鎵╁睍瀛楁
    private int ext;
    
    public MessageHeader() {
        this.timestamp = System.currentTimeMillis();
    }
    
    public MessageHeader(int messageId, int length) {
        this();
        this.messageId = messageId;
        this.length = length;
    }
    
    public MessageHeader(int messageId, int length, int sessionId) {
        this(messageId, length);
        this.sessionId = sessionId;
    }
    
    // Getter methods
    public int getMessageId() {
        return messageId;
    }
    
    public void setMessageId(int messageId) {
        this.messageId = messageId;
    }
    
    public int getLength() {
        return length;
    }
    
    public void setLength(int length) {
        this.length = length;
    }
    
    public int getSessionId() {
        return sessionId;
    }
    
    public void setSessionId(int sessionId) {
        this.sessionId = sessionId;
    }
    
    public int getSequence() {
        return sequence;
    }
    
    public void setSequence(int sequence) {
        this.sequence = sequence;
    }
    
    public long getTimestamp() {
        return timestamp;
    }
    
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
    
    public int getExt() {
        return ext;
    }
    
    public void setExt(int ext) {
        this.ext = ext;
    }
    
    @Override
    public String toString() {
        return "MessageHeader{" +
                "messageId=" + messageId +
                ", length=" + length +
                ", sessionId=" + sessionId +
                ", sequence=" + sequence +
                ", timestamp=" + timestamp +
                ", ext=" + ext +
                '}';
    }
}
