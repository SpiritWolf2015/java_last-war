package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 战斗阶段推进的进程级窄接口：battle 作用域组件只依赖本接口，SHALL NOT 直接依赖 ProcessService 实现类。
 */
public interface BattlePhaseTickSink {

    /**
     * 推进本场战斗的阶段状态。
     *
     * @param battle 本场战斗元数据
     * @param now 当前时间戳（毫秒）
     */
    void advanceBattlePhase(BattleInfo battle, long now);
}
