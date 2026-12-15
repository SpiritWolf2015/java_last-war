package com.gzc.just.play.last.war.sceneserver.battle.manager;

/**
 * 生命周期特化钩子窄接口：把引导战专属心跳、超时与结束钩子从根对象覆写中抽出。
 *
 * <p>由 BattleAssembler 按本场战斗类型选择具名实现，使生命周期编排器
 * SHALL NOT 依赖战斗根对象，且不在编排层引入战斗类型分支。
 */
public interface BattleSpecializedLifecycle {

    /**
     * 特化心跳钩子。
     *
     * @param nowMillis 本帧权威时间
     * @param deltaMillis 与上一帧的间隔
     */
    void onSpecializedHeartbeat(long nowMillis, long deltaMillis);

    /**
     * 特化超时检查钩子。
     *
     * @param nowMillis 本帧权威时间
     */
    void onSpecializedTimeout(long nowMillis);

    /** 战斗结束钩子。 */
    void onBattleFinished();
}
