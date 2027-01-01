package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.RangeShapeType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightConsts;

@DisplayName("视野 AOI：Range 作为 SightLight 的生命周期")
class SightRangeLightLifecycleTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

    }

    private static boolean containsAppear(List<GSToGC.GOAppear> msgs, long objGuid) {
        if (msgs == null || msgs.isEmpty()) {
            return false;
        }
        for (GSToGC.GOAppear a : msgs) {
            for (GSToGC.GOAppear.AppearInfo info : a.getInfoList()) {
                if (info.getObjguid() == objGuid) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsDisappear(List<GSToGC.DisappearInfo> msgs, long objGuid) {
        if (msgs == null || msgs.isEmpty()) {
            return false;
        }
        return msgs.stream().anyMatch(m -> m.getGuidList().contains(objGuid));
    }

    private static boolean containsRangeEffect(List<GSToGC.RangeEffect> msgs, long casterGuid, int uniqueId) {
        if (msgs == null || msgs.isEmpty()) {
            return false;
        }
        for (GSToGC.RangeEffect m : msgs) {
            if (m.getGuid() == casterGuid && m.getUniqueid() == uniqueId) {
                return true;
            }
        }
        return false;
    }

    @Test
    @DisplayName("Range：作为 camp sight 的 Light，能让同阵营看到远处敌人；RangeEnd 后敌人应消失")
    void rangeLightShouldRevealEnemyAndBeRemovedOnEnd() throws Exception {
        BattleSession session = BattleSessions.create(16L, "range-light-lifecycle");

        // 两个同阵营 watcher
        long p1 = 101L;
        long hero1Guid = 1001L; // caster

        long p2 = 102L;
        long hero2Guid = 1002L;

        long enemyGuid = 2001L;

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.DisappearInfo>> disappears = new HashMap<>();
        Map<Long, List<GSToGC.RangeEffect>> ranges = new HashMap<>();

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
            } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                try {
                    GSToGC.RangeEffect msg = GSToGC.RangeEffect.parseFrom(payload);
                    ranges.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 注册一个带范围参数的 effectId，供 Range 作为 Light 取 radius。
        int effectId = 99001;
        EffectConfig cfg = new EffectConfig(effectId, "test-range-light", EffectType.RANGE,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService());
        cfg.setRangeShapeType(RangeShapeType.CIRCLE);
        cfg.setRangePar1(200f);
        cfg.setRange(200f);
        cfg.setRangeHasEffect(true);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(cfg);
        EffectConfig loaded = session.getCapabilityBundle().getSkillConfig().getEffectConfig(effectId);
        assertNotNull(loaded, "测试前置：effectId 必须能从 SkillConfigManager 查到");
        assertTrue(loaded.getRangePar1() > 0f || loaded.getRange() > 0f, "测试前置：range 半径必须>0");

        TestGameUnit hero1 =
            new TestGameUnit(hero1Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        TestGameUnit hero2 =
            new TestGameUnit(hero2Guid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(50);

        // 敌人放到非常远：正常情况下两个英雄都看不到。
        TestGameUnit enemy =
            new TestGameUnit(enemyGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(10_000);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, hero1Guid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, hero2Guid);

        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(enemy);

        long t0 = 1000;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(containsAppear(appears.get(p1), hero2Guid), "前置：CAMP sight 生效时 p1 应看到远处友军 p2");
        assertTrue(containsAppear(appears.get(p2), hero1Guid), "前置：CAMP sight 生效时 p2 应看到远处友军 p1");

        assertFalse(containsAppear(appears.get(p1), enemyGuid), "未加 Light 前：p1 不应看到远处敌人");
        assertFalse(containsAppear(appears.get(p2), enemyGuid), "未加 Light 前：p2 不应看到远处敌人");

        appears.clear();
        disappears.clear();
        ranges.clear();

        // Range 放在敌人附近：作为 Light 应让同阵营看到敌人。

        int uniqueId = 777;
        session.getCapabilityBundle().notifySkillModelRange(hero1Guid, effectId, uniqueId, new Vector3(1, 0, 0),
            new Position(10_000, 0, 0));

        assertTrue(containsRangeEffect(ranges.get(p2), hero1Guid, uniqueId),
            "Range 自身加入 CAMP sight 后，应通过 extra light 语义立即 seed 给远端同阵营 watcher");

        long t1 = 1200;

        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(containsAppear(appears.get(p1), enemyGuid), "Range Light：p1 应看到远处敌人");
        assertTrue(containsAppear(appears.get(p2), enemyGuid), "Range Light：p2 应看到远处敌人");

        // 对齐 C++ owner==sight 语义：Range 作为 AddSightLight(effect,effect,camp) 后，
        // 应视为“属于该 CAMP sight 容器”，同阵营 watcher（含远端）都应收到 RangeEffect。
        assertTrue(containsRangeEffect(ranges.get(p1), hero1Guid, uniqueId), "Range 对同阵营 watcher p1 应可见");
        assertTrue(containsRangeEffect(ranges.get(p2), hero1Guid, uniqueId), "Range 对同阵营 watcher p2 应可见");

        appears.clear();
        disappears.clear();

        // RangeEnd：回收 Light 后，敌人应对该阵营 watcher 消失。
        session.getCapabilityBundle().notifySkillModelRangeEnd(hero1Guid, uniqueId, new Position(10_000, 0, 0));

        long t2 = 1400;
        session.getCapabilityBundle().getSightSystem().tick(t2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        assertTrue(containsDisappear(disappears.get(p1), enemyGuid), "RangeEnd：p1 应收到敌人 Disappear");
        assertTrue(containsDisappear(disappears.get(p2), enemyGuid), "RangeEnd：p2 应收到敌人 Disappear");

        // 额外 sanity：敌人不应该因为 RangeEnd 而从战斗里被移除。
        assertNotNull(session.getUnitRegistry().getUnitsMap().get(enemyGuid));
    }

    @Test
    @DisplayName("Range 即时 seed 也应遵守最多 3 个 sight 容器限制")
    void rangeSeedShouldRespectMaxSightContainers() {
        BattleSession session = BattleSessions.create(17L, "range-seed-sight-limit");

        int effectId = 99002;
        EffectConfig cfg = new EffectConfig(effectId, "range-sight-limit", EffectType.RANGE,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService());
        cfg.setRangeShapeType(RangeShapeType.CIRCLE);
        cfg.setRangePar1(200f);
        cfg.setRange(200f);
        cfg.setRangeHasEffect(true);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(cfg);

        long pRed = 201L;
        long hRed = 12001L;
        long pBlue = 202L;
        long hBlue = 12002L;
        long pDefault = 203L;
        long hDefault = 12003L;
        long pSpecial = 204L;
        long hSpecial = 12004L;
        int specialGroup = 9401;

        Set<Long> rangeReceivers = new HashSet<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRange_VALUE) {
                rangeReceivers.add(guid);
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

        TestGameUnit heroDefault =
            new TestGameUnit(hDefault, GameObjectType.HERO, GameObjectCamp.ALL_PEACE, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroDefault).initialize(heroDefault);
        heroDefault.setVisible(true);
        heroDefault.setActive(true);
        heroDefault.setPosX(0);
        heroDefault.setPosZ(0);

        TestGameUnit heroSpecial =
            new TestGameUnit(hSpecial, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        QuerySupport.unitQuery().getCombatAccess(heroSpecial).initialize(heroSpecial);
        heroSpecial.setVisible(true);
        heroSpecial.setActive(true);
        heroSpecial.setPosX(0);
        heroSpecial.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(pRed, hRed);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pBlue, hBlue);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pDefault, hDefault);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(pSpecial, hSpecial);

        session.getCapabilityBundle().registerUnit(heroRed);
        session.getCapabilityBundle().registerUnit(heroBlue);
        session.getCapabilityBundle().registerUnit(heroDefault);
        session.getCapabilityBundle().registerUnit(heroSpecial);
        session.getCapabilityBundle().getSightSystem().bindWatcherToSpecialSight(pSpecial, specialGroup);

        session.getCapabilityBundle().notifySkillModelRange(hRed, effectId, 778, new Vector3(1, 0, 0),
            new Position(10, 0, 0));

        assertEquals(CssSightConsts.MAX_SIGHTS_PER_OBJECT, rangeReceivers.size(),
            "普通 Range 的即时 seed 最多只能进入 3 个不同 sight 容器");
    }
}
