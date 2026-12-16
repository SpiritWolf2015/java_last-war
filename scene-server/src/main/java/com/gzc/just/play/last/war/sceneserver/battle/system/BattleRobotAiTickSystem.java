package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;

/**
 * 机器人 AI tick 阶段系统：集中管理 battle 内 AI 行为树心跳编排。
 */
@BattleScope
public class BattleRobotAiTickSystem implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleRobotAiTickSystem.class);

    private final BattleIdentityAccess session;

    private final RobotAiSystem robotAiSystem;

    @Inject
    public BattleRobotAiTickSystem(BattleIdentityAccess session, RobotAiSystem robotAiSystem) {
        this.session = session;
        this.robotAiSystem = robotAiSystem;
    }

    public void tick(long nowMillis) {
        runTickStage("BATTLE_AI", nowMillis, new BattleRobotAiTickAction(this, nowMillis));
    }

    protected void processRobotAiTick(long nowMillis) {
        robotAiSystem.tick(nowMillis);
    }

    private void runTickStage(String stageName, long nowMillis, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.debug("[{}] tick failed: battleId={} now={}", stageName, session.getBattleId(), nowMillis, e);
        }
    }
}
