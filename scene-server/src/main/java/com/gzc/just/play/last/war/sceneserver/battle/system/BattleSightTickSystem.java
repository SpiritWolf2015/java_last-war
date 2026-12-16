package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;

/**
 * 视野 tick 阶段系统：集中管理 AOI/视野增量心跳编排。
 */
@BattleScope
public class BattleSightTickSystem implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleSightTickSystem.class);

    private final BattleIdentityAccess session;

    private final SightSystem sightSystem;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final UnitRegistry unitRegistry;

    @Inject
    public BattleSightTickSystem(BattleIdentityAccess session,
        SightSystem sightSystem,
        BattlePlayerRuntimeService playerRuntimeService,
        UnitRegistry unitRegistry) {
        this.session = session;
        this.sightSystem = sightSystem;
        this.playerRuntimeService = playerRuntimeService;
        this.unitRegistry = unitRegistry;
    }

    public void tick(long nowMillis) {
        runTickStage("BATTLE_SIGHT", nowMillis, new BattleSightTickAction(this, nowMillis));
    }

    protected void processSightTick(long nowMillis) {
        sightSystem.tick(nowMillis,
            playerRuntimeService.getPlayerToHeroObjGuidMap(),
            unitRegistry.getUnitsMap());
    }

    private void runTickStage(String stageName, long nowMillis, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            LOGGER.debug("[{}] update failed: battleId={}", stageName, session.getBattleId(), e);
        }
    }
}
