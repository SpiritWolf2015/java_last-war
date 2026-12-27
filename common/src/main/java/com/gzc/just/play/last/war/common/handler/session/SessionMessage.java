package com.gzc.just.play.last.war.common.handler.session;

import lombok.Getter;

import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionPojo;

/** 会话消息值对象，封装消息 ID、字节与时间戳；只由 dao 层创建与读取。 */
@Getter
public class SessionMessage implements TcpSessionPojo {

    private final int messageId;

    private final byte[] messageBytes;

    private final long timestamp;

    /**
     * @param messageId 消息 ID
     * @param messageBytes 消息字节数组
     */
    public SessionMessage(int messageId, byte[] messageBytes) {
        this.messageId = messageId;
        this.messageBytes = messageBytes;
        this.timestamp = System.currentTimeMillis();
    }
}
