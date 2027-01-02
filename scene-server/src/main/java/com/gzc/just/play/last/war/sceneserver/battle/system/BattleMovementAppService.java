package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.function.LongFunction;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NullPlayerBattleStatsProvider;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUserInfoWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;

/**
 * battle movement 应用服务：负责 MoveDir/MoveTar/StopMove 的业务编排，
 * 并统一收口移动拒绝状态回显。
 *
 * <p>per-battle 实例：依赖由图装配期注入，字段 SHALL NOT 持有战斗根对象；
 * {@link NavigationService} 与 {@link MoveRejectStateSyncService} 各自持有本场能力发布承载者，
 * 同线程直接调用业务方法。
 */
@BattleScope
public class BattleMovementAppService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 战斗中用户信息 pojo 的具名更新入口，由编译期图注入。 */
    private final BattleUserInfoWriteDao battleUserInfoWriteDao;

    private final GameUnitQueryDao queryDao;

    private final BattleUnitAccessFallbackService accessFallback;

    private final HeroAiStateService heroAiStateService;

    private final MoveDirResultService moveDirResultService;

    private final MoveDirCalcService moveDirCalcService;

    private final BattleUnitLookup unitLookup;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final MoveRejectStateSyncService rejectSync;

    private final NavigationService navigationService;

    private LongFunction<BattleUserInfo> playerBattleStatsProvider;
    @Inject
        public BattleMovementAppService(BattleUnitLookup unitLookup,
        BattlePlayerRuntimeService playerRuntimeService, MoveRejectStateSyncService rejectSync,
                NavigationService navigationService, BattleSeed seed, GameUnitQueryDao queryDao,
            BattleUnitAccessFallbackService accessFallback,
        HeroAiStateService heroAiStateService,
        MoveDirResultService moveDirResultService, MoveDirCalcService moveDirCalcService,
            BattleUserInfoWriteDao battleUserInfoWriteDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this(unitLookup, playerRuntimeService, rejectSync, navigationService,
            seed.getPlayerBattleStatsProvider() != null ? seed.getPlayerBattleStatsProvider()
                : new NullPlayerBattleStatsProvider(), queryDao, accessFallback,
            heroAiStateService, moveDirResultService, moveDirCalcService, battleUserInfoWriteDao,
                battleValueFactoryAccess);
    }
    public BattleMovementAppService(BattleUnitLookup unitLookup,
        BattlePlayerRuntimeService playerRuntimeService,
        MoveRejectStateSyncService rejectSync,
        NavigationService navigationService,
                LongFunction<BattleUserInfo> playerBattleStatsProvider, GameUnitQueryDao queryDao,
            BattleUnitAccessFallbackService accessFallback,
        HeroAiStateService heroAiStateService,
        MoveDirResultService moveDirResultService, MoveDirCalcService moveDirCalcService,
        BattleUserInfoWriteDao battleUserInfoWriteDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUserInfoWriteDao = battleUserInfoWriteDao;
        this.unitLookup = unitLookup;
        this.playerRuntimeService = playerRuntimeService;
        this.rejectSync = rejectSync;
        this.navigationService = navigationService;
        this.playerBattleStatsProvider = playerBattleStatsProvider;
        this.queryDao = queryDao;
        this.accessFallback = accessFallback;
        this.heroAiStateService = heroAiStateService;
        this.moveDirResultService = moveDirResultService;
        this.moveDirCalcService = moveDirCalcService;
    }

    /** 覆盖玩家战绩查询入口；供根对象的运行时 setter 注入转发。 */
    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.playerBattleStatsProvider = playerBattleStatsProvider;
    }

    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
        MoveDirResult result = moveDirCalcService.normalizeMoveDir(userId, dirX, dirZ, defaultSpeed);
        if (moveDirResultService.isSuccess(result)) {
            runDirectionalMove(userId, result.getNormalizedDirX(), result.getNormalizedDirZ(), defaultSpeed);
        }
        return result;
    }

    public void moveByDirection(long userId, double normalizedDirX, double normalizedDirZ, double speed) {
        if (userId <= 0) {
            return;
        }

        runDirectionalMove(userId, normalizedDirX, normalizedDirZ, speed);
    }

    public void moveTo(long userId, double targetX, double targetZ, double speed) {
        if (userId <= 0) {
            return;
        }

        runMoveTo(userId, targetX, targetZ, speed);
    }

    public void stopMove(long userId) {
        if (userId <= 0) {
            return;
        }

        runStopMove(userId);
    }

    /**
     * 清除英雄的意图状态（追击施法 / 按路径移动 / 自动普攻 / 站立普攻尾窗）。
     *
     * <p>这些状态随英雄的 AI 组件存储，直接清单位即可；经由 battle 侧按玩家 guid 清除
     * 需要先反查英雄，且在没有英雄时同样是 no-op，因此两者语义等价。
     *
     * @param unit 英雄单位；为 null 或非英雄时为 no-op
     */
    private void clearHeroIntents(GameUnit unit) {
        if (!(unit instanceof Hero hero)) {
            return;
        }
        HeroAiState heroAi = hero.getHeroAi();
        heroAiStateService.stopSkillChase(heroAi);
        heroAiStateService.stopAutoAttack(heroAi);
        heroAiStateService.stopStandAttack(heroAi);
        if (heroAi instanceof HeroRobotAiState robotAi) {
            heroAiStateService.stopMoveByPath(robotAi);
        }
    }

    private void handleDirectionalMove(long userId, double normalizedDirX, double normalizedDirZ, double speed) {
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
            accessFallback.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(userId, heroObjGuid, unit);
            return;
        }

        UnitSkillManagerAccess skillManager = unitLookup.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            accessFallback.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(userId, heroObjGuid, unit);
            return;
        }

        accessFallback.getMovementAccess(unit).startMove(unit,
            battleValueFactoryAccess.vector3((float) normalizedDirX, 0f, (float) normalizedDirZ), speed);
    }

    private void markUserActive(long userId) {
        BattleUserInfo userInfo = playerBattleStatsProvider != null
            ? playerBattleStatsProvider.apply(userId)
            : null;
        if (userInfo == null) {
            return;
        }

        battleUserInfoWriteDao.setOffline(userInfo, false);
        battleUserInfoWriteDao.setReconnected(userInfo, false);
    }

    private void syncRejectedMoveState(long userId, long heroObjGuid, GameUnit unit) {
        if (rejectSync != null) {
            rejectSync.syncRejectedMoveStateIfNeeded(userId, heroObjGuid, unit);
        }
    }

    private void updateHeroRuntimeSnapshot(long heroObjGuid, double targetX, double targetZ) {
        int ix = (int) Math.round(targetX);
        int iz = (int) Math.round(targetZ);
        HeroRuntime runtime = playerRuntimeService.getHeroRuntime(heroObjGuid);
        int angle = runtime != null ? runtime.getAngle() : 0;
        playerRuntimeService.updateHeroPos(heroObjGuid, ix, iz, angle);
    }

    private void syncStoppedHeroState(long heroObjGuid, GameUnit unit) {
        int ix = (int) Math.round(unit.getPosX());
        int iz = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg(Math.toDegrees(accessFallback.getDirectionAngle(unit)));
        playerRuntimeService.updateHeroPos(heroObjGuid, ix, iz, angle);

        if (rejectSync != null) {
            rejectSync.sendFreeStateSnapshotNow(heroObjGuid, unit);
        }
    }

    private boolean isMoveRejectedByControl(GameUnit unit) {
        return queryDao.isUnderControl(unit) || unit.isStunned() || unit.isRooted();
    }

    private int normalizeAngleDeg(double angle) {
        int normalized = ((int) Math.round(angle)) % 360;
        if (normalized < 0) {
            normalized += 360;
        }
        return normalized;
    }

    public void runDirectionalMove(long userId, double normalizedDirX, double normalizedDirZ, double speed) {
        handleDirectionalMove(userId, normalizedDirX, normalizedDirZ, speed);
    }

    public void runMoveTo(long userId, double targetX, double targetZ, double speed) {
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
            accessFallback.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(userId, heroObjGuid, unit);
            return;
        }

        UnitSkillManagerAccess skillManager = unitLookup.getSkillManager(heroObjGuid);
        if (skillManager != null && !skillManager.tryPrepareForMove()) {
            accessFallback.getMovementAccess(unit).stopMove(unit, false);
            syncRejectedMoveState(userId, heroObjGuid, unit);
            return;
        }

        navigationService.moveToPosition(userId, unit, targetX, targetZ, speed);
    }

    public void runStopMove(long userId) {
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }

        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }

        clearHeroIntents(unit);
        accessFallback.getMovementAccess(unit).stopMove(unit);
        syncStoppedHeroState(heroObjGuid, unit);
    }
}
