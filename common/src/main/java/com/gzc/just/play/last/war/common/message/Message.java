package com.gzc.just.play.last.war.common.message;

/**
 * 消息类
 */
public class Message {
    // 娑堟伅澶?
    private MessageHeader header;
    
    // 娑堟伅浣?
    private byte[] body;
    
    public Message() {
        this.header = new MessageHeader();
    }
    
    /**
     * 获取消息头
     */
    public MessageHeader getHeader() {
        return header;
    }
    
    /**
     * 设置消息头
     */
    public void setHeader(MessageHeader header) {
        this.header = header;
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
     * 鑾峰彇娑堟伅ID
     */
    public int getMessageId() {
        return header != null ? header.getMessageId() : 0;
    }
    
    /**
     * 璁剧疆娑堟伅ID
     */
    public void setMessageId(int messageId) {
        if (header != null) {
            header.setMessageId(messageId);
        }
    }
    
    /**
     * 鑾峰彇浼氳瘽ID
     */
    public int getSessionId() {
        return header != null ? header.getSessionId() : 0;
    }
    
    /**
     * 璁剧疆浼氳瘽ID
     */
    public void setSessionId(int sessionId) {
        if (header != null) {
            header.setSessionId(sessionId);
        }
    }
    
    /**
     * 鑾峰彇娑堟伅闀垮害
     */
    public int getLength() {
        return header != null ? header.getLength() : 0;
    }
    
    /**
     * 鑾峰彇搴忓垪鍙?
     */
    public int getSequence() {
        return header != null ? header.getSequence() : 0;
    }
    
    /**
     * 璁剧疆搴忓垪鍙?
     */
    public void setSequence(int sequence) {
        if (header != null) {
            header.setSequence(sequence);
        }
    }
    
    /**
     * 鑾峰彇鏃堕棿鎴?
     */
    public long getTimestamp() {
        return header != null ? header.getTimestamp() : 0;
    }
    
    /**
     * 璁剧疆鏃堕棿鎴?
     */
    public void setTimestamp(long timestamp) {
        if (header != null) {
            header.setTimestamp(timestamp);
        }
    }
    
    /**
     * 鑾峰彇鎵╁睍瀛楁
     */
    public int getExt() {
        return header != null ? header.getExt() : 0;
    }
    
    /**
     * 璁剧疆鎵╁睍瀛楁
     */
    public void setExt(int ext) {
        if (header != null) {
            header.setExt(ext);
        }
    }
    
    /**
     * 璁剧疆娑堟伅浣?
     */
    public void setBody(byte[] body) {
        this.body = body;
        if (header != null) {
            header.setLength(body != null ? body.length : 0);
        }
    }
    
    /**
     * 璁剧疆娑堟伅浣擄紙瀛楃涓诧級
     */
    public void setBody(String body) {
        this.body = body != null ? body.getBytes(java.nio.charset.StandardCharsets.UTF_8) : null;
        if (header != null) {
            header.setLength(this.body != null ? this.body.length : 0);
        }
    }
    
    /**
     * 获取消息体
     */
    public byte[] getBody() {
        return body;
    }
}
