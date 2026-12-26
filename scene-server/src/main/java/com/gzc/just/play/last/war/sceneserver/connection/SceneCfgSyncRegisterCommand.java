package com.gzc.just.play.last.war.sceneserver.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/** 配置就绪后的注册命令：把连接状态 owner 线程上的回调收口到场景服进程全局 actor。 */
public class SceneCfgSyncRegisterCommand implements ProcessGlobalCommand {

    private final SceneCfgSyncTryRegisterSink sink;

    /**
     * @param sink 注册尝试动作链的 owner 线程窄接口
     */
    public SceneCfgSyncRegisterCommand(SceneCfgSyncTryRegisterSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.registerInOwnerThread();
    }
}
