package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroService;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

/**
 * 英雄死亡后自动复活：对齐 C++ CSSGameUnit::OnGameUnitHeartBeat（SSGameUnit.cpp:83-89）
 * 与 CSSHero::CheckDeadState（SSHero.cpp:1846-1850）。
 *
 * <p>历史缺陷：Java 的 onHeartBeat 对死亡单位直接 return，死亡分支没有入口，
 * 英雄被打死后永远不会复活。</p>
 */
@DisplayName("英雄自动复活：死亡心跳入口与到期复活")
class HeroAutoReliveTest {

    @Test
    @DisplayName("未到复活时间 SHALL 保持死亡与回生态")
    void staysDeadBeforeReliveTime() {
        BattleSession session = BattleSessions.create(98301L, "auto-relive-wait");
        Hero hero = createHero(session, 1301L, 501L);
        new HeroService().setReliveTimeMillis(hero, 60_000L);

        new GameUnitQueryService().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());

        new GameUnitQueryService().getCombatAccess(hero).onHeartBeat(hero, System.currentTimeMillis(), 50L);

        assertTrue(hero.isDead(), "未到期 SHALL NOT 复活");
        assertTrue(hero.isReliving(), "死亡后 SHALL 进入回生态");
    }

    @Test
    @DisplayName("到期后 SHALL 自动复活：复位到出生点并满血满蓝")
    void revivesAfterReliveTimeElapsed() {
        BattleSession session = BattleSessions.create(98302L, "auto-relive-done");
        Hero hero = createHero(session, 1302L, 502L);
        new HeroService().setReliveTimeMillis(hero, 10L);
        new HeroService().setBornPos(hero, 5000.0, 6000.0, 7000.0, 90.0);

        new GameUnitQueryService().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());

        new GameUnitQueryService().getCombatAccess(hero).onHeartBeat(hero, System.currentTimeMillis(), 50L);
        assertTrue(hero.isReliving(), "第一个心跳 SHALL 启动回生计时");

        session.getCapabilityBundle().beginReliving(hero, System.currentTimeMillis() - 1L);
        new GameUnitQueryService().getCombatAccess(hero).onHeartBeat(hero, System.currentTimeMillis(), 50L);

        assertFalse(hero.isDead(), "到期后 SHALL 自动复活");
        assertEquals(hero.getMaxHealth(), hero.getCurrentHealth(), "复活 SHALL 满血（对齐 C++ FullHP）");
        assertEquals(hero.getMaxMana(), hero.getCurrentMana(), "复活 SHALL 满蓝（对齐 C++ FullMP）");
        assertEquals(5000.0, hero.getPosX(), "复活 SHALL 复位到出生点 X（对齐 C++ ResetPos）");
        assertEquals(7000.0, hero.getPosZ(), "复活 SHALL 复位到出生点 Z（对齐 C++ ResetPos）");
    }

    @Test
    @DisplayName("NPC 死亡 SHALL NOT 走英雄复活链路")
    void npcDoesNotAutoRelive() {
        BattleSession session = BattleSessions.create(98303L, "auto-relive-npc");
        TestNpc npc = new TestNpc(2301L, 21001, GameObjectCamp.CAMP_1, session);
        new GameUnitQueryService().getCombatAccess(npc).initialize(npc);
        session.getCapabilityBundle().registerUnit(npc);

        new GameUnitQueryService().getCombatAccess(npc).die(npc);
        assertTrue(npc.isDead());

        new GameUnitQueryService().getCombatAccess(npc).onHeartBeat(npc, System.currentTimeMillis(), 50L);

        assertTrue(npc.isDead(), "NPC SHALL NOT 自动复活");
        assertFalse(npc.isReliving(), "NPC SHALL NOT 进入回生态");
    }

    /** 测试用 NPC：NPC 是抽象类，测试里给一个最小实现。 */
    private static final class TestNpc extends NPC {

        private TestNpc(long objectId, int npcTypeId, GameObjectCamp camp, BattleSession session) {
            super(objectId, npcTypeId, "test-npc", camp, 1000, 0, 10, 10, 10,
                TestBundles.from(new TestCapabilitySource(session)));
        }
    }

    private static Hero createHero(BattleSession session, long objGuid, long playerGuid) {
        Hero hero = new Hero(objGuid, playerGuid, 13001, "ReliveHero", "P1", GameObjectCamp.CAMP_1,
            1000, 100, TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        session.getCapabilityBundle().registerUnit(hero);
        return hero;
    }
}
