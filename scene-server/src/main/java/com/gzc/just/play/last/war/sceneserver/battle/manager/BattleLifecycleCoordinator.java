package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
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

    @Inject

    public BattleLifecycleCoordinator(BattleActorRuntime actorRuntime,
        BattlePlayerMembershipService playerMembershipService,
        UnitRegistry unitRegistry,
        BattleDataSource datasource,
        BattleLifecycleState state) {
        this.actorRuntime = Objects.requireNonNull(actorRuntime, "actorRuntime");
        this.playerMembershipService = Objects.requireNonNull(playerMembershipService, "playerMembershipService");
        this.unitRegistry = Objects.requireNonNull(unitRegistry, "unitRegistry");
        this.datasource = Objects.requireNonNull(datasource, "datasource");
        this.state = Objects.requireNonNull(state, "state");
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
        runtimeState.setCurrentBattleTimeMillis(0L);
    }

    public SessionLifecycleState getBattleState() {
        return state.getBattleState();
    }

    public void startBattle() {
        int playerCount = playerMembershipService.getPlayerCount();
        if (playerCount < 2) {
            LOGGER.warn("Cannot start battle {} with less than 2 players", identityAccess.getBattleId());
            return;
        }

        state.setBattleState(SessionLifecycleState.IN_PROGRESS);
        LOGGER.info("Battle {} ({}) started with {} players", identityAccess.getBattleId(),
            threadContext.getBattleName(),
            playerCount);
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
        runtimeState.setCurrentBattleTimeMillis(Math.max(0L, nowMillis));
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
