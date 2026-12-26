package com.gzc.just.play.last.war.robotclient;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 监听器停止命令：把关闭线程的写收口到 robot 全局 actor。 */
public class StopWatcherCommand implements ProcessGlobalCommand {

    private final NacosWatcherStateSink sink;

    /** @param sink owner 线程内的状态窄接口 */
    public StopWatcherCommand(NacosWatcherStateSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.stopInOwnerThread();
    }
}
