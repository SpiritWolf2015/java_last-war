package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("视野 AOI：隐身(stealth)可见性")
class SightStealthVisibilityTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleCapabilityBundle battleSession) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed, battleSession);
        }

    }

    private static EffectConfig newStealthBuffCfg(int effectId, int durationMs) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("stealth#" + effectId);
        cfg.setEffectType(EffectType.BUFF);
        cfg.setDuration(durationMs);
        cfg.setBuffType(BuffType.STEALTH);
        cfg.setBaseValue(1);
        return cfg;
    }

    @Test
    @DisplayName("STEALTH：同阵营可见，敌方不可见；OB 仍可见")
    void stealthShouldHideOnlyFromEnemies() throws Exception {
        BattleSession session = BattleSessions.create(21L, "sight-stealth");

        long pRed = 101L;
        long hRed = 1001L;

        long pBlue = 102L;
        long hBlue = 1002L;

        long stealthGuid = 2001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();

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

        TestGameUnit stealthUnit =
            new TestGameUnit(stealthGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10,
                session.getCapabilityBundle());
        QuerySupport.unitQuery().getCombatAccess(stealthUnit).initialize(stealthUnit);
        stealthUnit.setVisible(true);
        stealthUnit.setActive(true);
        stealthUnit.setPosX(10);
        stealthUnit.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pRed, hRed);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pBlue, hBlue);

        session.getCapabilityBundle().registerUnit(heroRed);
        session.getCapabilityBundle().registerUnit(heroBlue);
        session.getCapabilityBundle().registerUnit(stealthUnit);

        long t0 = 1000;
        EffectConfig stealthCfg = newStealthBuffCfg(9001, 10_000);
        assertTrue(QuerySupport.unitQuery().getBuffManager(stealthUnit).addBuff(stealthCfg, heroBlue, t0));

        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToRed = flattenAppearedObjGuids(appears.get(pRed));
        HashSet<Long> appearedToBlue = flattenAppearedObjGuids(appears.get(pBlue));

        assertTrue(appearedToBlue.contains(stealthGuid), "同阵营 watcher 应能看到 STEALTH 单位");
        assertFalse(appearedToRed.contains(stealthGuid), "敌方 watcher 不应看到 STEALTH 单位");

        // 额外验证：把红方设为 OB，应能看到
        appears.clear();
        session.getCapabilityBundle().setPlayerObserver(pRed, true);

        long t1 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToRedOb = flattenAppearedObjGuids(appears.get(pRed));
        assertTrue(appearedToRedOb.contains(stealthGuid), "OB watcher 应能看到 STEALTH 单位");

        session.getCapabilityBundle().unregisterUnit(hRed, "end");
        session.getCapabilityBundle().unregisterUnit(hBlue, "end");
        session.getCapabilityBundle().unregisterUnit(stealthGuid, "end");
    }

    @Test
    @DisplayName("统一隐身入口 + 反隐钩子：敌方默认不可见，开启反隐后恢复可见，关闭后再次消失")
    void invisibleCounterAndRevealHookShouldToggleEnemyVisibility() throws Exception {
        BattleSession session = BattleSessions.create(22L, "sight-reveal-hook");

        long pRed = 201L;
        long hRed = 3001L;

        long pBlue = 202L;
        long hBlue = 3002L;

        long hiddenGuid = 4001L;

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

        TestGameUnit hiddenUnit =
            new TestGameUnit(hiddenGuid, GameObjectType.NPC, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hiddenUnit).initialize(hiddenUnit);
        hiddenUnit.setVisible(true);
        hiddenUnit.setActive(true);
        hiddenUnit.setPosX(10);
        hiddenUnit.setPosZ(0);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSightInvisibleCounter(hiddenUnit, 1);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pRed, hRed);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pBlue, hBlue);

        session.getCapabilityBundle().registerUnit(heroRed);
        session.getCapabilityBundle().registerUnit(heroBlue);
        session.getCapabilityBundle().registerUnit(hiddenUnit);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> appearedToRed = flattenAppearedObjGuids(appears.get(pRed));
        HashSet<Long> appearedToBlue = flattenAppearedObjGuids(appears.get(pBlue));
        assertFalse(appearedToRed.contains(hiddenGuid), "敌方 watcher 默认不应看到统一隐身入口隐藏的单位");
        assertTrue(appearedToBlue.contains(hiddenGuid), "同阵营 watcher 仍应看到统一隐身入口隐藏的单位");

        appears.clear();
        disappears.clear();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSightRevealCounter(heroRed, 1);

        long t1 = 1600;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> revealedToRed = flattenAppearedObjGuids(appears.get(pRed));
        assertTrue(revealedToRed.contains(hiddenGuid), "开启反隐后，敌方 watcher 应恢复看到隐身单位");

        appears.clear();
        disappears.clear();
        new GameUnitWriteDao(new SkillStateAccessImpl()).setSightRevealCounter(heroRed, 0);

        long t2 = 2200;
        session.getCapabilityBundle().getSightSystem().tick(t2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        HashSet<Long> disappearedFromRed = flattenDisappearedObjGuids(disappears.get(pRed));
        assertTrue(disappearedFromRed.contains(hiddenGuid), "关闭反隐后，敌方 watcher 应再次收到隐身单位消失");

        session.getCapabilityBundle().unregisterUnit(hRed, "end");
        session.getCapabilityBundle().unregisterUnit(hBlue, "end");
        session.getCapabilityBundle().unregisterUnit(hiddenGuid, "end");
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

    private static HashSet<Long> flattenDisappearedObjGuids(List<GSToGC.DisappearInfo> msgs) {
        HashSet<Long> out = new HashSet<>();
        if (msgs == null) {
            return out;
        }
        for (GSToGC.DisappearInfo m : msgs) {
            out.addAll(m.getGuidList());
        }
        return out;
    }
}
