package com.gzc.just.play.last.war.sceneserver.gs;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * Gate 断线清理命令：把按 channel 判空与路由表清理投递到进程全局 actor 线程执行。
 */
public class RemoveGateServerCommand implements ProcessGlobalCommand {

    /** 承载清理逻辑的窄接口。 */
    private final GateRegistryOwnerSink sink;

    /** 断开的连接。 */
    private final Channel channel;

    public RemoveGateServerCommand(GateRegistryOwnerSink sink, Channel channel) {
        this.sink = sink;
        this.channel = channel;
    }

    @Override
    public void execute() {
        if (sink.getGateServerByChannelInOwnerThread(channel) != null) {
            sink.removeGateServerInOwnerThread(channel);
        }
    }
}
