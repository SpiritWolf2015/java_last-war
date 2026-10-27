package com.gzc.just.play.last.war.sceneserver.battle.finish;

/**
 * 战斗结束请求出口：battle 线程内判定出结束条件后，经此接口把结束动作交回 BattleService 执行。
 *
 * <p>判定在 {@link BattleFinishRulesService}（battle 线程内，例如基地死亡事件），
 * 执行（广播 / 上报 CS / 收尾）在 BattleService，两者由此接口解耦，避免反向依赖。
 */
public interface BattleFinishSink {

    /**
     * @param battleId   战斗 ID
     * @param winnerCamp 胜方阵营（0 表示无胜者，对齐 C++ 全员离线结束传 0）
     * @param reason     结束原因（仅用于日志）
     */
    void requestFinish(long battleId, int winnerCamp, String reason);
}
