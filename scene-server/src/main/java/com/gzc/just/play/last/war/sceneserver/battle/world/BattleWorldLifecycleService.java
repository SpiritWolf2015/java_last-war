package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.ai.AIController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * 战斗世界生命周期服务：集中管理单位注册、注销、child sight 绑定与召唤物自动回收规则。
 */
public class BattleWorldLifecycleService {

    private static final Logger logger = LoggerFactory.getLogger(BattleWorldLifecycleService.class);
    private static final long SUMMON_DESPAWN_DELAY_MS = 800;

    private final BattleSession session;
    private final UnitRegistry unitRegistry;
    private final PlayerRegistry playerRegistry;
    private final PassiveSkillManager passiveSkillManager;
    private final RobotAiSystem robotAiSystem;
    private final SightSystem sightSystem;
    private final MovementSyncSystem movementSyncSystem;
    private final ActionStateSyncSystem actionStateSyncSystem;
    private final SkillStateSyncSystem skillStateSyncSystem;

    public BattleWorldLifecycleService(BattleSession session,
                                       UnitRegistry unitRegistry,
                                       PlayerRegistry playerRegistry,
                                       PassiveSkillManager passiveSkillManager,
                                       RobotAiSystem robotAiSystem,
                                       SightSystem sightSystem,
                                       MovementSyncSystem movementSyncSystem,
                                       ActionStateSyncSystem actionStateSyncSystem,
                                       SkillStateSyncSystem skillStateSyncSystem) {
        this.session = session;
        this.unitRegistry = unitRegistry;
        this.playerRegistry = playerRegistry;
        this.passiveSkillManager = passiveSkillManager;
        this.robotAiSystem = robotAiSystem;
        this.sightSystem = sightSystem;
        this.movementSyncSystem = movementSyncSystem;
        this.actionStateSyncSystem = actionStateSyncSystem;
        this.skillStateSyncSystem = skillStateSyncSystem;
    }

    /**
     * @return true 注册成功；false 撞号被拒绝（调用方 SHALL 跳过后续装配动作）
     */
    public boolean registerUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return false;
        }

        session.getUnitConfig().applyTo(unit);

        boolean isSummon = isSummonUnit(unit);
        Set<Long> visibleSeedSnapshot = isSummon ? unitRegistry.snapshotUnitIds() : null;
        GameUnitListener listener = session.createUnitBroadcastListener(objGuid);

        if (!unitRegistry.registerUnit(unit, listener)) {
            return false;
        }
        sightSystem.onUnitRegistered(unit);
        robotAiSystem.ensureRobotBehaviorTreeForHeroIfNeeded(unit);


        if (unit.isNPC() && unit.getAiController() == null) {
            unit.setAiController(AIController.createForUnit(unit));
        }

        if (isSummon) {
            try {
                sightSystem.onSummonAdded(unit, visibleSeedSnapshot, playerRegistry.getPlayerToHeroObjGuidMap(), unitRegistry.getUnitsMap());
            } catch (Exception e) {
                logger.debug("onSummonAdded failed: battleId={} objGuid={}", session.getBattleId(), objGuid, e);
            }
        }
        return true;
    }

    public void unregisterUnit(long objGuid, String reason) {
        if (objGuid <= 0) {
            return;
        }

        try {
            passiveSkillManager.removeAllForOwner(objGuid, System.currentTimeMillis());
        } catch (Exception e) {
            logger.debug("removeAllForOwner failed: battleId={} objGuid={}", session.getBattleId(), objGuid, e);
        }

        movementSyncSystem.onUnitRemoved(objGuid);
        actionStateSyncSystem.onUnitRemoved(objGuid);
        skillStateSyncSystem.onUnitRemoved(objGuid);
        playerRegistry.clearLockedTargetsReferencing(objGuid);
        sightSystem.onUnitRemoved(objGuid);

        GameUnit removed = unitRegistry.unregisterUnit(objGuid);
        if (removed != null) {
            try {
                removed.destroy();
            } catch (Exception ex) {
                logger.debug("unregisterUnit destroy failed: battleId={} objGuid={} reason={}", session.getBattleId(), objGuid, reason, ex);
            }
        }

        if (logger.isDebugEnabled()) {
            logger.debug("[BATTLE_WORLD] unregisterUnit: battleId={} objGuid={} reason={} removed={} unitsNow={}",
                    session.getBattleId(), objGuid, reason, removed != null, unitRegistry.getUnitCount());
        }
    }


    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        sightSystem.bindChildSightObject(parentObjGuid, childObjGuid, unitRegistry.getUnitsMap());
    }

    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        sightSystem.unbindChildSightObject(parentObjGuid, childObjGuid, unitRegistry.getUnitsMap());
    }

    public boolean shouldAutoRemoveUnit(GameUnit unit, long nowMillis) {
        if (unit == null) {
            return false;
        }
        if (!isSummonUnit(unit)) {
            return false;
        }

        long expireAt = unit.getSummonExpireAtMillis();
        if (expireAt > 0 && nowMillis >= expireAt) {
            return true;
        }

        if (unit.isDead()) {
            if (unit.isReliving()) {
                return false;
            }

            long deathAt = unit.getDeathTime();
            if (deathAt <= 0) {
                return true;
            }
            return (nowMillis - deathAt) >= SUMMON_DESPAWN_DELAY_MS;
        }

        return unit.isDestroyed() || !unit.isActive();
    }

    private boolean isSummonUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        if (unit.isHero()) {
            return false;
        }
        return unit.getMasterGuid() > 0;
    }
}
