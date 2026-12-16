package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;

/**
 * 效果 tick 阶段系统：集中管理 battle 级 EffectMgr 心跳编排。
 */
@BattleScope
public class BattleEffectTickSystem implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleEffectTickSystem.class);

    private final BattleIdentityAccess session;

    private final BattleEffectManager effectManager;

    @Inject
    public BattleEffectTickSystem(BattleIdentityAccess session, BattleEffectManager effectManager) {
        this.session = session;
        this.effectManager = effectManager;
    }

    public void tick(long nowMillis, int deltaMillis) {
        runTickStage("BATTLE_EFFECT", nowMillis, new BattleEffectTickAction(this, nowMillis, deltaMillis));
    }

    protected void processEffectTick(long nowMillis, int deltaMillis) {
        effectManager.tick(nowMillis, deltaMillis);
    }

    private void runTickStage(String stageName, long nowMillis, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.debug("[{}] tick failed: battleId={} now={}", stageName, session.getBattleId(), nowMillis, e);
        }
    }
}
