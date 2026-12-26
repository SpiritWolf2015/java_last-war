package com.gzc.just.play.last.war.common.handler;

import java.util.Map;
import java.util.function.Consumer;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 活跃连接表查询命令：owner 线程内构造不可变快照后经窄回调发布。 */
public class ConnectionsQueryCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    private final Consumer<Map<Long, ChannelHandlerContext>> observer;

    /**
     * @param sink owner 线程内的状态窄接口
     * @param observer 连接表快照回调
     */
    public ConnectionsQueryCommand(ServerFrameworkStateSink sink,
        Consumer<Map<Long, ChannelHandlerContext>> observer) {
        this.sink = sink;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.connectionSnapshotInOwnerThread());
    }
}
