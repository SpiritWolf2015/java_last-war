package com.gzc.just.play.last.war.sceneserver.battle.manager;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 战斗生命周期状态：承接状态机、tick 计数与调试节流状态。
 *
 * <p>把生命周期运行态从 {@link BattleLifecycleCoordinator} 中抽出，
 * 使编排器只保留流程决策，状态由本对象统一持有；同一场战斗只有一份实例。
 */
@BattleScope
public class BattleLifecycleState implements InBattleService {
    @Inject
    public BattleLifecycleState() {
    }
    private SessionLifecycleState battleState = SessionLifecycleState.PREPARING;

    private long tickCount = 0L;

    private long lastDebugLogMillis = 0L;

    private long lastTickMillis = 0L;

    /** session 启动时重置全部运行态。 */
    public void reset() {
        battleState = SessionLifecycleState.PREPARING;
        tickCount = 0L;
        lastDebugLogMillis = 0L;
        lastTickMillis = 0L;
    }

    public SessionLifecycleState getBattleState() {
        return battleState;
    }

    public void setBattleState(SessionLifecycleState battleState) {
        this.battleState = battleState;
    }

    public boolean isInProgress() {
        return battleState == SessionLifecycleState.IN_PROGRESS;
    }

    public void markFinished() {
        battleState = SessionLifecycleState.FINISHED;
    }

    public long getTickCount() {
        return tickCount;
    }

    public long getLastDebugLogMillis() {
        return lastDebugLogMillis;
    }

    public void setLastDebugLogMillis(long lastDebugLogMillis) {
        this.lastDebugLogMillis = lastDebugLogMillis;
    }

    /**
     * 记录一帧 tick 并返回与上一帧的时间差（毫秒）。
     *
     * @param nowMillis 本帧权威时间
     * @return 与上一帧的间隔；首帧为 0
     */
    public long beginTick(long nowMillis) {
        tickCount++;
        long deltaMillis;
        if (lastTickMillis <= 0) {
            deltaMillis = 0;
        } else {
            deltaMillis = Math.max(0, nowMillis - lastTickMillis);
        }
        lastTickMillis = nowMillis;
        return deltaMillis;
    }
}
