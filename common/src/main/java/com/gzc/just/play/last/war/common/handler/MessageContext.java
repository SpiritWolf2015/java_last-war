package com.gzc.just.play.last.war.common.handler;

/** 消息上下文，封装消息和相关信息。 */
public class MessageContext {

    private final int messageId;

    private final byte[] messageBytes;

    private final long timestamp;

    public MessageContext(int messageId, byte[] messageBytes) {
        this.messageId = messageId;
        this.messageBytes = messageBytes;
        this.timestamp = System.currentTimeMillis();
    }

    public int getMessageId() {
        return messageId;
    }

    public byte[] getMessageBytes() {
        return messageBytes;
    }

    public long getTimestamp() {
        return timestamp;
    }
}
