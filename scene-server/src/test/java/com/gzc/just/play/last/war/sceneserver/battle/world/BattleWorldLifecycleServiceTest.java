package com.gzc.just.play.last.war.sceneserver.battle.world;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@DisplayName("Battle 世界生命周期拆分回归")
class BattleWorldLifecycleServiceTest {

    @Test
    @DisplayName("registerUnit 应保留 unit->session 绑定并为 NPC 补齐 AIController")
    void registerUnitShouldPreserveSessionBindingAndNpcAiController() {
        BattleSession session = new BattleSession(7901L, "lifecycle-register");
        NPC npc = new NPC(7901001L, 21023, "npc", GameObjectCamp.RED, 1000, 0, 30, 10, 4) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };

        session.registerUnit(npc);

        assertEquals(session, UnitRegistry.getSessionByUnitId(npc.getObjectId()));
        assertNotNull(session.getUnit(npc.getObjectId()));
        assertNotNull(npc.getAiController());

        session.unregisterUnit(npc.getObjectId(), "cleanup");
    }

    @Test
    @DisplayName("unregisterUnit 应清理锁定目标与 unit->session 绑定")
    void unregisterUnitShouldClearLockedTargetAndSessionBinding() {
        BattleSession session = new BattleSession(7902L, "lifecycle-unregister");
        long playerGuid = 501L;

        Hero hero = new Hero(7902001L, playerGuid, 13001, "HeroA", "P1", GameObjectCamp.RED, 1000, 200);
        Hero target = new Hero(7902002L, 502L, 13002, "HeroB", "P2", GameObjectCamp.BLUE, 1000, 200);

        session.bindPlayerHeroObjGuid(playerGuid, hero.getObjectId());
        session.registerUnit(hero);
        session.registerUnit(target);
        session.setLockedTarget(playerGuid, target.getObjectId());

        assertEquals(target.getObjectId(), session.getLockedTarget(playerGuid));
        assertEquals(session, UnitRegistry.getSessionByUnitId(target.getObjectId()));

        session.unregisterUnit(target.getObjectId(), "test-remove");

        assertNull(session.getLockedTarget(playerGuid));
        assertNull(UnitRegistry.getSessionByUnitId(target.getObjectId()));
        assertNull(session.getUnit(target.getObjectId()));

        session.unregisterUnit(hero.getObjectId(), "cleanup");
    }
}
