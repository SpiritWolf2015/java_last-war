package com.gzc.just.play.last.war.sceneserver.connection;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 把配置握手注册尝试收口到场景服进程全局 actor 线程串行执行的具名命令。
 *
 * <p>替代 {@link TryRegisterTask} 在 {@code scene-cfg-sync} 调度虚拟线程上直接读
 * {@link SceneCfgSyncService} 的注册标志，SHALL NOT 在调度线程就地修改进程级状态。
 */
public class SceneCfgSyncTryRegisterCommand implements ProcessGlobalCommand {

    private final SceneCfgSyncTryRegisterSink sink;

    /**
     * 构造注册尝试命令。
     *
     * @param sink 注册尝试动作链的 owner 线程窄接口
     */
    public SceneCfgSyncTryRegisterCommand(SceneCfgSyncTryRegisterSink sink) {
        this.sink = sink;
    }

    @Override
    public void execute() {
        sink.tryRegisterInOwnerThread();
    }
}
