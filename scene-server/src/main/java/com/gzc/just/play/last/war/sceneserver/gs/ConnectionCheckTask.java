package com.gzc.just.play.last.war.sceneserver.gs;

/**
 * GateServer 连接巡检定时任务，以具名顶层类替代方法引用，符合 JVM 热更一文件一主体规范。
 */
public class ConnectionCheckTask implements Runnable {

    private final GateServerManager manager;

    /**
     * 构造巡检任务。
     *
     * @param manager GateServer 管理器
     */
    public ConnectionCheckTask(GateServerManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        manager.submitGateCommand(new CheckGateConnectionsCommand(manager));
    }
}
