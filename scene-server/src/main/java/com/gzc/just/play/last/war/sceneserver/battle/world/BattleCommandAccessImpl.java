package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeroAiQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightRegistrationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗命令入口承载者：早构造、不依赖战斗根对象，装配末尾经 bindDependencies 一次性注入真实 service。
 *
 * <p>对齐 D4：原 guardVoid 的 shouldSkip 参数校验逐字保留，门禁投递与命令类退场。
 */
@BattleScope
public class BattleCommandAccessImpl implements BattleCommandAccess, InBattleService {
    @Inject
    public BattleCommandAccessImpl(GameUnitWriteDao gameUnitWriteDao, HeroAiStateService heroAiStateService) {
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.heroAiStateService = heroAiStateService;
    }

    private final GameUnitWriteDao gameUnitWriteDao;

    private final HeroAiStateService heroAiStateService;

    /** 单位能力发布承载者。 */
    private BattleCapabilityBundle capabilityBundle;

    /** 英雄 AI 查询服务。 */
    private BattleHeroAiQueryService heroAiQueryService;

    /** 通知服务。 */
    private BattleNotifyService notifyService;

    /** 玩家运行态服务。 */
    private BattlePlayerRuntimeService playerRuntimeService;

    /** 世界生命周期服务。 */
    private BattleWorldLifecycleService worldLifecycleService;

    /** 野怪刷新系统。 */
    private BattleSpawnSystem spawnSystem;

    /** 视野系统。 */
    private SightSystem sightSystem;

    /** 重连快照服务。 */
    private BattleReconnectSnapshotService reconnectSnapshotService;

    /** 单位注册表。 */
    private UnitRegistry unitRegistry;

    /** 视野注册服务。 */
    private BattleSightRegistrationService sightRegistrationService;

    /** 机器人技能态容器。 */
    private RobotSkillMemory robotSkillMemory;

    /** 玩家成员表。 */
    private BattlePlayerMembershipService playerMembershipService;

    /** 效果管理器。 */
    private BattleEffectManager effectManager;

    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleCapabilityBundle capabilityBundle,
        BattleHeroAiQueryService heroAiQueryService, BattleNotifyService notifyService,
        BattlePlayerRuntimeService playerRuntimeService,
        BattleWorldLifecycleService worldLifecycleService, BattleSpawnSystem spawnSystem,
        SightSystem sightSystem, BattleReconnectSnapshotService reconnectSnapshotService,
        UnitRegistry unitRegistry, BattleSightRegistrationService sightRegistrationService,
        RobotSkillMemory robotSkillMemory,
        BattlePlayerMembershipService playerMembershipService,
        BattleEffectManager effectManager) {
        this.capabilityBundle = capabilityBundle;
        this.heroAiQueryService = heroAiQueryService;
        this.notifyService = notifyService;
        this.playerRuntimeService = playerRuntimeService;
        this.worldLifecycleService = worldLifecycleService;
        this.spawnSystem = spawnSystem;
        this.sightSystem = sightSystem;
        this.reconnectSnapshotService = reconnectSnapshotService;
        this.unitRegistry = unitRegistry;
        this.sightRegistrationService = sightRegistrationService;
        this.robotSkillMemory = robotSkillMemory;
        this.playerMembershipService = playerMembershipService;
        this.effectManager = effectManager;
    }

    /** 覆盖效果管理器；供后置装配与效果录制注入共用。 */
    public void bindEffectManager(BattleEffectManager effectManager) {
        this.effectManager = effectManager;
    }

    @Override
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }

        playerMembershipService.setPlayerIsAi(playerGuid, isAi);
    }

    @Override
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (altarGuid <= 0) {
            return;
        }
        notifyService.updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }

    @Override
    public void sendReconnectWorldSnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：先调用 RemoveISSUserToSight 清理旧的视野注册
        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
            if (unit != null) {
                GameObjectCamp camp = unit.getCamp();
                if (camp != null) {
                    sightSystem.removeUserFromSight(playerGuid, camp);
                }
            }
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：调用 AddISSUserToSight(piUser, pHero->GetCampID())
        sightRegistrationService.addUserToSightForReconnect(playerGuid);

        reconnectSnapshotService.sendReconnectBattleTimingSnapshots(playerGuid);

        sightSystem.rebuildWatcherVisibilityForReconnect(
            playerGuid,
            playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            unitRegistry.getUnitsMap());

        reconnectSnapshotService.broadcastBattleHeroInfoSnapshot();

        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
            if (unit instanceof Hero hero && (hero.isDead() || hero.isReliving())) {
                long nowMillis = System.currentTimeMillis();
                long remainMillis = Math.max(0L, hero.getReliveEndTimeMillis() - nowMillis);
                int remainTimes = (int) Math.min(Integer.MAX_VALUE, remainMillis);
                notifyService.notifyHeroRebornTimes(playerGuid, hero, remainTimes, false);
            }
        }

        sendReconnectHeroPrivateSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroPrivateSnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
        notifyService.sendGoodsInfoSnapshotToWatcher(playerGuid, unit);
        notifyService.sendSkillInfoSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, unit);
        notifyService.sendAbsorbInfoSnapshotToWatcher(playerGuid, unit);
    }

    @Override
    public void sendReconnectHeroFurySnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
        notifyService.sendFuryValueSnapshotToWatcher(playerGuid, unit);
        notifyService.sendFuryStateSnapshotToWatcher(playerGuid, unit);
    }

    @Override
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        if (playerId == 0) {
            return;
        }

        // 允许 heroObjGuid==0：用于 OB/旁观者（没有可控英雄但需要加入 watcher 集合）。
        playerRuntimeService.bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }

    @Override
    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid == 0) {
            return;
        }

        playerRuntimeService.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }

        playerRuntimeService.updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public void setWantUseSkill(long playerId, int skillId, long targetObjGuid, double targetX,
        double targetZ, long nowMillis) {
        if (playerId <= 0 || skillId <= 0 || targetObjGuid <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.startSkillChase(heroAi, skillId, targetObjGuid, targetX, targetZ, nowMillis);
        }
    }

    @Override
    public void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.refreshSkillChaseMoveTarget(heroAi, targetX, targetZ, nowMillis);
        }
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.stopSkillChase(heroAi);
        }
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        if (playerId <= 0 || pathIndex < 0 || nodeIndex < 0) {
            return;
        }
        HeroRobotAiState robotAi = heroAiQueryService.resolveRobotAi(playerId);
        if (robotAi != null) {
            heroAiStateService.startMoveByPath(robotAi, pathIndex, nodeIndex, forward, nowMillis);
        }
    }

    @Override
    public void clearMoveByPath(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroRobotAiState robotAi = heroAiQueryService.resolveRobotAi(playerId);
        if (robotAi != null) {
            heroAiStateService.stopMoveByPath(robotAi);
        }
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        if (playerId <= 0 || targetObjGuid <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.startAutoAttack(heroAi, targetObjGuid, nowMillis);
        }
    }

    @Override
    public void clearAutoAttack(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.stopAutoAttack(heroAi);
        }
    }

    @Override
    public void setStandAttack(long playerId, long nowMillis) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.enterStandAttack(heroAi, nowMillis);
        }
    }

    @Override
    public void clearStandAttack(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = heroAiQueryService.resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.stopStandAttack(heroAi);
        }
    }

    @Override
    public boolean registerUnit(GameUnit unit) {
        if (unit == null) {
            return false;
        }
        long objGuid = unit.getObjectId();
        if (objGuid <= 0) {
            return false;
        }
        return worldLifecycleService.registerUnit(unit);
    }

    @Override
    public void unregisterUnit(long objGuid, String reason) {
        if (objGuid <= 0) {
            return;
        }
        Long playerGuid = capabilityBundle.resolvePlayerGuidByHeroObjGuid(objGuid);
        worldLifecycleService.unregisterUnit(objGuid, reason);
        if (playerGuid != null && playerGuid > 0) {
            capabilityBundle.clearWantUseSkill(playerGuid);
            capabilityBundle.clearMoveByPath(playerGuid);
            capabilityBundle.clearAutoAttack(playerGuid);
            clearStandAttack(playerGuid);
        }

        robotSkillMemory.clear(objGuid);

    }

    @Override
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        worldLifecycleService.bindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        worldLifecycleService.unbindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        if (pointId <= 0 || npcTypeIds == null || npcTypeIds.isEmpty()) {
            return;
        }
        spawnSystem.registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds,
            num, random, bornPos, bornDir,
            refreshTimeMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (level <= 0) {
            return;
        }
        spawnSystem.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        if (mapId <= 0 || stepId <= 0) {
            return;
        }
        spawnSystem.enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        if (closeStepId <= 0) {
            return;
        }
        spawnSystem.disableGuideBornSoldierByCloseStep(closeStepId);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        if (effect == null) {
            return;
        }
        effect.bindBattleContext(capabilityBundle, capabilityBundle, capabilityBundle,
            capabilityBundle, capabilityBundle);
        effectManager.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 对齐 C++ CSSBattle::AskLockTar：无英雄时直接拒绝（eEC_NullHero），锁定目标落在单位上
        GameUnit hero = heroAiQueryService.resolveHeroUnit(playerGuid);
        if (hero == null) {
            return;
        }
        gameUnitWriteDao.setLockedTargetObjGuid(hero, targetObjGuid);
    }

    @Override
    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        if (playerGuid <= 0) {
            return;
        }
        playerRuntimeService.setPlayerObserver(playerGuid, isObserver);
    }
}
