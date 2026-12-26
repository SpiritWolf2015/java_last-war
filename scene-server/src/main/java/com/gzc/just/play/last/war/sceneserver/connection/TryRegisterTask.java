package com.gzc.just.play.last.war.sceneserver.connection;

/** TryRegisterTask：定时尝试发送 AskRegiste。 */
public class TryRegisterTask implements Runnable {

    private final SceneCfgSyncService owner;

    public TryRegisterTask(SceneCfgSyncService owner) {
        this.owner = owner;
    }

    @Override
    public void run() {
        owner.submitTryRegister();
    }
}
