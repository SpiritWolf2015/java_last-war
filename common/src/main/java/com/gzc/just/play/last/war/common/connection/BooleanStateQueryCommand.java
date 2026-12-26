package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 布尔状态查询命令：owner 线程内读取后经窄回调发布不可变布尔值。 */
public class BooleanStateQueryCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final int kind;

    private final Consumer<Boolean> observer;

    /** 构造命令。 */
    public BooleanStateQueryCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        int kind,
        Consumer<Boolean> observer) {
        this.sink = sink;
        this.serverType = serverType;
        this.kind = kind;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.booleanStateInOwnerThread(serverType, kind));
    }
}
