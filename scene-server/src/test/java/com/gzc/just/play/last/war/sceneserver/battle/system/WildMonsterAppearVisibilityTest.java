package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 野怪客户端不可见排查（change `fix-wild-monster-client-invisible` 第一步：可观测性）。
 *
 * <p>本测试锁住「野怪注册后会进入 GOAppear 下发」这一事实，并记录已知缺口：
 * 野怪的 {@code masterguid} 恒为 0（`unit.getMasterGuid()` 从未被赋值），
 * 若客户端按 masterguid 建实体，这里就是候选断点之一。</p>
 */
@DisplayName("野怪可见性：GOAppear 下发与已知缺口")
class WildMonsterAppearVisibilityTest {

    static class TestNpc extends NPC {
        TestNpc(long objectId, int npcTypeId, GameObjectCamp camp, BattleSession session) {
            super(objectId, npcTypeId, "wild-monster", camp, 1000, 0, 10, 10, 10,
                TestBundles.from(new TestCapabilitySource(session)));
        }
    }

    static class TestHero extends GameUnit {
        TestHero(long objectId, GameObjectCamp camp, BattleSession session) {
            super(objectId, GameObjectType.HERO, camp, 1000, 200, 10, 10, 10,
                TestBundles.from(new TestCapabilitySource(session)));
        }

    }

    @Test
    @DisplayName("野怪注册后应进入 GOAppear 下发（objTypeId 正确，masterguid 已知为 0）")
    void wildMonsterShouldBeIncludedInGoAppear() throws Exception {
        BattleSession session = BattleSessions.create(31L, "wild-monster-appear");

        long playerGuid = 301L;
        long heroGuid = 3001L;
        long monsterGuid = 4001L;
        int monsterTypeId = 20001;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    appears.computeIfAbsent(guid, k -> new ArrayList<>())
                        .add(GSToGC.GOAppear.parseFrom(payload));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestHero hero = new TestHero(heroGuid, GameObjectCamp.CAMP_1, session);
        GameUnitUtils.getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        TestNpc monster = new TestNpc(monsterGuid, monsterTypeId, GameObjectCamp.CAMP_2, session);
        GameUnitUtils.getCombatAccess(monster).initialize(monster);
        monster.setVisible(true);
        monster.setActive(true);
        monster.setPosX(10);
        monster.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(monster);

        session.getCapabilityBundle().getSightSystem().tick(1000L,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.GOAppear> msgs = appears.get(playerGuid);
        assertTrue(msgs != null && !msgs.isEmpty(), "野怪注册后应产生 GOAppear 下发");

        boolean found = false;
        for (GSToGC.GOAppear msg : msgs) {
            for (GSToGC.GOAppear.AppearInfo info : msg.getInfoList()) {
                if (info.getObjguid() == monsterGuid) {
                    found = true;
                    assertEquals(monsterTypeId, info.getObjTypeId(), "野怪的 objTypeId 应取自 npcTypeId");
                    assertEquals(GSToGC.ObjType.ObjType_NPC, info.getObjType());
                    // 已知缺口：野怪从未 setMasterGuid，恒为 0（C++ GOAppear 的填法待逐字段核对）
                    assertEquals(0L, info.getMasterguid(), "已知缺口：野怪 masterguid 恒为 0");
                }
            }
        }
        assertTrue(found, "GOAppear 中应包含该野怪");

        session.getCapabilityBundle().unregisterUnit(heroGuid, "end");
        session.getCapabilityBundle().unregisterUnit(monsterGuid, "end");
    }
}
