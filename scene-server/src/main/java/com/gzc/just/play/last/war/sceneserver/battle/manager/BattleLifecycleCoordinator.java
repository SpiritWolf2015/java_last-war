package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightRegistrationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;

/**
 * battle 生命周期总编排器：统一承接状态机、主 tick 顺序与停机清理语义。
 *
 * <p>运行态由 {@link BattleLifecycleState} 持有，本类只保留流程决策；
 * phase 系统调用经 {@link BattleTickDispatcher} 的 dispatchAllPhaseTicks 一次驱动；
 * 特化钩子与身份 / 时间依赖由装配期注入，不持有战斗根对象。
 */
@BattleScope
public class BattleLifecycleCoordinator implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleLifecycleCoordinator.class);

    /** 一帧内 phase 推进顺序的承载者。 */
    private BattleTickDispatcher tickDispatcher;

    /** 生命周期特化钩子。 */
    private BattleSpecializedLifecycle specializedLifecycle;

    /** 战斗运行态共享容器。 */
    private BattleRuntimeState runtimeState;

    /** 身份与 ID 窄接口。 */
    private BattleIdentityAccess identityAccess;

    /** 战斗线程上下文（提供战斗名）。 */
    private BattleThreadContext threadContext;

    private final BattleActorRuntime actorRuntime;

    private final BattlePlayerMembershipService playerMembershipService;

    private final UnitRegistry unitRegistry;

    private final BattleDataSource datasource;

    private final BattleLifecycleState state;

    /** 重连快照能力承载者：提供 rush timing 初始化。 */
    private final BattleReconnectSnapshotService reconnectSnapshotService;

    /** 视野注册能力承载者：提供全体玩家入场视野注册。 */
    private final BattleSightRegistrationService sightRegistrationService;

    @Inject

    public BattleLifecycleCoordinator(BattleActorRuntime actorRuntime,
        BattlePlayerMembershipService playerMembershipService,
        UnitRegistry unitRegistry,
        BattleDataSource datasource,
        BattleLifecycleState state,
        BattleReconnectSnapshotService reconnectSnapshotService,
        BattleSightRegistrationService sightRegistrationService) {
        this.actorRuntime = Objects.requireNonNull(actorRuntime, "actorRuntime");
        this.playerMembershipService = Objects.requireNonNull(playerMembershipService, "playerMembershipService");
        this.unitRegistry = Objects.requireNonNull(unitRegistry, "unitRegistry");
        this.datasource = Objects.requireNonNull(datasource, "datasource");
        this.state = Objects.requireNonNull(state, "state");
        this.reconnectSnapshotService = Objects.requireNonNull(reconnectSnapshotService, "reconnectSnapshotService");
        this.sightRegistrationService = Objects.requireNonNull(sightRegistrationService, "sightRegistrationService");
    }
    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleTickDispatcher tickDispatcher,
        BattleSpecializedLifecycle specializedLifecycle, BattleRuntimeState runtimeState,
        BattleIdentityAccess identityAccess, BattleThreadContext threadContext) {
        this.tickDispatcher = Objects.requireNonNull(tickDispatcher, "tickDispatcher");
        this.specializedLifecycle = Objects.requireNonNull(specializedLifecycle, "specializedLifecycle");
        this.runtimeState = Objects.requireNonNull(runtimeState, "runtimeState");
        this.identityAccess = Objects.requireNonNull(identityAccess, "identityAccess");
        this.threadContext = Objects.requireNonNull(threadContext, "threadContext");
    }

    public void onSessionStarted() {
        state.reset();
        BattleRuntimeStateWriteDao.updateBattleTimeMillis(runtimeState, 0L);
    }

    public SessionLifecycleState getBattleState() {
        return state.getBattleState();
    }

    /**
     * 开始战斗：统一承接人数门槛、会话状态置位与 C++ 对齐的入场编排。
     *
     * <p>对齐 C++ CSSBattle::SetBattleState(eSSBS_Playing)。
     */
    public void startBattle() {
        boolean enteringInProgress = runtimeState.getBattleState() != BattleState.IN_PROGRESS;
        int playerCount = playerMembershipService.getPlayerCount();
        if (playerCount < 2) {
            LOGGER.warn("Cannot start battle {} with less than 2 players", identityAccess.getBattleId());
            return;
        }

        state.setBattleState(SessionLifecycleState.IN_PROGRESS);
        LOGGER.info("Battle {} ({}) started with {} players", identityAccess.getBattleId(),
            threadContext.getBattleName(),
            playerCount);

        // 对齐 C++：当会话生命周期进入 IN_PROGRESS 时，更新战斗业务状态
        if (enteringInProgress && state.getBattleState() == SessionLifecycleState.IN_PROGRESS) {
            BattleRuntimeStateWriteDao.setBattleState(runtimeState, BattleState.IN_PROGRESS);
            reconnectSnapshotService.initializeRushTiming(System.currentTimeMillis());

            // 对齐 C++ CSSBattle::SetBattleState：循环所有玩家，调用 addUserToSight
            sightRegistrationService.addAllPlayersToSight();
        }
    }

    public void pauseBattle() {
        if (state.isInProgress()) {
            state.setBattleState(SessionLifecycleState.PAUSED);
            LOGGER.info("Battle {} ({}) paused", identityAccess.getBattleId(), threadContext.getBattleName());
        }
    }

    public void resumeBattle() {
        if (state.getBattleState() == SessionLifecycleState.PAUSED) {
            state.setBattleState(SessionLifecycleState.IN_PROGRESS);
            LOGGER.info("Battle {} ({}) resumed", identityAccess.getBattleId(), threadContext.getBattleName());
        }
    }

    public void processActorTick(long nowMillis) {
        if (state.isInProgress()) {
            updateBattleState(nowMillis);
        }
    }

    public void stopInBattleThread() {
        actorRuntime.markStoppedInBattleThread();
        state.markFinished();
        specializedLifecycle.onBattleFinished();
        datasource.clear();
    }

    private void updateBattleState(long nowMillis) {
        long deltaMillis = state.beginTick(nowMillis);
        BattleRuntimeStateWriteDao.updateBattleTimeMillis(runtimeState, Math.max(0L, nowMillis));
        specializedLifecycle.onSpecializedHeartbeat(nowMillis, deltaMillis);
        specializedLifecycle.onSpecializedTimeout(nowMillis);

        tickDispatcher.dispatchAllPhaseTicks(nowMillis, deltaMillis);

        if (LOGGER.isDebugEnabled() && (nowMillis - state.getLastDebugLogMillis()) >= 5000) {
            state.setLastDebugLogMillis(nowMillis);
            LOGGER.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}",
                identityAccess.getBattleId(),
                state.getTickCount(),
                actorRuntime.getQueueSize(),
                playerMembershipService.getPlayerCount(),
                unitRegistry.getUnitCount());
        }
    }
}
