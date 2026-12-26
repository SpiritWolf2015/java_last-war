package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 框架关闭命令：由装配入口关闭时投递，在 owner 线程内停止全部会话并清空状态。 */
public class ShutdownFrameworkCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    /**
     * @param sink owner 线程内的状态窄接口
     */
    public ShutdownFrameworkCommand(ServerFrameworkStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.shutdownInOwnerThread();
    }
}
