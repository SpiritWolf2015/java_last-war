package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 会话停止命令：把连接关闭线程上的移除操作收口到框架状态 owner 线程。 */
public class StopSessionCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final long sessionId;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     */
    public StopSessionCommand(ServerFrameworkStateSink sink, long sessionId) {
        this.sink = sink;
        this.sessionId = sessionId;
    }

    @Override
    public void execute() {
        sink.stopSessionInOwnerThread(sessionId);
    }
}
