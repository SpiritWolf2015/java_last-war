package com.gzc.just.play.last.war.centralserver.service;

import java.util.function.Consumer;

import io.netty.channel.Channel;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/** 连接查询的具名回调：owner 线程内提取不可变 ssId 快照后回投到 central 全局 actor。 */
public class SceneSsidCallback implements Consumer<Channel> {

    private final DispatchCommandSink commandSink;

    private final Consumer<Integer> action;

    /**
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @param action 回投后执行的具名动作
     */
    public SceneSsidCallback(DispatchCommandSink commandSink, Consumer<Integer> action) {
        this.commandSink = commandSink;
        this.action = action;
    }

    @Override
    public void accept(Channel channel) {
        Integer ssid = SceneServerIdentity.readSsid(channel);
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：连接状态 owner → central 全局 actor
        commandSink.accept(ThreadDispatchRoute.PROCESS_TO_IO, new CentralValueBackCommand<>(action, ssid));
    }
}
