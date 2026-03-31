package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * battle movement 应用服务：负责点地移动、停移动作的 battle/session 定位与 battle-command 编排。
 */
@Service
public class BattleMovementAppService {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private NavigationService navigationService;

    @Autowired
    private MoveRejectStateSyncService moveRejectStateSyncService;

    public void moveTo(long userId, double targetX, double targetZ, double speed) {
        BattleSession session = resolveBattleSession(userId);
        if (session == null) {
            return;
        }

        final long uid = userId;
        final double fx = targetX;
        final double fz = targetZ;
        final double moveSpeed = speed;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            updateHeroRuntimeSnapshot(s, heroObjGuid, fx, fz);

            GameUnit unit = s.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            if (isMoveRejectedByControl(unit)) {
                unit.stopMove(false);
                moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                return;
            }

            SkillManager skillManager = s.getSkillManager(heroObjGuid);
            if (skillManager != null && !skillManager.tryPrepareForMove()) {
                unit.stopMove(false);
                moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                return;
            }

            navigationService.moveToPosition(s, uid, unit, fx, fz, moveSpeed);
        });
    }

    public void stopMove(long userId, Runnable moveStateCleanup) {
        BattleSession session = resolveBattleSession(userId);
        if (session == null) {
            return;
        }

        final long uid = userId;
        session.submitCommand(s -> {
            if (moveStateCleanup != null) {
                moveStateCleanup.run();
            }

            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit unit = s.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            unit.stopMove();
            syncStoppedHeroState(s, heroObjGuid, unit);
        });
    }

    private BattleSession resolveBattleSession(long userId) {
        if (userId <= 0) {
            return null;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        return enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
    }

    private void updateHeroRuntimeSnapshot(BattleSession session, long heroObjGuid, double targetX, double targetZ) {
        int ix = (int) Math.round(targetX);
        int iz = (int) Math.round(targetZ);
        HeroRuntime runtime = session.getHeroRuntime(heroObjGuid);
        int angle = runtime != null ? runtime.getAngle() : 0;
        session.updateHeroPos(heroObjGuid, ix, iz, angle);
    }

    private void syncStoppedHeroState(BattleSession session, long heroObjGuid, GameUnit unit) {
        int ix = (int) Math.round(unit.getPosX());
        int iz = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg(Math.toDegrees(unit.getDirectionAngle()));
        session.updateHeroPos(heroObjGuid, ix, iz, angle);
        moveRejectStateSyncService.sendFreeStateSnapshotNow(session, heroObjGuid, unit);
    }

    private static boolean isMoveRejectedByControl(GameUnit unit) {
        return unit.isUnderControl() || unit.isStunned() || unit.isRooted();
    }

    private static int normalizeAngleDeg(double angle) {
        int normalized = ((int) Math.round(angle)) % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }
}
