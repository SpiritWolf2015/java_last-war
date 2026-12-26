package com.gzc.just.play.last.war.sceneserver.connection;

import java.util.function.Consumer;

/** CS 连接配置就绪查询的具名回调：由连接状态 owner 线程发布不可变布尔值。 */
public class SceneCfgConfigReadyCallback implements Consumer<Boolean> {

    private final SceneCfgSyncService service;

    /**
     * @param service 配置同步服务宿主
     */
    public SceneCfgConfigReadyCallback(SceneCfgSyncService service) {
        this.service = service;
    }

    @Override
    public void accept(Boolean ready) {
        service.submitRegisterIfConfigReady(Boolean.TRUE.equals(ready));
    }
}
