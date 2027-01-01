package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.RangeShapeType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("Battle 世界生命周期拆分回归")
class BattleWorldLifecycleServiceTest {

    private static GSToGC.NotifySkillModelLeading dummyLeadingMsg(long guid) {
        return GSToGC.NotifySkillModelLeading.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading)
            .setGuid(guid)
            .setEffectid(1)
            .setUniqueid(1)
            .setState(0)
            .build();
    }

    private static boolean containsAppear(List<GSToGC.GOAppear> msgs, long objGuid) {
        if (msgs == null || msgs.isEmpty()) {
            return false;
        }
        for (GSToGC.GOAppear msg : msgs) {
            for (GSToGC.GOAppear.AppearInfo info : msg.getInfoList()) {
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
        return msgs.stream().anyMatch(msg -> msg.getGuidList().contains(objGuid));
    }

    @Test
    @DisplayName("registerUnit 应保留 unit->session 绑定并为 NPC 补齐 AiBehaviorService")
    void registerUnitShouldPreserveSessionBindingAndNpcAiController() {
        BattleSession session = BattleSessions.create(7901L, "lifecycle-register");
        NPC npc = new NPC(7901001L, 21023, "npc", GameObjectCamp.CAMP_1, 1000, 0, 30, 10, 4,
            session.getCapabilityBundle()) {
            // 匿名内部类
        };

        session.getCapabilityBundle().registerUnit(npc);

        assertEquals(session.getCapabilityBundle().getBattleId(),
            npc.getBattleSession().getBattleId(),
            "单位能力句柄 SHALL 委托回所属战斗根对象");
        assertNotNull(session.getCapabilityBundle().getUnit(npc.getObjectId()));
        assertNotNull(QuerySupport.unitQuery().getAiController(npc));

        session.getCapabilityBundle().unregisterUnit(npc.getObjectId(), "cleanup");
    }

    @Test
    @DisplayName("unregisterUnit 应清理锁定目标与战斗内注册表")
    void unregisterUnitShouldClearLockedTargetAndSessionBinding() {
        BattleSession session = BattleSessions.create(7902L, "lifecycle-unregister");
        long playerGuid = 501L;

        Hero hero = new Hero(7902001L, playerGuid, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            session.getCapabilityBundle());
        Hero target = new Hero(7902002L, 502L, 13002, "HeroB", "P2", GameObjectCamp.CAMP_2, 1000, 200,
            session.getCapabilityBundle());

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, hero.getObjectId());
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);
        session.getCapabilityBundle().setLockedTarget(playerGuid, target.getObjectId());

        assertEquals(target.getObjectId(), session.getLockedTarget(playerGuid));
        assertEquals(session.getCapabilityBundle().getBattleId(),
            target.getBattleSession().getBattleId(),
            "单位能力句柄 SHALL 委托回所属战斗根对象");

        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "test-remove");

        assertNull(session.getLockedTarget(playerGuid));
        // 构造注入后 unit 始终持有所属 session，注销只清理战斗内注册表
        assertNull(session.getCapabilityBundle().getUnit(target.getObjectId()));

        session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "cleanup");
    }

    @Test
    @DisplayName("unregisterUnit 应清理 owner 派生视野对象与额外 Light")
    void unregisterUnitShouldCleanupOwnedSightObjectsAndExtraLights() throws Exception {
        BattleSession session = BattleSessions.create(7903L, "lifecycle-owned-sight-cleanup");

        long p1 = 601L;
        long h1 = 7903001L;
        long p2 = 602L;
        long h2 = 7903002L;
        long enemyGuid = 7903003L;
        int rangeEffectId = 99031;
        int rangeUniqueId = 7701;
        int privateUniqueId = 8801;

        EffectConfig cfg = new EffectConfig(rangeEffectId, "cleanup-range-light", EffectType.RANGE,
            new CampRelationService(new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService());
        cfg.setRangeShapeType(RangeShapeType.CIRCLE);
        cfg.setRangePar1(200f);
        cfg.setRange(200f);
        cfg.setRangeHasEffect(true);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(cfg);

        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        Map<Long, List<GSToGC.DisappearInfo>> disappears = new HashMap<>();
        Set<Long> leadingReceivers = new HashSet<>();
        Set<Long> rangeEndReceivers = new HashSet<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectDisappear_VALUE) {
                    GSToGC.DisappearInfo msg = GSToGC.DisappearInfo.parseFrom(payload);
                    disappears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE) {
                    leadingReceivers.add(guid);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelRangeEnd_VALUE) {
                    rangeEndReceivers.add(guid);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        Hero hero1 = new Hero(h1, p1, 13011, "HeroOwner", "P1", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        Hero hero2 = new Hero(h2, p2, 13012, "HeroMate", "P2", GameObjectCamp.CAMP_1, 1000, 200);
        QuerySupport.unitQuery().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(0);
        hero2.setPosZ(50);

        NPC enemy = new NPC(enemyGuid, 22001, "enemy", GameObjectCamp.CAMP_2, 1000, 0, 30, 10, 4) {
            // 匿名内部类
        };
        QuerySupport.unitQuery().getCombatAccess(enemy).initialize(enemy);
        enemy.setVisible(true);
        enemy.setActive(true);
        enemy.setPosX(10_000);
        enemy.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(p1, h1);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(p2, h2);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(enemy);

        long t0 = 1000L;
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());
        assertFalse(containsAppear(appears.get(p2), enemyGuid), "前置：未加 extra light 前，远端同阵营 watcher 不应看到敌人");

        session.getCapabilityBundle().notifySkillModelRange(h1, rangeEffectId, rangeUniqueId, new Vector3(1, 0, 0),
            new Position(10_000, 0, 0));
        long privateObjGuid = session.getCapabilityBundle().getSightSystem().registerOrUpdatePrivateEffectModel(
            h1,
            31031,
            privateUniqueId,
            new Position(10_000, 0, 0));
        assertTrue(privateObjGuid > 0);

        leadingReceivers.clear();
        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            privateObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(privateObjGuid));
        assertTrue(leadingReceivers.contains(p1), "owner 删除前，owner-only 对象应仍可定向发送给 owner");
        assertFalse(leadingReceivers.contains(p2), "owner 删除前，owner-only 对象不应泄漏给队友");

        appears.clear();
        disappears.clear();
        rangeEndReceivers.clear();
        long t1 = 1200L;
        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());
        assertTrue(containsAppear(appears.get(p2), enemyGuid), "extra light 生效后，远端同阵营 watcher 应看到敌人");

        leadingReceivers.clear();
        appears.clear();
        disappears.clear();
        session.getCapabilityBundle().unregisterUnit(h1, "remove-owner");

        assertTrue(rangeEndReceivers.contains(p2), "owner 删除时应回收其 Range 并给可见 watcher 发送 RangeEnd");

        session.getCapabilityBundle().getSightSystem().aoiSendToVisibleWatchers(
            privateObjGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelLeading_VALUE,
            dummyLeadingMsg(privateObjGuid));
        assertFalse(leadingReceivers.contains(p1), "owner 删除后，owner-only 虚拟对象不应残留在旧可见索引中");
        assertFalse(leadingReceivers.contains(p2), "owner 删除后，owner-only 虚拟对象不应被任何 watcher 继续收到");

        long t2 = 1400L;
        session.getCapabilityBundle().getSightSystem().tick(t2,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());
        assertTrue(containsDisappear(disappears.get(p2), enemyGuid), "owner 删除后，其额外 Light 应被回收，远端敌人应从队友视野中消失");

        session.getCapabilityBundle().unregisterUnit(h2, "cleanup");
        session.getCapabilityBundle().unregisterUnit(enemyGuid, "cleanup");
    }
}
