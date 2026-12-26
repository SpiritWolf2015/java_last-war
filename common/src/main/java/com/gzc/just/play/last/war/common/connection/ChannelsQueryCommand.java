package com.gzc.just.play.last.war.common.connection;

import java.util.List;
import java.util.function.Consumer;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 连接列表查询命令：owner 线程内构造不可变快照后经窄回调发布。 */
public class ChannelsQueryCommand implements ProcessGlobalCommand {

    private final ServerConnectionStateSink sink;

    private final ConnectionServerType serverType;

    private final Consumer<List<Channel>> observer;

    /** 构造命令。 */
    public ChannelsQueryCommand(ServerConnectionStateSink sink,
        ConnectionServerType serverType,
        Consumer<List<Channel>> observer) {
        this.sink = sink;
        this.serverType = serverType;
        this.observer = observer;
    }

    @Override
    public void execute() {
        observer.accept(sink.channelsInOwnerThread(serverType));
    }
}
