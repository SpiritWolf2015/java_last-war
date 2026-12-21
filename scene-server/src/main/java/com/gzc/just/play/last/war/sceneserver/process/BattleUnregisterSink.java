package com.gzc.just.play.last.war.sceneserver.process;

/**
 * 战斗会话注销的编译期窄接口：进程级命令只依赖本接口，SHALL NOT 直接依赖上层 service 契约。
 */
public interface BattleUnregisterSink {

    /**
     * 按战斗 ID 注销会话。
     *
     * @param battleId 战斗 ID
     */
    void unregisterBattle(long battleId);
}
