package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * battle 生命周期总编排器：统一承接状态机、主 tick 顺序与停机清理语义。
 */
public class BattleLifecycleCoordinator {

    private static final Logger logger = LoggerFactory.getLogger(BattleLifecycleCoordinator.class);

    private final BattleSession session;
    private final BattleActorRuntime actorRuntime;
    private final BattlePlayerMembershipService playerMembershipService;
    private final UnitRegistry unitRegistry;

    private volatile SessionLifecycleState battleState = SessionLifecycleState.PREPARING;
    private volatile long tickCount = 0;
    private volatile long lastDebugLogMillis = 0;
    private volatile long lastTickMillis = 0;

    public BattleLifecycleCoordinator(BattleSession session,
                                      BattleActorRuntime actorRuntime,
                                      BattlePlayerMembershipService playerMembershipService,
                                      UnitRegistry unitRegistry) {
        this.session = Objects.requireNonNull(session, "session");
        this.actorRuntime = Objects.requireNonNull(actorRuntime, "actorRuntime");
        this.playerMembershipService = Objects.requireNonNull(playerMembershipService, "playerMembershipService");
        this.unitRegistry = Objects.requireNonNull(unitRegistry, "unitRegistry");
    }

    public void onSessionStarted() {
        battleState = SessionLifecycleState.PREPARING;
        tickCount = 0;
        lastDebugLogMillis = 0;
        lastTickMillis = 0;
        session.setCurrentBattleTimeMillis(0L);
    }

    public SessionLifecycleState getBattleState() {
        return battleState;
    }

    public void startBattle() {
        int playerCount = playerMembershipService.getPlayerCount();
        if (playerCount < 2) {
            logger.warn("Cannot start battle {} with less than 2 players", session.getBattleId());
            return;
        }

        battleState = SessionLifecycleState.IN_PROGRESS;
        logger.info("Battle {} ({}) started with {} players", session.getBattleId(), session.getBattleName(), playerCount);
    }

    public void pauseBattle() {
        if (battleState == SessionLifecycleState.IN_PROGRESS) {
            battleState = SessionLifecycleState.PAUSED;
            logger.info("Battle {} ({}) paused", session.getBattleId(), session.getBattleName());
        }
    }

    public void resumeBattle() {
        if (battleState == SessionLifecycleState.PAUSED) {
            battleState = SessionLifecycleState.IN_PROGRESS;
            logger.info("Battle {} ({}) resumed", session.getBattleId(), session.getBattleName());
        }
    }

    public void processActorTick(long nowMillis) {
        if (battleState == SessionLifecycleState.IN_PROGRESS) {
            updateBattleState(nowMillis);
        }
    }

    public void stopInBattleThread() {
        actorRuntime.markStoppedInBattleThread();
        battleState = SessionLifecycleState.FINISHED;
        session.onBattleFinished();
        unitRegistry.clearUnitToSessionBindings();
    }

    private void updateBattleState(long nowMillis) {
        tickCount++;

        long deltaMillis;
        if (lastTickMillis <= 0) {
            deltaMillis = 0;
        } else {
            deltaMillis = Math.max(0, nowMillis - lastTickMillis);
        }
        lastTickMillis = nowMillis;
        session.setCurrentBattleTimeMillis(nowMillis);
        session.processSpecializedHeartbeat(nowMillis, deltaMillis);
        session.processSpecializedTimeout(nowMillis);

        session.processRobotAiTick(nowMillis);
        session.processUnitTick(nowMillis, deltaMillis);
        session.processEffectTick(nowMillis, (int) deltaMillis);
        session.processPassiveTick(nowMillis, (int) deltaMillis);
        session.processSpawnTick(nowMillis);
        session.processSightTick(nowMillis);


        if (logger.isDebugEnabled() && (nowMillis - lastDebugLogMillis) >= 5000) {
            lastDebugLogMillis = nowMillis;
            logger.debug("[BATTLE_TICK] battleId={} ticks={} queueSize={} players={} units={}",
                    session.getBattleId(),
                    tickCount,
                    actorRuntime.getQueueSize(),
                    playerMembershipService.getPlayerCount(),
                    unitRegistry.getUnitCount());
        }
    }
}
