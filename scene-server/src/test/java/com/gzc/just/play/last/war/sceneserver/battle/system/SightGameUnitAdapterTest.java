package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野接口化：GameUnit adapter 接线")
class SightGameUnitAdapterTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("registerUnit/unregisterUnit：应同步维护 GameUnit 的 sight object/light registry")
    void registerAndUnregisterUnitShouldMaintainSightRegistries() {
        BattleSession session = BattleSessions.create(81L, "sight-gameunit-registry");

        long heroGuid = 8101L;
        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);

        session.getCapabilityBundle().registerUnit(hero);

        assertNotNull(session.getCapabilityBundle().getSightSystem().getSightObjectRegistry().getObject(heroGuid));
        assertNotNull(session.getCapabilityBundle().getSightSystem().getSightLightRegistry().getLight(heroGuid));

        session.getCapabilityBundle().unregisterUnit(heroGuid, "registry-cleanup");

        assertNull(session.getCapabilityBundle().getSightSystem().getSightObjectRegistry().getObject(heroGuid));
        assertNull(session.getCapabilityBundle().getSightSystem().getSightLightRegistry().getLight(heroGuid));
    }

    @Test
    @DisplayName("GameUnit 走 adapter 后，tick 仍应通过对象回调下发 GOAppear")
    void gameUnitAdapterShouldStillSendGoAppear() throws Exception {
        BattleSession session = BattleSessions.create(82L, "sight-gameunit-appear");

        long playerGuid = 8201L;
        long watcherGuid = 8202L;
        long enemyGuid = 8203L;

        Map<Long, List<GSToGC.GOAppear>> appearMsgs = new HashMap<>();
        session.setBattleUnicastOutbound((guid, msgId, payload) -> {
            if (msgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appearMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, watcherGuid);

        TestGameUnit watcher =
            new TestGameUnit(watcherGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(watcher).initialize(watcher);
        watcher.setVisible(true);
        watcher.setActive(true);
        watcher.setPosX(0);
        watcher.setPosZ(0);

        TestGameUnit enemy =
            new TestGameUnit(enemyGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(10);
        enemy.setPosZ(0);

        session.getCapabilityBundle().registerUnit(watcher);
        session.getCapabilityBundle().registerUnit(enemy);

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.GOAppear> msgs = appearMsgs.get(playerGuid);
        assertNotNull(msgs, "应收到 GOAppear");
        assertTrue(msgs.stream()
            .flatMap(m -> m.getInfoList().stream())
            .anyMatch(info -> info.getObjguid() == enemyGuid),
            "enemy 应通过 GameUnitSightAdapter 的对象回调进入视野");
    }

    @Test
    @DisplayName("单位死亡/注销时，sight 对象应按正确顺序清理")
    void testUnitDeathCleanupOrder() {
        BattleSession session = BattleSessions.create(83L, "sight-unit-death-cleanup");

        long heroGuid = 8301L;
        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);
        session.getCapabilityBundle().registerUnit(hero);

        // 注册一个 Range 对象（caster = heroGuid）
        // registerOrUpdateRangeModel 返回 void，注册后通过 registry 验证
        session.getCapabilityBundle().getSightSystem().registerOrUpdateRangeModel(
            heroGuid,
            95001,
            1,
            new com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3(1, 0, 0),
            new com.gzc.just.play.last.war.sceneserver.gameobject.base.Position(5, 0, 5));

        // 注册一个 Trap 对象（owner = heroGuid）
        long trapGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdateTrapModel(
            heroGuid, 9001, 9001,
            new com.gzc.just.play.last.war.sceneserver.gameobject.base.Position(3, 0, 3));
        assertTrue(trapGuid > 0, "Trap 对象应注册成功");

        // 验证对象已注册
        assertNotNull(session.getCapabilityBundle().getSightSystem().getSightObjectRegistry().getObject(trapGuid),
            "Trap 对象应在 registry 中");

        // 注销单位（模拟死亡清理）
        session.getCapabilityBundle().unregisterUnit(heroGuid, "unit-death-cleanup");

        // 验证所有该单位拥有的 sight 对象已被清理
        assertNull(session.getCapabilityBundle().getSightSystem().getSightObjectRegistry().getObject(trapGuid),
            "Trap 对象应在单位注销后被清理");
    }
}
