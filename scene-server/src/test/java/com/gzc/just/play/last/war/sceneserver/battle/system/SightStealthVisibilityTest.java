package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("视野 AOI：隐身(stealth)可见性")
class SightStealthVisibilityTest {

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

    private static EffectConfig newStealthBuffCfg(int effectId, int durationMs) {
        EffectConfig cfg = new EffectConfig();
        cfg.setEffectId(effectId);
        cfg.setEffectName("stealth#" + effectId);
        cfg.setEffectType(EffectConfig.EffectType.BUFF);
        cfg.setDuration(durationMs);
        cfg.setBuffType(EffectConfig.BuffType.STEALTH);
        cfg.setBaseValue(1);
        return cfg;
    }

    @Test
    @DisplayName("STEALTH：同阵营可见，敌方不可见；OB 仍可见")
    void stealthShouldHideOnlyFromEnemies() throws Exception {
        BattleSession session = new BattleSession(21L, "sight-stealth");

        long pRed = 101L;
        long hRed = 1001L;

        long pBlue = 102L;
        long hBlue = 1002L;

        long stealthGuid = 2001L;

        ConcurrentHashMap<Long, List<GSToGC.GOAppear>> appears = new ConcurrentHashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit heroRed = new TestGameUnit(hRed, GameObjectType.HERO, GameObjectCamp.RED, 1000, 200, 10, 10, 10);
        heroRed.initialize();
        heroRed.setVisible(true);
        heroRed.setActive(true);
        heroRed.setPosX(0);
        heroRed.setPosZ(0);

        TestGameUnit heroBlue = new TestGameUnit(hBlue, GameObjectType.HERO, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        heroBlue.initialize();
        heroBlue.setVisible(true);
        heroBlue.setActive(true);
        heroBlue.setPosX(0);
        heroBlue.setPosZ(0);

        TestGameUnit stealthUnit = new TestGameUnit(stealthGuid, GameObjectType.NPC, GameObjectCamp.BLUE, 1000, 200, 10, 10, 10);
        stealthUnit.initialize();
        stealthUnit.setVisible(true);
        stealthUnit.setActive(true);
        stealthUnit.setPosX(10);
        stealthUnit.setPosZ(0);

        session.bindPlayerHeroObjGuid(pRed, hRed);
        session.bindPlayerHeroObjGuid(pBlue, hBlue);

        session.registerUnit(heroRed);
        session.registerUnit(heroBlue);
        session.registerUnit(stealthUnit);

        long t0 = 1000;
        EffectConfig stealthCfg = newStealthBuffCfg(9001, 10_000);
        assertTrue(stealthUnit.getBuffManager().addBuff(stealthCfg, heroBlue, t0));

        session.getSightSystem().tick(t0,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToRed = flattenAppearedObjGuids(appears.get(pRed));
        HashSet<Long> appearedToBlue = flattenAppearedObjGuids(appears.get(pBlue));

        assertTrue(appearedToBlue.contains(stealthGuid), "同阵营 watcher 应能看到 STEALTH 单位");
        assertFalse(appearedToRed.contains(stealthGuid), "敌方 watcher 不应看到 STEALTH 单位");

        // 额外验证：把红方设为 OB，应能看到
        appears.clear();
        session.setPlayerObserver(pRed, true);

        long t1 = 1600;
        session.getSightSystem().tick(t1,
                session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
                session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToRedOb = flattenAppearedObjGuids(appears.get(pRed));
        assertTrue(appearedToRedOb.contains(stealthGuid), "OB watcher 应能看到 STEALTH 单位");

        session.unregisterUnit(hRed, "end");
        session.unregisterUnit(hBlue, "end");
        session.unregisterUnit(stealthGuid, "end");
    }

    private static HashSet<Long> flattenAppearedObjGuids(List<GSToGC.GOAppear> msgs) {
        HashSet<Long> out = new HashSet<>();
        if (msgs == null) {
            return out;
        }
        for (GSToGC.GOAppear m : msgs) {
            for (GSToGC.GOAppear.AppearInfo info : m.getInfoList()) {
                out.add(info.getObjguid());
            }
        }
        return out;
    }
}
