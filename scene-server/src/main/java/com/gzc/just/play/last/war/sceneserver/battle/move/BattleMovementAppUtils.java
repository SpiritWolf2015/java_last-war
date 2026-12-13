package com.gzc.just.play.last.war.sceneserver.battle.move;

import java.util.function.LongFunction;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiStateUtils;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleThreadContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirResultService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * battle movement 应用服务：负责 MoveDir/MoveTar/StopMove 的 battle-command 编排，
 * 并统一收口移动拒绝状态回显。
 *
 * <p>per-battle 实例：依赖由工厂装配期注入，字段 SHALL NOT 持有战斗根对象。
 * 写入统一经 {@link BattleThreadContext} 投递；命令参数里的 session 只透传给
 * {@link NavigationService} 与 {@link MoveRejectStateSyncService} 等需要它的服务。
 */
public class BattleMovementAppUtils {

    private final MoveDirResultService moveDirResultService = new MoveDirResultService();

    private static final int ERR_OK = 0;

    private static final int ERR_NOT_IN_BATTLE = 4;

    private static final int ERR_INVALID_DIR = 5;

    private static final double EPS = 1e-6;

    private final BattleThreadContext threadContext;

    private final BattleUnitLookup unitLookup;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final MoveRejectStateSyncService rejectSync;

    private final NavigationService navigationService;

    private final LongFunction<BattleUserInfo> playerBattleStatsProvider;

    public BattleMovementAppUtils(BattleThreadContext threadContext,
        BattleUnitLookup unitLookup,
        BattlePlayerRuntimeService playerRuntimeService,
        MoveRejectStateSyncService rejectSync,
        NavigationService navigationService,
        LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.threadContext = threadContext;
        this.unitLookup = unitLookup;
        this.playerRuntimeService = playerRuntimeService;
        this.rejectSync = rejectSync;
        this.navigationService = navigationService;
        this.playerBattleStatsProvider = playerBattleStatsProvider;
    }

    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
        MoveDirResult result = normalizeMoveDir(userId, dirX, dirZ, defaultSpeed);
        if (moveDirResultService.isSuccess(result)) {
            moveByDirection(userId, result.getNormalizedDirX(), result.getNormalizedDirZ(), defaultSpeed);
        }
        return result;
    }

    /**
     * 纯计算：参数校验与方向归一化（不触碰战斗状态）。
     *
     * <p>玩家所在战斗尚未装配时也可用它产出回包，保持与 battle 内一致的校验口径。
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

        threadContext.submitCommand(new DirectionalMoveCommand(this, userId, normalizedDirX, normalizedDirZ, speed));
    }

    public void moveTo(long userId, double targetX, double targetZ, double speed) {
        if (userId <= 0) {
            return;
        }

        threadContext.submitCommand(new MoveToCommand(this, userId, targetX, targetZ, speed));
    }

    public void stopMove(long userId) {
        if (userId <= 0) {
            return;
        }

        threadContext.submitCommand(new StopMoveCommand(this, userId));
    }

    /**
     * 清除英雄的意图状态（追击施法 / 按路径移动 / 自动普攻 / 站立普攻尾窗）。
     *
     * <p>这些状态随英雄的 AI 组件存储，直接清单位即可；经由 battle 侧按玩家 guid 清除
     * 需要先反查英雄，且在没有英雄时同样是 no-op，因此两者语义等价。
     *
     * @param unit 英雄单位；为 null 或非英雄时为 no-op
     */
    private static void clearHeroIntents(GameUnit unit) {
        if (!(unit instanceof Hero hero)) {
            return;
        }
        HeroAiState heroAi = hero.getHeroAi();
        HeroAiStateUtils.stopSkillChase(heroAi);
        HeroAiStateUtils.stopAutoAttack(heroAi);
        HeroAiStateUtils.stopStandAttack(heroAi);
        if (heroAi instanceof HeroRobotAiState robotAi) {
            HeroAiStateUtils.stopMoveByPath(robotAi);
        }
    }

    private void handleDirectionalMove(BattleSession targetSession,
        long userId,
        double normalizedDirX,
        double normalizedDirZ,
        double speed) {
        markUserActive(userId);

        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(userId);

        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        clearHeroIntents(unit);

        if (isMoveRejectedByControl(unit)) {
            GameUnitUtils.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(targetSession, userId, heroObjGuid, unit);
            return;
        }

        SkillManager skillManager = unitLookup.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            GameUnitUtils.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(targetSession, userId, heroObjGuid, unit);
            return;
        }

        GameUnitUtils.getMovementAccess(unit).startMove(unit,
            new Vector3((float) normalizedDirX, 0f, (float) normalizedDirZ), speed);
    }

    private void markUserActive(long userId) {
        BattleUserInfo userInfo = playerBattleStatsProvider != null
            ? playerBattleStatsProvider.apply(userId)
            : null;
        if (userInfo == null) {
            return;
        }

        userInfo.setOffline(false);
        userInfo.setReconnected(false);
    }

    private void syncRejectedMoveState(BattleSession targetSession, long userId, long heroObjGuid, GameUnit unit) {
        if (rejectSync != null) {
            rejectSync.syncRejectedMoveStateIfNeeded(targetSession, userId, heroObjGuid, unit);
        }
    }

    private void updateHeroRuntimeSnapshot(long heroObjGuid, double targetX, double targetZ) {
        int ix = (int) Math.round(targetX);
        int iz = (int) Math.round(targetZ);
        HeroRuntime runtime = playerRuntimeService.getHeroRuntime(heroObjGuid);
        int angle = runtime != null ? runtime.getAngle() : 0;
        playerRuntimeService.updateHeroPos(heroObjGuid, ix, iz, angle);
    }

    private void syncStoppedHeroState(BattleSession targetSession, long heroObjGuid, GameUnit unit) {
        int ix = (int) Math.round(unit.getPosX());
        int iz = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg(Math.toDegrees(GameUnitUtils.getDirectionAngle(unit)));
        playerRuntimeService.updateHeroPos(heroObjGuid, ix, iz, angle);

        if (rejectSync != null) {
            rejectSync.sendFreeStateSnapshotNow(targetSession, heroObjGuid, unit);
        }
    }

    private static boolean isMoveRejectedByControl(GameUnit unit) {
        return GameUnitUtils.isUnderControl(unit) || unit.isStunned() || unit.isRooted();
    }

    private static int normalizeAngleDeg(double angle) {
        int normalized = ((int) Math.round(angle)) % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }

    void runDirectionalMove(BattleSession session, long userId, double normalizedDirX,
        double normalizedDirZ, double speed) {
        handleDirectionalMove(session, userId, normalizedDirX, normalizedDirZ, speed);
    }

    void runMoveTo(BattleSession session, long userId, double targetX, double targetZ, double speed) {
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        clearHeroIntents(unit);
        updateHeroRuntimeSnapshot(heroObjGuid, targetX, targetZ);

        if (unit == null) {
            return;
        }

        if (isMoveRejectedByControl(unit)) {
            GameUnitUtils.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(session, userId, heroObjGuid, unit);
            return;
        }

        SkillManager skillManager = unitLookup.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            GameUnitUtils.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(session, userId, heroObjGuid, unit);
            return;
        }

        navigationService.moveToPosition(session, userId, unit, targetX, targetZ, speed);
    }

    void runStopMove(BattleSession session, long userId) {
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        clearHeroIntents(unit);
        GameUnitUtils.getMovementAccess(unit).stopMove(unit);
        syncStoppedHeroState(session, heroObjGuid, unit);
    }
}
