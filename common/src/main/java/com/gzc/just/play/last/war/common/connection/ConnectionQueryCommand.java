package com.gzc.just.play.last.war.common.connection;

import java.util.function.Consumer;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接查询命令：owner 线程内读取后经窄回调发布 Channel 引用。 */
public class ConnectionQueryCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final Consumer<Channel> observer;

    /** 构造命令。 */
    public ConnectionQueryCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        Consumer<Channel> observer) {
        this.sink = sink;
        this.serverType = serverType;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.connectionInOwnerThread(serverType));
    }
}
