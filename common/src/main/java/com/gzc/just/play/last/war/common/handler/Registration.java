package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.annotation.MessagePeer;

/** 注册项快照。 */
public class Registration {

    private final int messageId;

    private final MessagePeer namespace;

    private final SimpleMessageHandler handler;

    Registration(int messageId, MessagePeer namespace, SimpleMessageHandler handler) {
        this.messageId = messageId;
        this.namespace = namespace;
        this.handler = handler;
    }

    public int getMessageId() {
        return messageId;
    }

    public MessagePeer getNamespace() {
        return namespace;
    }

    public SimpleMessageHandler getHandler() {
        return handler;
    }
}
