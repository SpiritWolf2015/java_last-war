package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * battle movement 应用服务：负责 MoveDir/MoveTar/StopMove 的 battle-command 编排，
 * 并统一收口持续移动意图与移动拒绝状态回显。
 */
@Service
public class BattleMovementAppService {

    public static class MoveDirResult {
        private int errorCode;
        private double normalizedDirX;
        private double normalizedDirZ;
        private double speed;

        public int getErrorCode() {
            return errorCode;
        }

        public void setErrorCode(int errorCode) {
            this.errorCode = errorCode;
        }

        public double getNormalizedDirX() {
            return normalizedDirX;
        }

        public void setNormalizedDirX(double normalizedDirX) {
            this.normalizedDirX = normalizedDirX;
        }

        public double getNormalizedDirZ() {
            return normalizedDirZ;
        }

        public void setNormalizedDirZ(double normalizedDirZ) {
            this.normalizedDirZ = normalizedDirZ;
        }

        public double getSpeed() {
            return speed;
        }

        public void setSpeed(double speed) {
            this.speed = speed;
        }

        public boolean isSuccess() {
            return errorCode == ERR_OK;
        }
    }

    private static final int ERR_OK = 0;
    private static final int ERR_NOT_IN_BATTLE = 4;
    private static final int ERR_INVALID_DIR = 5;
    private static final double EPS = 1e-6;

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattleCommandExecutor battleCommandExecutor;

    @Autowired
    private NavigationService navigationService;

    @Autowired
    private MoveRejectStateSyncService moveRejectStateSyncService;

    private final Map<Long, DirectionalMoveIntent> directionalMoveIntents = new ConcurrentHashMap<>();

    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
        MoveDirResult result = new MoveDirResult();
        result.setErrorCode(ERR_OK);

        if (userId == null || userId <= 0) {
            result.setErrorCode(ERR_NOT_IN_BATTLE);
            return result;
        }

        if (dirX == null || dirZ == null || (Math.abs(dirX) < EPS && Math.abs(dirZ) < EPS)) {
            result.setErrorCode(ERR_INVALID_DIR);
            return result;
        }

        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        double nx = dirX / len;
        double nz = dirZ / len;

        result.setNormalizedDirX(nx);
        result.setNormalizedDirZ(nz);
        result.setSpeed(defaultSpeed);

        moveByDirection(userId, nx, nz, defaultSpeed);
        return result;
    }

    public void moveByDirection(long userId, double normalizedDirX, double normalizedDirZ, double speed) {
        if (userId <= 0) {
            return;
        }

        if (!battleCommandExecutor.executeInBattle(
                userId,
                session -> handleDirectionalMove(session, userId, normalizedDirX, normalizedDirZ, speed))) {
            rememberDirectionalMoveIntent(userId, normalizedDirX, normalizedDirZ, speed);
            markUserActive(userId);
        }
    }

    public void moveTo(long userId, double targetX, double targetZ, double speed) {
        if (userId <= 0) {
            return;
        }

        clearMovementIntent(userId);
        battleCommandExecutor.executeInBattle(userId, session -> {
            Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            updateHeroRuntimeSnapshot(session, heroObjGuid, targetX, targetZ);

            GameUnit unit = session.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            if (isMoveRejectedByControl(unit)) {
                unit.stopMove(false);
                moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(session, userId, heroObjGuid, unit);
                return;
            }

            SkillManager skillManager = session.getSkillManager(heroObjGuid);
            if (skillManager != null && !skillManager.tryPrepareForMove()) {
                unit.stopMove(false);
                moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(session, userId, heroObjGuid, unit);
                return;
            }

            navigationService.moveToPosition(session, userId, unit, targetX, targetZ, speed);
        });
    }

    public void stopMove(long userId) {
        if (userId <= 0) {
            return;
        }

        clearMovementIntent(userId);
        battleCommandExecutor.executeInBattle(userId, session -> {
            Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit unit = session.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            unit.stopMove();
            syncStoppedHeroState(session, heroObjGuid, unit);
        });
    }

    public void clearMovementIntent(long userId) {
        if (userId > 0) {
            directionalMoveIntents.remove(userId);
        }
    }

    private void handleDirectionalMove(BattleSession session,
                                       long userId,
                                       double normalizedDirX,
                                       double normalizedDirZ,
                                       double speed) {
        markUserActive(userId);

        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            rememberDirectionalMoveIntent(userId, normalizedDirX, normalizedDirZ, speed);
            return;
        }

        GameUnit unit = session.getUnit(heroObjGuid);
        if (unit == null) {
            rememberDirectionalMoveIntent(userId, normalizedDirX, normalizedDirZ, speed);
            return;
        }

        if (isMoveRejectedByControl(unit)) {
            clearMovementIntent(userId);
            unit.stopMove(false);
            moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(session, userId, heroObjGuid, unit);
            return;
        }

        SkillManager skillManager = session.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            clearMovementIntent(userId);
            unit.stopMove(false);
            moveRejectStateSyncService.syncRejectedMoveStateIfNeeded(session, userId, heroObjGuid, unit);
            return;
        }

        rememberDirectionalMoveIntent(userId, normalizedDirX, normalizedDirZ, speed);
        unit.startMove(new Vector3((float) normalizedDirX, 0f, (float) normalizedDirZ), speed);
    }

    private void markUserActive(long userId) {
        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            return;
        }

        userInfo.setOffline(false);
        userInfo.setReconnected(false);
    }

    private void rememberDirectionalMoveIntent(long userId, double dirX, double dirZ, double speed) {
        DirectionalMoveIntent intent = directionalMoveIntents.computeIfAbsent(userId, ignored -> new DirectionalMoveIntent());
        intent.setDirX(dirX);
        intent.setDirZ(dirZ);
        intent.setSpeed(speed);
        intent.setLastUpdateMillis(System.currentTimeMillis());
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

    private static class DirectionalMoveIntent {
        private double dirX;
        private double dirZ;
        private double speed;
        private long lastUpdateMillis;

        public void setDirX(double dirX) {
            this.dirX = dirX;
        }

        public void setDirZ(double dirZ) {
            this.dirZ = dirZ;
        }

        public void setSpeed(double speed) {
            this.speed = speed;
        }

        public void setLastUpdateMillis(long lastUpdateMillis) {
            this.lastUpdateMillis = lastUpdateMillis;
        }
    }
}

