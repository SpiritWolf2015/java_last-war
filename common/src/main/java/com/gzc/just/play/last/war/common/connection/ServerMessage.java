package com.gzc.just.play.last.war.common.connection;

/** 服务器间消息：解码后的消息 ID 与消息体。 */
public class ServerMessage {
    private final int messageId;

    private final byte[] data;

    public ServerMessage(int messageId, byte[] data) {
        this.messageId = messageId;
        this.data = data;
    }

    public int getMessageId() {
        return messageId;
    }

    public byte[] getData() {
        return data;
    }
}
