package com.gzc.just.play.last.war.common.message;

import lombok.Getter;
import lombok.Setter;

/**
 * 消息类
 */
@Getter
@Setter
public class Message {
    // 消息头
    private MessageHeader header;
    
    // 消息体
    private byte[] body;
    
    public Message() {
        this.header = new MessageHeader();
    }
    
    public Message(int messageId, byte[] body) {
        this.header = new MessageHeader(messageId, body != null ? body.length : 0);
        this.body = body;
    }
    
    public Message(int messageId, int sessionId, byte[] body) {
        this.header = new MessageHeader(messageId, body != null ? body.length : 0, sessionId);
        this.body = body;
    }
    
    /**
     * 获取消息ID
     */
    public int getMessageId() {
        return header != null ? header.getMessageId() : 0;
    }
    
    /**
     * 获取会话ID
     */
    public int getSessionId() {
        return header != null ? header.getSessionId() : 0;
    }
    
    /**
     * 获取消息长度
     */
    public int getLength() {
        return header != null ? header.getLength() : 0;
    }
    
    /**
     * 获取序列号
     */
    public int getSequence() {
        return header != null ? header.getSequence() : 0;
    }
    
    /**
     * 获取时间戳
     */
    public long getTimestamp() {
        return header != null ? header.getTimestamp() : 0;
    }
    
    /**
     * 获取扩展字段
     */
    public int getExt() {
        return header != null ? header.getExt() : 0;
    }
}