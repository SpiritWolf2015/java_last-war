package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 单位主流水线系统：集中管理 unit heartbeat、技能推进、状态/移动同步与生命周期扫尾。
 */
public class BattleUnitTickSystem {

    private static final Logger logger = LoggerFactory.getLogger(BattleUnitTickSystem.class);

    private final BattleSession session;
    private final UnitRegistry unitRegistry;
    private final BattleWorldLifecycleService worldLifecycleService;
    private final SkillStateSyncSystem skillStateSyncSystem;
    private final ActionStateSyncSystem actionStateSyncSystem;
    private final MovementSyncSystem movementSyncSystem;

    public BattleUnitTickSystem(BattleSession session,
                                UnitRegistry unitRegistry,
                                BattleWorldLifecycleService worldLifecycleService,
                                SkillStateSyncSystem skillStateSyncSystem,
                                ActionStateSyncSystem actionStateSyncSystem,
                                MovementSyncSystem movementSyncSystem) {
        this.session = session;
        this.unitRegistry = unitRegistry;
        this.worldLifecycleService = worldLifecycleService;
        this.skillStateSyncSystem = skillStateSyncSystem;
        this.actionStateSyncSystem = actionStateSyncSystem;
        this.movementSyncSystem = movementSyncSystem;
    }

    public void tick(long nowMillis, long deltaMillis) {
        List<Long> autoRemoveObjGuids = new ArrayList<>();
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            processUnitSafely(unit, nowMillis, deltaMillis, autoRemoveObjGuids);
        }
        drainAutoRemoveUnits(autoRemoveObjGuids);
    }

    protected void processUnitSafely(GameUnit unit,
                                     long nowMillis,
                                     long deltaMillis,
                                     List<Long> autoRemoveObjGuids) {
        try {
            processUnitTick(unit, nowMillis, deltaMillis, autoRemoveObjGuids);
        } catch (Exception e) {
            logger.error("[BATTLE_TICK] unit heartbeat failed: battleId={} unitId={}",
                    session.getBattleId(),
                    unit != null ? unit.getObjectId() : 0,
                    e);
        }
    }

    protected void processUnitTick(GameUnit unit,
                                   long nowMillis,
                                   long deltaMillis,
                                   List<Long> autoRemoveObjGuids) {
        if (unit == null) {
            return;
        }
        processUnitHeartbeat(unit, nowMillis, deltaMillis);
        processUnitSkill(unit, nowMillis, deltaMillis);
        processUnitStateAndMovementSync(unit, nowMillis);
        processUnitLifecycle(unit, nowMillis, autoRemoveObjGuids);
    }

    protected void processUnitHeartbeat(GameUnit unit, long nowMillis, long deltaMillis) {
        unit.setNavMap(session.getNavMap());
        unit.processHeartbeat(nowMillis, deltaMillis);
        unit.heartBeat(nowMillis, (int) deltaMillis);

        StatusEffectManager effects = unitRegistry.getStatusEffectManager(unit.getObjectId());
        if (effects != null) {
            effects.updateEffects(nowMillis, deltaMillis);
        }
    }

    protected void processUnitSkill(GameUnit unit, long nowMillis, long deltaMillis) {
        SkillManager skillManager = unitRegistry.getSkillManager(unit.getObjectId());
        if (skillManager != null) {
            skillManager.heartBeat(nowMillis, (int) deltaMillis);
        }

        if (unit instanceof Hero hero && hero.checkFuryRunTimeout(nowMillis)) {
            session.notifyFuryStateChanged(hero.getObjectId());
        }

        skillStateSyncSystem.syncIfNeeded(unit);
    }


    protected void processUnitStateAndMovementSync(GameUnit unit, long nowMillis) {
        actionStateSyncSystem.syncIfNeeded(unit);
        movementSyncSystem.syncIfNeeded(unit, nowMillis);
    }

    protected void processUnitLifecycle(GameUnit unit, long nowMillis, List<Long> autoRemoveObjGuids) {
        if (worldLifecycleService.shouldAutoRemoveUnit(unit, nowMillis)) {
            autoRemoveObjGuids.add(unit.getObjectId());
        }
    }

    protected void drainAutoRemoveUnits(List<Long> autoRemoveObjGuids) {
        if (autoRemoveObjGuids == null || autoRemoveObjGuids.isEmpty()) {
            return;
        }
        for (Long objGuid : autoRemoveObjGuids) {
            if (objGuid != null && objGuid > 0) {
                unregisterAutoRemovedUnit(objGuid);
            }
        }
    }

    protected void unregisterAutoRemovedUnit(long objGuid) {
        worldLifecycleService.unregisterUnit(objGuid, "dead/auto-remove");
    }
}
