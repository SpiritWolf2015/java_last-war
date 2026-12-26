package com.gzc.just.play.last.war.centralserver.service;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;

/** 布尔结果的具名回调：把结果动作回投到 central 全局 actor，SHALL NOT 就地写业务状态。 */
public class CentralResultCallback implements Consumer<Boolean> {

    private final DispatchCommandSink commandSink;

    private final Consumer<Boolean> action;

    /**
     * @param commandSink 进程全局 actor 命令投递窄接口
     * @param action 回投后执行的具名动作
     */
    public CentralResultCallback(DispatchCommandSink commandSink, Consumer<Boolean> action) {
        this.commandSink = commandSink;
        this.action = action;
    }

    @Override
    public void accept(Boolean ok) {
        // @ThreadDispatch(ThreadDispatchRoute.PROCESS_TO_IO)：连接状态 owner → central 全局 actor
        commandSink.accept(ThreadDispatchRoute.PROCESS_TO_IO,
            new CentralValueBackCommand<>(action, Boolean.TRUE.equals(ok)));
    }
}
