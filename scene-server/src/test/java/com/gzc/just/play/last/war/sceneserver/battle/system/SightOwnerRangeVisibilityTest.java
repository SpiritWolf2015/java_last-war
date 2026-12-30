package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

@DisplayName("视野 AOI：owner-sight（Range/场域对施法者恒可见）")
class SightOwnerRangeVisibilityTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    @Test
    @DisplayName("RangeEffect：不在视野范围内时，只有施法者(owner)仍应看到")
    void rangeShouldBeAlwaysVisibleToCasterOnly() throws Exception {
        BattleSession session = BattleSessions.create(31L, "sight-owner-range");

        long pRed = 101L;
        long hRed = 1001L;

        long pBlue = 102L;
        long hBlue = 1002L;

        int effectId = 70001;
        int uniqueId = 4001;

        Map<Long, List<GSToGC.RangeEffect>> ranges = new HashMap<>();
        Map<Long, List<GSToGC.RangeEffectEnd>> rangeEnds = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    ranges.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE) {
                try {
                    GSToGC.RangeEffectEnd msg = GSToGC.RangeEffectEnd.parseFrom(payload);
                    rangeEnds.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit heroRed =
            new TestGameUnit(hRed, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroRed).initialize(heroRed);
        heroRed.setVisible(true);
        heroRed.setActive(true);
        heroRed.setPosX(0);
        heroRed.setPosZ(0);

        TestGameUnit heroBlue =
            new TestGameUnit(hBlue, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroBlue).initialize(heroBlue);
        heroBlue.setVisible(true);
        heroBlue.setActive(true);
        heroBlue.setPosX(0);
        heroBlue.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pRed, hRed);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pBlue, hBlue);

        session.getCapabilityBundle().registerUnit(heroRed);
        session.getCapabilityBundle().registerUnit(heroBlue);

        // 把 Range 放在极远处：按距离应当对所有人都不可见。
        Position farAway = new Position(10_000, 0, 0);
        session.getCapabilityBundle().getSightSystem().registerOrUpdateRangeModel(hBlue, effectId, uniqueId,
            /*dir=*/null, farAway);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.RangeEffect> toBlue = ranges.get(pBlue);
        List<GSToGC.RangeEffect> toRed = ranges.get(pRed);

        assertNotNull(toBlue, "施法者应收到 RangeEffect");
        assertTrue(
            toBlue.stream()
                .anyMatch(m -> m.getGuid() == hBlue && m.getEffectid() == effectId && m.getUniqueid() == uniqueId),
            "施法者应看到自己创建的 Range（owner-sight）");
        assertTrue(toRed == null || toRed.isEmpty(), "非施法者且不在范围内不应收到 RangeEffect");

        // 额外锁死：unregister 时只对“当前可见集合”发送 End，因此施法者应收到 End。
        ranges.clear();
        assertTrue(session.getCapabilityBundle().getSightSystem().unregisterRangeModel(hBlue, uniqueId));

        List<GSToGC.RangeEffectEnd> endToBlue = rangeEnds.get(pBlue);
        assertNotNull(endToBlue, "施法者应收到 RangeEffectEnd");
        assertTrue(endToBlue.stream().anyMatch(m -> m.getGuid() == hBlue && m.getUniqueid() == uniqueId),
            "施法者应收到自己 Range 的 End");

        session.getCapabilityBundle().unregisterUnit(hRed, "end");
        session.getCapabilityBundle().unregisterUnit(hBlue, "end");
    }
}
