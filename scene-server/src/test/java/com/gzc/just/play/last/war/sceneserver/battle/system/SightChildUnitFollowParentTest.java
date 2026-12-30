package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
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

@DisplayName("视野 AOI：ChildSightObject 绑定/解绑增量语义")
class SightChildUnitFollowParentTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("child：绑定后应随 parent 立即 Appear；不做独立距离 diff；解绑后应立即 Disappear")
    void childShouldFollowParentVisibilityAndUnbindImmediatelyDisappear() throws Exception {
        BattleSession session = BattleSessions.create(1L, "child-sight");

        long playerGuid = 101L;
        long watcherHeroGuid = 1001L;

        long parentGuid = 2001L;
        long childGuid = 2002L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.DisappearInfo>> disappears = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE) {
                try {
                    GSToGC.DisappearInfo msg = GSToGC.DisappearInfo.parseFrom(payload);
                    disappears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // watcher hero（看得见 parent）
        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        // parent（在视野内）
        TestGameUnit parent = new TestGameUnit(parentGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(parent).initialize(parent);
        parent.setVisible(true);
        parent.setActive(true);
        parent.setPosX(10);
        parent.setPosZ(0);

        // child（故意放很远：若错误地做独立距离 diff，则会出现/消失异常）
        TestGameUnit child = new TestGameUnit(childGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(child).initialize(child);
        child.setVisible(true);
        child.setActive(true);
        child.setPosX(10_000);
        child.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);
        session.getCapabilityBundle().registerUnit(parent);
        session.getCapabilityBundle().registerUnit(child);

        // 1) tick 建立可见性：应看到 parent，但不应看到 child
        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appeared0 = new HashSet<>();
        List<GSToGC.GOAppear> a0 = appears.get(playerGuid);
        if (a0 != null) {
            for (GSToGC.GOAppear a : a0) {
                for (GSToGC.GOAppear.AppearInfo info : a.getInfoList()) {
                    appeared0.add(info.getObjguid());
                }
            }
        }

        assertTrue(appeared0.contains(parentGuid), "parent 应在初始视野内出现");
        assertFalse(appeared0.contains(childGuid), "child 初始距离很远，不应独立进入视野");

        appears.clear();
        disappears.clear();

        // 2) 绑定：若 parent 当前可见，则 child 应立即对该 watcher Appear（不等 tick）
        session.getCapabilityBundle().bindChildSightObject(parentGuid, childGuid);

        HashSet<Long> appeared1 = new HashSet<>();
        List<GSToGC.GOAppear> a1 = appears.get(playerGuid);
        if (a1 != null) {
            for (GSToGC.GOAppear a : a1) {
                for (GSToGC.GOAppear.AppearInfo info : a.getInfoList()) {
                    appeared1.add(info.getObjguid());
                }
            }
        }

        assertTrue(appeared1.contains(childGuid), "绑定后：child 应立即随 parent 出现");

        appears.clear();
        disappears.clear();

        // 3) child 继续放很远，跑一次 tick：child 不应因距离被独立 Disappear
        child.setPosX(20_000);
        long t1 = 1300;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.DisappearInfo> d1 = disappears.get(playerGuid);
        if (d1 != null) {
            boolean childDisappeared = d1.stream().anyMatch(m -> m.getGuidList().contains(childGuid));
            assertFalse(childDisappeared, "绑定期间：child 不应因独立距离判定而消失");
        }

        appears.clear();
        disappears.clear();

        // 4) 解绑：若 parent 当前可见，则 child 应立即对该 watcher Disappear（不等 tick）
        session.getCapabilityBundle().unbindChildSightObject(parentGuid, childGuid);

        List<GSToGC.DisappearInfo> d2 = disappears.get(playerGuid);
        assertNotNull(d2, "解绑后应立即收到 Disappear");

        boolean childGone = d2.stream().anyMatch(m -> m.getGuidList().contains(childGuid));
        boolean parentGone = d2.stream().anyMatch(m -> m.getGuidList().contains(parentGuid));

        assertTrue(childGone, "解绑后：child 应立即消失");
        assertFalse(parentGone, "解绑不应影响 parent 可见性");
    }
}
