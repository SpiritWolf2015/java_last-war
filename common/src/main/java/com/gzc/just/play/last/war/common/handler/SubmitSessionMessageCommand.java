package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 会话消息投递命令：把入站 I/O 线程上的会话读取收口到框架状态 owner 线程。 */
public class SubmitSessionMessageCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final long sessionId;

    private final int messageId;

    private final byte[] messageBytes;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     * @param messageId 消息 ID
     * @param messageBytes 消息体字节
     */
    public SubmitSessionMessageCommand(ServerFrameworkStateSink sink, long sessionId, int messageId,
        byte[] messageBytes) {
        this.sink = sink;
        this.sessionId = sessionId;
        this.messageId = messageId;
        this.messageBytes = messageBytes;
    }

    @Override
    public void execute() {
        sink.submitMessageInOwnerThread(sessionId, messageId, messageBytes);
    }
}
