package com.gzc.just.play.last.war.common.message;

import lombok.Getter;
import lombok.Setter;

/**
 * 消息头
 */
@Getter
@Setter
public class MessageHeader {
    // 消息ID
    private int messageId;
    
    // 消息长度
    private int length;
    
    // 会话ID
    private int sessionId;
    
    // 序列号
    private int sequence;
    
    // 时间戳
    private long timestamp;
    
    // 扩展字段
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