package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("视野 ChildSightObject：子单位跟随父单位可见性")
class SightChildUnitFollowParentTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 测试实现
        }
    }

    @Test
    @DisplayName("ChildSightObject 不应被距离 diff 独立移除；解绑应立即消失")
    void childUnitShouldFollowParentVisibilityAndSupportUnbind() throws Exception {
        BattleSession session = new BattleSession(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long parentGuid = 2001L;
        long childGuid = 3001L;

        ConcurrentHashMap<Long, List<GSToGC.GOAppear>> appearMsgs = new ConcurrentHashMap<>();
        ConcurrentHashMap<Long, List<GSToGC.DisappearInfo>> disappearMsgs = new ConcurrentHashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    appearMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.GOAppear.parseFrom(payload));
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE) {
                    disappearMsgs.computeIfAbsent(guid, k -> new ArrayList<>()).add(GSToGC.DisappearInfo.parseFrom(payload));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // watcher hero（RED）
        TestGameUnit hero = new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        hero.initialize();
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        // parent（BLUE）：靠近 hero，确保可见
        TestGameUnit parent = new TestGameUnit(parentGuid, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        parent.initialize();
        parent.setVisible(true);
        parent.setActive(true);
        parent.setPosX(10);
        parent.setPosZ(0);

        // child（BLUE）：距离很远，本应不可见，但作为 ChildSightObject 应跟随 parent
        TestGameUnit child = new TestGameUnit(childGuid, GameObjectType.NPC, GameObjectCamp.BLUE, 500, 0, 1, 1, 1);
        child.initialize();
        child.setVisible(true);
        child.setActive(true);
        child.setPosX(10_000);
        child.setPosZ(0);

        session.bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.registerUnit(hero);
        session.registerUnit(parent);
        session.registerUnit(child);

        // 先绑定 child
        session.bindChildSightObject(parentGuid, childGuid);

        // 第一次 tick：parent 进入视野，child 也应随之 appear
        long t0 = 1000;
        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        List<GSToGC.GOAppear> a0 = appearMsgs.get(playerGuid);
        assertNotNull(a0);

        boolean parentAppeared = a0.stream().anyMatch(m -> m.getInfoList().stream().anyMatch(i -> i.getObjguid() == parentGuid));
        boolean childAppeared = a0.stream().anyMatch(m -> m.getInfoList().stream().anyMatch(i -> i.getObjguid() == childGuid));
        assertTrue(parentAppeared, "Expect parent GOAppear");
        assertTrue(childAppeared, "Expect child GOAppear due to ChildSightObject binding");

        // 第二次 tick：parent 仍可见；child 不应因为距离而被 diff 独立移除
        appearMsgs.clear();
        disappearMsgs.clear();

        long t1 = 1300;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        List<GSToGC.DisappearInfo> d1 = disappearMsgs.get(playerGuid);
        if (d1 != null) {
            boolean childDisappeared = d1.stream().anyMatch(m -> m.getGuidList().contains(childGuid));
            assertFalse(childDisappeared, "Child should not disappear while parent still visible");
        }

        // 解绑：应立刻对当前可见 watcher 发送 child 消失
        disappearMsgs.clear();
        session.unbindChildSightObject(parentGuid, childGuid);

        List<GSToGC.DisappearInfo> dUnbind = disappearMsgs.get(playerGuid);
        assertNotNull(dUnbind);
        boolean childGone = dUnbind.stream().anyMatch(m -> m.getGuidList().contains(childGuid));
        assertTrue(childGone, "Expect child Disappear on unbind");

        // parent 仍应保持可见（解绑不应影响父对象）
        boolean parentGone = dUnbind.stream().anyMatch(m -> m.getGuidList().contains(parentGuid));
        assertFalse(parentGone, "Unbind should not make parent disappear");

        // 父对象离开视野：不应再重复推 child 消失（因为已解绑）
        disappearMsgs.clear();
        hero.setPosX(10_000);
        hero.setPosZ(0);

        long t2 = 1800;
        session.getSightSystem().tick(t2,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        List<GSToGC.DisappearInfo> d2 = disappearMsgs.get(playerGuid);
        assertNotNull(d2);
        boolean parentGone2 = d2.stream().anyMatch(m -> m.getGuidList().contains(parentGuid));
        assertTrue(parentGone2, "Expect parent Disappear");

        boolean childGone2 = d2.stream().anyMatch(m -> m.getGuidList().contains(childGuid));
        assertFalse(childGone2, "Child already unbound; should not disappear again with parent");
    }
}
