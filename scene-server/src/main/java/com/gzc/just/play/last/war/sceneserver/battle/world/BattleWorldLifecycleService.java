package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.process.PlayerAiRobotAccess;

/**
 * 战斗世界生命周期服务：集中管理单位注册、注销、child sight 绑定与召唤物自动回收规则。
 */
@BattleScope
public class BattleWorldLifecycleService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleWorldLifecycleService.class);

    private final BattleConfigLookup configLookup;

    private final BattleNotifyGateway notifyGateway;

    private final BattleEffectChainAccess effectChain;

    private final BattleIdentityAccess identity;

    private final UnitRegistry unitRegistry;

    private final PlayerAiRobotAccess playerRegistry;

    private final PassiveSkillManager passiveSkillManager;

    private final RobotAiSystem robotAiSystem;

    private final SightSystem sightSystem;

    private final MovementSyncSystem movementSyncSystem;

    private final ActionStateSyncSystem actionStateSyncSystem;

    private final SkillStateSyncSystem skillStateSyncSystem;

    @Inject
    public BattleWorldLifecycleService(BattleConfigLookup configLookup,
        BattleNotifyGateway notifyGateway, BattleEffectChainAccess effectChain,
        BattleIdentityAccess identity,
        UnitRegistry unitRegistry,
        PlayerAiRobotAccess playerRegistry,
        PassiveSkillManager passiveSkillManager,
        RobotAiSystem robotAiSystem,
        SightSystem sightSystem,
        MovementSyncSystem movementSyncSystem,
        ActionStateSyncSystem actionStateSyncSystem,
                SkillStateSyncSystem skillStateSyncSystem, GameUnitQueryService gameUnitQueryService,
            GameUnitWriteDao gameUnitWriteDao) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.configLookup = configLookup;
        this.notifyGateway = notifyGateway;
        this.effectChain = effectChain;
        this.identity = identity;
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

        configLookup.getUnitConfig().applyTo(unit);

        boolean isSummon = isSummonUnit(unit);
        Set<Long> visibleSeedSnapshot = isSummon ? unitRegistry.snapshotUnitIds() : null;
        GameUnitListener listener = notifyGateway.createUnitBroadcastListener(objGuid);

        if (!unitRegistry.registerUnit(unit, listener)) {
            return false;
        }
        sightSystem.onUnitRegistered(unit);
        robotAiSystem.ensureRobotBehaviorTreeForHeroIfNeeded(unit);

        if (gameUnitQueryService.isNPC(unit) && gameUnitQueryService.getAiController(unit) == null) {
            gameUnitWriteDao.setAiController(unit, effectChain.getAiFactory().createForUnit(unit));
        }

        if (isSummon) {
            try {
                sightSystem.onSummonAdded(unit, visibleSeedSnapshot, playerRegistry.getPlayerToHeroObjGuidMap(),
                    unitRegistry.getUnitsMap());
            } catch (Exception e) {
                LOGGER.debug("onSummonAdded failed: battleId={} objGuid={}", identity.getBattleId(), objGuid, e);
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
            LOGGER.debug("removeAllForOwner failed: battleId={} objGuid={}", identity.getBattleId(), objGuid, e);
        }

        movementSyncSystem.onUnitRemoved(objGuid);
        actionStateSyncSystem.onUnitRemoved(objGuid);
        skillStateSyncSystem.onUnitRemoved(objGuid);
        clearLockedTargetsReferencing(objGuid);
        sightSystem.onUnitRemoved(objGuid);

        GameUnit removed = unitRegistry.unregisterUnit(objGuid);
        if (removed != null) {
            try {
                gameUnitQueryService.getCombatAccess(removed).destroy(removed);
            } catch (Exception ex) {
                LOGGER.debug("unregisterUnit destroy failed: battleId={} objGuid={} reason={}", identity.getBattleId(),
                    objGuid, reason, ex);
            }
        }

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_WORLD] unregisterUnit: battleId={} objGuid={} reason={} removed={} unitsNow={}",
                identity.getBattleId(), objGuid, reason, removed != null, unitRegistry.getUnitCount());
        }
    }

    /**
     * 清理所有存活单位中指向 objGuid 的锁定目标（对齐 C++ 单位移除时清除他人锁定的语义）。
     *
     * <p>锁定目标已随单位存储，因此清理范围是当前存活单位，不再需要按玩家 guid 建索引反查。
     *
     * @param objGuid 被锁定的目标 objguid
     */
    private void clearLockedTargetsReferencing(long objGuid) {
        if (objGuid <= 0) {
            return;
        }
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            if (unit != null && unit.getLockedTargetObjGuid() == objGuid) {
                gameUnitWriteDao.setLockedTargetObjGuid(unit, 0L);
            }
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
            return (nowMillis - deathAt) >= BattleWorldConsts.SUMMON_DESPAWN_DELAY_MS;
        }

        return unit.isDestroyed() || !unit.isActive();
    }

    private boolean isSummonUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        if (gameUnitQueryService.isHero(unit)) {
            return false;
        }
        return unit.getMasterGuid() > 0;
    }
}
