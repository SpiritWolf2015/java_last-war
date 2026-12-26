package com.gzc.just.play.last.war.common.handler;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 会话活跃查询命令：owner 线程内读取后经窄回调发布不可变布尔值。 */
public class SessionActiveQueryCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final long sessionId;

    private final Consumer<Boolean> observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param sessionId 会话 ID
     * @param observer 活跃状态回调
     */
    public SessionActiveQueryCommand(ServerFrameworkStateSink sink, long sessionId,
        Consumer<Boolean> observer) {
        this.sink = sink;
        this.sessionId = sessionId;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.isSessionActiveInOwnerThread(sessionId));
    }
}
