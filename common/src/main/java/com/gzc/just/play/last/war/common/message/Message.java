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
     * 设置消息ID
     */
    public void setMessageId(int messageId) {
        if (header != null) {
            header.setMessageId(messageId);
        }
    }
    
    /**
     * 获取会话ID
     */
    public int getSessionId() {
        return header != null ? header.getSessionId() : 0;
    }
    
    /**
     * 设置会话ID
     */
    public void setSessionId(int sessionId) {
        if (header != null) {
            header.setSessionId(sessionId);
        }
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
     * 设置序列号
     */
    public void setSequence(int sequence) {
        if (header != null) {
            header.setSequence(sequence);
        }
    }
    
    /**
     * 获取时间戳
     */
    public long getTimestamp() {
        return header != null ? header.getTimestamp() : 0;
    }
    
    /**
     * 设置时间戳
     */
    public void setTimestamp(long timestamp) {
        if (header != null) {
            header.setTimestamp(timestamp);
        }
    }
    
    /**
     * 获取扩展字段
     */
    public int getExt() {
        return header != null ? header.getExt() : 0;
    }
    
    /**
     * 设置扩展字段
     */
    public void setExt(int ext) {
        if (header != null) {
            header.setExt(ext);
        }
    }
    
    /**
     * 设置消息体
     */
    public void setBody(byte[] body) {
        this.body = body;
        if (header != null) {
            header.setLength(body != null ? body.length : 0);
        }
    }
    
    /**
     * 设置消息体（字符串）
     */
    public void setBody(String body) {
        this.body = body != null ? body.getBytes(java.nio.charset.StandardCharsets.UTF_8) : null;
        if (header != null) {
            header.setLength(this.body != null ? this.body.length : 0);
        }
    }
}