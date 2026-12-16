package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;

/**
 * 被动 tick 阶段系统：集中管理被动技能心跳，以及被动后动作态补同步。
 */
@BattleScope
public class BattlePassiveTickSystem implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePassiveTickSystem.class);

    private final BattleIdentityAccess session;

    private final PassiveSkillManager passiveSkillManager;

    private final UnitRegistry unitRegistry;

    private final ActionStateSyncSystem actionStateSyncSystem;

    @Inject
    public BattlePassiveTickSystem(BattleIdentityAccess session,
        PassiveSkillManager passiveSkillManager,
        UnitRegistry unitRegistry,
        ActionStateSyncSystem actionStateSyncSystem) {
        this.session = session;
        this.passiveSkillManager = passiveSkillManager;
        this.unitRegistry = unitRegistry;
        this.actionStateSyncSystem = actionStateSyncSystem;
    }

    public void tick(long nowMillis, int deltaMillis) {
        runTickStage("BATTLE_PASSIVE", nowMillis, new BattlePassiveTickAction(this, nowMillis, deltaMillis));
        runTickStage("BATTLE_STATE_SYNC", nowMillis, new BattleStateSyncTickAction(this));
    }

    protected void processPassiveSkillTick(long nowMillis, int deltaMillis) {
        passiveSkillManager.tick(nowMillis, deltaMillis);
    }

    protected void processPostPassiveActionStateSync() {
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            syncActionStateForUnit(unit);
        }
    }

    protected void syncActionStateForUnit(GameUnit unit) {
        if (unit == null) {
            return;
        }
        try {
            actionStateSyncSystem.syncIfNeeded(unit);
        } catch (Exception e) {
            LOGGER.debug("[BATTLE_STATE_SYNC] failed after passive tick: battleId={} unitId={}",
                session.getBattleId(),
                unit.getObjectId(),
                e);
        }
    }

    private void runTickStage(String stageName, long nowMillis, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.debug("[{}] tick failed: battleId={} now={}", stageName, session.getBattleId(), nowMillis, e);
        }
    }
}
