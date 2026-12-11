package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleDataSource;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;

/**
 * battle 生命周期总编排器：统一承接状态机、主 tick 顺序与停机清理语义。
 *
 * <p>运行态由 {@link BattleLifecycleState} 持有，本类只保留流程决策；
 * phase 系统调用经 {@link BattleSession} 的 facade 委托到 {@link BattleTickDispatcher}。
 */
public class BattleLifecycleCoordinator implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleLifecycleCoordinator.class);

    private final BattleSession session;

    private final BattleActorRuntime actorRuntime;

    private final BattlePlayerMembershipService playerMembershipService;

    private final UnitRegistry unitRegistry;

    private final BattleDataSource datasource;

    private final BattleLifecycleState state;

    public BattleLifecycleCoordinator(BattleSession session,
        BattleActorRuntime actorRuntime,
        BattlePlayerMembershipService playerMembershipService,
        UnitRegistry unitRegistry,
        BattleDataSource datasource,
        BattleLifecycleState state) {
        this.session = Objects.requireNonNull(session, "session");
        this.actorRuntime = Objects.requireNonNull(actorRuntime, "actorRuntime");
        this.playerMembershipService = Objects.requireNonNull(playerMembershipService, "playerMembershipService");
        this.unitRegistry = Objects.requireNonNull(unitRegistry, "unitRegistry");
        this.datasource = Objects.requireNonNull(datasource, "datasource");
        this.state = Objects.requireNonNull(state, "state");
    }

    public void onSessionStarted() {
        state.reset();
        session.setCurrentBattleTimeMillis(0L);
    }

    public SessionLifecycleState getBattleState() {
        return state.getBattleState();
    }

    public void startBattle() {
        int playerCount = playerMembershipService.getPlayerCount();
        if (playerCount < 2) {
            LOGGER.warn("Cannot start battle {} with less than 2 players", session.getCapabilityBundle().getBattleId());
            return;
        }

        state.setBattleState(SessionLifecycleState.IN_PROGRESS);
        LOGGER.info("Battle {} ({}) started with {} players", session.getCapabilityBundle().getBattleId(),
            session.getBattleName(),
            playerCount);
    }

    public void pauseBattle() {
        if (state.isInProgress()) {
            state.setBattleState(SessionLifecycleState.PAUSED);
            LOGGER.info("Battle {} ({}) paused", session.getCapabilityBundle().getBattleId(), session.getBattleName());
        }
    }

    public void resumeBattle() {
        if (state.getBattleState() == SessionLifecycleState.PAUSED) {
            state.setBattleState(SessionLifecycleState.IN_PROGRESS);
            LOGGER.info("Battle {} ({}) resumed", session.getCapabilityBundle().getBattleId(), session.getBattleName());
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
        session.onBattleFinished();
        datasource.clear();
    }

    private void updateBattleState(long nowMillis) {
        long deltaMillis = state.beginTick(nowMillis);
        session.setCurrentBattleTimeMillis(nowMillis);
        session.processSpecializedHeartbeat(nowMillis, deltaMillis);
        session.processSpecializedTimeout(nowMillis);

        session.processRobotAiTick(nowMillis);
        session.processUnitTick(nowMillis, deltaMillis);
        session.processEffectTick(nowMillis, (int) deltaMillis);
        session.processPassiveTick(nowMillis, (int) deltaMillis);
        session.processSpawnTick(nowMillis);
        session.processRushTimingTick(nowMillis);
        session.processSightTick(nowMillis);

        if (LOGGER.isDebugEnabled() && (nowMillis - state.getLastDebugLogMillis()) >= 5000) {
            state.setLastDebugLogMillis(nowMillis);
            LOGGER.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}",
                session.getCapabilityBundle().getBattleId(),
                state.getTickCount(),
                actorRuntime.getQueueSize(),
                playerMembershipService.getPlayerCount(),
                unitRegistry.getUnitCount());
        }
    }
}
