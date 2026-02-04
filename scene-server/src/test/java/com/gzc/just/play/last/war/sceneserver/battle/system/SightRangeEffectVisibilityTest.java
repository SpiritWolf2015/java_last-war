package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("视野 AOI：RangeEffect 按位置可见性发送")
class SightRangeEffectVisibilityTest {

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
    @DisplayName("RangeEffect：施法者不可见但场域在视野内时，仍应收到 RangeEffect")
    void rangeEffectShouldBeSentByAreaPositionNotCasterVisibility() throws Exception {
        BattleSession session = new BattleSession(11L, "range-aoi");

        long playerGuid = 101L;
        long watcherHeroGuid = 1001L;

        long casterGuid = 2001L;

        ConcurrentHashMap<Long, List<GSToGC.RangeEffect>> received = new ConcurrentHashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        watcherHero.initialize();
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        // caster 放很远，确保 watcher 看不到 caster
        TestGameUnit caster = new TestGameUnit(casterGuid, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        caster.initialize();
        caster.setVisible(true);
        caster.setActive(true);
        caster.setPosX(10000);
        caster.setPosZ(0);

        session.bindPlayerHeroObjGuid(playerGuid, watcherHeroGuid);
        session.registerUnit(watcherHero);
        session.registerUnit(caster);

        received.clear();

        // 场域中心在 watcher 视野内（原点）
        session.notifySkillModelRange(casterGuid, 91001, 12345, new Vector3(1, 0, 0), new Position(0, 0, 0));

        List<GSToGC.RangeEffect> msgs = received.get(playerGuid);
        assertNotNull(msgs, "应收到 RangeEffect");
        assertTrue(msgs.stream().anyMatch(m -> m.getUniqueid() == 12345 && m.getEffectid() == 91001));
    }
}
