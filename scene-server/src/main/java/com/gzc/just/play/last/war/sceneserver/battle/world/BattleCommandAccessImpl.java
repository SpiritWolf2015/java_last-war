package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

/**
 * 战斗命令入口承载者：早构造、只依赖战斗根对象，经装配 getter 延迟解引用真实 service。
 *
 * <p>对齐 D4：原 guardVoid 的 shouldSkip 参数校验逐字保留，门禁投递与命令类退场。
 */
public class BattleCommandAccessImpl implements BattleCommandAccess, InBattleService {

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final HeroAiStateService heroAiStateService = new HeroAiStateService();

    private final BattleSession session;

    public BattleCommandAccessImpl(BattleSession session) {
        this.session = session;
    }

    @Override
    public void setPlayerIsAi(long playerGuid, boolean isAi) {
        if (playerGuid <= 0) {
            return;
        }

        session.getPlayerMembershipService().setPlayerIsAi(playerGuid, isAi);
    }

    @Override
    public void updateAltarHeldNpcIcon(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        if (altarGuid <= 0) {
            return;
        }
        session.getNotifyService().updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }

    @Override
    public void sendReconnectWorldSnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：先调用 RemoveISSUserToSight 清理旧的视野注册
        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
            if (unit != null) {
                GameObjectCamp camp = unit.getCamp();
                if (camp != null) {
                    session.getSightSystem().removeUserFromSight(playerGuid, camp);
                }
            }
        }

        // 对齐 C++ CSSBattle::UserReconnectToBattleSS：调用 AddISSUserToSight(piUser, pHero->GetCampID())
        session.getSightRegistrationService().addUserToSightForReconnect(playerGuid);

        session.getReconnectSnapshotService().sendReconnectBattleTimingSnapshots(playerGuid);

        session.getSightSystem().rebuildWatcherVisibilityForReconnect(
            playerGuid,
            session.getPlayerRuntimeService().getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        session.getReconnectSnapshotService().broadcastBattleHeroInfoSnapshot();

        if (heroObjGuid != null && heroObjGuid > 0) {
            GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
            if (unit instanceof Hero hero && (hero.isDead() || hero.isReliving())) {
                long nowMillis = System.currentTimeMillis();
                long remainMillis = Math.max(0L, hero.getReliveEndTimeMillis() - nowMillis);
                int remainTimes = (int) Math.min(Integer.MAX_VALUE, remainMillis);
                session.getNotifyService().notifyHeroRebornTimes(playerGuid, hero, remainTimes, false);
            }
        }

        sendReconnectHeroPrivateSnapshots(playerGuid);
    }

    @Override
    public void sendReconnectHeroPrivateSnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
        session.getNotifyService().sendGoodsInfoSnapshotToWatcher(playerGuid, unit);
        session.getNotifyService().sendSkillInfoSnapshotToWatcher(playerGuid, unit);
        session.getNotifyService().sendFuryValueSnapshotToWatcher(playerGuid, unit);
        session.getNotifyService().sendFuryStateSnapshotToWatcher(playerGuid, unit);
        session.getNotifyService().sendAbsorbInfoSnapshotToWatcher(playerGuid, unit);
    }

    @Override
    public void sendReconnectHeroFurySnapshots(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }

        Long heroObjGuid = session.getCapabilityBundle().getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = session.getCapabilityBundle().getUnit(heroObjGuid);
        session.getNotifyService().sendFuryValueSnapshotToWatcher(playerGuid, unit);
        session.getNotifyService().sendFuryStateSnapshotToWatcher(playerGuid, unit);
    }

    @Override
    public void bindPlayerHeroObjGuid(long playerId, long heroObjGuid) {
        if (playerId == 0) {
            return;
        }

        // 允许 heroObjGuid==0：用于 OB/旁观者（没有可控英雄但需要加入 watcher 集合）。
        session.getPlayerRuntimeService().bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }

    @Override
    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid == 0) {
            return;
        }

        session.getPlayerRuntimeService().initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }

    @Override
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }

        session.getPlayerRuntimeService().updateHeroPos(heroObjGuid, x, z, angle);
    }

    @Override
    public void setWantUseSkill(long playerId, int skillId, long targetObjGuid, double targetX,
        double targetZ, long nowMillis) {
        if (playerId <= 0 || skillId <= 0 || targetObjGuid <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.startSkillChase(heroAi, skillId, targetObjGuid, targetX, targetZ, nowMillis);
        }
    }

    @Override
    public void refreshWantUseSkillMoveTarget(long playerId, double targetX, double targetZ, long nowMillis) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.refreshSkillChaseMoveTarget(heroAi, targetX, targetZ, nowMillis);
        }
    }

    @Override
    public void clearWantUseSkill(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.stopSkillChase(heroAi);
        }
    }

    @Override
    public void setMoveByPath(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        if (playerId <= 0 || pathIndex < 0 || nodeIndex < 0) {
            return;
        }
        HeroRobotAiState robotAi = session.getHeroAiQueryService().resolveRobotAi(playerId);
        if (robotAi != null) {
            heroAiStateService.startMoveByPath(robotAi, pathIndex, nodeIndex, forward, nowMillis);
        }
    }

    @Override
    public void clearMoveByPath(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroRobotAiState robotAi = session.getHeroAiQueryService().resolveRobotAi(playerId);
        if (robotAi != null) {
            heroAiStateService.stopMoveByPath(robotAi);
        }
    }

    @Override
    public void setAutoAttack(long playerId, long targetObjGuid, long nowMillis) {
        if (playerId <= 0 || targetObjGuid <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.startAutoAttack(heroAi, targetObjGuid, nowMillis);
        }
    }

    @Override
    public void clearAutoAttack(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.stopAutoAttack(heroAi);
        }
    }

    @Override
    public void setStandAttack(long playerId, long nowMillis) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
        if (heroAi != null) {
            heroAiStateService.enterStandAttack(heroAi, nowMillis);
        }
    }

    @Override
    public void clearStandAttack(long playerId) {
        if (playerId <= 0) {
            return;
        }
        HeroAiState heroAi = session.getHeroAiQueryService().resolveHeroAi(playerId);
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
        return session.getWorldLifecycleService().registerUnit(unit);
    }

    @Override
    public void unregisterUnit(long objGuid, String reason) {
        if (objGuid <= 0) {
            return;
        }
        Long playerGuid = session.getCapabilityBundle().resolvePlayerGuidByHeroObjGuid(objGuid);
        session.getWorldLifecycleService().unregisterUnit(objGuid, reason);
        if (playerGuid != null && playerGuid > 0) {
            session.getCapabilityBundle().clearWantUseSkill(playerGuid);
            session.getCapabilityBundle().clearMoveByPath(playerGuid);
            session.getCapabilityBundle().clearAutoAttack(playerGuid);
            clearStandAttack(playerGuid);
        }

        session.getRobotSkillMemory().clear(objGuid);

    }

    @Override
    public void bindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        session.getWorldLifecycleService().bindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void unbindChildSightObject(long parentObjGuid, long childObjGuid) {
        if (parentObjGuid <= 0 || childObjGuid <= 0) {
            return;
        }
        session.getWorldLifecycleService().unbindChildSightObject(parentObjGuid, childObjGuid);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis) {
        if (pointId <= 0 || npcTypeIds == null || npcTypeIds.isEmpty()) {
            return;
        }
        session.getSpawnSystem().registerCommonWildMonsterSpawnPoint(pointId, level, npcTypeIds,
            num, random, bornPos, bornDir,
            refreshTimeMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        if (level <= 0) {
            return;
        }
        session.getSpawnSystem().setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void enableGuideBornSoldierByStep(int mapId, int stepId) {
        if (mapId <= 0 || stepId <= 0) {
            return;
        }
        session.getSpawnSystem().enableGuideBornSoldierByStep(mapId, stepId);
    }

    @Override
    public void disableGuideBornSoldierByCloseStep(int closeStepId) {
        if (closeStepId <= 0) {
            return;
        }
        session.getSpawnSystem().disableGuideBornSoldierByCloseStep(closeStepId);
    }

    @Override
    public void addEffect(SkillEffect effect, long nowMillis, int triggerDelayOverrideMs) {
        session.addEffect(effect, nowMillis, triggerDelayOverrideMs);
    }

    @Override
    public void setLockedTarget(long playerGuid, long targetObjGuid) {
        if (playerGuid <= 0) {
            return;
        }

        // 对齐 C++ CSSBattle::AskLockTar：无英雄时直接拒绝（eEC_NullHero），锁定目标落在单位上
        GameUnit hero = session.getHeroAiQueryService().resolveHeroUnit(playerGuid);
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
        session.getPlayerRuntimeService().setPlayerObserver(playerGuid, isObserver);
    }
}
