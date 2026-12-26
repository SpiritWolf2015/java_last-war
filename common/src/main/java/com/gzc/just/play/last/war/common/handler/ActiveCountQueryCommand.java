package com.gzc.just.play.last.war.common.handler;

import java.util.function.IntConsumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 活跃数量查询命令：owner 线程内读取后经窄回调发布不可变 int 值。 */
public class ActiveCountQueryCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final boolean connectionsOnly;

    private final IntConsumer observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param connectionsOnly true 查询活跃连接数，false 查询活跃会话数
     * @param observer 数量回调
     */
    public ActiveCountQueryCommand(ServerFrameworkStateSink sink, boolean connectionsOnly,
        IntConsumer observer) {
        this.sink = sink;
        this.connectionsOnly = connectionsOnly;
        this.observer = observer;
    }

    @Override
    public void execute() {
        if (connectionsOnly) {
            observer.accept(sink.activeConnectionCountInOwnerThread());
        } else {
            observer.accept(sink.activeSessionCountInOwnerThread());
        }
    }
}
