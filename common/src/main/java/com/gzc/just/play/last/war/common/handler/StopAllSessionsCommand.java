package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 全量会话停止命令：由装配入口关闭时投递。 */
public class StopAllSessionsCommand implements ProcessGlobalCommand {

    private final ServerFrameworkStateSink sink;

    /**
     * @param sink owner 线程内的状态窄接口
     */
    public StopAllSessionsCommand(ServerFrameworkStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.stopAllSessionsInOwnerThread();
    }
}
