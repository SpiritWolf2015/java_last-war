package com.gzc.just.play.last.war.sceneserver.process;

/**
 * 全量清空的进程级窄接口：命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface BattleMappingsClearSink {

    /** 在进程全局 actor 线程内停止所有会话并清空注册表。 */
    void clearAllBattlesInOwnerThread();
}
