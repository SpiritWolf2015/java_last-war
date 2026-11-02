package com.gzc.just.play.last.war.sceneserver.battle.move;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * battle movement 应用服务：负责 MoveDir/MoveTar/StopMove 的 battle-command 编排，
 * 并统一收口移动拒绝状态回显。
 *
 * <p>per-battle 实例：本类由 BattleSessionRuntimeFactory 每场 new 并注入 BattleSession，
 * 不再持有按玩家 guid 索引的进程级状态——调用方先定位本场 BattleSession，再经本类投递 command，
 * 由 owner 线程执行实际改动。
 */
public class BattleMovementAppService {

    private static final int ERR_OK = 0;

    private static final int ERR_NOT_IN_BATTLE = 4;

    private static final int ERR_INVALID_DIR = 5;

    private static final double EPS = 1e-6;

    private final BattleSession session;

    private final NavigationService navigationService;

    public BattleMovementAppService(BattleSession session, NavigationService navigationService) {
        this.session = session;
        this.navigationService = navigationService;
    }

    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
        MoveDirResult result = normalizeMoveDir(userId, dirX, dirZ, defaultSpeed);
        if (result.isSuccess()) {
            moveByDirection(userId, result.getNormalizedDirX(), result.getNormalizedDirZ(), defaultSpeed);
        }
        return result;
    }

    /**
     * 纯计算：参数校验与方向归一化（不触碰战斗状态）。
     *
     * <p>玩家所在战斗尚未装配时（session 缺失）也可用它产出回包，保持与 battle 内一致的校验口径。
     *
     * @param userId       玩家 guid
     * @param dirX         原始方向 X
     * @param dirZ         原始方向 Z
     * @param defaultSpeed 默认移动速度
     * @return 归一化后的移动结果（含错误码）
     */
    public static MoveDirResult normalizeMoveDir(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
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
        result.setNormalizedDirX(dirX / len);
        result.setNormalizedDirZ(dirZ / len);
        result.setSpeed(defaultSpeed);
        return result;
    }

    public void moveByDirection(long userId, double normalizedDirX, double normalizedDirZ, double speed) {
        if (userId <= 0) {
            return;
        }

        session.submitCommand(s -> handleDirectionalMove(s, userId, normalizedDirX, normalizedDirZ, speed));
    }

    public void moveTo(long userId, double targetX, double targetZ, double speed) {
        if (userId <= 0) {
            return;
        }

        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(userId);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            s.clearWantUseSkill(userId);
            s.clearMoveByPath(userId);
            s.clearAutoAttack(userId);
            s.clearStandAttack(userId);
            updateHeroRuntimeSnapshot(s, heroObjGuid, targetX, targetZ);

            GameUnit unit = s.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            if (isMoveRejectedByControl(unit)) {
                unit.stopMove(false);
                syncRejectedMoveState(s, userId, heroObjGuid, unit);
                return;
            }

            SkillManager skillManager = s.getSkillManager(heroObjGuid);
            if (skillManager != null && !skillManager.tryPrepareForMove()) {
                unit.stopMove(false);
                syncRejectedMoveState(s, userId, heroObjGuid, unit);
                return;
            }

            navigationService.moveToPosition(s, userId, unit, targetX, targetZ, speed);
        });
    }

    public void stopMove(long userId) {
        if (userId <= 0) {
            return;
        }

        session.submitCommand(s -> {
            s.clearMoveByPath(userId);
            Long heroObjGuid = s.getPlayerHeroObjGuid(userId);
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

    private void handleDirectionalMove(BattleSession targetSession,
        long userId,
        double normalizedDirX,
        double normalizedDirZ,
        double speed) {
        markUserActive(targetSession, userId);
        targetSession.clearWantUseSkill(userId);
        targetSession.clearMoveByPath(userId);
        targetSession.clearAutoAttack(userId);
        targetSession.clearStandAttack(userId);

        Long heroObjGuid = targetSession.getPlayerHeroObjGuid(userId);

        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = targetSession.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        if (isMoveRejectedByControl(unit)) {
            unit.stopMove(false);
            syncRejectedMoveState(targetSession, userId, heroObjGuid, unit);
            return;
        }

        SkillManager skillManager = targetSession.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            unit.stopMove(false);
            syncRejectedMoveState(targetSession, userId, heroObjGuid, unit);
            return;
        }

        unit.startMove(new Vector3((float) normalizedDirX, 0f, (float) normalizedDirZ), speed);
    }

    private void markUserActive(BattleSession targetSession, long userId) {
        BattleUserInfo userInfo = targetSession.getPlayerBattleStatsProvider() != null
            ? targetSession.getPlayerBattleStatsProvider().apply(userId)
            : null;
        if (userInfo == null) {
            return;
        }

        userInfo.setOffline(false);
        userInfo.setReconnected(false);
    }

    private void syncRejectedMoveState(BattleSession targetSession, long userId, long heroObjGuid, GameUnit unit) {
        MoveRejectStateSyncService rejectSync = targetSession.getMoveRejectStateSyncService();
        if (rejectSync != null) {
            rejectSync.syncRejectedMoveStateIfNeeded(targetSession, userId, heroObjGuid, unit);
        }
    }

    private void updateHeroRuntimeSnapshot(BattleSession targetSession, long heroObjGuid, double targetX, double targetZ) {
        int ix = (int) Math.round(targetX);
        int iz = (int) Math.round(targetZ);
        HeroRuntime runtime = targetSession.getHeroRuntime(heroObjGuid);
        int angle = runtime != null ? runtime.getAngle() : 0;
        targetSession.updateHeroPos(heroObjGuid, ix, iz, angle);
    }

    private void syncStoppedHeroState(BattleSession targetSession, long heroObjGuid, GameUnit unit) {
        int ix = (int) Math.round(unit.getPosX());
        int iz = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg(Math.toDegrees(unit.getDirectionAngle()));
        targetSession.updateHeroPos(heroObjGuid, ix, iz, angle);

        MoveRejectStateSyncService rejectSync = targetSession.getMoveRejectStateSyncService();
        if (rejectSync != null) {
            rejectSync.sendFreeStateSnapshotNow(targetSession, heroObjGuid, unit);
        }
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
